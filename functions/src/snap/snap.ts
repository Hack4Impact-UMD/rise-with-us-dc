/*
 * functions/src/snap/snap.ts
 *
 * POST /snap: a photo in, up to two safe recipes out. Everything that guards the
 * Gemini key and the participants runs here, where a modified app can't skip it:
 * the photo checks, the fixed prompt, the safety policy, the validator and the
 * daily budget. Ported from GeminiSnapAndCook in core/data.
 */

import type { GeminiClient, Photo } from "./gemini";
import { LIMITS } from "./prompt";
import type { FailureReason, SafetyPolicy, SnapResponse } from "./types";
import { RecipeValidator } from "./validator";

// The app sends a JPEG of at most 1024 px a side (preparePhoto), well under this.
export const MAX_PHOTO_BYTES = 2 * 1024 * 1024;
// The app gives up after 90 s, so answer before that.
export const DEADLINE_MS = 85_000;
const ATTEMPTS = 2;
const RETRY_DELAY_MS = 500;

const JPEG_MAGIC = [0xff, 0xd8, 0xff];
const PNG_MAGIC = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];

export type SnapDeps = {
  gemini: GeminiClient;
  policy: SafetyPolicy | null;
  // Reserves one Gemini call from the daily budget; false when it is used up.
  reserve: () => Promise<boolean>;
  deadlineMs?: number;
  retryDelayMs?: number;
};

// The photo, if it is a JPEG or PNG the size limit allows.
export function readPhoto(bytes: Buffer | undefined): Photo | null {
  if (!bytes || bytes.length < PNG_MAGIC.length || bytes.length > MAX_PHOTO_BYTES) return null;
  const starts = (magic: number[]) => magic.every((byte, i) => bytes[i] === byte);
  if (starts(JPEG_MAGIC)) return { bytes, mimeType: "image/jpeg" };
  if (starts(PNG_MAGIC)) return { bytes, mimeType: "image/png" };
  return null;
}

export async function snap(photo: Photo | null, deps: SnapDeps): Promise<SnapResponse> {
  const { policy } = deps;
  if (!policy) return { result: "FAILED", reason: "NOT_CONFIGURED" };
  if (!photo) return { result: "BAD_PHOTO" };

  // A plain timer, not AbortSignal.timeout: that one doesn't keep Node 22's event loop alive.
  const controller = new AbortController();
  const timer = setTimeout(
    () => controller.abort(new DOMException("Snap & Cook deadline", "TimeoutError")),
    deps.deadlineMs ?? DEADLINE_MS
  );
  try {
    return await attempts(photo, policy, deps, controller.signal);
  } catch (error) {
    if (controller.signal.aborted) return { result: "TIMED_OUT" };
    throw error;
  } finally {
    clearTimeout(timer);
  }
}

async function attempts(
  photo: Photo,
  policy: SafetyPolicy,
  deps: SnapDeps,
  deadline: AbortSignal
): Promise<SnapResponse> {
  const validator = new RecipeValidator(policy);
  let failure: FailureReason = "INVALID_REPLY";

  for (let attempt = 0; attempt < ATTEMPTS; attempt++) {
    if (attempt > 0) await sleep(deps.retryDelayMs ?? RETRY_DELAY_MS, deadline);
    // Reserve before calling, so a failed call still counts against the budget.
    if (!(await deps.reserve())) return { result: "LIMIT_REACHED" };

    const result = await deps.gemini(photo, policy, deadline);
    if (!result.ok) {
      failure = result.reason;
      if (!result.retryable) return { result: "FAILED", reason: failure };
      continue;
    }

    const { reply } = result;
    if (!reply.foodFound && reply.recipes.length === 0) return { result: "BAD_PHOTO" };
    if (!reply.foodFound || reply.recipes.length > LIMITS.maxRecipes) {
      console.warn(`Unusable reply: foodFound=${reply.foodFound}, ${reply.recipes.length} recipes`);
      failure = "INVALID_REPLY";
      continue;
    }

    const safe = reply.recipes.filter((recipe) => {
      const problems = validator.rejections(recipe);
      if (problems.length > 0) console.info(`Rejected "${recipe.title}":\n- ${problems.join("\n- ")}`);
      return problems.length === 0;
    });
    // Even one safe recipe beats showing nothing, so don't spend a retry on more.
    if (safe.length > 0) return { result: "RECIPES", recipes: safe };
    failure = "INVALID_REPLY";
  }
  return { result: "FAILED", reason: failure };
}

function sleep(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal.aborted) return reject(signal.reason);
    const timer = setTimeout(resolve, ms);
    signal.addEventListener("abort", () => {
      clearTimeout(timer);
      reject(signal.reason);
    }, { once: true });
  });
}

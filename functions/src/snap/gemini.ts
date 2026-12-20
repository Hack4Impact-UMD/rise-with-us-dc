/*
 * functions/src/snap/gemini.ts
 *
 * One Gemini generateContent call: the fixed prompt, the policy and the photo in,
 * the decoded recipe JSON (or why there is none) out. Ported from HttpGeminiClient
 * in core/data. The key never leaves the server.
 */

import { RESPONSE_SCHEMA, STICKER_LIST, SYSTEM_INSTRUCTION } from "./prompt";
import type { FailureReason, GeneratedReply, SafetyPolicy } from "./types";

export type Photo = { bytes: Buffer; mimeType: string };

export type GeminiReply =
  | { ok: true; reply: GeneratedReply }
  | { ok: false; reason: FailureReason; retryable: boolean };

export type GeminiClient = (
  photo: Photo,
  policy: SafetyPolicy,
  signal: AbortSignal
) => Promise<GeminiReply>;

// TODO(ticket 4): check this id against Google's current model list before turning Snap & Cook on.
export const GEMINI_MODEL = "gemini-4-hydrogen";

// rise-dc-dev uses a free-tier key (an unbilled project, rise-dc-gemini-free), and the free tier is often
// refused on the newest models ("high demand"). Free-tier inputs may be used by Google, so only test
// photos go to dev; never photos taken at RISE.
const MODELS: Record<string, string> = {
  "rise-dc-dev": "gemini-3.5-flash",
};

export function modelFor(projectId: string | undefined): string {
  return (projectId && MODELS[projectId]) || GEMINI_MODEL;
}
const MAX_OUTPUT_TOKENS = 4096;

type GenerateResponse = {
  candidates?: {
    content?: { parts?: { text?: string }[] };
    finishReason?: string;
  }[];
};

export function httpGeminiClient(apiKey: string, model = GEMINI_MODEL): GeminiClient {
  return async (photo, policy, signal) => {
    if (!apiKey) throw new Error("GEMINI_API_KEY is not configured");
    let response: Response;
    try {
      response = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`,
        {
          method: "POST",
          headers: { "x-goog-api-key": apiKey, "content-type": "application/json" },
          body: JSON.stringify(generateRequest(photo, policy)),
          signal,
        }
      );
    } catch (error) {
      if (signal.aborted) throw error; // The caller's deadline, not a network failure.
      console.warn("Gemini request failed:", error);
      return { ok: false, reason: "NETWORK", retryable: true };
    }

    // Don't retry: 429 means Gemini's own limit for this period is used up.
    if (response.status === 429) return { ok: false, reason: "RATE_LIMITED", retryable: false };
    // A 5xx could be a passing problem at Google.
    if (response.status >= 500) return { ok: false, reason: "SERVICE_UNAVAILABLE", retryable: true };
    if (!response.ok) {
      console.error("Gemini rejected the request:", response.status, await response.text());
      return { ok: false, reason: "REQUEST", retryable: false };
    }

    try {
      return decode((await response.json()) as GenerateResponse);
    } catch (error) {
      if (signal.aborted) throw error;
      console.warn("Couldn't read Gemini's reply:", error);
      return { ok: false, reason: "INVALID_REPLY", retryable: true };
    }
  };
}

export function generateRequest(photo: Photo, policy: SafetyPolicy) {
  return {
    systemInstruction: {
      parts: [
        { text: SYSTEM_INSTRUCTION },
        { text: STICKER_LIST },
        { text: JSON.stringify(policy) },
      ],
    },
    contents: [{ parts: [{ inlineData: { mimeType: photo.mimeType, data: photo.bytes.toString("base64") } }] }],
    generationConfig: {
      responseMimeType: "application/json",
      responseSchema: RESPONSE_SCHEMA,
      thinkingConfig: { thinkingLevel: "LOW" },
      maxOutputTokens: MAX_OUTPUT_TOKENS,
    },
  };
}

export function decode(response: GenerateResponse): GeminiReply {
  // No candidate means Gemini blocked the request.
  const candidate = response.candidates?.[0];
  if (!candidate) return { ok: false, reason: "BLOCKED", retryable: false };
  // Reject incomplete replies; only a token-limit cut-off gets another attempt.
  if (candidate.finishReason !== "STOP") {
    return { ok: false, reason: "INVALID_REPLY", retryable: candidate.finishReason === "MAX_TOKENS" };
  }
  const text = candidate.content?.parts?.map((it) => it.text ?? "").join("");
  if (!text) return { ok: false, reason: "INVALID_REPLY", retryable: true };
  try {
    const reply = JSON.parse(text) as GeneratedReply;
    // Only the envelope here; RecipeValidator checks each recipe's shape.
    if (typeof reply?.foodFound !== "boolean" || !Array.isArray(reply.recipes ?? [])) {
      return { ok: false, reason: "INVALID_REPLY", retryable: true };
    }
    return { ok: true, reply: { foodFound: reply.foodFound, recipes: reply.recipes ?? [] } };
  } catch {
    return { ok: false, reason: "INVALID_REPLY", retryable: true };
  }
}

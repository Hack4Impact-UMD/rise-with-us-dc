/*
 * functions/src/snap/policy.ts
 *
 * The Snap & Cook safety policy for each Firebase project. A project with no policy
 * answers every /snap request with NOT_CONFIGURED, so Gemini is never called.
 *
 * rise-dc-prod stays null until the project lead confirms the never-use ingredients
 * and the allowed tools (Ticket 4). rise-dc-dev uses a made-up test policy: it is
 * NOT RISE's policy. Cookbook-style tools only, no stovetop or oven.
 */

import type { SafetyPolicy } from "./types";
import { checkPolicy } from "./validator";

export const DEBUG_TEST_POLICY: SafetyPolicy = {
  neverUseIngredients: ["peanut"],
  allowedTools: [
    "spoon", "fork", "butter knife", "knife", "cutting board", "bowl", "plate", "cup", "mug",
    "measuring cup", "measuring spoon", "whisk", "spatula", "peeler", "can opener", "microwave", "toaster",
  ],
};

const POLICIES: Record<string, SafetyPolicy | null> = {
  "rise-dc-dev": DEBUG_TEST_POLICY,
  // The emulator (functions/README.md).
  "demo-rise-dc": DEBUG_TEST_POLICY,
  "rise-dc-prod": null,
};

// The policy for the project this function runs in (GCLOUD_PROJECT is set by the runtime and the emulator).
export function policyFor(projectId: string | undefined): SafetyPolicy | null {
  const policy = projectId ? POLICIES[projectId] ?? null : null;
  return policy && checkPolicy(policy);
}

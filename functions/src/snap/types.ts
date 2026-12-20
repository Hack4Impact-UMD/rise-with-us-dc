/*
 * functions/src/snap/types.ts
 *
 * The recipe JSON Gemini writes (must match RESPONSE_SCHEMA in prompt.ts) and what
 * /snap sends back. Mirrors GeneratedReply and friends in core/data, which decode it.
 */

export type GeneratedIngredient = {
  name: string;
  amount: string;
  storeSection?: string;
  imageId?: string;
};

export type GeneratedUtensil = { name: string; imageId?: string };

export type GeneratedStep = {
  instruction: string;
  verb?: string;
  food?: string;
  onto?: string;
  into?: string;
  ingredients?: string[];
  utensils?: string[];
  safety?: string[];
};

export type GeneratedRecipe = {
  title: string;
  mealType: string;
  minutes: number;
  servings: number;
  imageId?: string;
  ingredients: GeneratedIngredient[];
  utensils: GeneratedUtensil[];
  steps: GeneratedStep[];
};

export type GeneratedReply = { foodFound: boolean; recipes: GeneratedRecipe[] };

// Same names as the app's FailureReason, so it can decode them directly.
export type FailureReason =
  | "NOT_CONFIGURED"
  | "NETWORK"
  | "SERVICE_UNAVAILABLE"
  | "REQUEST"
  | "RATE_LIMITED"
  | "INVALID_REPLY"
  | "BLOCKED";

// The /snap response body. "result" names the app's SnapResult case.
export type SnapResponse =
  | { result: "RECIPES"; recipes: GeneratedRecipe[] }
  | { result: "BAD_PHOTO" }
  | { result: "LIMIT_REACHED" }
  | { result: "TIMED_OUT" }
  | { result: "FAILED"; reason: FailureReason };

/*
 * Org-wide safety policy: what recipes must never include and which tools participants may use.
 */
export type SafetyPolicy = {
  neverUseIngredients: string[];
  allowedTools: string[];
};

/*
 * functions/src/snap/validator.ts
 *
 * Checks each recipe Gemini writes against the safety policy and the prompt's limits.
 * A recipe that breaks any rule is dropped before it reaches the app. Ported from
 * RecipeValidator in core/data (Guardrails.kt); the regexes are the same.
 */

import catalog from "./catalog.generated.json";
import { LIMITS, NO_IMAGE, SAFETY_TAGS } from "./prompt";
import type {
  GeneratedIngredient,
  GeneratedRecipe,
  GeneratedStep,
  SafetyPolicy,
} from "./types";

// "Toast" the action counts, as do "toaster" and "toasted"; "the toast" (the slice, already made) doesn't.
const HEAT = new RegExp(
  "\\b(microwav(?!e[- ]safe\\b)|toast(?=[a-z])|(?<!\\b(the|a|your|some|of) )toast\\b|" +
    "(pre|re)?heat|hot|boil|broil|melt(?!ed\\b)|steam|" +
    "bak(?!ing\\s+(powder|sheets?)\\b)|fry|stir-fr|grill|cook(?!ie|book|ed\\b)|simmer|roast|sear(?!ch)|" +
    "poach|saut|brais|stew|scald|sizzl|" +
    "oven|stove|burner|skillet)[a-z]*"
);

// "the cut tomato" is already cut, and "cutting board" names a tool, like "microwave-safe bowl". A butter
// knife isn't sharp.
// "Slice" counts only as an action: starting a sentence, after "then" or "and", before what gets
// sliced ("slice the", "slice 1"), or as "slicing". "1 slice of bread" and "the other slice" don't.
const SHARP = new RegExp(
  "\\b(((?<!butter )knife|(?<!butter )knives|(?<!pre-|\\bthe )cut(?![- ]side\\b|ting[- ]boards?\\b)|" +
    "(?<=\\bthe )cut(?=[a-z])(?!ting[- ]boards?\\b)|" +
    "(?<=^|\\. |\\bthen |\\band )slic(?!es\\b)|" +
    "slic(?=ing\\b|e (the|a|an|it|them|into|up|each|both|\\d)\\b)|" +
    "chop|dic|minc|peeler|grate|shred)" +
    "(\\b|[a-z]*(?<!ed)\\b)|" +
    "can openers?|open(ing)?( (the|a))? (cans?|canned)\\b)"
);

const RESTRICTED_TOOLS = /\b(stove|stovetop|oven|skillet|grill)\b/g;

const RAW_FOOD = new RegExp(
  "\\b(raw|uncooked|undercooked)\\s+([a-z-]+\\s+){0,2}(meats?|chicken|beef|pork|turkey|lamb|veal|ham|bacon|" +
    "sausages?|steaks?|fish|salmon|tuna|cod|tilapia|shrimp|prawns?|crabs?|lobsters?|clams?|mussels?|" +
    "oysters?|scallops?|eggs?|ducks?|venison|poultry|seafood|shellfish|squids?|sardines?|trout|livers?|" +
    "ribs?|hamburgers?(?! buns?)|meatballs?)\\b|" +
    "\\b(ceviche|(steak|beef|tuna|salmon) tartare)\\b"
);

// A number and at most two words: "1 bag", "1 jar", "2 cans", "1 small box", "3".
const AMOUNT = /^(\d+( \d+\/\d+)?|\d+\/\d+)( [a-z.]+){0,2}$/;

const escapeRegExp = (text: string) => text.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");

// Standardizes item names for comparison.
export const key = (name: string) => name.trim().toLowerCase();

const inRange = (value: number, max: number) =>
  Number.isInteger(value) && value >= 1 && value <= max;

export class RecipeValidator {
  private readonly neverUse: RegExp[];
  private readonly allowedTools: Set<string>;

  constructor(policy: SafetyPolicy) {
    this.neverUse = policy.neverUseIngredients.map(
      (name) => new RegExp(`\\b${escapeRegExp(key(name))}`)
    );
    this.allowedTools = new Set(policy.allowedTools.map(key));
  }

  // Why the recipe is turned down, one line per broken rule; empty if it's accepted.
  // Gemini's JSON is checked for shape first: the app decodes it strictly (an unknown enum value
  // fails the whole reply there), and the rules below assume the fields have the right types.
  rejections(recipe: GeneratedRecipe): string[] {
    const shape = shapeProblems(recipe);
    if (shape.length > 0) return shape;
    const out: string[] = [];
    const ingredients = recipe.ingredients ?? [];
    const utensils = recipe.utensils ?? [];
    const steps = recipe.steps ?? [];
    const ingredientNames = new Set(ingredients.map((it) => key(it.name)));
    const utensilNames = new Set(utensils.map((it) => key(it.name)));

    if (!recipe.title?.trim()) out.push("title is blank");
    if ((recipe.title ?? "").length > LIMITS.maxTitleLength) {
      out.push(`title longer than ${LIMITS.maxTitleLength}`);
    }
    if (this.mentionsForbiddenFood(recipe)) {
      out.push("mentions raw meat, fish or eggs, or a never-use ingredient");
    }
    if (!inRange(recipe.minutes, LIMITS.maxMinutes)) {
      out.push(`minutes ${recipe.minutes} not in 1..${LIMITS.maxMinutes}`);
    }
    if (!inRange(recipe.servings, LIMITS.maxServings)) {
      out.push(`servings ${recipe.servings} not in 1..${LIMITS.maxServings}`);
    }
    if (!inRange(ingredients.length, LIMITS.maxIngredients)) {
      out.push(`${ingredients.length} ingredients, allowed 1..${LIMITS.maxIngredients}`);
    }
    for (const it of ingredients.filter((it) => !acceptsIngredient(it))) {
      out.push(`ingredient "${it.name}" amount "${it.amount}" (needs a number and at most two words)`);
    }
    if (!inRange(utensils.length, LIMITS.maxUtensils)) {
      out.push(`${utensils.length} utensils, allowed 1..${LIMITS.maxUtensils}`);
    }
    for (const it of utensils.filter((it) => !this.allowedTools.has(key(it.name)))) {
      out.push(`tool "${it.name}" isn't allowed`);
    }
    if (!inRange(steps.length, LIMITS.maxSteps)) {
      out.push(`${steps.length} steps, allowed 1..${LIMITS.maxSteps}`);
    }
    steps.forEach((step, i) => {
      for (const problem of this.stepRejections(step)) out.push(`step ${i + 1}: ${problem}`);
      // A step may only point at items the recipe lists, so the app can find their pictures.
      const unlisted = [
        ...(step.ingredients ?? []).filter((it) => !ingredientNames.has(key(it))),
        ...(step.utensils ?? []).filter((it) => !utensilNames.has(key(it))),
      ];
      if (unlisted.length > 0) {
        out.push(`step ${i + 1} uses items the recipe doesn't list: ${unlisted.join(", ")}`);
      }
    });
    return out;
  }

  accepts(recipe: GeneratedRecipe): boolean {
    return this.rejections(recipe).length === 0;
  }

  private stepRejections(step: GeneratedStep): string[] {
    const out: string[] = [];
    const instruction = step.instruction ?? "";
    const text = instruction.toLowerCase();
    const safety = step.safety ?? [];
    if (!instruction.trim()) out.push("blank instruction");
    if (instruction.length > LIMITS.maxInstructionLength) out.push("instruction too long");
    if (
      safety.length > SAFETY_TAGS.length ||
      !safety.every((tag) => (SAFETY_TAGS as readonly string[]).includes(tag))
    ) {
      out.push(`unknown safety tags ${JSON.stringify(safety)}`);
    }
    const heat = HEAT.exec(text);
    if (heat && !safety.includes("HOT")) out.push(`heat word "${heat[0]}" without HOT`);
    const sharp = SHARP.exec(text);
    if (sharp && !safety.includes("SHARP")) out.push(`sharp word "${sharp[0]}" without SHARP`);
    for (const match of text.matchAll(RESTRICTED_TOOLS)) {
      if (!this.allowedTools.has(match[0])) out.push(`restricted tool "${match[0]}" not allowed`);
    }
    return out;
  }

  private mentionsForbiddenFood(recipe: GeneratedRecipe): boolean {
    // Joined with ". " so separate fields can't match as one phrase.
    const text = [
      ...(recipe.ingredients ?? []).map((it) => it.name),
      ...(recipe.steps ?? []).map((it) => it.instruction),
      recipe.title,
    ]
      .join(". ")
      .toLowerCase();
    return RAW_FOOD.test(text) || this.neverUse.some((it) => it.test(text));
  }
}

const isString = (value: unknown): value is string => typeof value === "string";
const isObject = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null && !Array.isArray(value);
const isStringArray = (value: unknown) => value === undefined || (Array.isArray(value) && value.every(isString));
const optionalString = (value: unknown) => value === undefined || isString(value);

// Type and enum checks, so a malformed recipe is rejected rather than crashing the rules or the app's decoder.
export function shapeProblems(recipe: unknown): string[] {
  if (!isObject(recipe)) return ["recipe is not an object"];
  const out: string[] = [];
  if (!isString(recipe.title)) out.push("title is not text");
  if (!catalog.mealTypes.includes(recipe.mealType as string)) out.push(`unknown mealType ${JSON.stringify(recipe.mealType)}`);
  if (typeof recipe.minutes !== "number") out.push("minutes is not a number");
  if (typeof recipe.servings !== "number") out.push("servings is not a number");
  if (!optionalString(recipe.imageId)) out.push("imageId is not text");

  const lists = { ingredients: recipe.ingredients, utensils: recipe.utensils, steps: recipe.steps };
  for (const [name, list] of Object.entries(lists)) {
    if (!Array.isArray(list) || !list.every(isObject)) out.push(`${name} is not a list of objects`);
  }
  if (out.length > 0) return out;

  (recipe.ingredients as Record<string, unknown>[]).forEach((it, i) => {
    if (!isString(it.name) || !isString(it.amount)) out.push(`ingredient ${i + 1} needs a name and an amount`);
    if (it.storeSection !== undefined && !catalog.storeSections.includes(it.storeSection as string)) {
      out.push(`ingredient ${i + 1} has unknown storeSection ${JSON.stringify(it.storeSection)}`);
    }
    if (!optionalString(it.imageId)) out.push(`ingredient ${i + 1} imageId is not text`);
  });
  (recipe.utensils as Record<string, unknown>[]).forEach((it, i) => {
    if (!isString(it.name) || !optionalString(it.imageId)) out.push(`utensil ${i + 1} needs a name`);
  });
  (recipe.steps as Record<string, unknown>[]).forEach((it, i) => {
    if (!isString(it.instruction)) out.push(`step ${i + 1} needs an instruction`);
    if (it.verb !== undefined && !(isString(it.verb) && [...catalog.stepVerbs, NO_IMAGE].includes(it.verb))) {
      out.push(`step ${i + 1} has unknown verb ${JSON.stringify(it.verb)}`);
    }
    if (![it.food, it.onto, it.into].every(optionalString)) out.push(`step ${i + 1} has a non-text input`);
    if (![it.ingredients, it.utensils, it.safety].every(isStringArray)) out.push(`step ${i + 1} has a non-text list`);
  });
  return out;
}

function acceptsIngredient(ingredient: GeneratedIngredient): boolean {
  const name = ingredient.name ?? "";
  const amount = ingredient.amount ?? "";
  return (
    name.trim().length > 0 &&
    name.length <= LIMITS.maxNameLength &&
    amount.length <= LIMITS.maxAmountLength &&
    AMOUNT.test(amount.trim().toLowerCase())
  );
}

// Throws if the policy can't be used: a blank entry, or no tools at all.
export function checkPolicy(policy: SafetyPolicy): SafetyPolicy {
  if (policy.neverUseIngredients.some((it) => !it.trim())) {
    throw new Error("neverUseIngredients has a blank entry");
  }
  if (policy.allowedTools.length === 0 || policy.allowedTools.some((it) => !it.trim())) {
    throw new Error("allowedTools is empty or has a blank entry");
  }
  return policy;
}

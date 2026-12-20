// Ported from SnapAndCookTest in core/data: the same cases, so the server's guardrails match the app's.
import assert from "node:assert/strict";
import { describe, it } from "node:test";

import { LIMITS } from "./prompt";
import type { GeneratedRecipe, GeneratedStep, SafetyPolicy } from "./types";
import { checkPolicy, RecipeValidator } from "./validator";

const policy: SafetyPolicy = { neverUseIngredients: ["peanut"], allowedTools: ["spoon"] };
const step = (instruction: string, ...safety: string[]): GeneratedStep => ({ instruction, safety });
const tools = (...names: string[]) => names.map((name) => ({ name }));
const recipe: GeneratedRecipe = {
  title: "Beans",
  mealType: "LUNCH",
  minutes: 2,
  servings: 1,
  ingredients: [{ name: "canned beans", amount: "1 can", storeSection: "PANTRY" }],
  utensils: tools("spoon"),
  steps: [step("Mix the beans.")],
};
const withIngredient = (patch: Partial<GeneratedRecipe["ingredients"][0]>) => ({
  ...recipe,
  ingredients: [{ ...recipe.ingredients[0], ...patch }],
});
const withSteps = (...steps: GeneratedStep[]) => ({ ...recipe, steps });
const validatorWith = (allowedTools: string[]) => new RecipeValidator({ ...policy, allowedTools });

describe("RecipeValidator", () => {
  it("rejects forbidden food, tools and invalid steps", () => {
    const validator = new RecipeValidator(policy);
    assert.ok(validator.accepts(recipe));
    const invalid: GeneratedRecipe[] = [
      { ...recipe, title: "" },
      { ...recipe, minutes: 16 },
      { ...recipe, minutes: 2.5 },
      { ...recipe, ingredients: [] },
      withIngredient({ name: "" }),
      withIngredient({ name: "raw chicken with cooked rice" }),
      withIngredient({ name: "Raw Eggs" }),
      withIngredient({ amount: "some" }),
      { ...recipe, utensils: tools("oven") },
      withSteps(...Array(LIMITS.maxSteps + 1).fill(recipe.steps[0])),
      withSteps(step("")),
      withSteps(step("Heat in the oven.", "HOT")),
    ];
    invalid.forEach((it) => assert.equal(validator.accepts(it), false, JSON.stringify(it)));
  });

  it("does not flag the toast itself or butter knives", () => {
    const validator = validatorWith(["spoon", "toaster", "butter knife", "knife"]);
    [
      "Put the toast on the plate.",
      "Spread jelly on the toast.",
      "Put the banana slices on top of the toast.",
      "Spread jam on a toast with the butter knife.",
    ].forEach((it) => assert.deepEqual(validator.rejections(withSteps(step(it))), [], it));
    [
      "Toast 1 slice of bread.",
      "Put the bread in the toaster.",
      "Then toast the bread.",
      "Eat the toasted bread.",
      "Spread jam with the knife.",
    ].forEach((it) => assert.equal(validator.accepts(withSteps(step(it))), false, it));
  });

  it("rejects raw meat, fish and eggs without flagging other food", () => {
    const validator = new RecipeValidator(policy);
    [
      "uncooked chicken", "undercooked beef", "raw whole egg", "Raw Eggs", "raw ground beef",
      "raw free-range chicken", "raw wild caught salmon", "raw carrots and chicken", "raw duck", "raw poultry",
      "raw seafood", "raw shellfish", "raw squid", "raw sardines", "raw trout", "raw liver", "raw ribs",
      "raw hamburger", "raw meatballs", "ceviche",
    ].forEach((name) => assert.equal(validator.accepts(withIngredient({ name })), false, name));
    assert.equal(validator.accepts(withSteps(step("Add the uncooked shrimp."))), false);
    ["raw eggplant", "raw carrots", "raw hamburger buns", "raw carrots, cooked chicken", "tartare sauce"].forEach(
      (name) => assert.ok(validator.accepts(withIngredient({ name })), name)
    );
    const separate = [
      { ...recipe.ingredients[0], name: "raw carrots" },
      { ...recipe.ingredients[0], name: "cooked chicken" },
    ];
    assert.ok(validator.accepts({ ...recipe, ingredients: separate }));
  });

  it("rejects never-use ingredients anywhere in the recipe", () => {
    const validator = new RecipeValidator(policy);
    [
      withIngredient({ name: "Peanut Butter" }),
      withIngredient({ name: "salted peanuts" }),
      { ...recipe, title: "Peanut beans" },
      withSteps(step("Add peanuts to the beans.")),
    ].forEach((it) => assert.equal(validator.accepts(it), false));
    ["canned corn", "apples", "raw carrots", "cooked chicken"].forEach((name) =>
      assert.ok(validator.accepts(withIngredient({ name })), name)
    );
  });

  it("still rejects raw food with an empty never-use list, and blank entries are invalid", () => {
    const validator = new RecipeValidator({ neverUseIngredients: [], allowedTools: ["spoon"] });
    assert.ok(validator.accepts(recipe));
    assert.equal(validator.accepts(withIngredient({ name: "raw chicken" })), false);
    assert.throws(() => checkPolicy({ neverUseIngredients: [" "], allowedTools: ["spoon"] }));
    assert.throws(() => checkPolicy({ neverUseIngredients: [], allowedTools: [] }));
  });

  it("needs SHARP to open a can but not to mention canned food", () => {
    const validator = validatorWith(["can opener"]);
    const can = { ...recipe, utensils: tools("can opener") };
    for (const opening of ["Open the can of beans.", "Open the canned beans.", "Use the can opener on the beans."]) {
      assert.equal(validator.accepts({ ...can, steps: [step(opening)] }), false, opening);
      assert.ok(validator.accepts({ ...can, steps: [step(opening, "SHARP")] }), opening);
    }
    assert.ok(validator.accepts({ ...can, steps: [step("Add the canned beans.")] }));
    assert.equal(new RecipeValidator(policy).accepts(can), false);
  });

  it("ignores case in allowed tools", () => {
    const validator = validatorWith(["Spoon", "Oven"]);
    assert.ok(validator.accepts({ ...recipe, steps: [step("Bake in the oven.", "HOT")] }));
    assert.ok(validator.accepts({ ...recipe, utensils: tools("SPOON") }));
    assert.equal(validator.accepts({ ...recipe, utensils: tools("fork") }), false);
  });

  it("keeps servings between one and the limit", () => {
    const validator = new RecipeValidator(policy);
    [1, LIMITS.maxServings].forEach((servings) => assert.ok(validator.accepts({ ...recipe, servings })));
    [0, -1, LIMITS.maxServings + 1].forEach((servings) =>
      assert.equal(validator.accepts({ ...recipe, servings }), false, String(servings))
    );
  });

  it("wants store amounts as a number and a short package", () => {
    const validator = new RecipeValidator(policy);
    ["1 bag", "1 jar", "1 loaf", "1 dozen", "2 cans", "1 small box", "3", "1 Bunch", " 1 bag "].forEach((amount) =>
      assert.ok(validator.accepts(withIngredient({ amount })), amount)
    );
    [
      "", " ", "a jar", "some", "one bag", "1 bag, any brand", "1 can (15 oz)", "1 loaf of whole wheat bread",
      "enough for the recipe",
    ].forEach((amount) => assert.equal(validator.accepts(withIngredient({ amount })), false, amount));
  });

  it("lets steps use only items the recipe lists", () => {
    const validator = new RecipeValidator(policy);
    const listed: GeneratedStep = { instruction: "Mix the beans.", ingredients: [" Canned Beans "], utensils: ["SPOON"] };
    assert.ok(validator.accepts(withSteps(listed)));
    assert.equal(validator.accepts(withSteps({ ...listed, ingredients: ["rice"] })), false);
    assert.equal(validator.accepts(withSteps({ ...listed, utensils: ["fork"] })), false);
  });

  it("needs HOT on heat words without flagging lookalikes", () => {
    const validator = validatorWith(["spoon", "oven", "stove", "skillet", "grill"]);
    [
      "Cook the beans.", "Simmer the beans.", "Roast the beans.", "Sear the beans.", "Poach the beans.",
      "Saute the beans.", "Sauté the beans.", "Reheat the beans.", "Preheat the oven.", "Fry the beans.",
      "Stir-fry the beans.", "Stir-fried beans.", "Braise the beans.", "Stew the beans.", "Scald the milk.",
      "Put the pan on the burner.", "Use the stove.", "Warm the skillet.", "Bake the beans.",
      "Add baking powder, then bake.", "Baking the beans.", "Melt the butter.", "Melting the butter.",
      "Add the melted butter, then melt the cheese.", "Bake on the baking sheet.",
      "Microwave the bowl.", "Put the microwave-safe bowl in the microwave.",
      "Microwave the microwave-safe bowl.", "Microwaving the peas.",
      "Cooking the beans.", "Add the cooked beef, then cook the rice.",
    ].forEach((it) => {
      assert.equal(validator.accepts(withSteps(step(it))), false, it);
      assert.ok(validator.accepts(withSteps(step(it, "HOT"))), it);
    });
    [
      "Add the cookies.", "Follow the cookbook.", "Search the pantry.", "Add the chard.", "Add the baking powder.",
      "Stir in Baking Powder.", "Add the melted butter.", "Stir until Melted.", "Place the bagels on a baking sheet.",
      "Line two Baking Sheets with paper.", "Add green peas to the microwave-safe bowl.",
      "Mix the peas in the Microwave-Safe Bowl.", "Pour the milk into the microwave safe bowl.",
      "Mix the warm fruit with the spoon.", "Scoop 2 tablespoons of cooked ground beef into each taco shell.",
    ].forEach((it) => assert.deepEqual(validator.rejections(withSteps(step(it))), [], it));
  });

  it("needs SHARP on knife actions", () => {
    const validator = validatorWith(["spoon", "knife"]);
    [
      "Slice the bagel.", "Slicing the bagel.", "Cut the bagel into slices.", "Cut the bagel.", "Cutting the bagel.",
      "Chop the onion.", "Dice the tomato.", "Mince the garlic.", "Peel the potato with the peeler.",
      "Grate the cheese.", "Shred the cheese.", "Shredding the cheese.", "Use the knife.",
      "Add the slices, then slice the bagel.", "Add the shredded cheese, then shred the lettuce.",
      "Add the pre-cut carrots, then cut the bagel.", "Place the bagel cut side up, then cut the apple.",
      "Put 1 slice of bread on the plate, then slice the tomato.",
      "Put the cut tomato in the bowl, then cut the avocado.", "Cut the apple on the cutting board.",
      "Slice bananas into the bowl.", "Put the bread on the plate. Slice the tomato.",
      "Put the bread on the plate and slice the tomato.", "Use the knife to slice 2 apples.",
      "Keep slicing the bread.", "Put the apple on the cutting board, then cutting the apple.",
    ].forEach((it) => {
      assert.equal(validator.accepts(withSteps(step(it))), false, it);
      assert.ok(validator.accepts(withSteps(step(it, "SHARP"))), it);
    });
  });

  it("does not need SHARP for prepared food or cutting boards", () => {
    const validator = validatorWith(["spoon", "knife"]);
    [
      "Top with pepperoni slices.", "Add the Apple Slices.", "Put 1 slice of bread on the plate.",
      "Put a slice of cheese on top of the bread.", "Put 12 slice of cheese on the plate.",
      "Put the cut tomato into the bowl.", "Put the other slice of bread on top.", "Put each slice on the plate.",
      "Put the top slice on the sandwich.", "Sliced apples go in the bowl.", "Place the apple on the cutting board.",
      "Put the bread on a cutting-board.", "Wash the cutting boards.",
      "Sprinkle the shredded mozzarella cheese on top.", "Use sliced bagels.", "Add the chopped onion.",
      "Add the Diced tomatoes.", "Add the minced garlic.", "Add the peeled banana.", "Add the grated cheese.",
      "Add the pre-cut carrots.", "Add the precut carrots.", "Place the bagel cut side up.",
      "Place the bagel cut-side up.",
    ].forEach((it) => assert.deepEqual(validator.rejections(withSteps(step(it))), [], it));
  });

  it("rejects unknown safety tags", () => {
    const validator = validatorWith(["microwave", "knife"]);
    const warm = { ...recipe, utensils: tools("microwave", "knife") };
    assert.ok(validator.accepts({ ...warm, steps: [step("Microwave the beans.", "HOT"), step("Slice the food.", "SHARP")] }));
    assert.equal(validator.accepts({ ...warm, steps: [step("Microwave the beans.", "UNKNOWN")] }), false);
  });

  it("rejects malformed recipes instead of crashing", () => {
    const validator = new RecipeValidator(policy);
    const malformed: unknown[] = [
      null,
      "Beans",
      { title: "Beans", mealType: "LUNCH", minutes: 2, servings: 1 },
      { ...recipe, ingredients: [{ amount: "1 can" }] },
      { ...recipe, ingredients: [null] },
      { ...recipe, utensils: [{}] },
      { ...recipe, steps: "Mix" },
      { ...recipe, steps: [{ instruction: "Mix.", safety: "HOT" }] },
      { ...recipe, steps: [{ instruction: "Mix.", ingredients: [1] }] },
      { ...recipe, steps: [{ instruction: 5 }] },
    ];
    for (const it of malformed) {
      assert.doesNotThrow(() => validator.rejections(it as GeneratedRecipe), JSON.stringify(it));
      assert.equal(validator.accepts(it as GeneratedRecipe), false, JSON.stringify(it));
    }
  });

  it("rejects enum values the app can't decode", () => {
    const validator = new RecipeValidator(policy);
    assert.equal(validator.accepts({ ...recipe, mealType: "BRUNCH" }), false);
    assert.equal(validator.accepts(withIngredient({ storeSection: "AISLE_9" })), false);
    assert.equal(validator.accepts(withSteps({ instruction: "Mix the beans.", verb: "JUGGLE" })), false);
    assert.ok(validator.accepts(withSteps({ instruction: "Mix the beans.", verb: "MIX" })));
    assert.ok(validator.accepts(withSteps({ instruction: "Mix the beans.", verb: "NONE" })));
  });
});

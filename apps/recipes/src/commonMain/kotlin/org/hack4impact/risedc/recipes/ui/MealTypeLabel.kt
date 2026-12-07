package org.hack4impact.risedc.recipes.ui

import androidx.compose.runtime.Composable
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.meal_breakfast
import org.hack4impact.risedc.recipes.resources.meal_dessert
import org.hack4impact.risedc.recipes.resources.meal_dinner
import org.hack4impact.risedc.recipes.resources.meal_lunch
import org.hack4impact.risedc.recipes.resources.meal_snack
import org.jetbrains.compose.resources.stringResource

/** A meal type's name, as the Add Recipe dropdown and the recipe page show it. */
@Composable
internal fun mealTypeLabel(type: MealType): String = stringResource(
    when (type) {
        MealType.BREAKFAST -> Res.string.meal_breakfast
        MealType.LUNCH -> Res.string.meal_lunch
        MealType.DINNER -> Res.string.meal_dinner
        MealType.SNACK -> Res.string.meal_snack
        MealType.DESSERT -> Res.string.meal_dessert
    },
)

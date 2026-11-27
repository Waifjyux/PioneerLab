package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.GeneratorFuel;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * Fuel of the Alien Power Augmenter in Satisfactory 1.2, modelled as a recipe.
 * One Alien Power Matrix lasts 12 s and adds +20% grid boost (on top of the base +10%).
 */
public enum AlienPowerAugmenterFuels implements GeneratorFuel {

    ALIEN_POWER_MATRIX(new Recipe(
            "Alien Power Matrix", false,
            List.of(
                new RecipeThroughput(Resource.ALIEN_POWER_MATRIX, 1f, 5f)
            ),
            List.of()
    ));

    private final Recipe recipe;

    AlienPowerAugmenterFuels(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

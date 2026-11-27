package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.GeneratorFuel;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All fuels of the Coal-Powered Generator (75 MW) in Satisfactory 1.2, modelled as recipes.
 * One cycle = 1 fuel item / 1 m³ fuel. Per minute values at 100% clock speed (fluids in m³).
 * Consumption per minute = power (MW) * 60 / energy value of the fuel (MJ).
 */
public enum CoalGeneratorFuels implements GeneratorFuel {

    // 300 MJ/item
    COAL(new Recipe(
            "Coal", false,
            List.of(
                new RecipeThroughput(Resource.COAL, 1f, 15f),
                new RecipeThroughput(Resource.WATER, 3f, 45f)
            ),
            List.of()
    )),

    // 630 MJ/item
    COMPACTED_COAL(new Recipe(
            "Compacted Coal", false,
            List.of(
                new RecipeThroughput(Resource.COMPACTED_COAL, 1f, 7.142857f),
                new RecipeThroughput(Resource.WATER, 6.3f, 45f)
            ),
            List.of()
    )),

    // 180 MJ/item
    PETROLEUM_COKE(new Recipe(
            "Petroleum Coke", false,
            List.of(
                new RecipeThroughput(Resource.PETROLEUM_COKE, 1f, 25f),
                new RecipeThroughput(Resource.WATER, 1.8f, 45f)
            ),
            List.of()
    ));

    private final Recipe recipe;

    CoalGeneratorFuels(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

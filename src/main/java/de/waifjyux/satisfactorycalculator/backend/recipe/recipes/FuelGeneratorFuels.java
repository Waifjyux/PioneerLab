package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.GeneratorFuel;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All fuels of the Fuel-Powered Generator (250 MW) in Satisfactory 1.2, modelled as recipes.
 * One cycle = 1 fuel item / 1 m³ fuel. Per minute values at 100% clock speed (fluids in m³).
 * Consumption per minute = power (MW) * 60 / energy value of the fuel (MJ).
 */
public enum FuelGeneratorFuels implements GeneratorFuel {

    // 750 MJ/m³
    FUEL(new Recipe(
            "Fuel", false,
            List.of(
                new RecipeThroughput(Resource.FUEL, 1f, 20f)
            ),
            List.of()
    )),

    // 2000 MJ/m³
    TURBOFUEL(new Recipe(
            "Turbofuel", false,
            List.of(
                new RecipeThroughput(Resource.TURBOFUEL, 1f, 7.5f)
            ),
            List.of()
    )),

    // 750 MJ/m³
    LIQUID_BIOFUEL(new Recipe(
            "Liquid Biofuel", false,
            List.of(
                new RecipeThroughput(Resource.LIQUID_BIOFUEL, 1f, 20f)
            ),
            List.of()
    )),

    // 3600 MJ/m³
    ROCKET_FUEL(new Recipe(
            "Rocket Fuel", false,
            List.of(
                new RecipeThroughput(Resource.ROCKET_FUEL, 1f, 4.166667f)
            ),
            List.of()
    )),

    // 5000 MJ/m³
    IONIZED_FUEL(new Recipe(
            "Ionized Fuel", false,
            List.of(
                new RecipeThroughput(Resource.IONIZED_FUEL, 1f, 3f)
            ),
            List.of()
    ));

    private final Recipe recipe;

    FuelGeneratorFuels(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

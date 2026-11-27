package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All fuels of the Nuclear Power Plant (2500 MW) in Satisfactory 1.2, modelled as recipes.
 * One cycle = 1 fuel item / 1 m³ fuel. Per minute values at 100% clock speed (fluids in m³).
 * Consumption per minute = power (MW) * 60 / energy value of the fuel (MJ).
 */
public enum NuclearPowerPlantFuels implements MachineRecipe {

    // 750000 MJ/item
    URANIUM_FUEL_ROD(new Recipe(
            "Uranium Fuel Rod", false,
            List.of(
                new RecipeThroughput(Resource.URANIUM_FUEL_ROD, 1f, 0.2f),
                new RecipeThroughput(Resource.WATER, 1200f, 240f)
            ),
            List.of(
                new RecipeThroughput(Resource.URANIUM_WASTE, 50f, 10f)
            )
    )),

    // 1500000 MJ/item
    PLUTONIUM_FUEL_ROD(new Recipe(
            "Plutonium Fuel Rod", false,
            List.of(
                new RecipeThroughput(Resource.PLUTONIUM_FUEL_ROD, 1f, 0.1f),
                new RecipeThroughput(Resource.WATER, 2400f, 240f)
            ),
            List.of(
                new RecipeThroughput(Resource.PLUTONIUM_WASTE, 10f, 1f)
            )
    )),

    // 150000 MJ/item
    FICSONIUM_FUEL_ROD(new Recipe(
            "Ficsonium Fuel Rod", false,
            List.of(
                new RecipeThroughput(Resource.FICSONIUM_FUEL_ROD, 1f, 1f),
                new RecipeThroughput(Resource.WATER, 240f, 240f)
            ),
            List.of()
    ));

    private final Recipe recipe;

    NuclearPowerPlantFuels(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

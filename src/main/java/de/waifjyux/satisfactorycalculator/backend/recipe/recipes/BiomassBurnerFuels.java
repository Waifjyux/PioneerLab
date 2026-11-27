package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.GeneratorFuel;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All fuels of the Biomass Burner (30 MW) in Satisfactory 1.2, modelled as recipes.
 * One cycle = 1 fuel item / 1 m³ fuel. Per minute values at 100% clock speed (fluids in m³).
 * Consumption per minute = power (MW) * 60 / energy value of the fuel (MJ).
 */
public enum BiomassBurnerFuels implements GeneratorFuel {

    // 15 MJ/item
    LEAVES(new Recipe(
            "Leaves", false,
            List.of(
                new RecipeThroughput(Resource.LEAVES, 1f, 120f)
            ),
            List.of()
    )),

    // 100 MJ/item
    WOOD(new Recipe(
            "Wood", false,
            List.of(
                new RecipeThroughput(Resource.WOOD, 1f, 18f)
            ),
            List.of()
    )),

    // 20 MJ/item
    MYCELIA(new Recipe(
            "Mycelia", false,
            List.of(
                new RecipeThroughput(Resource.MYCELIA, 1f, 90f)
            ),
            List.of()
    )),

    // 180 MJ/item
    BIOMASS(new Recipe(
            "Biomass", false,
            List.of(
                new RecipeThroughput(Resource.BIOMASS, 1f, 10f)
            ),
            List.of()
    )),

    // 450 MJ/item
    SOLID_BIOFUEL(new Recipe(
            "Solid Biofuel", false,
            List.of(
                new RecipeThroughput(Resource.SOLID_BIOFUEL, 1f, 4f)
            ),
            List.of()
    )),

    // 750 MJ/item
    PACKAGED_LIQUID_BIOFUEL(new Recipe(
            "Packaged Liquid Biofuel", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_LIQUID_BIOFUEL, 1f, 2.4f)
            ),
            List.of()
    ));

    private final Recipe recipe;

    BiomassBurnerFuels(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

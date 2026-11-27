package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All Smelter recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum SmelterRecipes implements MachineRecipe {

    CATERIUM_INGOT(new Recipe(
            "Caterium Ingot", false,
            List.of(
                new RecipeThroughput(Resource.CATERIUM_ORE, 3f, 45f)
            ),
            List.of(
                new RecipeThroughput(Resource.CATERIUM_INGOT, 1f, 15f)
            )
    )),

    COPPER_INGOT(new Recipe(
            "Copper Ingot", false,
            List.of(
                new RecipeThroughput(Resource.COPPER_ORE, 1f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 1f, 30f)
            )
    )),

    IRON_INGOT(new Recipe(
            "Iron Ingot", false,
            List.of(
                new RecipeThroughput(Resource.IRON_ORE, 1f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 1f, 30f)
            )
    )),

    ALT_PURE_ALUMINUM_INGOT(new Recipe(
            "Pure Aluminum Ingot", true,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_SCRAP, 2f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 1f, 30f)
            )
    ));

    private final Recipe recipe;

    SmelterRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

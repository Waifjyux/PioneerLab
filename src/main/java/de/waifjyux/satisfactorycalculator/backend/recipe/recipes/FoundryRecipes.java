package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All Foundry recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum FoundryRecipes implements MachineRecipe {

    ALUMINUM_INGOT(new Recipe(
            "Aluminum Ingot", false,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_SCRAP, 6f, 90f),
                new RecipeThroughput(Resource.SILICA, 5f, 75f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 4f, 60f)
            )
    )),

    STEEL_INGOT(new Recipe(
            "Steel Ingot", false,
            List.of(
                new RecipeThroughput(Resource.IRON_ORE, 3f, 45f),
                new RecipeThroughput(Resource.COAL, 3f, 45f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 3f, 45f)
            )
    )),

    ALT_BASIC_IRON_INGOT(new Recipe(
            "Basic Iron Ingot", true,
            List.of(
                new RecipeThroughput(Resource.IRON_ORE, 5f, 25f),
                new RecipeThroughput(Resource.LIMESTONE, 8f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 10f, 50f)
            )
    )),

    ALT_COKE_STEEL_INGOT(new Recipe(
            "Coke Steel Ingot", true,
            List.of(
                new RecipeThroughput(Resource.IRON_ORE, 15f, 75f),
                new RecipeThroughput(Resource.PETROLEUM_COKE, 15f, 75f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 20f, 100f)
            )
    )),

    ALT_COMPACTED_STEEL_INGOT(new Recipe(
            "Compacted Steel Ingot", true,
            List.of(
                new RecipeThroughput(Resource.IRON_ORE, 2f, 5f),
                new RecipeThroughput(Resource.COMPACTED_COAL, 1f, 2.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 4f, 10f)
            )
    )),

    ALT_COPPER_ALLOY_INGOT(new Recipe(
            "Copper Alloy Ingot", true,
            List.of(
                new RecipeThroughput(Resource.COPPER_ORE, 5f, 50f),
                new RecipeThroughput(Resource.IRON_ORE, 5f, 50f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 10f, 100f)
            )
    )),

    ALT_FUSED_QUARTZ_CRYSTAL(new Recipe(
            "Fused Quartz Crystal", true,
            List.of(
                new RecipeThroughput(Resource.RAW_QUARTZ, 25f, 75f),
                new RecipeThroughput(Resource.COAL, 12f, 36f)
            ),
            List.of(
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 18f, 54f)
            )
    )),

    ALT_IRON_ALLOY_INGOT(new Recipe(
            "Iron Alloy Ingot", true,
            List.of(
                new RecipeThroughput(Resource.IRON_ORE, 8f, 40f),
                new RecipeThroughput(Resource.COPPER_ORE, 2f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 15f, 75f)
            )
    )),

    ALT_MOLDED_BEAM(new Recipe(
            "Molded Beam", true,
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 24f, 120f),
                new RecipeThroughput(Resource.CONCRETE, 16f, 80f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_BEAM, 9f, 45f)
            )
    )),

    ALT_MOLDED_STEEL_PIPE(new Recipe(
            "Molded Steel Pipe", true,
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 5f, 50f),
                new RecipeThroughput(Resource.CONCRETE, 3f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_PIPE, 5f, 50f)
            )
    )),

    ALT_SOLID_STEEL_INGOT(new Recipe(
            "Solid Steel Ingot", true,
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 2f, 40f),
                new RecipeThroughput(Resource.COAL, 2f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 3f, 60f)
            )
    )),

    ALT_STEEL_CAST_PLATE(new Recipe(
            "Steel Cast Plate", true,
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 1f, 15f),
                new RecipeThroughput(Resource.STEEL_INGOT, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_PLATE, 3f, 45f)
            )
    )),

    ALT_TEMPERED_CATERIUM_INGOT(new Recipe(
            "Tempered Caterium Ingot", true,
            List.of(
                new RecipeThroughput(Resource.CATERIUM_ORE, 6f, 45f),
                new RecipeThroughput(Resource.PETROLEUM_COKE, 2f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.CATERIUM_INGOT, 3f, 22.5f)
            )
    )),

    ALT_TEMPERED_COPPER_INGOT(new Recipe(
            "Tempered Copper Ingot", true,
            List.of(
                new RecipeThroughput(Resource.COPPER_ORE, 5f, 25f),
                new RecipeThroughput(Resource.PETROLEUM_COKE, 8f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 12f, 60f)
            )
    ));

    private final Recipe recipe;

    FoundryRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

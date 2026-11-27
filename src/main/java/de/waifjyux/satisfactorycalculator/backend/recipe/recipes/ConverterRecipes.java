package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All Converter recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum ConverterRecipes implements MachineRecipe {

    BAUXITE_CATERIUM(new Recipe(
            "Bauxite (Caterium)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.CATERIUM_ORE, 15f, 150f)
            ),
            List.of(
                new RecipeThroughput(Resource.BAUXITE, 12f, 120f)
            )
    )),

    BAUXITE_COPPER(new Recipe(
            "Bauxite (Copper)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.COPPER_ORE, 18f, 180f)
            ),
            List.of(
                new RecipeThroughput(Resource.BAUXITE, 12f, 120f)
            )
    )),

    CATERIUM_ORE_COPPER(new Recipe(
            "Caterium Ore (Copper)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.COPPER_ORE, 15f, 150f)
            ),
            List.of(
                new RecipeThroughput(Resource.CATERIUM_ORE, 12f, 120f)
            )
    )),

    CATERIUM_ORE_QUARTZ(new Recipe(
            "Caterium Ore (Quartz)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.RAW_QUARTZ, 12f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.CATERIUM_ORE, 12f, 120f)
            )
    )),

    COAL_IRON(new Recipe(
            "Coal (Iron)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.IRON_ORE, 18f, 180f)
            ),
            List.of(
                new RecipeThroughput(Resource.COAL, 12f, 120f)
            )
    )),

    COAL_LIMESTONE(new Recipe(
            "Coal (Limestone)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.LIMESTONE, 36f, 360f)
            ),
            List.of(
                new RecipeThroughput(Resource.COAL, 12f, 120f)
            )
    )),

    COPPER_ORE_QUARTZ(new Recipe(
            "Copper Ore (Quartz)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.RAW_QUARTZ, 10f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_ORE, 12f, 120f)
            )
    )),

    COPPER_ORE_SULFUR(new Recipe(
            "Copper Ore (Sulfur)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.SULFUR, 12f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_ORE, 12f, 120f)
            )
    )),

    DARK_MATTER_RESIDUE(new Recipe(
            "Dark Matter Residue", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 5f, 50f)
            ),
            List.of(
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 10f, 100f)
            )
    )),

    EXCITED_PHOTONIC_MATTER(new Recipe(
            "Excited Photonic Matter", false,
            List.of(
                
            ),
            List.of(
                new RecipeThroughput(Resource.EXCITED_PHOTONIC_MATTER, 10f, 200f)
            )
    )),

    FICSITE_INGOT_ALUMINUM(new Recipe(
            "Ficsite Ingot (Aluminum)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 2f, 60f),
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 4f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.FICSITE_INGOT, 1f, 30f)
            )
    )),

    FICSITE_INGOT_CATERIUM(new Recipe(
            "Ficsite Ingot (Caterium)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 3f, 45f),
                new RecipeThroughput(Resource.CATERIUM_INGOT, 4f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.FICSITE_INGOT, 1f, 15f)
            )
    )),

    FICSITE_INGOT_IRON(new Recipe(
            "Ficsite Ingot (Iron)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 4f, 40f),
                new RecipeThroughput(Resource.IRON_INGOT, 24f, 240f)
            ),
            List.of(
                new RecipeThroughput(Resource.FICSITE_INGOT, 1f, 10f)
            )
    )),

    IRON_ORE_LIMESTONE(new Recipe(
            "Iron Ore (Limestone)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.LIMESTONE, 24f, 240f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_ORE, 12f, 120f)
            )
    )),

    LIMESTONE_SULFUR(new Recipe(
            "Limestone (Sulfur)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.SULFUR, 2f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.LIMESTONE, 12f, 120f)
            )
    )),

    NITROGEN_GAS_BAUXITE(new Recipe(
            "Nitrogen Gas (Bauxite)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.BAUXITE, 10f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.NITROGEN_GAS, 12f, 120f)
            )
    )),

    NITROGEN_GAS_CATERIUM(new Recipe(
            "Nitrogen Gas (Caterium)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.CATERIUM_ORE, 12f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.NITROGEN_GAS, 12f, 120f)
            )
    )),

    RAW_QUARTZ_BAUXITE(new Recipe(
            "Raw Quartz (Bauxite)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.BAUXITE, 10f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.RAW_QUARTZ, 12f, 120f)
            )
    )),

    RAW_QUARTZ_COAL(new Recipe(
            "Raw Quartz (Coal)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.COAL, 24f, 240f)
            ),
            List.of(
                new RecipeThroughput(Resource.RAW_QUARTZ, 12f, 120f)
            )
    )),

    SULFUR_COAL(new Recipe(
            "Sulfur (Coal)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.COAL, 20f, 200f)
            ),
            List.of(
                new RecipeThroughput(Resource.SULFUR, 12f, 120f)
            )
    )),

    SULFUR_IRON(new Recipe(
            "Sulfur (Iron)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.IRON_ORE, 30f, 300f)
            ),
            List.of(
                new RecipeThroughput(Resource.SULFUR, 12f, 120f)
            )
    )),

    TIME_CRYSTAL(new Recipe(
            "Time Crystal", false,
            List.of(
                new RecipeThroughput(Resource.DIAMONDS, 2f, 12f)
            ),
            List.of(
                new RecipeThroughput(Resource.TIME_CRYSTAL, 1f, 6f)
            )
    )),

    URANIUM_ORE_BAUXITE(new Recipe(
            "Uranium Ore (Bauxite)", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 10f),
                new RecipeThroughput(Resource.BAUXITE, 48f, 480f)
            ),
            List.of(
                new RecipeThroughput(Resource.URANIUM, 12f, 120f)
            )
    )),

    ALT_DARK_ION_FUEL(new Recipe(
            "Dark-Ion Fuel", true,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_ROCKET_FUEL, 12f, 240f),
                new RecipeThroughput(Resource.DARK_MATTER_CRYSTAL, 4f, 80f)
            ),
            List.of(
                new RecipeThroughput(Resource.IONIZED_FUEL, 10f, 200f),
                new RecipeThroughput(Resource.COMPACTED_COAL, 2f, 40f)
            )
    )),

    ALT_PINK_DIAMONDS(new Recipe(
            "Pink Diamonds", true,
            List.of(
                new RecipeThroughput(Resource.COAL, 8f, 120f),
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 3f, 45f)
            ),
            List.of(
                new RecipeThroughput(Resource.DIAMONDS, 1f, 15f)
            )
    ));

    private final Recipe recipe;

    ConverterRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

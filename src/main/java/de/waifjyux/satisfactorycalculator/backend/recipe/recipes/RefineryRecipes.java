package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All Refinery recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum RefineryRecipes implements MachineRecipe {

    ALUMINA_SOLUTION(new Recipe(
            "Alumina Solution", false,
            List.of(
                new RecipeThroughput(Resource.BAUXITE, 12f, 120f),
                new RecipeThroughput(Resource.WATER, 18f, 180f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINA_SOLUTION, 12f, 120f),
                new RecipeThroughput(Resource.SILICA, 5f, 50f)
            )
    )),

    ALUMINUM_SCRAP(new Recipe(
            "Aluminum Scrap", false,
            List.of(
                new RecipeThroughput(Resource.ALUMINA_SOLUTION, 4f, 240f),
                new RecipeThroughput(Resource.COAL, 2f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_SCRAP, 6f, 360f),
                new RecipeThroughput(Resource.WATER, 2f, 120f)
            )
    )),

    FUEL(new Recipe(
            "Fuel", false,
            List.of(
                new RecipeThroughput(Resource.CRUDE_OIL, 6f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.FUEL, 4f, 40f),
                new RecipeThroughput(Resource.POLYMER_RESIN, 3f, 30f)
            )
    )),

    IONIZED_FUEL(new Recipe(
            "Ionized Fuel", false,
            List.of(
                new RecipeThroughput(Resource.ROCKET_FUEL, 16f, 40f),
                new RecipeThroughput(Resource.POWER_SHARD, 1f, 2.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.IONIZED_FUEL, 16f, 40f),
                new RecipeThroughput(Resource.COMPACTED_COAL, 2f, 5f)
            )
    )),

    LIQUID_BIOFUEL(new Recipe(
            "Liquid Biofuel", false,
            List.of(
                new RecipeThroughput(Resource.SOLID_BIOFUEL, 6f, 90f),
                new RecipeThroughput(Resource.WATER, 3f, 45f)
            ),
            List.of(
                new RecipeThroughput(Resource.LIQUID_BIOFUEL, 4f, 60f)
            )
    )),

    PETROLEUM_COKE(new Recipe(
            "Petroleum Coke", false,
            List.of(
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 4f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.PETROLEUM_COKE, 12f, 120f)
            )
    )),

    PLASTIC(new Recipe(
            "Plastic", false,
            List.of(
                new RecipeThroughput(Resource.CRUDE_OIL, 3f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.PLASTIC, 2f, 20f),
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 1f, 10f)
            )
    )),

    RESIDUAL_FUEL(new Recipe(
            "Residual Fuel", false,
            List.of(
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 6f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.FUEL, 4f, 40f)
            )
    )),

    RESIDUAL_PLASTIC(new Recipe(
            "Residual Plastic", false,
            List.of(
                new RecipeThroughput(Resource.POLYMER_RESIN, 6f, 60f),
                new RecipeThroughput(Resource.WATER, 2f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.PLASTIC, 2f, 20f)
            )
    )),

    RESIDUAL_RUBBER(new Recipe(
            "Residual Rubber", false,
            List.of(
                new RecipeThroughput(Resource.POLYMER_RESIN, 4f, 40f),
                new RecipeThroughput(Resource.WATER, 4f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.RUBBER, 2f, 20f)
            )
    )),

    RUBBER(new Recipe(
            "Rubber", false,
            List.of(
                new RecipeThroughput(Resource.CRUDE_OIL, 3f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.RUBBER, 2f, 20f),
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 2f, 20f)
            )
    )),

    SMOKELESS_POWDER(new Recipe(
            "Smokeless Powder", false,
            List.of(
                new RecipeThroughput(Resource.BLACK_POWDER, 2f, 20f),
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 1f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.SMOKELESS_POWDER, 2f, 20f)
            )
    )),

    SULFURIC_ACID(new Recipe(
            "Sulfuric Acid", false,
            List.of(
                new RecipeThroughput(Resource.SULFUR, 5f, 50f),
                new RecipeThroughput(Resource.WATER, 5f, 50f)
            ),
            List.of(
                new RecipeThroughput(Resource.SULFURIC_ACID, 5f, 50f)
            )
    )),

    ALT_COATED_CABLE(new Recipe(
            "Coated Cable", true,
            List.of(
                new RecipeThroughput(Resource.WIRE, 5f, 37.5f),
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 2f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.CABLE, 9f, 67.5f)
            )
    )),

    ALT_DILUTED_PACKAGED_FUEL(new Recipe(
            "Diluted Packaged Fuel", true,
            List.of(
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 1f, 30f),
                new RecipeThroughput(Resource.PACKAGED_WATER, 2f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_FUEL, 2f, 60f)
            )
    )),

    ALT_ELECTRODE_ALUMINUM_SCRAP(new Recipe(
            "Electrode Aluminum Scrap", true,
            List.of(
                new RecipeThroughput(Resource.ALUMINA_SOLUTION, 12f, 180f),
                new RecipeThroughput(Resource.PETROLEUM_COKE, 4f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_SCRAP, 20f, 300f),
                new RecipeThroughput(Resource.WATER, 7f, 105f)
            )
    )),

    ALT_HEAVY_OIL_RESIDUE(new Recipe(
            "Heavy Oil Residue", true,
            List.of(
                new RecipeThroughput(Resource.CRUDE_OIL, 3f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 4f, 40f),
                new RecipeThroughput(Resource.POLYMER_RESIN, 2f, 20f)
            )
    )),

    ALT_LEACHED_CATERIUM_INGOT(new Recipe(
            "Leached Caterium Ingot", true,
            List.of(
                new RecipeThroughput(Resource.CATERIUM_ORE, 9f, 54f),
                new RecipeThroughput(Resource.SULFURIC_ACID, 5f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.CATERIUM_INGOT, 6f, 36f)
            )
    )),

    ALT_LEACHED_COPPER_INGOT(new Recipe(
            "Leached Copper Ingot", true,
            List.of(
                new RecipeThroughput(Resource.COPPER_ORE, 9f, 45f),
                new RecipeThroughput(Resource.SULFURIC_ACID, 5f, 25f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 22f, 110f)
            )
    )),

    ALT_LEACHED_IRON_INGOT(new Recipe(
            "Leached Iron Ingot", true,
            List.of(
                new RecipeThroughput(Resource.IRON_ORE, 5f, 50f),
                new RecipeThroughput(Resource.SULFURIC_ACID, 1f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 10f, 100f)
            )
    )),

    ALT_POLYESTER_FABRIC(new Recipe(
            "Polyester Fabric", true,
            List.of(
                new RecipeThroughput(Resource.POLYMER_RESIN, 1f, 30f),
                new RecipeThroughput(Resource.WATER, 1f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.FABRIC, 1f, 30f)
            )
    )),

    ALT_POLYMER_RESIN(new Recipe(
            "Polymer Resin", true,
            List.of(
                new RecipeThroughput(Resource.CRUDE_OIL, 6f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.POLYMER_RESIN, 13f, 130f),
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 2f, 20f)
            )
    )),

    ALT_PURE_CATERIUM_INGOT(new Recipe(
            "Pure Caterium Ingot", true,
            List.of(
                new RecipeThroughput(Resource.CATERIUM_ORE, 2f, 24f),
                new RecipeThroughput(Resource.WATER, 2f, 24f)
            ),
            List.of(
                new RecipeThroughput(Resource.CATERIUM_INGOT, 1f, 12f)
            )
    )),

    ALT_PURE_COPPER_INGOT(new Recipe(
            "Pure Copper Ingot", true,
            List.of(
                new RecipeThroughput(Resource.COPPER_ORE, 6f, 15f),
                new RecipeThroughput(Resource.WATER, 4f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 15f, 37.5f)
            )
    )),

    ALT_PURE_IRON_INGOT(new Recipe(
            "Pure Iron Ingot", true,
            List.of(
                new RecipeThroughput(Resource.IRON_ORE, 7f, 35f),
                new RecipeThroughput(Resource.WATER, 4f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 13f, 65f)
            )
    )),

    ALT_PURE_QUARTZ_CRYSTAL(new Recipe(
            "Pure Quartz Crystal", true,
            List.of(
                new RecipeThroughput(Resource.RAW_QUARTZ, 9f, 67.5f),
                new RecipeThroughput(Resource.WATER, 5f, 37.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 7f, 52.5f)
            )
    )),

    ALT_QUARTZ_PURIFICATION(new Recipe(
            "Quartz Purification", true,
            List.of(
                new RecipeThroughput(Resource.RAW_QUARTZ, 24f, 120f),
                new RecipeThroughput(Resource.NITRIC_ACID, 2f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 15f, 75f),
                new RecipeThroughput(Resource.DISSOLVED_SILICA, 12f, 60f)
            )
    )),

    ALT_RECYCLED_PLASTIC(new Recipe(
            "Recycled Plastic", true,
            List.of(
                new RecipeThroughput(Resource.RUBBER, 6f, 30f),
                new RecipeThroughput(Resource.FUEL, 6f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.PLASTIC, 12f, 60f)
            )
    )),

    ALT_RECYCLED_RUBBER(new Recipe(
            "Recycled Rubber", true,
            List.of(
                new RecipeThroughput(Resource.PLASTIC, 6f, 30f),
                new RecipeThroughput(Resource.FUEL, 6f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.RUBBER, 12f, 60f)
            )
    )),

    ALT_SLOPPY_ALUMINA(new Recipe(
            "Sloppy Alumina", true,
            List.of(
                new RecipeThroughput(Resource.BAUXITE, 10f, 200f),
                new RecipeThroughput(Resource.WATER, 10f, 200f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINA_SOLUTION, 12f, 240f)
            )
    )),

    ALT_STEAMED_COPPER_SHEET(new Recipe(
            "Steamed Copper Sheet", true,
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 3f, 22.5f),
                new RecipeThroughput(Resource.WATER, 3f, 22.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_SHEET, 3f, 22.5f)
            )
    )),

    ALT_TURBO_HEAVY_FUEL(new Recipe(
            "Turbo Heavy Fuel", true,
            List.of(
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 5f, 37.5f),
                new RecipeThroughput(Resource.COMPACTED_COAL, 4f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.TURBOFUEL, 4f, 30f)
            )
    )),

    // a normal recipe in 1.2 (unlocked in the MAM), not an alternate
    TURBOFUEL(new Recipe(
            "Turbofuel", false,
            List.of(
                new RecipeThroughput(Resource.FUEL, 6f, 22.5f),
                new RecipeThroughput(Resource.COMPACTED_COAL, 4f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.TURBOFUEL, 5f, 18.75f)
            )
    )),

    ALT_WET_CONCRETE(new Recipe(
            "Wet Concrete", true,
            List.of(
                new RecipeThroughput(Resource.LIMESTONE, 6f, 120f),
                new RecipeThroughput(Resource.WATER, 5f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.CONCRETE, 4f, 80f)
            )
    ));

    private final Recipe recipe;

    RefineryRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All Blender recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum BlenderRecipes implements MachineRecipe {

    BATTERY(new Recipe(
            "Battery", false,
            List.of(
                new RecipeThroughput(Resource.SULFURIC_ACID, 2.5f, 50f),
                new RecipeThroughput(Resource.ALUMINA_SOLUTION, 2f, 40f),
                new RecipeThroughput(Resource.ALUMINUM_CASING, 1f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.BATTERY, 1f, 20f),
                new RecipeThroughput(Resource.WATER, 1.5f, 30f)
            )
    )),

    BIOCHEMICAL_SCULPTOR(new Recipe(
            "Biochemical Sculptor", false,
            List.of(
                new RecipeThroughput(Resource.ASSEMBLY_DIRECTOR_SYSTEM, 1f, 0.5f),
                new RecipeThroughput(Resource.FICSITE_TRIGON, 80f, 40f),
                new RecipeThroughput(Resource.WATER, 20f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.BIOCHEMICAL_SCULPTOR, 4f, 2f)
            )
    )),

    COOLING_SYSTEM(new Recipe(
            "Cooling System", false,
            List.of(
                new RecipeThroughput(Resource.HEAT_SINK, 2f, 12f),
                new RecipeThroughput(Resource.RUBBER, 2f, 12f),
                new RecipeThroughput(Resource.WATER, 5f, 30f),
                new RecipeThroughput(Resource.NITROGEN_GAS, 25f, 150f)
            ),
            List.of(
                new RecipeThroughput(Resource.COOLING_SYSTEM, 1f, 6f)
            )
    )),

    ENCASED_URANIUM_CELL(new Recipe(
            "Encased Uranium Cell", false,
            List.of(
                new RecipeThroughput(Resource.URANIUM, 10f, 50f),
                new RecipeThroughput(Resource.CONCRETE, 3f, 15f),
                new RecipeThroughput(Resource.SULFURIC_ACID, 8f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.ENCASED_URANIUM_CELL, 5f, 25f),
                new RecipeThroughput(Resource.SULFURIC_ACID, 2f, 10f)
            )
    )),

    FUSED_MODULAR_FRAME(new Recipe(
            "Fused Modular Frame", false,
            List.of(
                new RecipeThroughput(Resource.HEAVY_MODULAR_FRAME, 1f, 1.5f),
                new RecipeThroughput(Resource.ALUMINUM_CASING, 50f, 75f),
                new RecipeThroughput(Resource.NITROGEN_GAS, 25f, 37.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.FUSED_MODULAR_FRAME, 1f, 1.5f)
            )
    )),

    NITRIC_ACID(new Recipe(
            "Nitric Acid", false,
            List.of(
                new RecipeThroughput(Resource.NITROGEN_GAS, 12f, 120f),
                new RecipeThroughput(Resource.WATER, 3f, 30f),
                new RecipeThroughput(Resource.IRON_PLATE, 1f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.NITRIC_ACID, 3f, 30f)
            )
    )),

    NON_FISSILE_URANIUM(new Recipe(
            "Non-Fissile Uranium", false,
            List.of(
                new RecipeThroughput(Resource.URANIUM_WASTE, 15f, 37.5f),
                new RecipeThroughput(Resource.SILICA, 10f, 25f),
                new RecipeThroughput(Resource.NITRIC_ACID, 6f, 15f),
                new RecipeThroughput(Resource.SULFURIC_ACID, 6f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.NON_FISSILE_URANIUM, 20f, 50f),
                new RecipeThroughput(Resource.WATER, 6f, 15f)
            )
    )),

    ROCKET_FUEL(new Recipe(
            "Rocket Fuel", false,
            List.of(
                new RecipeThroughput(Resource.TURBOFUEL, 6f, 60f),
                new RecipeThroughput(Resource.NITRIC_ACID, 1f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.ROCKET_FUEL, 10f, 100f),
                new RecipeThroughput(Resource.COMPACTED_COAL, 1f, 10f)
            )
    )),

    TURBO_RIFLE_AMMO(new Recipe(
            "Turbo Rifle Ammo", false,
            List.of(
                new RecipeThroughput(Resource.RIFLE_AMMO, 25f, 125f),
                new RecipeThroughput(Resource.ALUMINUM_CASING, 3f, 15f),
                new RecipeThroughput(Resource.TURBOFUEL, 3f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.TURBO_RIFLE_AMMO, 50f, 250f)
            )
    )),

    ALT_COOLING_DEVICE(new Recipe(
            "Cooling Device", true,
            List.of(
                new RecipeThroughput(Resource.HEAT_SINK, 4f, 10f),
                new RecipeThroughput(Resource.MOTOR, 1f, 2.5f),
                new RecipeThroughput(Resource.NITROGEN_GAS, 24f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.COOLING_SYSTEM, 2f, 5f)
            )
    )),

    ALT_DILUTED_FUEL(new Recipe(
            "Diluted Fuel", true,
            List.of(
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 5f, 50f),
                new RecipeThroughput(Resource.WATER, 10f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.FUEL, 10f, 100f)
            )
    )),

    ALT_DISTILLED_SILICA(new Recipe(
            "Distilled Silica", true,
            List.of(
                new RecipeThroughput(Resource.DISSOLVED_SILICA, 12f, 120f),
                new RecipeThroughput(Resource.LIMESTONE, 5f, 50f),
                new RecipeThroughput(Resource.WATER, 10f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.SILICA, 27f, 270f),
                new RecipeThroughput(Resource.WATER, 8f, 80f)
            )
    )),

    ALT_FERTILE_URANIUM(new Recipe(
            "Fertile Uranium", true,
            List.of(
                new RecipeThroughput(Resource.URANIUM, 5f, 25f),
                new RecipeThroughput(Resource.URANIUM_WASTE, 5f, 25f),
                new RecipeThroughput(Resource.NITRIC_ACID, 3f, 15f),
                new RecipeThroughput(Resource.SULFURIC_ACID, 5f, 25f)
            ),
            List.of(
                new RecipeThroughput(Resource.NON_FISSILE_URANIUM, 20f, 100f),
                new RecipeThroughput(Resource.WATER, 8f, 40f)
            )
    )),

    ALT_HEAT_FUSED_FRAME(new Recipe(
            "Heat-Fused Frame", true,
            List.of(
                new RecipeThroughput(Resource.HEAVY_MODULAR_FRAME, 1f, 3f),
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 50f, 150f),
                new RecipeThroughput(Resource.NITRIC_ACID, 8f, 24f),
                new RecipeThroughput(Resource.FUEL, 10f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.FUSED_MODULAR_FRAME, 1f, 3f)
            )
    )),

    ALT_INSTANT_SCRAP(new Recipe(
            "Instant Scrap", true,
            List.of(
                new RecipeThroughput(Resource.BAUXITE, 15f, 150f),
                new RecipeThroughput(Resource.COAL, 10f, 100f),
                new RecipeThroughput(Resource.SULFURIC_ACID, 5f, 50f),
                new RecipeThroughput(Resource.WATER, 6f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_SCRAP, 30f, 300f),
                new RecipeThroughput(Resource.WATER, 5f, 50f)
            )
    )),

    ALT_NITRO_ROCKET_FUEL(new Recipe(
            "Nitro Rocket Fuel", true,
            List.of(
                new RecipeThroughput(Resource.FUEL, 4f, 100f),
                new RecipeThroughput(Resource.NITROGEN_GAS, 3f, 75f),
                new RecipeThroughput(Resource.SULFUR, 4f, 100f),
                new RecipeThroughput(Resource.COAL, 2f, 50f)
            ),
            List.of(
                new RecipeThroughput(Resource.ROCKET_FUEL, 6f, 150f),
                new RecipeThroughput(Resource.COMPACTED_COAL, 1f, 25f)
            )
    )),

    ALT_TURBO_BLEND_FUEL(new Recipe(
            "Turbo Blend Fuel", true,
            List.of(
                new RecipeThroughput(Resource.FUEL, 2f, 15f),
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 4f, 30f),
                new RecipeThroughput(Resource.SULFUR, 3f, 22.5f),
                new RecipeThroughput(Resource.PETROLEUM_COKE, 3f, 22.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.TURBOFUEL, 6f, 45f)
            )
    ));

    private final Recipe recipe;

    BlenderRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All Packager recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum PackagerRecipes implements MachineRecipe {

    PACKAGED_ALUMINA_SOLUTION(new Recipe(
            "Packaged Alumina Solution", false,
            List.of(
                new RecipeThroughput(Resource.ALUMINA_SOLUTION, 2f, 120f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_ALUMINA_SOLUTION, 2f, 120f)
            )
    )),

    PACKAGED_FUEL(new Recipe(
            "Packaged Fuel", false,
            List.of(
                new RecipeThroughput(Resource.FUEL, 2f, 40f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_FUEL, 2f, 40f)
            )
    )),

    PACKAGED_HEAVY_OIL_RESIDUE(new Recipe(
            "Packaged Heavy Oil Residue", false,
            List.of(
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 2f, 30f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_HEAVY_OIL_RESIDUE, 2f, 30f)
            )
    )),

    PACKAGED_IONIZED_FUEL(new Recipe(
            "Packaged Ionized Fuel", false,
            List.of(
                new RecipeThroughput(Resource.IONIZED_FUEL, 4f, 80f),
                new RecipeThroughput(Resource.EMPTY_FLUID_TANK, 2f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_IONIZED_FUEL, 2f, 40f)
            )
    )),

    PACKAGED_LIQUID_BIOFUEL(new Recipe(
            "Packaged Liquid Biofuel", false,
            List.of(
                new RecipeThroughput(Resource.LIQUID_BIOFUEL, 2f, 40f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_LIQUID_BIOFUEL, 2f, 40f)
            )
    )),

    PACKAGED_NITRIC_ACID(new Recipe(
            "Packaged Nitric Acid", false,
            List.of(
                new RecipeThroughput(Resource.NITRIC_ACID, 1f, 30f),
                new RecipeThroughput(Resource.EMPTY_FLUID_TANK, 1f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_NITRIC_ACID, 1f, 30f)
            )
    )),

    PACKAGED_NITROGEN_GAS(new Recipe(
            "Packaged Nitrogen Gas", false,
            List.of(
                new RecipeThroughput(Resource.NITROGEN_GAS, 4f, 240f),
                new RecipeThroughput(Resource.EMPTY_FLUID_TANK, 1f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_NITROGEN_GAS, 1f, 60f)
            )
    )),

    PACKAGED_OIL(new Recipe(
            "Packaged Oil", false,
            List.of(
                new RecipeThroughput(Resource.CRUDE_OIL, 2f, 30f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_OIL, 2f, 30f)
            )
    )),

    PACKAGED_ROCKET_FUEL(new Recipe(
            "Packaged Rocket Fuel", false,
            List.of(
                new RecipeThroughput(Resource.ROCKET_FUEL, 2f, 120f),
                new RecipeThroughput(Resource.EMPTY_FLUID_TANK, 1f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_ROCKET_FUEL, 1f, 60f)
            )
    )),

    PACKAGED_SULFURIC_ACID(new Recipe(
            "Packaged Sulfuric Acid", false,
            List.of(
                new RecipeThroughput(Resource.SULFURIC_ACID, 2f, 40f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_SULFURIC_ACID, 2f, 40f)
            )
    )),

    PACKAGED_TURBOFUEL(new Recipe(
            "Packaged Turbofuel", false,
            List.of(
                new RecipeThroughput(Resource.TURBOFUEL, 2f, 20f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_TURBOFUEL, 2f, 20f)
            )
    )),

    PACKAGED_WATER(new Recipe(
            "Packaged Water", false,
            List.of(
                new RecipeThroughput(Resource.WATER, 2f, 60f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.PACKAGED_WATER, 2f, 60f)
            )
    )),

    UNPACKAGE_ALUMINA_SOLUTION(new Recipe(
            "Unpackage Alumina Solution", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_ALUMINA_SOLUTION, 2f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINA_SOLUTION, 2f, 120f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 120f)
            )
    )),

    UNPACKAGE_FUEL(new Recipe(
            "Unpackage Fuel", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_FUEL, 2f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.FUEL, 2f, 60f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 60f)
            )
    )),

    UNPACKAGE_HEAVY_OIL_RESIDUE(new Recipe(
            "Unpackage Heavy Oil Residue", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_HEAVY_OIL_RESIDUE, 2f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.HEAVY_OIL_RESIDUE, 2f, 20f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 20f)
            )
    )),

    UNPACKAGE_IONIZED_FUEL(new Recipe(
            "Unpackage Ionized Fuel", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_IONIZED_FUEL, 2f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.IONIZED_FUEL, 4f, 80f),
                new RecipeThroughput(Resource.EMPTY_FLUID_TANK, 2f, 40f)
            )
    )),

    UNPACKAGE_LIQUID_BIOFUEL(new Recipe(
            "Unpackage Liquid Biofuel", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_LIQUID_BIOFUEL, 2f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.LIQUID_BIOFUEL, 2f, 60f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 60f)
            )
    )),

    UNPACKAGE_NITRIC_ACID(new Recipe(
            "Unpackage Nitric Acid", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_NITRIC_ACID, 1f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.NITRIC_ACID, 1f, 20f),
                new RecipeThroughput(Resource.EMPTY_FLUID_TANK, 1f, 20f)
            )
    )),

    UNPACKAGE_NITROGEN_GAS(new Recipe(
            "Unpackage Nitrogen Gas", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_NITROGEN_GAS, 1f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.NITROGEN_GAS, 4f, 240f),
                new RecipeThroughput(Resource.EMPTY_FLUID_TANK, 1f, 60f)
            )
    )),

    UNPACKAGE_OIL(new Recipe(
            "Unpackage Oil", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_OIL, 2f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.CRUDE_OIL, 2f, 60f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 60f)
            )
    )),

    UNPACKAGE_ROCKET_FUEL(new Recipe(
            "Unpackage Rocket Fuel", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_ROCKET_FUEL, 1f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.ROCKET_FUEL, 2f, 120f),
                new RecipeThroughput(Resource.EMPTY_FLUID_TANK, 1f, 60f)
            )
    )),

    UNPACKAGE_SULFURIC_ACID(new Recipe(
            "Unpackage Sulfuric Acid", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_SULFURIC_ACID, 1f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.SULFURIC_ACID, 1f, 60f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 1f, 60f)
            )
    )),

    UNPACKAGE_TURBOFUEL(new Recipe(
            "Unpackage Turbofuel", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_TURBOFUEL, 2f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.TURBOFUEL, 2f, 20f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 20f)
            )
    )),

    UNPACKAGE_WATER(new Recipe(
            "Unpackage Water", false,
            List.of(
                new RecipeThroughput(Resource.PACKAGED_WATER, 2f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.WATER, 2f, 120f),
                new RecipeThroughput(Resource.EMPTY_CANISTER, 2f, 120f)
            )
    ));

    private final Recipe recipe;

    PackagerRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

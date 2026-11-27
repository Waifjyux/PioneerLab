package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All ParticleAccelerator recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum ParticleAcceleratorRecipes implements MachineRecipe {

    DARK_MATTER_CRYSTAL(new Recipe(
            "Dark Matter Crystal", false,
            List.of(
                new RecipeThroughput(Resource.DIAMONDS, 1f, 30f),
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 5f, 150f)
            ),
            List.of(
                new RecipeThroughput(Resource.DARK_MATTER_CRYSTAL, 1f, 30f)
            )
    )),

    DIAMONDS(new Recipe(
            "Diamonds", false,
            List.of(
                new RecipeThroughput(Resource.COAL, 20f, 600f)
            ),
            List.of(
                new RecipeThroughput(Resource.DIAMONDS, 1f, 30f)
            )
    )),

    FICSONIUM(new Recipe(
            "Ficsonium", false,
            List.of(
                new RecipeThroughput(Resource.PLUTONIUM_WASTE, 1f, 10f),
                new RecipeThroughput(Resource.SINGULARITY_CELL, 1f, 10f),
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 20f, 200f)
            ),
            List.of(
                new RecipeThroughput(Resource.FICSONIUM, 1f, 10f)
            )
    )),

    NUCLEAR_PASTA(new Recipe(
            "Nuclear Pasta", false,
            List.of(
                new RecipeThroughput(Resource.COPPER_POWDER, 200f, 100f),
                new RecipeThroughput(Resource.PRESSURE_CONVERSION_CUBE, 1f, 0.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.NUCLEAR_PASTA, 1f, 0.5f)
            )
    )),

    PLUTONIUM_PELLET(new Recipe(
            "Plutonium Pellet", false,
            List.of(
                new RecipeThroughput(Resource.NON_FISSILE_URANIUM, 100f, 100f),
                new RecipeThroughput(Resource.URANIUM_WASTE, 25f, 25f)
            ),
            List.of(
                new RecipeThroughput(Resource.PLUTONIUM_PELLET, 30f, 30f)
            )
    )),

    ALT_CLOUDY_DIAMONDS(new Recipe(
            "Cloudy Diamonds", true,
            List.of(
                new RecipeThroughput(Resource.COAL, 12f, 240f),
                new RecipeThroughput(Resource.LIMESTONE, 24f, 480f)
            ),
            List.of(
                new RecipeThroughput(Resource.DIAMONDS, 1f, 20f)
            )
    )),

    ALT_DARK_MATTER_CRYSTALLIZATION(new Recipe(
            "Dark Matter Crystallization", true,
            List.of(
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 10f, 200f)
            ),
            List.of(
                new RecipeThroughput(Resource.DARK_MATTER_CRYSTAL, 1f, 20f)
            )
    )),

    ALT_DARK_MATTER_TRAP(new Recipe(
            "Dark Matter Trap", true,
            List.of(
                new RecipeThroughput(Resource.TIME_CRYSTAL, 1f, 30f),
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 5f, 150f)
            ),
            List.of(
                new RecipeThroughput(Resource.DARK_MATTER_CRYSTAL, 2f, 60f)
            )
    )),

    ALT_INSTANT_PLUTONIUM_CELL(new Recipe(
            "Instant Plutonium Cell", true,
            List.of(
                new RecipeThroughput(Resource.NON_FISSILE_URANIUM, 150f, 75f),
                new RecipeThroughput(Resource.ALUMINUM_CASING, 20f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.ENCASED_PLUTONIUM_CELL, 20f, 10f)
            )
    )),

    ALT_OIL_BASED_DIAMONDS(new Recipe(
            "Oil-Based Diamonds", true,
            List.of(
                new RecipeThroughput(Resource.CRUDE_OIL, 10f, 200f)
            ),
            List.of(
                new RecipeThroughput(Resource.DIAMONDS, 2f, 40f)
            )
    )),

    ALT_PETROLEUM_DIAMONDS(new Recipe(
            "Petroleum Diamonds", true,
            List.of(
                new RecipeThroughput(Resource.PETROLEUM_COKE, 24f, 720f)
            ),
            List.of(
                new RecipeThroughput(Resource.DIAMONDS, 1f, 30f)
            )
    )),

    ALT_TURBO_DIAMONDS(new Recipe(
            "Turbo Diamonds", true,
            List.of(
                new RecipeThroughput(Resource.COAL, 30f, 600f),
                new RecipeThroughput(Resource.PACKAGED_TURBOFUEL, 2f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.DIAMONDS, 3f, 60f)
            )
    ));

    private final Recipe recipe;

    ParticleAcceleratorRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

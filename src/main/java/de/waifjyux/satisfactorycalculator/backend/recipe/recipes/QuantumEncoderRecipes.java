package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All QuantumEncoder recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum QuantumEncoderRecipes implements MachineRecipe {

    AI_EXPANSION_SERVER(new Recipe(
            "AI Expansion Server", false,
            List.of(
                new RecipeThroughput(Resource.MAGNETIC_FIELD_GENERATOR, 1f, 4f),
                new RecipeThroughput(Resource.NEURAL_QUANTUM_PROCESSOR, 1f, 4f),
                new RecipeThroughput(Resource.SUPERPOSITION_OSCILLATOR, 1f, 4f),
                new RecipeThroughput(Resource.EXCITED_PHOTONIC_MATTER, 25f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.AI_EXPANSION_SERVER, 1f, 4f),
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 25f, 100f)
            )
    )),

    ALIEN_POWER_MATRIX(new Recipe(
            "Alien Power Matrix", false,
            List.of(
                new RecipeThroughput(Resource.SAM_FLUCTUATOR, 5f, 12.5f),
                new RecipeThroughput(Resource.POWER_SHARD, 3f, 7.5f),
                new RecipeThroughput(Resource.SUPERPOSITION_OSCILLATOR, 3f, 7.5f),
                new RecipeThroughput(Resource.EXCITED_PHOTONIC_MATTER, 24f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALIEN_POWER_MATRIX, 1f, 2.5f),
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 24f, 60f)
            )
    )),

    FICSONIUM_FUEL_ROD(new Recipe(
            "Ficsonium Fuel Rod", false,
            List.of(
                new RecipeThroughput(Resource.FICSONIUM, 2f, 5f),
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 2f, 5f),
                new RecipeThroughput(Resource.FICSITE_TRIGON, 40f, 100f),
                new RecipeThroughput(Resource.EXCITED_PHOTONIC_MATTER, 20f, 50f)
            ),
            List.of(
                new RecipeThroughput(Resource.FICSONIUM_FUEL_ROD, 1f, 2.5f),
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 20f, 50f)
            )
    )),

    NEURAL_QUANTUM_PROCESSOR(new Recipe(
            "Neural-Quantum Processor", false,
            List.of(
                new RecipeThroughput(Resource.TIME_CRYSTAL, 5f, 15f),
                new RecipeThroughput(Resource.SUPERCOMPUTER, 1f, 3f),
                new RecipeThroughput(Resource.FICSITE_TRIGON, 15f, 45f),
                new RecipeThroughput(Resource.EXCITED_PHOTONIC_MATTER, 25f, 75f)
            ),
            List.of(
                new RecipeThroughput(Resource.NEURAL_QUANTUM_PROCESSOR, 1f, 3f),
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 25f, 75f)
            )
    )),

    SUPERPOSITION_OSCILLATOR(new Recipe(
            "Superposition Oscillator", false,
            List.of(
                new RecipeThroughput(Resource.DARK_MATTER_CRYSTAL, 6f, 30f),
                new RecipeThroughput(Resource.CRYSTAL_OSCILLATOR, 1f, 5f),
                new RecipeThroughput(Resource.ALCLAD_ALUMINUM_SHEET, 9f, 45f),
                new RecipeThroughput(Resource.EXCITED_PHOTONIC_MATTER, 25f, 125f)
            ),
            List.of(
                new RecipeThroughput(Resource.SUPERPOSITION_OSCILLATOR, 1f, 5f),
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 25f, 125f)
            )
    )),

    SYNTHETIC_POWER_SHARD(new Recipe(
            "Synthetic Power Shard", false,
            List.of(
                new RecipeThroughput(Resource.TIME_CRYSTAL, 2f, 10f),
                new RecipeThroughput(Resource.DARK_MATTER_CRYSTAL, 2f, 10f),
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 12f, 60f),
                new RecipeThroughput(Resource.EXCITED_PHOTONIC_MATTER, 12f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.POWER_SHARD, 1f, 5f),
                new RecipeThroughput(Resource.DARK_MATTER_RESIDUE, 12f, 60f)
            )
    ));

    private final Recipe recipe;

    QuantumEncoderRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}

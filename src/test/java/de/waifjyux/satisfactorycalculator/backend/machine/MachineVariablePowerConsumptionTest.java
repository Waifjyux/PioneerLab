package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.machine.machines.Converter;
import de.waifjyux.satisfactorycalculator.backend.machine.machines.ParticleAccelerator;
import de.waifjyux.satisfactorycalculator.backend.machine.machines.QuantumEncoder;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ConverterRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ParticleAcceleratorRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.QuantumEncoderRecipes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Missing recipes in the switches are already caught by the compiler (exhaustive enum switch),
// these tests check the values and the default behaviour.
class MachineVariablePowerConsumptionTest {

    private static final List<MachinePowerConsumption> MACHINES = List.of(
            new ParticleAccelerator(), new Converter(), new QuantumEncoder());

    @Test
    void everyRecipeConsumesPower() {
        assertAllNegative(new ParticleAccelerator(), ParticleAcceleratorRecipes.values());
        assertAllNegative(new Converter(), ConverterRecipes.values());
        assertAllNegative(new QuantumEncoder(), QuantumEncoderRecipes.values());
    }

    @Test
    void defaultPowerConsumptionThrows() {
        MACHINES.forEach(machine ->
                assertThrows(UnsupportedOperationException.class, machine::getPowerConsumption));
    }

    @Test
    void particleAcceleratorUsesRecipeRange() {
        ParticleAccelerator accelerator = new ParticleAccelerator();
        assertEquals(-500, accelerator.getPowerConsumption(ParticleAcceleratorRecipes.DIAMONDS));
        assertEquals(-1000, accelerator.getPowerConsumption(ParticleAcceleratorRecipes.NUCLEAR_PASTA));
    }

    private static <R extends Enum<R> & MachineRecipe> void assertAllNegative(MachineVariablePowerConsumption<R> machine, R[] recipes) {
        for (R recipe : recipes) {
            assertTrue(machine.getPowerConsumption(recipe) < 0, recipe.getRecipe().name() + " must consume power");
        }
    }

}

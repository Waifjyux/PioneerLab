package de.waifjyux.satisfactorycalculator.backend.recipe;

import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.BiomassBurnerFuels;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.CoalGeneratorFuels;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.FuelGeneratorFuels;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.NuclearPowerPlantFuels;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GeneratorFuelsTest {

    @Test
    void fuelConsumptionPerMinute() {
        assertEquals(120f, perMinute(BiomassBurnerFuels.LEAVES.getRecipe().inputs(), Resource.LEAVES));
        assertEquals(15f, perMinute(CoalGeneratorFuels.COAL.getRecipe().inputs(), Resource.COAL));
        assertEquals(20f, perMinute(FuelGeneratorFuels.FUEL.getRecipe().inputs(), Resource.FUEL));
        assertEquals(0.2f, perMinute(NuclearPowerPlantFuels.URANIUM_FUEL_ROD.getRecipe().inputs(), Resource.URANIUM_FUEL_ROD));
    }

    @Test
    void waterConsumptionIsIndependentOfFuel() {
        for (CoalGeneratorFuels fuel : CoalGeneratorFuels.values()) {
            assertEquals(45f, perMinute(fuel.getRecipe().inputs(), Resource.WATER), fuel.name());
        }
        for (NuclearPowerPlantFuels fuel : NuclearPowerPlantFuels.values()) {
            assertEquals(240f, perMinute(fuel.getRecipe().inputs(), Resource.WATER), fuel.name());
        }
    }

    @Test
    void nuclearWaste() {
        assertEquals(10f, perMinute(NuclearPowerPlantFuels.URANIUM_FUEL_ROD.getRecipe().outputs(), Resource.URANIUM_WASTE));
        assertEquals(1f, perMinute(NuclearPowerPlantFuels.PLUTONIUM_FUEL_ROD.getRecipe().outputs(), Resource.PLUTONIUM_WASTE));
        assertTrue(NuclearPowerPlantFuels.FICSONIUM_FUEL_ROD.getRecipe().outputs().isEmpty());
    }

    private static float perMinute(List<RecipeThroughput> throughputs, Resource resource) {
        return throughputs.stream()
                .filter(throughput -> throughput.resource() == resource)
                .findFirst()
                .orElseThrow()
                .amountPerMinute();
    }

}

package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ConstructorRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ParticleAcceleratorRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.SmelterRecipes;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FactorySaveTest {

    // Miner (60 iron ore) -> Smelter (30 ore -> 30 ingot) -> Constructor (30 ingot -> 20 plate)
    private static FactorySave ironPlateSave() {
        FactorySave save = new FactorySave("Test");
        Factory factory = save.addFactory("Iron", 2, 3);

        FactoryMachine miner = factory.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.IRON_ORE);
        miner.setNodeQuality(ResourceQuality.NORMAL);

        FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);

        FactoryMachine constructor = factory.addMachine(Machines.CONSTRUCTOR);
        constructor.setRecipe(ConstructorRecipes.IRON_PLATE);

        factory.connect(miner.getId(), smelter.getId(), Resource.IRON_ORE, 30f);
        factory.connect(smelter.getId(), constructor.getId(), Resource.IRON_INGOT, 30f);
        return save;
    }

    @Test
    void inputsAndOutputs() {
        FactorySave save = ironPlateSave();
        Factory factory = save.getFactories().getFirst();

        Map<Resource, Float> outputs = factory.getOutputs(save.getSettings());
        assertEquals(Map.of(Resource.IRON_ORE, 30f, Resource.IRON_PLATE, 20f), outputs);
        assertTrue(factory.getInputs(save.getSettings()).isEmpty());
        assertEquals(-13f, factory.getPowerBalance(save.getSettings()), 0.001f);   // 5 + 4 + 4 MW
    }

    @Test
    void jsonRoundTrip() {
        FactorySave save = ironPlateSave();
        save.getSettings().setRecipeCostMultiplier(2f);
        String json = save.toJson();

        FactorySave loaded = FactorySave.fromJson(json);
        assertEquals(json, loaded.toJson());
        assertEquals(SmelterRecipes.IRON_INGOT, loaded.getFactories().getFirst().getMachine(2).getRecipe());
        assertEquals(2f, loaded.getSettings().getRecipeCostMultiplier());
    }

    @Test
    void overclockSomersloopsAndSettings() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Test", 0, 0);
        FactoryMachine constructor = factory.addMachine(Machines.CONSTRUCTOR);
        constructor.setRecipe(ConstructorRecipes.IRON_PLATE);
        constructor.setClockSpeed(2f);
        constructor.setSomersloops(1);
        constructor.setQuantity(3);

        // output: 20 * 2 (clock) * 2 (sloop) * 3 (quantity)
        assertEquals(240f, constructor.getOutputsPerMinute(settings).get(Resource.IRON_PLATE), 0.001f);
        // power: 4 * 2^1.321929 * 2^2 * 3 = 120
        assertEquals(-120f, constructor.getPower(settings), 0.01f);

        settings.setRecipeCostMultiplier(2f);
        settings.setPowerConsumptionMultiplier(0.5f);
        // input: 30 * 2 * 3 * 2 (cost multiplier), somersloops do not change inputs
        assertEquals(360f, constructor.getInputsPerMinute(settings).get(Resource.IRON_INGOT), 0.001f);
        assertEquals(-60f, constructor.getPower(settings), 0.01f);
    }

    @Test
    void variablePowerAndInvalidSettings() {
        FactoryMachine accelerator = new FactoryMachine(1, Machines.PARTICLE_ACCELERATOR);
        accelerator.setRecipe(ParticleAcceleratorRecipes.NUCLEAR_PASTA);
        assertEquals(-1000f, accelerator.getPower(new GameSettings()), 0.001f);

        assertThrows(IllegalArgumentException.class, () -> accelerator.setRecipe(SmelterRecipes.IRON_INGOT));
        assertThrows(IllegalArgumentException.class, () -> accelerator.setSomersloops(5));
        assertThrows(IllegalArgumentException.class, () -> accelerator.setClockSpeed(3f));
    }

}

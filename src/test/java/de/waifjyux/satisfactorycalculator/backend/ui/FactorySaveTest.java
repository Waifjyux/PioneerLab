package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ConstructorRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ParticleAcceleratorRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.SmelterRecipes;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import org.junit.jupiter.api.Test;

import java.util.List;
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

    @Test
    void autoConnectAndValidation() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Auto", 0, 0);
        FactoryMachine miner = factory.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.IRON_ORE);
        miner.setNodeQuality(ResourceQuality.NORMAL);           // 60 ore
        FactoryMachine smelter1 = factory.addMachine(Machines.SMELTER);
        smelter1.setRecipe(SmelterRecipes.IRON_INGOT);           // needs 30 ore
        FactoryMachine smelter2 = factory.addMachine(Machines.SMELTER);
        smelter2.setRecipe(SmelterRecipes.IRON_INGOT);
        FactoryMachine sink = factory.addMachine(Machines.AWESOME_SINK);

        // amount = min(left at source, missing at target)
        assertEquals(30f, factory.connect(miner.getId(), smelter1.getId(), Resource.IRON_ORE, settings).amountPerMinute(), 0.001f);
        assertEquals(30f, factory.connect(miner.getId(), smelter2.getId(), Resource.IRON_ORE, settings).amountPerMinute(), 0.001f);
        // nothing left at the miner
        assertThrows(IllegalArgumentException.class, () -> factory.connect(miner.getId(), sink.getId(), Resource.IRON_ORE, settings));
        // wrong resource / direction / duplicate
        assertNotNull(factory.checkConnection(miner.getId(), smelter1.getId(), Resource.COPPER_ORE));
        assertNotNull(factory.checkConnection(smelter1.getId(), miner.getId(), Resource.IRON_INGOT));
        assertNotNull(factory.checkConnection(miner.getId(), smelter1.getId(), Resource.IRON_ORE));
        // the sink takes everything that is left and counts as consumption
        assertEquals(30f, factory.connect(smelter1.getId(), sink.getId(), Resource.IRON_INGOT, settings).amountPerMinute(), 0.001f);
        assertEquals(30f, factory.getConsumed(settings).get(Resource.IRON_INGOT), 0.001f);
        assertEquals(Map.of(Resource.IRON_INGOT, 30f), factory.getOutputs(settings));

        // over-connected after a clock change -> problem, recipe change -> invalid connections removed
        miner.setClockSpeed(0.5f);
        assertEquals(1, factory.getProblems(settings).size());
        smelter1.setRecipe(SmelterRecipes.COPPER_INGOT);
        assertEquals(2, factory.removeInvalidConnections());
        assertEquals(1, factory.getConnections().size());
    }

    @Test
    void alternateRecipesCanBeTurnedOff() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Alt", 0, 0);
        FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);
        FactoryMachine constructor = factory.addMachine(Machines.CONSTRUCTOR);
        factory.connect(smelter.getId(), constructor.getId(), Resource.IRON_INGOT, settings);

        // default: all alternates
        assertTrue(factory.getMatchingRecipes(constructor.getId(), settings).contains(ConstructorRecipes.ALT_CAST_SCREWS));

        settings.setAltRecipes(GameSettings.AltRecipes.NONE);
        List<?> none = factory.getMatchingRecipes(constructor.getId(), settings);
        assertFalse(none.contains(ConstructorRecipes.ALT_CAST_SCREWS));
        assertTrue(none.contains(ConstructorRecipes.IRON_PLATE));

        settings.setAltRecipes(GameSettings.AltRecipes.SELECTED);
        settings.getSelectedAltRecipes().add(GameSettings.key(ConstructorRecipes.ALT_CAST_SCREWS));
        assertEquals("ConstructorRecipes.ALT_CAST_SCREWS", GameSettings.key(ConstructorRecipes.ALT_CAST_SCREWS));
        assertTrue(factory.getMatchingRecipes(constructor.getId(), settings).contains(ConstructorRecipes.ALT_CAST_SCREWS));

        // stored in the save
        GameSettings loaded = GameSettings.fromJson(settings.toJson());
        assertEquals(GameSettings.AltRecipes.SELECTED, loaded.getAltRecipes());
        assertEquals(settings.getSelectedAltRecipes(), loaded.getSelectedAltRecipes());
    }

    @Test
    void balanceUsesEverythingThatComesIn() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Balance", 0, 0);
        FactoryMachine miner = factory.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.IRON_ORE);
        miner.setNodeQuality(ResourceQuality.PURE);
        miner.setQuantity(2);                                          // 240 ore
        FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);                  // 30 ore each
        factory.connect(miner.getId(), smelter.getId(), Resource.IRON_ORE, settings);

        assertEquals(8, factory.balance(smelter.getId(), settings));
        assertEquals(240f, factory.findConnection(miner.getId(), smelter.getId(), Resource.IRON_ORE).amountPerMinute(), 0.001f);

        smelter.setClockSpeed(2f);                                     // 60 ore each
        assertEquals(4, factory.balance(smelter.getId(), settings));
        assertEquals(240f, factory.findConnection(miner.getId(), smelter.getId(), Resource.IRON_ORE).amountPerMinute(), 0.001f);

        // a miner without input is balanced against what its consumers need: 4 × 60 ore = 2 pure Mk.1 miners (120 each)
        miner.setQuantity(5);
        assertEquals(2, factory.balance(miner.getId(), settings));
        assertTrue(factory.getProblems(settings).isEmpty());

        // exact clock: 250 ore -> 9 smelters at 92.59 % (rounded down, nothing missing)
        miner.setQuantity(1);
        miner.setClockSpeed(250f / 120f);                              // 250 ore
        smelter.setClockSpeed(1f);
        assertEquals(9, factory.balance(smelter.getId(), settings, true));
        assertEquals(0.9259f, smelter.getClockSpeed(), 0.00005f);
        assertTrue(factory.getProblems(settings).isEmpty());

        // not connected -> message
        FactoryMachine single = factory.addMachine(Machines.CONSTRUCTOR);
        single.setRecipe(ConstructorRecipes.IRON_PLATE);
        assertThrows(IllegalArgumentException.class, () -> factory.balance(single.getId(), settings));
    }

    @Test
    void openMachinesGetTheirRecipeFromConnections() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Open", 0, 0);
        FactoryMachine miner = factory.addMachine(Machines.MINER_MK1);
        miner.setNodeQuality(ResourceQuality.NORMAL);
        FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
        FactoryMachine constructor = factory.addMachine(Machines.CONSTRUCTOR);
        assertTrue(miner.isOpen());
        assertTrue(smelter.isOpen());

        // two open machines can not be connected
        assertNotNull(factory.checkConnection(miner.getId(), smelter.getId(), Resource.IRON_ORE));
        miner.setExtractedResource(Resource.IRON_ORE);               // 60 ore

        // only one smelter recipe uses iron ore -> chosen, amount reduced to what the smelter needs
        Connection ore = factory.connect(miner.getId(), smelter.getId(), Resource.IRON_ORE, settings);
        assertEquals(SmelterRecipes.IRON_INGOT, smelter.getRecipe());
        assertEquals(30f, ore.amountPerMinute(), 0.001f);

        // a constructor has several recipes with iron ingot -> stays open, only those are offered
        Connection ingot = factory.connect(smelter.getId(), constructor.getId(), Resource.IRON_INGOT, settings);
        assertTrue(constructor.isOpen());
        assertEquals(30f, ingot.amountPerMinute(), 0.001f);
        assertTrue(factory.getMatchingRecipes(constructor.getId()).size() > 1);
        // a constructor has one input: no free input port any more, but several possible outputs
        assertTrue(factory.getPossibleInputs(constructor.getId()).isEmpty());
        assertFalse(factory.getPossibleOutputs(constructor.getId()).isEmpty());
        assertTrue(factory.getMatchingRecipes(constructor.getId()).stream()
                .allMatch(r -> r.getRecipe().inputs().stream().anyMatch(t -> t.resource() == Resource.IRON_INGOT)));
        assertTrue(factory.getMatchingRecipes(constructor.getId()).contains(ConstructorRecipes.IRON_PLATE));
        assertFalse(factory.getMatchingRecipes(constructor.getId()).contains(ConstructorRecipes.COPPER_SHEET));
        assertNotNull(factory.checkConnection(miner.getId(), constructor.getId(), Resource.IRON_ORE));

        // picking iron rod (15 ingot) reduces the connection
        constructor.setRecipe(ConstructorRecipes.IRON_ROD);
        factory.fitConnections(constructor.getId(), settings);
        assertEquals(15f, factory.getConnections().get(1).amountPerMinute(), 0.001f);

        // an open miner gets its resource from the connection to a smelter that needs copper ore
        FactoryMachine miner2 = factory.addMachine(Machines.MINER_MK1);
        miner2.setNodeQuality(ResourceQuality.NORMAL);
        FactoryMachine copper = factory.addMachine(Machines.SMELTER);
        copper.setRecipe(SmelterRecipes.COPPER_INGOT);
        factory.connect(miner2.getId(), copper.getId(), Resource.COPPER_ORE, settings);
        assertEquals(Resource.COPPER_ORE, miner2.getExtractedResource());
    }

    // the example world in src/test/resources/saves (also handy to load in the ui)
    @Test
    void exampleSaveHasNoProblems() throws Exception {
        String json;
        try (var in = getClass().getResourceAsStream("/saves/iron-and-copper.json")) {
            json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        FactorySave save = FactorySave.fromJson(json);
        GameSettings settings = save.getSettings();
        assertEquals(2, save.getFactories().size());
        for (Factory factory : save.getFactories()) {
            assertEquals(List.of(), factory.getProblems(settings), factory.getName());
            assertEquals(Map.of(), factory.getInputs(settings), factory.getName() + " gets everything it needs");
        }
        Factory iron = save.getFactories().get(0);
        assertEquals(5f, iron.getOutputs(settings).get(Resource.REINFORCED_IRON_PLATE), 0.001f);
        assertEquals(10f, iron.getOutputs(settings).get(Resource.IRON_PLATE), 0.001f);
        assertEquals(40f, iron.getOutputs(settings).get(Resource.IRON_ROD), 0.001f);
        assertEquals(20f, iron.getOutputs(settings).get(Resource.SCREW), 0.001f);
        Factory copper = save.getFactories().get(1);
        assertEquals(60f, copper.getOutputs(settings).get(Resource.CABLE), 0.001f);
        assertEquals(30f, copper.getOutputs(settings).get(Resource.COPPER_SHEET), 0.001f);
        assertEquals(60f, copper.getOutputs(settings).get(Resource.COPPER_INGOT), 0.001f);
    }

}

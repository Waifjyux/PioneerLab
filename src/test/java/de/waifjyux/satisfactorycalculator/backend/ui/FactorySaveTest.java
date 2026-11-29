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
    void duplicate() {
        FactorySave save = ironPlateSave();
        Factory factory = save.getFactories().getFirst();
        FactoryMachine smelter = factory.getMachine(2);
        smelter.setClockSpeed(1.5f);
        smelter.setQuantity(3);
        smelter.setPosition(260, 0);

        // smelter + constructor: both copied with their settings, only the ingot belt between them comes along
        Map<Integer, FactoryMachine> copies = factory.duplicate(List.of(2, 3), 520, 0);
        assertEquals(5, factory.getMachines().size());
        FactoryMachine smelterCopy = copies.get(2);
        assertEquals(SmelterRecipes.IRON_INGOT, smelterCopy.getRecipe());
        assertEquals(1.5f, smelterCopy.getClockSpeed());
        assertEquals(3, smelterCopy.getQuantity());
        assertEquals(780, smelterCopy.getX());
        assertEquals(ConstructorRecipes.IRON_PLATE, copies.get(3).getRecipe());
        assertEquals(3, factory.getConnections().size());
        assertTrue(factory.getConnections().contains(
                new Connection(smelterCopy.getId(), copies.get(3).getId(), Resource.IRON_INGOT, 30f)));
        // the copied smelter gets no ore: the belt from the miner was not copied
        assertTrue(factory.getConnections().stream().noneMatch(c -> c.toMachineId() == smelterCopy.getId()));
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
        // nothing left at the miner: shared, every belt gets a third
        Connection toSink = factory.connect(miner.getId(), sink.getId(), Resource.IRON_ORE, settings);
        assertEquals(20f, toSink.amountPerMinute(), 0.001f);
        assertEquals(20f, factory.findConnection(miner.getId(), smelter1.getId(), Resource.IRON_ORE).amountPerMinute(), 0.001f);
        factory.disconnect(toSink);
        factory.changeConnectionAmount(factory.findConnection(miner.getId(), smelter1.getId(), Resource.IRON_ORE), 30f, settings);
        assertEquals(30f, factory.findConnection(miner.getId(), smelter2.getId(), Resource.IRON_ORE).amountPerMinute(), 0.001f);        // wrong resource / direction / duplicate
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
    void factoriesCanBeLinked() {
        FactorySave save = new FactorySave("Links");
        GameSettings settings = save.getSettings();
        Factory smelting = save.addFactory("Smelting", 0, 0);
        FactoryMachine smelter = smelting.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);
        smelter.setQuantity(4);                                        // 120 ingot left, needs 120 ore
        Factory plates = save.addFactory("Plates", 1, 0);
        FactoryMachine constructor = plates.addMachine(Machines.CONSTRUCTOR);
        constructor.setRecipe(ConstructorRecipes.IRON_PLATE);
        constructor.setQuantity(2);                                    // needs 60 ingot
        Factory rods = save.addFactory("Rods", 2, 0);
        FactoryMachine rod = rods.addMachine(Machines.CONSTRUCTOR);
        rod.setRecipe(ConstructorRecipes.IRON_ROD);
        rod.setQuantity(8);                                            // needs 120 ingot

        // nothing is at the factory ports until it is connected on purpose
        assertTrue(smelting.getPortOutputs().isEmpty());
        assertNotNull(save.checkLink(0, 1, Resource.IRON_INGOT));
        assertTrue(smelting.canConnectPorts(settings));
        assertEquals(2, smelting.connectPorts(settings));              // ore in, ingot out
        assertFalse(smelting.canConnectPorts(settings));               // all connected: button is gone
        assertEquals(120f, smelting.getPortInputs().get(Resource.IRON_ORE), 0.001f);
        assertEquals(120f, smelting.getPortOutputs().get(Resource.IRON_INGOT), 0.001f);
        assertTrue(smelting.getInputs(settings).isEmpty());           // nothing missing any more
        assertEquals(0, smelting.connectPorts(settings));              // a second time: nothing to do
        plates.connectPorts(settings);
        rods.connectPorts(settings);

        // amount = min(left, missing)
        FactoryLink toPlates = save.link(0, 1, Resource.IRON_INGOT);
        assertEquals(60f, toPlates.amountPerMinute(), 0.001f);
        assertEquals(60f, save.link(0, 2, Resource.IRON_INGOT).amountPerMinute(), 0.001f);
        assertEquals(0f, save.getLeft(0, Resource.IRON_INGOT), 0.001f);
        assertEquals(60f, save.getMissing(2, Resource.IRON_INGOT), 0.001f);
        // wrong direction / resource / itself
        assertNotNull(save.checkLink(1, 0, Resource.IRON_INGOT));
        assertNotNull(save.checkLink(0, 1, Resource.IRON_ORE));
        assertNotNull(save.checkLink(0, 0, Resource.IRON_INGOT));
        assertThrows(IllegalArgumentException.class, () -> save.link(0, 1, Resource.IRON_INGOT));

        // stored in the json
        FactorySave loaded = FactorySave.fromJson(save.toJson());
        assertEquals(2, loaded.getLinks().size());

        // removing a factory removes its links, the others get the new index
        save.removeFactory(1);
        assertEquals(1, save.getLinks().size());
        assertEquals(new FactoryLink(0, 1, Resource.IRON_INGOT, 60f), save.getLinks().getFirst());

        // more rods: not connected to the port by itself (only the button does that)
        rod.setQuantity(10);
        assertEquals(120f, rods.getPortInputs().get(Resource.IRON_INGOT), 0.001f);
        assertEquals(30f, rods.getInputs(settings).get(Resource.IRON_INGOT), 0.001f);

        // the rods get another recipe -> the port belt and then the link are no longer valid
        rod.setRecipe(ConstructorRecipes.SCREWS);
        rods.removeInvalidConnections();
        assertEquals(1, save.removeInvalidLinks());
    }

    @Test
    void fullOutputIsSharedWithANewBelt() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Share", 0, 0);
        FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);
        smelter.setQuantity(8);                                        // 240 ingot
        FactoryMachine first = factory.addMachine(Machines.CONSTRUCTOR);   // open: takes everything
        FactoryMachine second = factory.addMachine(Machines.CONSTRUCTOR);
        Connection a = factory.connect(smelter.getId(), first.getId(), Resource.IRON_INGOT, settings);
        assertEquals(240f, a.amountPerMinute(), 0.001f);

        // nothing left -> still possible, both get half
        Connection b = factory.connect(smelter.getId(), second.getId(), Resource.IRON_INGOT, settings);
        assertEquals(120f, b.amountPerMinute(), 0.001f);
        a = factory.findConnection(smelter.getId(), first.getId(), Resource.IRON_INGOT);
        assertEquals(120f, a.amountPerMinute(), 0.001f);

        // one set to 100 -> the other gets the rest
        factory.changeConnectionAmount(a, 100f, settings);
        b = factory.findConnection(smelter.getId(), second.getId(), Resource.IRON_INGOT);
        assertEquals(140f, b.amountPerMinute(), 0.001f);
        assertTrue(factory.getProblems(settings).isEmpty());

        // more than produced is allowed, the other stays, the smelter shows a problem
        a = factory.findConnection(smelter.getId(), first.getId(), Resource.IRON_INGOT);
        factory.changeConnectionAmount(a, 300f, settings);
        assertEquals(140f, factory.findConnection(smelter.getId(), second.getId(), Resource.IRON_INGOT).amountPerMinute(), 0.001f);
        assertFalse(factory.getProblems(settings).isEmpty());

        // a target that needs less only gets what it needs
        FactoryMachine plates = factory.addMachine(Machines.CONSTRUCTOR);
        plates.setRecipe(ConstructorRecipes.IRON_PLATE);               // 30 ingot
        Connection c = factory.connect(smelter.getId(), plates.getId(), Resource.IRON_INGOT, settings);
        assertEquals(30f, c.amountPerMinute(), 0.001f);
    }

    @Test
    void alternateRecipesCanBeTurnedOff() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Alt", 0, 0);
        FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);
        FactoryMachine constructor = factory.addMachine(Machines.CONSTRUCTOR);
        factory.connect(smelter.getId(), constructor.getId(), Resource.IRON_INGOT, settings);

        // default for first-time pioneers: no alternates
        assertEquals(GameSettings.AltRecipes.NONE, settings.getAltRecipes());
        assertFalse(factory.getMatchingRecipes(constructor.getId(), settings).contains(ConstructorRecipes.ALT_CAST_SCREWS));
        settings.setAltRecipes(GameSettings.AltRecipes.ALL);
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
    void balanceFollowsTheNeighbourChangedLast() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Middle", 0, 0);
        FactoryMachine miner = factory.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.IRON_ORE);
        miner.setNodeQuality(ResourceQuality.PURE);
        miner.setQuantity(2);                                          // 240 ore
        FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);                  // 30 ore -> 30 ingot each
        smelter.setQuantity(8);
        FactoryMachine plates = factory.addMachine(Machines.CONSTRUCTOR);
        plates.setRecipe(ConstructorRecipes.IRON_PLATE);               // 30 ingot each
        plates.setQuantity(8);
        factory.connect(miner.getId(), smelter.getId(), Resource.IRON_ORE, settings);
        factory.connect(smelter.getId(), plates.getId(), Resource.IRON_INGOT, settings);

        // the consumer was changed last: the smelters follow it (4 plate constructors need 120 ingot)
        plates.setQuantity(4);
        assertEquals(4, factory.balance(smelter.getId(), settings));
        // now the miner was changed last: the smelters follow the ore (3 pure miners = 360 ore)
        miner.setQuantity(3);
        assertEquals(12, factory.balance(smelter.getId(), settings));
    }

    @Test
    void removePortsRemovesEveryPortBelt() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Ports", 0, 0);
        FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);
        FactoryMachine plates = factory.addMachine(Machines.CONSTRUCTOR);
        plates.setRecipe(ConstructorRecipes.IRON_PLATE);
        factory.connect(smelter.getId(), plates.getId(), Resource.IRON_INGOT, settings);
        assertFalse(factory.hasPorts());
        assertEquals(2, factory.connectPorts(settings));               // ore in, plates out
        assertTrue(factory.hasPorts());
        assertEquals(2, factory.removePorts());
        assertFalse(factory.hasPorts());
        assertEquals(1, factory.getConnections().size());              // the belt between the machines stays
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

        // exact clock: 250 ore -> 9 smelters at 92.5926 % (4 decimals in percent like the game)
        miner.setQuantity(1);
        miner.setClockSpeed(250f / 120f);                              // 250 ore
        smelter.setClockSpeed(1f);
        assertEquals(9, factory.balance(smelter.getId(), settings, true));
        assertEquals(0.925926f, smelter.getClockSpeed(), 0.000001f);
        assertTrue(factory.getProblems(settings).isEmpty());
        // nothing left over that would show up as "0.01" somewhere
        assertTrue(factory.getOutputs(settings).keySet().stream().noneMatch(r -> r == Resource.IRON_ORE));

        // 140 ingot into iron rods (15 each) -> 10 constructors at 93.3333 %, the belt stays 140
        FactoryMachine ingots = factory.addMachine(Machines.SMELTER);
        ingots.setRecipe(SmelterRecipes.IRON_INGOT);
        ingots.setQuantity(8);                                         // 240 ingot (no ore connected, only an input)
        FactoryMachine rods = factory.addMachine(Machines.CONSTRUCTOR);
        rods.setRecipe(ConstructorRecipes.IRON_ROD);
        FactoryMachine plates = factory.addMachine(Machines.CONSTRUCTOR);
        plates.setRecipe(ConstructorRecipes.IRON_PLATE);
        plates.setQuantity(8);                                         // could use 240
        Connection rodBelt = factory.connect(ingots.getId(), rods.getId(), Resource.IRON_INGOT, settings);
        factory.connect(ingots.getId(), plates.getId(), Resource.IRON_INGOT, settings);
        factory.changeConnectionAmount(rodBelt, 140f, settings);       // plates get the other 100
        assertEquals(100f, factory.findConnection(ingots.getId(), plates.getId(), Resource.IRON_INGOT).amountPerMinute(), 0.001f);
        assertEquals(10, factory.balance(rods.getId(), settings, true));
        assertEquals(0.933333f, rods.getClockSpeed(), 0.000001f);
        // shown with 2 decimals: must be 140, not 139.99
        assertEquals(140f, factory.findConnection(ingots.getId(), rods.getId(), Resource.IRON_INGOT).amountPerMinute(), 0.004f);
        assertTrue(factory.getProblems(settings).isEmpty());

        // a clock below 100 % is no limit: from 50 % the exact fit still gives 10 at 93.3333 % (not 19 at 49 %)
        rods.setClockSpeed(0.5f);
        assertEquals(10, factory.balance(rods.getId(), settings, true));
        assertEquals(0.933333f, rods.getClockSpeed(), 0.000001f);
        // an overclock the user set is the limit: 140 / (15 × 2) -> 5 at 93.3333 % of 200 % = 186.6667 %
        rods.setClockSpeed(2f);
        assertEquals(5, factory.balance(rods.getId(), settings, true));
        assertEquals(1.866667f, rods.getClockSpeed(), 0.000001f);
        assertTrue(factory.getProblems(settings).isEmpty());

        // not connected -> message
        FactoryMachine single = factory.addMachine(Machines.CONSTRUCTOR);
        single.setRecipe(ConstructorRecipes.IRON_PLATE);
        assertThrows(IllegalArgumentException.class, () -> factory.balance(single.getId(), settings));
    }

    @Test
    void balanceFollowsThePreferredSupplier() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Coal power", 0, 0);
        FactoryMachine miner = factory.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.COAL);
        miner.setNodeQuality(ResourceQuality.NORMAL);
        miner.setQuantity(4);                                          // 240 coal
        FactoryMachine water = factory.addMachine(Machines.WATER_EXTRACTOR);
        water.setExtractedResource(Resource.WATER);                    // 120 m³
        FactoryMachine generator = factory.addMachine(Machines.COAL_GENERATOR);
        generator.setRecipe(de.waifjyux.satisfactorycalculator.backend.recipe.recipes.CoalGeneratorFuels.COAL);  // 15 coal, 45 m³
        factory.connect(miner.getId(), generator.getId(), Resource.COAL, settings);
        factory.connect(water.getId(), generator.getId(), Resource.WATER, settings);

        // automatic: the scarcest input (water, 120 / 45 = 2.67)
        Factory.BalanceSource auto = factory.balanceSource(generator.getId(), settings, null);
        assertEquals(Resource.WATER, auto.resource());
        assertEquals(List.of(water.getId()), auto.machineIds());
        assertEquals(3, factory.balance(generator.getId(), settings));

        // the miner was clicked before: everything it sends is used, the water belt stays and water is missing
        Factory.BalanceSource fromMiner = factory.balanceSource(generator.getId(), settings, miner.getId());
        assertEquals(Resource.COAL, fromMiner.resource());
        assertEquals(List.of(miner.getId()), fromMiner.machineIds());
        assertEquals(16, factory.balance(generator.getId(), settings, false, miner.getId()));
        assertEquals(240f, factory.findConnection(miner.getId(), generator.getId(), Resource.COAL).amountPerMinute(), 0.001f);
        assertEquals(120f, factory.findConnection(water.getId(), generator.getId(), Resource.WATER).amountPerMinute(), 0.001f);

        // a preferred machine that is not connected is ignored
        assertEquals(Resource.WATER, factory.balanceSource(generator.getId(), settings, 999).resource());
    }

    @Test
    void starterWorldLoads() throws Exception {
        try (java.io.InputStream in = getClass().getResourceAsStream("/examples/starter-world.json")) {
            FactorySave save = FactorySave.fromJson(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            assertNull(SaveLimits.problem(save));
            assertEquals(5, save.getFactories().size());
        }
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
        try (var in = getClass().getResourceAsStream("/saves/example.json")) {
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

    // edited / broken saves must not get in (they would break the page later), the examples are fine
    @Test
    void brokenSavesAreRefused() throws Exception {
        for (String file : List.of("/saves/example.json", "/saves/example-world.json")) {
            try (var in = getClass().getResourceAsStream(file)) {
                FactorySave ok = FactorySave.fromJson(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                assertNull(SaveLimits.problem(ok), file);
            }
        }
        FactorySave save = new FactorySave("Broken");
        Factory factory = save.addFactory("A", 0, 0);
        FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);
        assertNull(SaveLimits.problem(save));

        // belt to a machine that does not exist
        factory.getConnections().add(new Connection(smelter.getId(), 99, Resource.IRON_INGOT, 10));
        assertNotNull(SaveLimits.problem(save));
        factory.getConnections().clear();
        // negative / endless amounts
        factory.getConnections().add(new Connection(Factory.PORT, smelter.getId(), Resource.IRON_ORE, -5));
        assertNotNull(SaveLimits.problem(save));
        factory.getConnections().clear();
        factory.getConnections().add(new Connection(Factory.PORT, smelter.getId(), Resource.IRON_ORE, Float.POSITIVE_INFINITY));
        assertNotNull(SaveLimits.problem(save));
        factory.getConnections().clear();
        // link to a factory that does not exist / to itself
        save.getLinks().add(new FactoryLink(0, 5, Resource.IRON_INGOT, 10));
        assertNotNull(SaveLimits.problem(save));
        save.getLinks().clear();
        save.getLinks().add(new FactoryLink(0, 0, Resource.IRON_INGOT, 10));
        assertNotNull(SaveLimits.problem(save));
        save.getLinks().clear();
        // endless name
        factory.setName("x".repeat(SaveLimits.MAX_NAME + 1));
        assertNotNull(SaveLimits.problem(save));
        factory.setName("A");
        // too many machines in one box
        smelter.setQuantity(SaveLimits.MAX_QUANTITY + 1);
        assertNotNull(SaveLimits.problem(save));
        smelter.setQuantity(1);
        assertNull(SaveLimits.problem(save));
    }

    // bigger example world (also handy to load in the ui): reinforced plates linked into a modular frame factory,
    // coal and biomass power, factory ports and a link between factories
    @Test
    void exampleWorldWithLinksAndPower() throws Exception {
        String json;
        try (var in = getClass().getResourceAsStream("/saves/example-world.json")) {
            json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        FactorySave save = FactorySave.fromJson(json);
        GameSettings settings = save.getSettings();
        assertEquals(4, save.getFactories().size());
        assertEquals(1, save.getLinks().size());
        for (Factory factory : save.getFactories()) {
            assertEquals(List.of(), factory.getProblems(settings), factory.getName());
        }

        // 8 assemblers make 40 reinforced plates for the output port, 30 go to the modular frames, 10 are left
        assertEquals(40f, save.getFactories().get(0).getPortOutputs().get(Resource.REINFORCED_IRON_PLATE), 0.001f);
        assertEquals(10f, save.getLeft(0, Resource.REINFORCED_IRON_PLATE), 0.001f);
        assertEquals(0f, save.getMissing(1, Resource.REINFORCED_IRON_PLATE), 0.001f);
        Factory frames = save.getFactories().get(1);
        assertEquals(Map.of(), frames.getInputs(settings));
        assertEquals(20f, frames.getPortOutputs().get(Resource.MODULAR_FRAME), 0.001f);

        // 16 coal generators (75 MW each) with exactly their coal and water, 6 biomass burners (30 MW each)
        assertEquals(1200f, save.getFactories().get(2).getPowerProduction(settings), 0.01f);
        assertEquals(Map.of(), save.getFactories().get(2).getInputs(settings));
        assertEquals(180f, save.getFactories().get(3).getPowerProduction(settings), 0.01f);
        // the biofuel constructor at 40 % still needs its biomass from outside
        assertEquals(48f, save.getFactories().get(3).getInputs(settings).get(Resource.BIOMASS), 0.001f);

        // the port sums are computed, not stored
        assertFalse(save.toJson().contains("portInputs"));
        assertEquals(save.toJson(), FactorySave.fromJson(save.toJson()).toJson());
    }

}

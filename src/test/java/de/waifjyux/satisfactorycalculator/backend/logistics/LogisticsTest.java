package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ConstructorRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.SmelterRecipes;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogisticsTest {

    private static final GameSettings SETTINGS = new GameSettings();

    private static Factory logisticsFactory() {
        Factory factory = new Factory("test", 0, 0);
        factory.setLogistics(new Logistics());
        return factory;
    }

    private static FactoryMachine rods(Factory factory, int quantity) {
        FactoryMachine m = factory.addMachine(Machines.CONSTRUCTOR);
        m.setRecipe(ConstructorRecipes.IRON_ROD);  // 15 ingots -> 15 rods per minute
        m.setQuantity(quantity);
        return m;
    }

    private static Belt belt(Factory f, End from, End to, Transport tier) {
        Belt b = LogisticsEditor.connect(f, from, to, SETTINGS);
        LogisticsEditor.setTier(f, b.id(), tier);
        return f.getLogistics().findBelt(b.id());
    }

    private static float flow(Factory f, Belt b) {
        return f.getLogistics().getResult().belts().get(b.id()).flow();
    }

    private static final String INGOT = Resource.IRON_INGOT.name();
    private static final String ROD = Resource.IRON_ROD.name();

    @Test
    void waterfillSharesEvenlyAndGivesTheRestToTheOthers() {
        float[] a = LogisticsSimulation.waterfill(100, new float[]{30, 100});
        assertEquals(30, a[0], 1e-4);
        assertEquals(70, a[1], 1e-4);
        float[] b = LogisticsSimulation.waterfill(90, new float[]{100, 100, 100});
        assertEquals(30, b[2], 1e-4);
        float[] c = LogisticsSimulation.waterfill(50, new float[]{10, 10});
        assertEquals(10, c[0], 1e-4);
    }

    @Test
    void splitterFeedsThreeMachinesAndUnconnectedOutputsStopMachines() {
        Factory f = logisticsFactory();
        FactoryMachine m = rods(f, 3);
        Part splitter = LogisticsEditor.addPart(f, PartType.SPLITTER, 0, 0);
        belt(f, End.port(INGOT), End.part(splitter.getId(), "L"), Transport.BELT_MK1);
        String[] sides = {"T", "R", "B"};
        List<Belt> outs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            outs.add(belt(f, End.part(splitter.getId(), sides[i]), End.machine(m.getId(), i, INGOT), Transport.BELT_MK1));
        }
        f.refresh(SETTINGS);
        // outputs not connected yet: counted as taken away (like the simple mode), the machines run
        outs.forEach(b -> assertEquals(15, flow(f, b), 1e-3));
        for (int i = 0; i < 3; i++) {
            belt(f, End.machine(m.getId(), i, ROD), End.port(ROD), Transport.BELT_MK1);
        }
        f.refresh(SETTINGS);
        outs.forEach(b -> assertEquals(15, flow(f, b), 1e-3));
        assertEquals(45, f.getPortOutputs().get(Resource.IRON_ROD), 1e-2);
        assertEquals(45, f.getPortInputs().get(Resource.IRON_INGOT), 1e-2);
        for (float ratio : f.getLogistics().getResult().instances().get(m.getId())) {
            assertEquals(1, ratio, 1e-4);
        }
    }

    @Test
    void tooSmallBeltLimitsTheManifoldAndIsFlagged() {
        Factory f = logisticsFactory();
        FactoryMachine m = rods(f, 6);  // needs 90 ingots, Mk.1 carries 60
        End line = End.port(INGOT);
        Belt first = null;
        for (int i = 0; i < 5; i++) {
            Part s = LogisticsEditor.addPart(f, PartType.SPLITTER, i * 65, 0);
            Belt b = belt(f, line, End.part(s.getId(), "L"), Transport.BELT_MK1);
            if (first == null) {
                first = b;
            }
            belt(f, End.part(s.getId(), "B"), End.machine(m.getId(), i, INGOT), Transport.BELT_MK1);
            line = End.part(s.getId(), "R");
        }
        belt(f, line, End.machine(m.getId(), 5, INGOT), Transport.BELT_MK1);
        for (int i = 0; i < 6; i++) {
            belt(f, End.machine(m.getId(), i, ROD), End.port(ROD), Transport.BELT_MK1);
        }
        f.refresh(SETTINGS);
        LogisticsSimulation.BeltFlow main = f.getLogistics().getResult().belts().get(first.id());
        assertEquals(60, main.flow(), 1e-2);
        // the rest of the line is Mk.1 too: 15 for the first machine + 60 on
        assertEquals(75, main.wanted(), 1e-2);
        assertTrue(main.tooSmall());
        float sum = 0;
        for (float ratio : f.getLogistics().getResult().instances().get(m.getId())) {
            sum += ratio;
        }
        assertEquals(4, sum, 1e-3);
        // the simple view sees what really arrives
        assertEquals(60, f.getPortOutputs().get(Resource.IRON_ROD), 1e-2);
    }

    @Test
    void mergerTakesEvenlyAndBacksUpTheMiners() {
        Factory f = logisticsFactory();
        FactoryMachine miners = f.addMachine(Machines.MINER_MK1);
        miners.setExtractedResource(Resource.IRON_ORE);
        miners.setNodeQuality(ResourceQuality.NORMAL);  // 60 per minute each
        miners.setQuantity(2);
        Part merger = LogisticsEditor.addPart(f, PartType.MERGER, 0, 0);
        String ore = Resource.IRON_ORE.name();
        belt(f, End.machine(miners.getId(), 0, ore), End.part(merger.getId(), "L"), Transport.BELT_MK1);
        belt(f, End.machine(miners.getId(), 1, ore), End.part(merger.getId(), "T"), Transport.BELT_MK1);
        Belt out = belt(f, End.part(merger.getId(), "R"), End.port(ore), Transport.BELT_MK1);
        f.refresh(SETTINGS);
        assertEquals(60, flow(f, out), 1e-2);
        float[] ratios = f.getLogistics().getResult().instances().get(miners.getId());
        assertEquals(0.5, ratios[0], 1e-3);
        assertEquals(0.5, ratios[1], 1e-3);
        LogisticsEditor.setTier(f, out.id(), Transport.BELT_MK2);
        f.refresh(SETTINGS);
        assertEquals(120, flow(f, out), 1e-2);
    }

    @Test
    void scarceInputStopsTheChainBelow() {
        // smelter gets 15 ore on a Mk.1 from the port, constructor behind it: everything runs, then the constructor
        // output goes into a merger that leads nowhere: it backs up, the smelter too (an output without any belt would
        // count as taken away)
        Factory f = logisticsFactory();
        FactoryMachine smelter = f.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.IRON_INGOT);  // 30 ore -> 30 ingots
        FactoryMachine constructor = rods(f, 2);
        String ore = Resource.IRON_ORE.name();
        belt(f, End.port(ore), End.machine(smelter.getId(), 0, ore), Transport.BELT_MK1);
        Part s = LogisticsEditor.addPart(f, PartType.SPLITTER, 0, 0);
        belt(f, End.machine(smelter.getId(), 0, INGOT), End.part(s.getId(), "L"), Transport.BELT_MK1);
        belt(f, End.part(s.getId(), "B"), End.machine(constructor.getId(), 0, INGOT), Transport.BELT_MK1);
        belt(f, End.part(s.getId(), "R"), End.machine(constructor.getId(), 1, INGOT), Transport.BELT_MK1);
        Belt r0 = belt(f, End.machine(constructor.getId(), 0, ROD), End.port(ROD), Transport.BELT_MK1);
        belt(f, End.machine(constructor.getId(), 1, ROD), End.port(ROD), Transport.BELT_MK1);
        f.refresh(SETTINGS);
        assertEquals(30, f.getPortOutputs().get(Resource.IRON_ROD), 1e-2);
        LogisticsEditor.removeBelt(f, r0.id());
        Part dead = LogisticsEditor.addPart(f, PartType.MERGER, 65, 0);
        belt(f, End.machine(constructor.getId(), 0, ROD), End.part(dead.getId(), "L"), Transport.BELT_MK1);
        f.refresh(SETTINGS);
        // constructor 0 stops, the splitter gives everything it can to constructor 1 (15), the smelter backs up to 50 %
        assertEquals(15, f.getPortOutputs().get(Resource.IRON_ROD), 1e-2);
        assertEquals(0.5f, f.getLogistics().getResult().instances().get(smelter.getId())[0], 1e-3);
    }

    @Test
    void connectRulesAreChecked() {
        Factory f = logisticsFactory();
        FactoryMachine m = rods(f, 1);
        Part splitter = LogisticsEditor.addPart(f, PartType.SPLITTER, 0, 0);
        Part junction = LogisticsEditor.addPart(f, PartType.JUNCTION, 65, 0);
        // a part without anything does not know what it carries
        assertNotNull(LogisticsEditor.check(f, End.port(INGOT), End.part(splitter.getId(), "T"), SETTINGS));
        assertNull(LogisticsEditor.check(f, End.port(INGOT), End.part(splitter.getId(), "L"), SETTINGS));
        LogisticsEditor.connect(f, End.port(INGOT), End.part(splitter.getId(), "L"), SETTINGS);
        // one belt per connector
        assertNotNull(LogisticsEditor.check(f, End.port(INGOT), End.part(splitter.getId(), "L"), SETTINGS));
        // mixing
        assertNotNull(LogisticsEditor.check(f, End.part(splitter.getId(), "B"), End.port(ROD), SETTINGS));
        // items into a pipeline junction
        assertNotNull(LogisticsEditor.check(f, End.port(INGOT), End.part(junction.getId(), "L"), SETTINGS));
        // wrong direction / not an input
        assertNotNull(LogisticsEditor.check(f, End.machine(m.getId(), 0, INGOT), End.port(INGOT), SETTINGS));
        // the belt gets the smallest tier that carries what flows (15 ingots -> Mk.1)
        Belt b = LogisticsEditor.connect(f, End.part(splitter.getId(), "B"), End.machine(m.getId(), 0, INGOT), SETTINGS);
        assertEquals(Transport.BELT_MK1, b.tier());
        // fewer machines: the belts of the removed ones go away
        m.setQuantity(1);
        FactoryMachine more = rods(f, 3);
        LogisticsEditor.connect(f, End.machine(more.getId(), 2, ROD), End.port(ROD), SETTINGS);
        more.setQuantity(2);
        f.refresh(SETTINGS);
        assertTrue(f.getLogistics().getBelts().stream().noneMatch(x -> x.from().id() == more.getId()));
        // a recipe change removes belts that no longer fit
        m.setRecipe(ConstructorRecipes.CONCRETE);
        f.refresh(SETTINGS);
        assertTrue(f.getLogistics().getBelts().stream().noneMatch(x -> x.to().kind() == End.Kind.MACHINE));
    }

    @Test
    void saveRoundTripKeepsTheLogistics() {
        FactorySave save = new FactorySave("w");
        Factory f = plannedFactory(Resource.REINFORCED_IRON_PLATE, 10, SETTINGS, true);
        save.getFactories().add(f);
        LogisticsBuilder.toLogistics(f, SETTINGS, true);
        f.refresh(SETTINGS);
        FactorySave loaded = FactorySave.fromJson(save.toJson());
        Factory g = loaded.getFactories().getFirst();
        assertTrue(g.isLogisticsMode());
        assertEquals(f.getLogistics().getBelts(), g.getLogistics().getBelts());
        assertEquals(f.getLogistics().getParts().size(), g.getLogistics().getParts().size());
        g.refresh(SETTINGS);
        assertEquals(f.getPortOutputs().get(Resource.REINFORCED_IRON_PLATE), g.getPortOutputs().get(Resource.REINFORCED_IRON_PLATE), 1e-3);
        assertNull(de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.problem(loaded));
    }

    // ---------- Conversion of complex (nested) chains ----------

    private static Factory plannedFactory(Resource target, float amount, GameSettings settings, boolean exact) {
        ProductionPlanner.Plan plan = ProductionPlanner.plan(new ProductionPlanner.Request(target, amount, settings,
                Map.of(), Set.of(), Machines.MINER_MK1, ResourceQuality.NORMAL, exact, Map.of()));
        Factory factory = new Factory("check", 0, 0);
        PlanBuilder.build(factory, plan);
        // rows like the auto setup: a few machines per row
        int i = 0;
        for (FactoryMachine m : factory.getMachines()) {
            m.setPosition((i % 5) * 260.0, (i / 5) * 240.0);
            i++;
        }
        factory.connectPorts(settings);
        return factory;
    }

    // Every craftable item, auto setup -> logistics mode: the manifolds must deliver exactly what the simple plan
    // said (every machine at full speed, same in- and outputs at the ports), unless a belt is too small even at the
    // highest tier. Back to simple: no problems.
    @Test
    void everyPlannedChainRunsTheSameInTheLogisticsMode() {
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (GameSettings.AltRecipes alternates : List.of(GameSettings.AltRecipes.NONE, GameSettings.AltRecipes.ALL)) {
            for (boolean exact : new boolean[]{true, false}) {
                GameSettings settings = new GameSettings();
                settings.setAltRecipes(alternates);
                for (Resource target : Resource.values()) {
                    if (ProductionPlanner.options(target, settings).stream().allMatch(ProductionPlanner.Source::isExtractor)) {
                        continue;
                    }
                    String name = target + " " + alternates + (exact ? " exact" : " whole");
                    checkConversion(name, target, settings, exact, problems);
                    checked++;
                }
            }
        }
        assertTrue(checked > 300);
        assertEquals(List.of(), problems, problems.size() + " problems");
    }

    private static void checkConversion(String name, Resource target, GameSettings settings, boolean exact, List<String> problems) {
        Factory f;
        try {
            f = plannedFactory(target, 7.5f, settings, exact);
        } catch (RuntimeException ex) {
            return;  // not plannable (covered by the planner tests)
        }
        Map<Resource, Float> outBefore = f.getPortOutputs();
        Map<Resource, Float> inBefore = f.getPortInputs();
        try {
            LogisticsBuilder.toLogistics(f, settings, true);
            f.refresh(settings);
        } catch (RuntimeException ex) {
            problems.add(name + ": " + ex);
            return;
        }
        LogisticsSimulation.Result result = f.getLogistics().getResult();
        boolean limited = result.belts().values().stream().anyMatch(LogisticsSimulation.BeltFlow::tooSmall);
        if (limited) {
            // only allowed when the belt is already the biggest tier
            result.belts().forEach((id, b) -> {
                Belt belt = f.getLogistics().findBelt(id);
                if (b.tooSmall() && belt.tier() != Transport.forResource(b.resource()).getLast()) {
                    problems.add(name + ": belt " + id + " " + belt.tier() + " too small: " + b.wanted());
                }
            });
            return;
        }
        for (FactoryMachine m : f.getMachines()) {
            float[] ratios = result.instances().get(m.getId());
            if (ratios == null || m.isAcceptingAnyItem() || m.getMachine() == Machines.RESOURCE_WELL_PRESSURIZER) {
                continue;
            }
            for (int i = 0; i < ratios.length; i++) {
                if (ratios[i] < 0.999f) {
                    problems.add(name + ": " + m.getMachine() + " #" + m.getId() + "/" + i + " runs at " + ratios[i]);
                }
            }
        }
        compare(name + " port out", outBefore, f.getPortOutputs(), problems);
        compare(name + " port in", inBefore, f.getPortInputs(), problems);
        // every belt carries something (no dead ends)
        result.belts().forEach((id, b) -> {
            if (b.resource() == null) {
                problems.add(name + ": belt " + id + " carries nothing");
            }
        });
        LogisticsBuilder.toSimple(f);
        f.getProblems(settings).forEach(p -> problems.add(name + " simple: " + p));
    }

    // highest tier of the factory (user 2026-12-01): nothing above it is laid, lines that need more are split and
    // every machine still runs at full speed; laying again keeps the setting
    @Test
    void maxTierIsKeptAndLinesAreSplit() {
        Factory f = plannedFactory(Resource.REINFORCED_IRON_PLATE, 15, SETTINGS, true);
        Logistics lx = new Logistics();
        lx.setMaxBelt(Transport.BELT_MK1);
        lx.setMaxPipe(Transport.PIPE_MK1);
        f.setLogistics(lx);
        LogisticsBuilder.toLogistics(f, SETTINGS, true);
        f.refresh(SETTINGS);
        assertEquals(Transport.BELT_MK1, f.getLogistics().getMaxBelt());
        for (Belt b : f.getLogistics().getBelts()) {
            assertTrue(b.tier() == Transport.BELT_MK1 || b.tier() == Transport.PIPE_MK1, "belt " + b.id() + " " + b.tier());
        }
        f.getLogistics().getResult().instances().forEach((id, ratios) -> {
            for (float r : ratios) {
                assertTrue(r > 0.999f, "machine " + id + " runs at " + r);
            }
        });
        // full lines pass the rest on: not flagged as too small
        f.getLogistics().getResult().belts().forEach((id, b) -> assertTrue(!b.tooSmall(), "belt " + id + " " + b));
        LogisticsBuilder.rebuild(f, SETTINGS);
        assertEquals(Transport.BELT_MK1, f.getLogistics().getMaxBelt());
        assertTrue(f.getLogistics().getBelts().stream().allMatch(b -> b.tier() == Transport.BELT_MK1 || b.tier() == Transport.PIPE_MK1));
    }

    private static void compare(String name, Map<Resource, Float> before, Map<Resource, Float> after, List<String> problems) {
        Set<Resource> all = new java.util.HashSet<>(before.keySet());
        all.addAll(after.keySet());
        for (Resource r : all) {
            float a = before.getOrDefault(r, 0f);
            float b = after.getOrDefault(r, 0f);
            if (Math.abs(a - b) > Math.max(0.02f, a * 0.002f)) {
                problems.add(name + " " + r + ": " + a + " -> " + b);
            }
        }
    }


    @Test
    void openMachineGetsFreeConnectorsAndItsRecipeFromTheBelt() {
        Factory f = logisticsFactory();
        FactoryMachine miner = f.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.IRON_ORE);
        miner.setNodeQuality(ResourceQuality.NORMAL);
        FactoryMachine smelter = f.addMachine(Machines.SMELTER);
        f.refresh(SETTINGS);
        // no recipe yet: a free connector on both sides
        assertEquals(List.of(End.ANY), LogisticsGrid.inputs(f, smelter, SETTINGS));
        assertEquals(List.of(End.ANY), LogisticsGrid.outputs(f, smelter, SETTINGS));
        // the belt gets the resource of its other end, the only recipe that fits is chosen
        LogisticsEditor.connect(f, End.machine(miner.getId(), 0, Resource.IRON_ORE.name()),
                End.machine(smelter.getId(), 0, Resource.IRON_ORE.name()), SETTINGS);
        assertEquals(SmelterRecipes.IRON_INGOT, smelter.getRecipe());
        assertEquals(List.of(Resource.IRON_ORE.name()), LogisticsGrid.inputs(f, smelter, SETTINGS));
        // something no smelter recipe uses is refused
        FactoryMachine smelter2 = f.addMachine(Machines.SMELTER);
        assertThrows(IllegalArgumentException.class, () -> LogisticsEditor.connect(f, End.port(Resource.COAL.name()),
                End.machine(smelter2.getId(), 0, Resource.COAL.name()), SETTINGS));
        // a constructor with several recipes for iron ingots stays open, the belt stays and carries nothing
        FactoryMachine constructor = f.addMachine(Machines.CONSTRUCTOR);
        Belt b = LogisticsEditor.connect(f, End.machine(smelter.getId(), 0, INGOT), End.machine(constructor.getId(), 0, INGOT), SETTINGS);
        assertTrue(constructor.isOpen());
        assertTrue(f.getMatchingRecipes(constructor.getId(), SETTINGS).contains(ConstructorRecipes.IRON_ROD));
        f.refresh(SETTINGS);
        assertNotNull(f.getLogistics().findBelt(b.id()));
        assertEquals(0, flow(f, b), 1e-3);
        // recipe picked: the belt is used
        constructor.setRecipe(ConstructorRecipes.IRON_ROD);
        LogisticsEditor.connect(f, End.machine(constructor.getId(), 0, ROD), End.port(ROD), SETTINGS);
        f.refresh(SETTINGS);
        assertEquals(15, flow(f, b), 1e-3);
    }

    @Test
    void partsCanBeWiredFirstAndTurnedWithoutLosingBelts() {
        Factory f = logisticsFactory();
        Part splitter = LogisticsEditor.addPart(f, PartType.SPLITTER, 0, 0);
        Part merger = LogisticsEditor.addPart(f, PartType.MERGER, 65, 0);
        Part junction = LogisticsEditor.addPart(f, PartType.JUNCTION, 130, 0);
        // splitter -> merger without any resource yet
        Belt between = LogisticsEditor.connect(f, End.part(splitter.getId(), "R"), End.part(merger.getId(), "L"), SETTINGS);
        assertEquals(Transport.BELT_MK1, between.tier());
        // items and fluids still do not meet
        assertNotNull(LogisticsEditor.check(f, End.part(merger.getId(), "R"), End.part(junction.getId(), "L"), SETTINGS));
        // the line gets its resource from the port, the earlier belt is sized with it (60 ingots -> Mk.1, 90 -> Mk.2)
        FactoryMachine m = rods(f, 6);
        LogisticsEditor.connect(f, End.port(INGOT), End.part(splitter.getId(), "L"), SETTINGS);
        for (int i = 0; i < 6; i++) {
            LogisticsEditor.connect(f, End.machine(m.getId(), i, ROD), End.port(ROD), SETTINGS);
        }
        f.refresh(SETTINGS);
        assertEquals(Resource.IRON_INGOT, f.getLogistics().getResult().partResources().get(merger.getId()));
        // turning keeps every belt
        int belts = f.getLogistics().getBelts().size();
        splitter.setRotation(1);
        merger.setRotation(-1);
        assertEquals(3, merger.getRotation());
        f.refresh(SETTINGS);
        assertEquals(belts, f.getLogistics().getBelts().size());
        FactorySave save = new FactorySave("w");
        save.getFactories().add(f);
        Factory g = FactorySave.fromJson(save.toJson()).getFactories().getFirst();
        assertEquals(1, g.getLogistics().findPart(splitter.getId()).getRotation());
        assertEquals(3, g.getLogistics().findPart(merger.getId()).getRotation());
    }

    @Test
    void waterFromThePortIsOneLineWithJunctionsAndLayingAgainKeepsThePlace() {
        Factory f = new Factory("power", 0, 0);
        for (int g = 0; g < 3; g++) {
            FactoryMachine gen = f.addMachine(Machines.COAL_GENERATOR);
            gen.setRecipe(de.waifjyux.satisfactorycalculator.backend.recipe.recipes.CoalGeneratorFuels.COAL);
            gen.setPosition(g * 260, 0);
        }
        f.connectPorts(SETTINGS);
        LogisticsBuilder.toLogistics(f, SETTINGS, true);
        f.refresh(SETTINGS);
        String water = Resource.WATER.name();
        long fromPort = f.getLogistics().getBelts().stream()
                .filter(b -> b.from().kind() == End.Kind.PORT && b.from().handle().equals(water)).count();
        assertEquals(1, fromPort, "one pipe from the port, junctions share it");
        assertTrue(f.getLogistics().getParts().stream().anyMatch(p -> p.getType() == PartType.JUNCTION));
        for (float ratio : f.getLogistics().getResult().instances().values().stream().flatMap(a -> {
            List<Float> l = new ArrayList<>();
            for (float v : a) l.add(v);
            return l.stream();
        }).toList()) {
            assertEquals(1f, ratio, 1e-3);
        }
        // lay belts again: the machines stay where they are
        List<String> before = f.getMachines().stream().map(m -> m.getX() + ":" + m.getY()).toList();
        LogisticsBuilder.rebuild(f, SETTINGS);
        LogisticsBuilder.rebuild(f, SETTINGS);
        assertEquals(before, f.getMachines().stream().map(m -> m.getX() + ":" + m.getY()).toList());
    }

    // user 2026-12-03: hand built, max belt Mk.1, switched to logistics. Before: the ore merged into one line and split
    // again (miners at 94 / 81 %), the ingots in one line with overflow splitters, a smelter at 50 % (75 ingots into
    // one sink, a Mk.1 carries 60). Now: one splitter per miner, smelters straight to their constructors, 2 sinks
    @Test
    void simpleFractionsGetSimpleBelts() {
        GameSettings settings = new GameSettings();
        Factory f = new Factory("copper", 0, 0);
        FactoryMachine miners = f.addMachine(Machines.MINER_MK1);
        miners.setExtractedResource(Resource.COPPER_ORE);
        miners.setNodeQuality(ResourceQuality.NORMAL);  // 60 each
        miners.setQuantity(2);
        miners.setPosition(60, 60);
        FactoryMachine smelters = f.addMachine(Machines.SMELTER);
        smelters.setRecipe(SmelterRecipes.COPPER_INGOT);  // 30 each
        smelters.setQuantity(4);
        smelters.setPosition(60, 300);
        FactoryMachine wire = f.addMachine(Machines.CONSTRUCTOR);
        wire.setRecipe(ConstructorRecipes.WIRE);  // 15 ingots each
        wire.setQuantity(3);
        wire.setPosition(60, 540);
        FactoryMachine sink = f.addMachine(Machines.AWESOME_SINK);
        sink.setPosition(-200, 540);
        f.connect(miners.getId(), smelters.getId(), Resource.COPPER_ORE, settings);
        f.connect(smelters.getId(), wire.getId(), Resource.COPPER_INGOT, settings);
        f.connect(smelters.getId(), sink.getId(), Resource.COPPER_INGOT, settings);
        f.connectPorts(settings);
        settings.setMaxBelt(Transport.BELT_MK1);
        LogisticsBuilder.toLogistics(f, settings, true);
        f.refresh(settings);
        Logistics lx = f.getLogistics();
        // every miner straight into its own splitter, no merger anywhere on the ore
        for (int i = 0; i < 2; i++) {
            End out = End.machine(miners.getId(), i, Resource.COPPER_ORE.name());
            Belt b = lx.getBelts().stream().filter(x -> x.from().equals(out)).findFirst().orElseThrow();
            assertEquals(PartType.SPLITTER, lx.findPart(b.to().id()).getType());
        }
        // 2 ore splitters, 2 ingot splitters, 1 merger into a sink, 1 wire merger (90 wire on Mk.1: 2 belts to the port)
        assertTrue(lx.getParts().size() <= 6, "parts: " + lx.getParts().size());
        assertEquals(2, lx.getBelts().stream().filter(b -> b.to().kind() == End.Kind.PORT).count());
        assertEquals(2, sink.getQuantity(), "75 ingots on Mk.1 belts need 2 sinks");
        f.getLogistics().getResult().instances().forEach((id, ratios) -> {
            for (float r : ratios) {
                assertEquals(1f, r, 1e-3, f.getMachine(id).getMachine() + " runs at " + r);
            }
        });
        assertEquals(90, f.getPortOutputs().get(Resource.WIRE), 1e-2);
    }

    // user 2026-12-03: 12 wire constructors had 12 belts into the output port. Neighbours share a line, as few lines as
    // the max tier allows, about the same amount each
    @Test
    void outputsGoToThePortInFullLines() {
        for (Transport max : List.of(Transport.BELT_MK1, Transport.BELT_MK3)) {
            GameSettings settings = new GameSettings();
            Factory f = new Factory("wire", 0, 0);
            FactoryMachine wire = f.addMachine(Machines.CONSTRUCTOR);
            wire.setRecipe(ConstructorRecipes.WIRE);  // 30 wire each
            wire.setQuantity(12);
            wire.setPosition(60, 60);
            f.connectPorts(settings);
            settings.setMaxBelt(max);
            LogisticsBuilder.toLogistics(f, settings, true);
            f.refresh(settings);
            List<Belt> toPort = f.getLogistics().getBelts().stream()
                    .filter(b -> b.to().kind() == End.Kind.PORT && b.to().handle().equals(Resource.WIRE.name())).toList();
            assertEquals(max == Transport.BELT_MK1 ? 6 : 2, toPort.size(), max + ": belts into the port");
            for (Belt b : toPort) {
                assertEquals(max == Transport.BELT_MK1 ? 60 : 180, f.getLogistics().getResult().belts().get(b.id()).flow(), 1e-2);
            }
            assertEquals(360, f.getPortOutputs().get(Resource.WIRE), 1e-2);
        }
    }
}

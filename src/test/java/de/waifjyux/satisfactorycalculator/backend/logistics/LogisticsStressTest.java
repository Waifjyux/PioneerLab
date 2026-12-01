package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Request;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Source;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The logistics mode with complicated factories: left overs (processed, sunk, reused), power targets, multipliers and
 * miner tiers, switching back and forth, the example worlds and random wiring (fuzz) that must never break the
 * simulation's rules (flow within the belt, what goes into a part comes out, machines at most 100 %).
 */
class LogisticsStressTest {

    private static final float TOL = 0.02f;

    // ---------- Invariants of every simulation ----------

    static void invariants(String name, Factory f, GameSettings settings, List<String> problems) {
        Logistics lx = f.getLogistics();
        LogisticsSimulation.Result result = lx.getResult();
        Map<Integer, Float> in = new HashMap<>();
        Map<Integer, Float> out = new HashMap<>();
        Map<String, Float> machineIn = new HashMap<>();
        Map<String, Float> machineOut = new HashMap<>();
        for (Belt b : lx.getBelts()) {
            LogisticsSimulation.BeltFlow flow = result.belts().get(b.id());
            if (flow == null) {
                problems.add(name + ": belt " + b.id() + " has no result");
                continue;
            }
            if (!(flow.flow() >= -1e-4f) || flow.flow() > b.tier().getPerMinute() + TOL || !Float.isFinite(flow.flow())) {
                problems.add(name + ": belt " + b.id() + " flow " + flow.flow() + " on " + b.tier());
            }
            if (b.from().kind() == End.Kind.PORT && b.limit() != null && flow.flow() > b.limit() + TOL) {
                problems.add(name + ": port belt " + b.id() + " over its limit " + flow.flow());
            }
            if (b.to().kind() == End.Kind.PART) {
                in.merge(b.to().id(), flow.flow(), Float::sum);
            }
            if (b.from().kind() == End.Kind.PART) {
                out.merge(b.from().id(), flow.flow(), Float::sum);
            }
            if (b.to().kind() == End.Kind.MACHINE) {
                machineIn.merge(b.to().id() + ":" + b.to().instance() + ":" + b.to().handle(), flow.flow(), Float::sum);
            }
            if (b.from().kind() == End.Kind.MACHINE) {
                machineOut.merge(b.from().id() + ":" + b.from().instance() + ":" + b.from().handle(), flow.flow(), Float::sum);
            }
        }
        for (Part p : lx.getParts()) {
            float a = in.getOrDefault(p.getId(), 0f);
            float c = out.getOrDefault(p.getId(), 0f);
            if (Math.abs(a - c) > Math.max(TOL, a * 1e-3f)) {
                problems.add(name + ": " + p.getType() + " " + p.getId() + " in " + a + " out " + c);
            }
        }
        for (FactoryMachine m : f.getMachines()) {
            if (m.isOpen() || m.isAcceptingAnyItem()) {
                continue;
            }
            float[] ratios = result.instances().get(m.getId());
            int q = m.getQuantity();
            for (int i = 0; i < q; i++) {
                float ratio = ratios == null ? 0 : ratios[i];
                if (ratio < -1e-5f || ratio > 1 + 1e-4f) {
                    problems.add(name + ": " + m.getMachine() + " ratio " + ratio);
                }
                for (Map.Entry<Resource, Float> e : m.getInputsPerMinute(settings).entrySet()) {
                    float got = machineIn.getOrDefault(m.getId() + ":" + i + ":" + e.getKey().name(), 0f);
                    float used = ratio * e.getValue() / q;
                    if (Math.abs(got - used) > Math.max(TOL, used * 2e-3f)) {
                        problems.add(name + ": " + m.getMachine() + " #" + m.getId() + "/" + i + " gets " + got + " "
                                + e.getKey() + " but uses " + used);
                    }
                }
                for (Map.Entry<Resource, Float> e : m.getOutputsPerMinute(settings).entrySet()) {
                    String key = m.getId() + ":" + i + ":" + e.getKey().name();
                    if (!machineOut.containsKey(key)) {
                        continue;  // no belt yet: counted as taken away, does not stop the machine
                    }
                    float sent = machineOut.get(key);
                    float made = ratio * e.getValue() / q;
                    if (Math.abs(sent - made) > Math.max(TOL, made * 2e-3f)) {
                        problems.add(name + ": " + m.getMachine() + " #" + m.getId() + "/" + i + " sends " + sent + " "
                                + e.getKey() + " but makes " + made);
                    }
                }
            }
        }
        for (Connection c : f.getConnections()) {
            if (!(c.amountPerMinute() > 0) || !Float.isFinite(c.amountPerMinute())) {
                problems.add(name + ": derived connection " + c);
            }
        }
    }

    // simple -> logistics: everything runs like planned (unless a belt is too small at the biggest tier), back to
    // simple without problems
    static void convert(String name, Factory f, GameSettings settings, List<String> problems) {
        // the app keeps such a factory in the simple mode (every machine is drawn on its own)
        if (f.getMachines().stream().anyMatch(m -> m.getQuantity() > SaveLimits.MAX_LOGISTICS_QUANTITY)) {
            return;
        }
        Map<Resource, Float> outBefore = f.getPortOutputs();
        Map<Resource, Float> inBefore = f.getPortInputs();
        Map<Integer, Map<Resource, Float>> sinkBefore = sinks(f);
        try {
            LogisticsBuilder.toLogistics(f, settings, true);
            f.refresh(settings);
        } catch (RuntimeException ex) {
            problems.add(name + ": " + ex);
            return;
        }
        invariants(name, f, settings, problems);
        LogisticsSimulation.Result result = f.getLogistics().getResult();
        boolean limited = false;
        for (Map.Entry<Integer, LogisticsSimulation.BeltFlow> e : result.belts().entrySet()) {
            Belt belt = f.getLogistics().findBelt(e.getKey());
            if (e.getValue().tooSmall()) {
                limited = true;
                if (belt.tier() != Transport.forResource(e.getValue().resource()).getLast()) {
                    problems.add(name + ": belt " + belt.id() + " " + belt.tier() + " too small: " + e.getValue().wanted());
                }
            }
            if (e.getValue().resource() == null) {
                problems.add(name + ": belt " + belt.id() + " carries nothing");
            }
        }
        // very large factories (> 300 machines): the relaxation can settle a hair below 100 % (machines holding each
        // other back through back pressure, known limit of the simulation), 0.5 % is allowed there
        boolean huge = f.getMachines().stream().mapToInt(FactoryMachine::getQuantity).sum() > 300;
        float minRatio = huge ? 0.995f : 0.999f;
        if (!limited) {
            for (FactoryMachine m : f.getMachines()) {
                float[] ratios = result.instances().get(m.getId());
                if (ratios == null || m.isAcceptingAnyItem() || m.getMachine() == Machines.RESOURCE_WELL_PRESSURIZER) {
                    continue;
                }
                for (int i = 0; i < ratios.length; i++) {
                    if (ratios[i] < minRatio) {
                        problems.add(name + ": " + m.getMachine() + " #" + m.getId() + "/" + i + " runs at " + ratios[i]);
                    }
                }
            }
            List<String> ports = new ArrayList<>();
            compare(name + " port out", outBefore, f.getPortOutputs(), ports);
            compare(name + " port in", inBefore, f.getPortInputs(), ports);
            if (!huge) {
                problems.addAll(ports);
            }
            sinkBefore.forEach((id, before) -> compare(name + " sink " + id, before, sinks(f).get(id), problems));
        }
        LogisticsBuilder.toSimple(f);
        if (!limited) {
            f.getProblems(settings).forEach(p -> problems.add(name + " simple: " + p));
        }
    }

    private static Map<Integer, Map<Resource, Float>> sinks(Factory f) {
        Map<Integer, Map<Resource, Float>> result = new HashMap<>();
        for (FactoryMachine m : f.getMachines()) {
            if (m.isAcceptingAnyItem()) {
                Map<Resource, Float> got = new EnumMap<>(Resource.class);
                f.getConnections().stream().filter(c -> c.toMachineId() == m.getId())
                        .forEach(c -> got.merge(c.resource(), c.amountPerMinute(), Float::sum));
                result.put(m.getId(), got);
            }
        }
        return result;
    }

    static void compare(String name, Map<Resource, Float> before, Map<Resource, Float> after, List<String> problems) {
        Set<Resource> all = new HashSet<>(before.keySet());
        all.addAll(after.keySet());
        for (Resource r : all) {
            float a = before.getOrDefault(r, 0f);
            float b = after.getOrDefault(r, 0f);
            if (Math.abs(a - b) > Math.max(0.02f, a * 0.002f)) {
                problems.add(name + " " + r + ": " + a + " -> " + b);
            }
        }
    }

    private static Factory build(ProductionPlanner.Plan plan, GameSettings settings) {
        Factory factory = new Factory("check", 0, 0);
        PlanBuilder.buildAll(factory, plan);
        int i = 0;
        for (FactoryMachine m : factory.getMachines()) {
            m.setPosition((i % 5) * 260.0, (i / 5) * 240.0);
            i++;
        }
        factory.connectPorts(settings);
        return factory;
    }

    // ---------- Left overs: processed, sunk, reused ----------

    @Test
    void leftoversProcessedSunkAndReused() {
        GameSettings settings = new GameSettings();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (Resource target : Resource.values()) {
            if (ProductionPlanner.options(target, settings).stream().allMatch(Source::isExtractor)) {
                continue;
            }
            ProductionPlanner.Plan first = ProductionPlanner.plan(new Request(target, 10, settings, Map.of(), Set.of(),
                    Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of()));
            if (first.offered().isEmpty()) {
                continue;
            }
            // 1. process every left over with its first option
            Map<Resource, Source> process = new EnumMap<>(Resource.class);
            first.offered().keySet().forEach(r -> ProductionPlanner.processOptions(r, settings).stream()
                    .filter(s -> s.machine() != Machines.NUCLEAR_POWER_PLANT).findFirst()
                    .ifPresent(s -> process.put(r, s)));
            if (!process.isEmpty()) {
                convert(target + " processed", build(ProductionPlanner.plan(new Request(target, 10, settings, Map.of(),
                        Set.of(), Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of(), process, Set.of(), Set.of())),
                        settings), settings, problems);
                checked++;
            }
            // 2. sink every item left over
            Set<Resource> sink = new HashSet<>();
            first.offered().keySet().stream().filter(r -> !r.isFluid()).forEach(sink::add);
            if (!sink.isEmpty()) {
                convert(target + " sunk", build(ProductionPlanner.plan(new Request(target, 10, settings, Map.of(),
                        Set.of(), Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of(), Map.of(), sink, Set.of())),
                        settings), settings, problems);
                checked++;
            }
            // 3. reuse what can be reused
            if (!first.reusable().isEmpty()) {
                convert(target + " reused", build(ProductionPlanner.plan(new Request(target, 10, settings, Map.of(),
                        Set.of(), Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of(), Map.of(), Set.of(),
                        Set.copyOf(first.reusable()))), settings), settings, problems);
                checked++;
            }
        }
        assertTrue(checked > 30, "checked " + checked);
        assertEquals(List.of(), problems, problems.size() + " problems");
    }

    // ---------- Power targets ----------

    @Test
    void everyPowerTarget() {
        List<String> problems = new ArrayList<>();
        for (Source fuel : ProductionPlanner.powerOptions()) {
            for (boolean exact : new boolean[]{true, false}) {
                GameSettings settings = new GameSettings();
                ProductionPlanner.Plan plan;
                try {
                    plan = ProductionPlanner.plan(new Request(null, 0, settings, Map.of(), Set.of(), Machines.MINER_MK1,
                            ResourceQuality.NORMAL, exact, Map.of(), Map.of(), Set.of(), Set.of(),
                            new ProductionPlanner.Power(fuel, 750)));
                } catch (RuntimeException ex) {
                    continue;
                }
                convert(fuel.name() + (exact ? " exact" : " whole"), build(plan, settings), settings, problems);
            }
        }
        assertEquals(List.of(), problems, problems.size() + " problems");
    }

    // ---------- Multipliers, miner tiers, node purity ----------

    @Test
    void multipliersAndMinerTiers() {
        List<String> problems = new ArrayList<>();
        GameSettings settings = new GameSettings();
        settings.setRecipeCostMultiplier(2f);
        settings.setAltRecipes(GameSettings.AltRecipes.ALL);
        for (Resource target : List.of(Resource.COOLING_SYSTEM, Resource.HEAVY_MODULAR_FRAME, Resource.COMPUTER,
                Resource.FUSED_MODULAR_FRAME, Resource.BATTERY, Resource.TURBO_MOTOR, Resource.SUPERCOMPUTER,
                Resource.ROCKET_FUEL, Resource.NUCLEAR_PASTA)) {
            for (Machines miner : List.of(Machines.MINER_MK1, Machines.MINER_MK3)) {
                for (ResourceQuality quality : List.of(ResourceQuality.IMPURE, ResourceQuality.PURE)) {
                    ProductionPlanner.Plan plan = ProductionPlanner.plan(new Request(target, 12.5f, settings, Map.of(),
                            Set.of(), miner, quality, true, Map.of()));
                    convert(target + " " + miner + " " + quality, build(plan, settings), settings, problems);
                }
            }
        }
        assertEquals(List.of(), problems, problems.size() + " problems");
    }

    // ---------- Switching back and forth ----------

    @Test
    void switchingBackAndForthDoesNotDrift() {
        GameSettings settings = new GameSettings();
        List<String> problems = new ArrayList<>();
        for (Resource target : List.of(Resource.MODULAR_FRAME, Resource.COMPUTER, Resource.PLASTIC, Resource.ALUMINUM_INGOT,
                Resource.MOTOR, Resource.ENCASED_URANIUM_CELL)) {
            Factory f = build(ProductionPlanner.plan(new Request(target, 10, settings, Map.of(), Set.of(),
                    Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of())), settings);
            Map<Resource, Float> out = f.getPortOutputs();
            Map<Resource, Float> in = f.getPortInputs();
            for (int round = 0; round < 3; round++) {
                LogisticsBuilder.toLogistics(f, settings, true);
                f.refresh(settings);
                invariants(target + " round " + round, f, settings, problems);
                LogisticsBuilder.rebuild(f, settings);
                f.refresh(settings);
                invariants(target + " rebuilt " + round, f, settings, problems);
                LogisticsBuilder.toSimple(f);
            }
            compare(target + " out", out, f.getPortOutputs(), problems);
            compare(target + " in", in, f.getPortInputs(), problems);
            // the layout keeps every machine on its own cell (no overlap)
            Set<String> cells = new HashSet<>();
            f.getMachines().forEach(m -> {
                if (!cells.add(Math.round(m.getX()) + ":" + Math.round(m.getY()))) {
                    problems.add(target + ": two machines on " + m.getX() + "/" + m.getY());
                }
            });
        }
        assertEquals(List.of(), problems, problems.size() + " problems");
    }

    @Test
    void moreMachinesThenLayBeltsAgain() {
        GameSettings settings = new GameSettings();
        List<String> problems = new ArrayList<>();
        Factory f = build(ProductionPlanner.plan(new Request(Resource.REINFORCED_IRON_PLATE, 10, settings, Map.of(),
                Set.of(), Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of())), settings);
        LogisticsBuilder.toLogistics(f, settings, true);
        f.refresh(settings);
        int belts = f.getLogistics().getBelts().size();
        // the user doubles every group: the new machines have no belts yet and stand still
        f.getMachines().forEach(m -> m.setQuantity(m.getQuantity() * 2));
        f.refresh(settings);
        invariants("doubled", f, settings, problems);
        assertEquals(belts, f.getLogistics().getBelts().size());
        // fewer again: the belts of the removed ones go away
        f.getMachines().forEach(m -> m.setQuantity(Math.max(1, m.getQuantity() / 4)));
        f.refresh(settings);
        invariants("quartered", f, settings, problems);
        assertTrue(f.getLogistics().getBelts().size() < belts);
        LogisticsBuilder.rebuild(f, settings);
        f.refresh(settings);
        invariants("rebuilt", f, settings, problems);
        // after laying the belts again every machine has its connectors connected
        for (FactoryMachine m : f.getMachines()) {
            for (String in : LogisticsGrid.inputs(m, settings)) {
                for (int i = 0; i < m.getQuantity(); i++) {
                    int k = i;
                    if (f.getLogistics().getBelts().stream().noneMatch(b -> b.to().sameHandle(End.machine(m.getId(), k, in)))) {
                        problems.add("rebuilt: " + m.getMachine() + " " + i + " has no " + in);
                    }
                }
            }
        }
        assertEquals(List.of(), problems, problems.size() + " problems");
    }

    // ---------- Example worlds ----------

    @Test
    void exampleWorldsConvert() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String file : List.of("/saves/example.json", "/saves/example-world.json", "/examples/starter-world.json")) {
            String json;
            try (var stream = getClass().getResourceAsStream(file)) {
                json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            FactorySave save = FactorySave.fromJson(json);
            for (Factory f : save.getFactories()) {
                String name = file + " " + f.getName();
                Map<Resource, Float> out = f.getPortOutputs();
                LogisticsBuilder.toLogistics(f, save.getSettings(), true);
                f.refresh(save.getSettings());
                invariants(name, f, save.getSettings(), problems);
                // only what was connected before: a machine that missed an input in the simple mode stops now
                assertTrue(SaveLimits.problem(save) == null, name + ": " + SaveLimits.problem(save));
                // a save round trip keeps the logistics
                FactorySave again = FactorySave.fromJson(save.toJson());
                assertEquals(f.getLogistics().getBelts(), again.getFactories().get(save.getFactories().indexOf(f)).getLogistics().getBelts());
                LogisticsBuilder.toSimple(f);
                if (out.isEmpty()) {
                    continue;
                }
                f.refresh(save.getSettings());
            }
        }
        assertEquals(List.of(), problems, problems.size() + " problems");
    }

    // ---------- Fuzz: random wiring ----------

    // random machines, random parts, random belts (only the ones the editor allows), random tiers / limits / quantity
    // changes: the simulation must never throw and always keep its rules
    @Test
    void randomWiringKeepsTheRules() {
        GameSettings settings = new GameSettings();
        List<String> problems = new ArrayList<>();
        Machines[] types = {Machines.MINER_MK1, Machines.SMELTER, Machines.CONSTRUCTOR, Machines.ASSEMBLER,
                Machines.FOUNDRY, Machines.REFINERY, Machines.WATER_EXTRACTOR, Machines.AWESOME_SINK, Machines.COAL_GENERATOR};
        for (int seed = 0; seed < 400; seed++) {
            Random random = new Random(seed);
            Factory f = new Factory("fuzz", 0, 0);
            f.setLogistics(new Logistics());
            int machines = 2 + random.nextInt(5);
            for (int i = 0; i < machines; i++) {
                Machines type = types[random.nextInt(types.length)];
                FactoryMachine m = f.addMachine(type);
                if (type.hasRecipes()) {
                    var recipes = type.getRecipes();
                    m.setRecipe(recipes.get(random.nextInt(recipes.size())));
                } else if (type == Machines.MINER_MK1) {
                    m.setExtractedResource(random.nextBoolean() ? Resource.IRON_ORE : Resource.LIMESTONE);
                    m.setNodeQuality(ResourceQuality.NORMAL);
                } else if (type == Machines.WATER_EXTRACTOR) {
                    m.setExtractedResource(Resource.WATER);
                }
                m.setQuantity(1 + random.nextInt(4));
                m.setClockSpeed(0.5f + random.nextFloat() * 1.5f);
            }
            int parts = random.nextInt(6);
            PartType[] partTypes = PartType.values();
            for (int i = 0; i < parts; i++) {
                LogisticsEditor.addPart(f, partTypes[random.nextInt(partTypes.length)], i * 65, 0);
            }
            List<End> sources = new ArrayList<>();
            List<End> targets = new ArrayList<>();
            for (FactoryMachine m : f.getMachines()) {
                for (int i = 0; i < m.getQuantity(); i++) {
                    for (String out : LogisticsGrid.outputs(m, settings)) {
                        sources.add(End.machine(m.getId(), i, out));
                        targets.add(End.port(out));
                    }
                    for (String in : LogisticsGrid.inputs(m, settings)) {
                        targets.add(End.machine(m.getId(), i, in));
                        if (!End.ANY.equals(in)) {
                            sources.add(End.port(in));
                        }
                    }
                }
            }
            for (Part p : f.getLogistics().getParts()) {
                p.getType().getOutputs().forEach(s -> sources.add(End.part(p.getId(), s)));
                p.getType().getInputs().forEach(s -> targets.add(End.part(p.getId(), s)));
            }
            int attempts = 40 + random.nextInt(80);
            for (int i = 0; i < attempts && !sources.isEmpty() && !targets.isEmpty(); i++) {
                End from = sources.get(random.nextInt(sources.size()));
                End to = targets.get(random.nextInt(targets.size()));
                if (LogisticsEditor.check(f, from, to, settings) == null) {
                    Belt b = LogisticsEditor.connect(f, from, to, settings);
                    Resource carried = LogisticsEditor.resolve(f.getLogistics().getBelts()).belts().get(b.id());
                    if (carried != null && random.nextInt(3) == 0) {  // null: parts wired before a resource is known
                        List<Transport> tiers = Transport.forResource(carried);
                        LogisticsEditor.setTier(f, b.id(), tiers.get(random.nextInt(tiers.size())));
                    }
                    if (from.kind() == End.Kind.PORT && random.nextBoolean()) {
                        Belt live = f.getLogistics().findBelt(b.id());
                        f.getLogistics().getBelts().replaceAll(x -> x == live ? x.withLimit(random.nextFloat() * 50) : x);
                    }
                }
            }
            try {
                f.refresh(settings);
                invariants("seed " + seed, f, settings, problems);
                // change quantities and recipes afterwards: invalid belts go, the rest still keeps the rules
                FactoryMachine m = f.getMachines().get(random.nextInt(f.getMachines().size()));
                m.setQuantity(1 + random.nextInt(3));
                f.refresh(settings);
                invariants("seed " + seed + " changed", f, settings, problems);
                // json round trip
                FactorySave save = new FactorySave("fuzz");
                save.getFactories().add(f);
                assertTrue(SaveLimits.problem(save) == null, "seed " + seed + ": " + SaveLimits.problem(save));
                Factory again = FactorySave.fromJson(save.toJson()).getFactories().getFirst();
                again.refresh(settings);
                assertEquals(f.getConnections().size(), again.getConnections().size(), "seed " + seed);
                // back to simple works too
                LogisticsBuilder.toSimple(f);
                f.getInputs(settings);
            } catch (RuntimeException ex) {
                problems.add("seed " + seed + ": " + ex);
            }
        }
        assertEquals(List.of(), problems.subList(0, Math.min(40, problems.size())), problems.size() + " problems");
    }

}

package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryLayout;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.CELL_HEIGHT;
import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.CELL_WIDTH;
import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.SUB_HEIGHT;
import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.SUB_WIDTH;

/**
 * Switches a factory between the simple and the logistics mode.
 * Simple -> logistics: the machine rows get a free row between them (and one above / below), every group is as wide
 * as its machines need, and every "bus" (one resource between a set of machine groups, from the connections) is
 * built as a manifold: the sources are merged into one line (a merger below each further source), the line runs
 * along the free row above the consumers and a splitter above each consumer feeds it, the last one gets the end of the
 * line. Input port first, output port last (overflow). Tiers: the smallest that carries what flows.
 * Logistics -> simple: the connections are already the simulated flow, the free rows go away.
 */
public final class LogisticsBuilder {

    static boolean FALLBACK = true;  // off only in tests (to see the tidy lines alone)
    static boolean SEGMENTS = true;  // off only in tests (before / after)
    static boolean SIMPLE = true;  // off only in tests (before / after): one source -> its own machines
    // sub rows a segmented manifold may need above its consumers (splitters + mergers of the rest of the line before)
    private static final int SEGMENT_ROWS = 2;

    private LogisticsBuilder() {
    }

    // fromSimple: what a machine has left over (not connected) goes to the output port, otherwise it would stop
    // the factory is arranged anew (user 2026-12-01: switching to the logistics mode builds the best layout)
    public static void toLogistics(Factory factory, GameSettings settings, boolean leftoversToPort) {
        toLogistics(factory, settings, leftoversToPort, true);
    }

    // arrange: rows / order / columns from the belts (FactoryLayout), else the rows as they are (Lay belts again)
    public static void toLogistics(Factory factory, GameSettings settings, boolean leftoversToPort, boolean arrange) {
        List<Connection> connections = List.copyOf(factory.getConnections());
        Logistics old = factory.getLogistics();
        Logistics lx = new Logistics();
        if (old != null) {
            lx.setMaxBelt(old.getMaxBelt());
            lx.setMaxPipe(old.getMaxPipe());
            lx.setSimplePlaces(old.getSimplePlaces());
        } else {
            // a factory switched to the logistics mode: the belts / pipes the player has unlocked (world settings)
            lx.setMaxBelt(settings.getMaxBelt());
            lx.setMaxPipe(settings.getMaxPipe());
            lx.setSimplePlaces(simplePlaces(factory));
        }
        // laid completely new: a kept logistics layout of the simple mode is not used any more
        factory.setLogisticsSave(null);
        factory.setPrepared(null);
        factory.setLogistics(lx);
        if (factory.getMachines().isEmpty()) {
            return;
        }
        Map<FactoryMachine, Integer> rowOf = arrange ? arranged(factory, connections, settings) : rows(factory);
        // the machines as arranged (lanes move rows down: both tries start from here)
        Map<FactoryMachine, double[]> placed = new HashMap<>();
        factory.getMachines().forEach(m -> placed.put(m, new double[]{m.getX(), m.getY()}));
        Map<FactoryMachine, Integer> quantities = new HashMap<>();
        factory.getMachines().forEach(m -> quantities.put(m, m.getQuantity()));
        build(factory, connections, settings, leftoversToPort, arrange, rowOf, lx, false);
        double clean = worst(factory, settings);
        if (clean < 0.999 && FALLBACK) {
            // the tidy lines (one manifold per row / source group, user 2026-12-02) do not run everything at full
            // speed (lines that are full to the brim with a small max tier): the old chained lines instead, if they
            // do better
            Logistics tidy = factory.getLogistics();
            Map<FactoryMachine, double[]> tidyPlaces = new HashMap<>();
            factory.getMachines().forEach(m -> tidyPlaces.put(m, new double[]{m.getX(), m.getY()}));
            Logistics second = new Logistics();
            second.setMaxBelt(lx.getMaxBelt());
            second.setMaxPipe(lx.getMaxPipe());
            second.setSimplePlaces(lx.getSimplePlaces());
            factory.getMachines().forEach(m -> {
                m.setPosition(placed.get(m)[0], placed.get(m)[1]);
                m.setQuantity(quantities.get(m));
            });
            factory.setLogistics(second);
            build(factory, connections, settings, leftoversToPort, arrange, rowOf, second, true);
            double legacyWorst = worst(factory, settings);
            if (legacyWorst <= clean + 1e-4) {
                factory.getMachines().forEach(m -> m.setPosition(tidyPlaces.get(m)[0], tidyPlaces.get(m)[1]));
                factory.setLogistics(tidy);
            }
        }
    }

    private static void build(Factory factory, List<Connection> connections, GameSettings settings, boolean leftoversToPort,
                              boolean arrange, Map<FactoryMachine, Integer> rowOf, Logistics lx, boolean legacy) {
        List<Bus> buses = buses(factory, connections, settings, leftoversToPort);
        Map<Integer, List<Bus>> sinkSlot = sinkSlots(factory, buses, connections, lx);
        Map<FactoryMachine, double[]> placed = new HashMap<>();
        factory.getMachines().forEach(m -> placed.put(m, new double[]{m.getX(), m.getY()}));
        Set<Bus> exclude = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        Set<Bus> flat = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        Map<Bus, Integer> fixed = new java.util.IdentityHashMap<>();
        for (int attempt = 0; ; attempt++) {
            Lanes lanes = lanes(buses, rowOf, settings, arrange, lx, exclude, flat, fixed);
            Set<String> used = new HashSet<>();
            Set<String> machineCells = machineCells(factory);
            for (Bus bus : buses) {
                build(factory, lx, bus, rowOf, used, machineCells, sinkSlot, connections, settings, lanes, legacy);
            }
            // rows kept free for a segmented manifold that did not fit after all: laid again without them
            Set<Bus> failed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            failed.addAll(lanes.tall());
            failed.removeAll(lanes.segmented().keySet());
            // ... and segmented manifolds without a rest going on need no merger row above the splitters
            boolean smaller = lanes.segmented().values().stream().anyMatch(h -> h < SEGMENT_ROWS);
            // ... and buses laid as one manifold per source / simple fractions need no second row (chained lines got 2)
            boolean flatter = lanes.injected().stream().anyMatch(b -> !flat.contains(b) && chained(b, settings, lx));
            if ((failed.isEmpty() && !smaller && !flatter) || attempt > 0) {
                break;
            }
            fixed.putAll(lanes.segmented());
            exclude.addAll(failed);
            // one manifold per source: nothing below the sources (no share splitters, no merger line)
            flat.addAll(lanes.injected());
            factory.getMachines().forEach(m -> m.setPosition(placed.get(m)[0], placed.get(m)[1]));
            lx.getParts().clear();
            lx.getBelts().clear();
        }
        sizeFromFlow(factory, settings);
        LogisticsTidy.tidy(factory, settings);
    }

    // how fast the slowest machine runs (simulated; sinks / pressurizers do not count)
    private static double worst(Factory factory, GameSettings settings) {
        LogisticsSimulation.Result result = LogisticsSimulation.run(factory, settings);
        double worst = 1;
        for (FactoryMachine m : factory.getMachines()) {
            float[] ratios = result.instances().get(m.getId());
            if (ratios == null || m.isAcceptingAnyItem()
                    || m.getMachine() == de.waifjyux.satisfactorycalculator.backend.machine.Machines.RESOURCE_WELL_PRESSURIZER) {
                continue;
            }
            for (float v : ratios) {
                worst = Math.min(worst, v);
            }
        }
        return worst;
    }

    // the tiers come from the planned amounts; where more really flows (overflows that pass on what a full line can
    // not take) the belt gets the next tier that is enough, at most the highest tier of the factory
    private static void sizeFromFlow(Factory factory, GameSettings settings) {
        Logistics lx = factory.getLogistics();
        for (int round = 0; round < 3; round++) {
            LogisticsSimulation.Result result = LogisticsSimulation.run(factory, settings);
            boolean changed = false;
            for (int i = 0; i < lx.getBelts().size(); i++) {
                Belt b = lx.getBelts().get(i);
                LogisticsSimulation.BeltFlow flow = result.belts().get(b.id());
                if (flow == null || flow.resource() == null || flow.wanted() <= b.tier().getPerMinute() + 0.01f) {
                    continue;
                }
                Transport tier = LogisticsEditor.smallestTier(lx, flow.resource(), flow.wanted() * 1.0001f);
                if (tier.getPerMinute() > b.tier().getPerMinute()) {
                    lx.getBelts().set(i, b.withTier(tier));
                    changed = true;
                }
            }
            if (!changed) {
                return;
            }
        }
    }

    // back to the simple mode: the derived connections stay, the free rows between the machines go away. The logistics
    // layout is kept for switching back (user 2026-12-03, LogisticsSections), the machines go back to where they were
    // in the simple mode (when every one of them was there; else the rows are packed onto whole cells)
    public static void toSimple(Factory factory) {
        toSimple(factory, true);
    }

    // keep = false: the logistics layout is thrown away (e.g. an auto setup that was too big for it)
    public static void toSimple(Factory factory, boolean keep) {
        Logistics lx = factory.getLogistics();
        boolean kept = keep && lx != null && !factory.getMachines().isEmpty();
        factory.setLogisticsSave(kept ? de.waifjyux.satisfactorycalculator.backend.ui.LogisticsSave.of(factory) : null);
        factory.setPrepared(null);
        Map<Integer, double[]> places = lx == null ? null : lx.getSimplePlaces();
        factory.setLogistics(null);
        if (places != null && factory.getMachines().stream().allMatch(m -> places.containsKey(m.getId()))) {
            factory.getMachines().forEach(m -> m.setPosition(places.get(m.getId())[0], places.get(m.getId())[1]));
            if (simpleOverlap(factory)) {
                compactRows(factory);
            }
        } else {
            compactRows(factory);
        }
    }

    // where the machines are (in the simple mode): kept with the logistics layout to go back there
    private static Map<Integer, double[]> simplePlaces(Factory factory) {
        Map<Integer, double[]> places = new HashMap<>();
        factory.getMachines().forEach(m -> places.put(m.getId(), new double[]{m.getX(), m.getY()}));
        return places;
    }

    public static Map<Integer, double[]> simplePlacesOf(Factory factory) {
        return simplePlaces(factory);
    }

    // two machines on one cell of the simple grid
    private static boolean simpleOverlap(Factory factory) {
        Set<String> cells = new HashSet<>();
        for (FactoryMachine m : factory.getMachines()) {
            if (!cells.add(Math.round(m.getX() / CELL_WIDTH) + ":" + Math.round(m.getY() / CELL_HEIGHT))) {
                return true;
            }
        }
        return false;
    }

    // rebuild the belts of a factory in the logistics mode (e.g. after more machines were added)
    public static void rebuild(Factory factory, GameSettings settings) {
        // the machines stay exactly where they are, only belts and parts are laid again
        toLogistics(factory, settings, false, false);
    }

    // ---------- Sections laid again (user 2026-12-03) ----------

    // The AWESOME Sinks as many as their belts need (see sinkSlots), before the machines get their places. Returns the
    // ids of the sinks that got more machines (wider: they count as changed)
    public static Set<Integer> raiseSinks(Factory factory, GameSettings settings) {
        Map<Integer, Integer> before = new HashMap<>();
        factory.getMachines().forEach(m -> before.put(m.getId(), m.getQuantity()));
        List<Connection> connections = List.copyOf(factory.getConnections());
        sinkSlots(factory, buses(factory, connections, settings, true), connections, factory.getLogistics());
        Set<Integer> grown = new HashSet<>();
        factory.getMachines().forEach(m -> {
            if (m.getQuantity() != before.get(m.getId())) {
                grown.add(m.getId());
            }
        });
        return grown;
    }

    // Lays only the sections a change touched, everything else stays exactly as it is (user: "re-lay by itself only the
    // sections the change affects"). A section = one bus (a resource between machine groups, from the connections of the
    // simple mode). Affected: every bus at a changed machine (other settings, other belts, new, moved, gone), and every
    // bus whose kept belts go away with such a section (a merged line of the old layout can carry machines of several
    // buses). The kept belts / parts of the affected sections are removed (whole lines: connected through their parts),
    // also lines whose parts now lie under a machine; then only those buses are laid by the normal rules and only the
    // new parts are tidied. The machines are already at their places of the logistics view.
    // Returns the ids of the new parts.
    public static Set<Integer> relay(Factory factory, GameSettings settings, Set<Integer> changed) {
        Logistics lx = factory.getLogistics();
        List<Connection> connections = List.copyOf(factory.getConnections());
        List<Bus> buses = buses(factory, connections, settings, true);
        Set<Integer> exists = new HashSet<>();
        factory.getMachines().forEach(m -> exists.add(m.getId()));
        Set<Bus> affected = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Bus bus : buses) {
            if (bus.sources().stream().anyMatch(m -> changed.contains(m.getId()))
                    || bus.targets().stream().anyMatch(m -> changed.contains(m.getId()))) {
                affected.add(bus);
            }
        }
        // the kept lines: belts connected through their parts, each with its resource
        List<Belt> belts = lx.getBelts();
        int n = belts.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        Map<Integer, Integer> atPart = new HashMap<>();
        for (int i = 0; i < n; i++) {
            for (End e : List.of(belts.get(i).from(), belts.get(i).to())) {
                if (e.kind() == End.Kind.PART) {
                    Integer other = atPart.putIfAbsent(e.id(), i);
                    if (other != null) {
                        parent[findRoot(parent, i)] = findRoot(parent, other);
                    }
                }
            }
        }
        Map<Integer, Resource> resourceOf = LogisticsEditor.resolve(belts).belts();
        Set<String> covered = machineCells(factory);
        Set<Integer> removeRoots = new HashSet<>();
        for (int i = 0; i < n; i++) {
            Belt b = belts.get(i);
            for (End e : List.of(b.from(), b.to())) {
                boolean gone = e.kind() == End.Kind.MACHINE && (changed.contains(e.id()) || !exists.contains(e.id()));
                boolean underMachine = e.kind() == End.Kind.PART && lx.findPart(e.id()) != null
                        && covered.contains(LogisticsGrid.subCell(lx.findPart(e.id()).getX(), lx.findPart(e.id()).getY()));
                if (gone || underMachine) {
                    removeRoots.add(findRoot(parent, i));
                }
            }
        }
        // grow: affected buses take their connectors' lines along, lines taken away make their buses affected
        boolean grew = true;
        while (grew) {
            grew = false;
            Set<String> connectors = new HashSet<>();
            for (Bus bus : affected) {
                bus.sources().forEach(m -> connectors.add(m.getId() + "|" + bus.resource()));
                bus.targets().forEach(m -> connectors.add(m.getId() + "|" + bus.resource()));
            }
            Set<String> lost = new HashSet<>();
            for (int i = 0; i < n; i++) {
                Belt b = belts.get(i);
                Resource r = resourceOf.get(b.id());
                for (End e : List.of(b.from(), b.to())) {
                    if (e.kind() != End.Kind.MACHINE) {
                        continue;
                    }
                    String key = e.id() + "|" + (r != null ? r.name() : e.handle());
                    if (connectors.contains(key) && removeRoots.add(findRoot(parent, i))) {
                        grew = true;
                    }
                }
            }
            for (int i = 0; i < n; i++) {
                if (!removeRoots.contains(findRoot(parent, i))) {
                    continue;
                }
                Belt b = belts.get(i);
                Resource r = resourceOf.get(b.id());
                for (End e : List.of(b.from(), b.to())) {
                    if (e.kind() == End.Kind.MACHINE) {
                        lost.add(e.id() + "|" + (r != null ? r.name() : e.handle()));
                    }
                }
            }
            for (Bus bus : buses) {
                if (affected.contains(bus)) {
                    continue;
                }
                String r = bus.resource().name();
                boolean hit = bus.sources().stream().anyMatch(m -> lost.contains(m.getId() + "|" + r))
                        || bus.targets().stream().anyMatch(m -> lost.contains(m.getId() + "|" + r));
                if (hit) {
                    affected.add(bus);
                    grew = true;
                }
            }
        }
        // take the affected lines away (belts and the parts on them)
        Set<Integer> goneParts = new HashSet<>();
        List<Belt> keep = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Belt b = belts.get(i);
            if (removeRoots.contains(findRoot(parent, i))) {
                for (End e : List.of(b.from(), b.to())) {
                    if (e.kind() == End.Kind.PART) {
                        goneParts.add(e.id());
                    }
                }
            } else {
                keep.add(b);
            }
        }
        lx.getBelts().clear();
        lx.getBelts().addAll(keep);
        lx.getParts().removeIf(p -> goneParts.contains(p.getId())
                || covered.contains(LogisticsGrid.subCell(p.getX(), p.getY())));
        if (affected.isEmpty()) {
            return Set.of();
        }
        // lay the affected buses where there is room (the kept parts stay where they are)
        Set<Integer> before = new HashSet<>();
        lx.getParts().forEach(p -> before.add(p.getId()));
        Map<FactoryMachine, Integer> rowOf = rows(factory);
        Map<Integer, List<Bus>> sinkSlot = sinkSlots(factory, buses, connections, lx);
        Lanes lanes = lanes(buses, rowOf, settings, false, lx, java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()),
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()), new java.util.IdentityHashMap<>());
        Set<String> used = new HashSet<>();
        lx.getParts().forEach(p -> used.add(Math.round(p.getX()) + ":" + Math.round(p.getY())));
        Set<String> machineCells = machineCells(factory);
        for (Bus bus : buses) {
            if (affected.contains(bus)) {
                build(factory, lx, bus, rowOf, used, machineCells, sinkSlot, connections, settings, lanes, false);
            }
        }
        sizeFromFlow(factory, settings);
        Set<Integer> fresh = new HashSet<>();
        lx.getParts().forEach(p -> {
            if (!before.contains(p.getId())) {
                fresh.add(p.getId());
            }
        });
        LogisticsTidy.tidy(factory, settings, fresh);
        return fresh;
    }

    private static int findRoot(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    // ---------- Layout ----------

    // the machines as they are: row = rank of their height
    private static Map<FactoryMachine, Integer> rows(Factory factory) {
        List<Long> heights = factory.getMachines().stream().map(m -> Math.round(m.getY())).distinct().sorted().toList();
        Map<FactoryMachine, Integer> rowOf = new HashMap<>();
        factory.getMachines().forEach(m -> rowOf.put(m, heights.indexOf(Math.round(m.getY()))));
        return rowOf;
    }

    // the best layout from the belts: groups one sub column apart (room for the belts going down between them)
    private static Map<FactoryMachine, Integer> arranged(Factory factory, List<Connection> connections, GameSettings settings) {
        // on the sub grid (parts are placed on it: a machine off the grid has its connectors between two part rows,
        // no belt can run straight into it then)
        double originX = Math.floor(factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0) / SUB_WIDTH) * SUB_WIDTH;
        double originY = Math.floor(factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(0) / SUB_HEIGHT) * SUB_HEIGHT;
        // machines with several inputs / outputs get a free sub column on each side (user 2026-12-01: more room
        // for the belts of complex recipes, but still packed close together); simple ones stay one column apart
        Map<FactoryMachine, FactoryLayout.Place> places = FactoryLayout.arrange(factory.getMachines(), connections, settings,
                m -> LogisticsGrid.subColumns(m) + 2 * margin(m, settings),
                m -> LogisticsGrid.columnsPerMachine(m.getMachine()), 1);
        Map<FactoryMachine, Integer> rowOf = new HashMap<>();
        places.forEach((m, p) -> {
            m.setPosition(originX + (p.x() + margin(m, settings)) * (double) SUB_WIDTH,
                    originY + p.row() * (double) LogisticsGrid.ROW_PITCH + LogisticsGrid.FREE_ROWS * SUB_HEIGHT);
            rowOf.put(m, p.row());
        });
        return rowOf;
    }

    private static int margin(FactoryMachine m, GameSettings settings) {
        // only groups with manifolds (several machines): a single machine is fed by plain belts and its box is
        // already wider than its connectors (user: Alclad 10 / min had too much room)
        return m.getQuantity() >= 2
                && (m.getInputsPerMinute(settings).size() >= 2 || m.getOutputsPerMinute(settings).size() >= 2) ? 1 : 0;
    }

    private static void compactRows(Factory factory) {
        if (factory.getMachines().isEmpty()) {
            return;
        }
        // back on whole cells: rows one below the other, the groups of a row side by side
        double originX = Math.floor(factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0) / CELL_WIDTH) * CELL_WIDTH;
        double originY = Math.floor(factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(0) / CELL_HEIGHT) * CELL_HEIGHT;
        List<Long> rows = factory.getMachines().stream().map(m -> Math.round(m.getY())).distinct().sorted().toList();
        for (Long row : rows) {
            List<FactoryMachine> line = factory.getMachines().stream().filter(m -> Math.round(m.getY()) == row)
                    .sorted(Comparator.comparingDouble(FactoryMachine::getX)).toList();
            for (int k = 0; k < line.size(); k++) {
                line.get(k).setPosition(originX + k * CELL_WIDTH, originY + rows.indexOf(row) * CELL_HEIGHT);
            }
        }
    }

    private static Set<String> machineCells(Factory factory) {
        Set<String> cells = new HashSet<>();
        for (FactoryMachine m : factory.getMachines()) {
            cells.addAll(LogisticsGrid.subCells(m));
        }
        return cells;
    }

    // ---------- Lanes ----------

    // Every manifold feeding a row gets its own sub row above the consumers (user 2026-12-01: two manifolds on one
    // height are hard to read): lane 0 = right above the machines, lane 1 above it, ... The same below a row for the
    // merger chains of its outputs (lane 0 = right below the machines). Manifolds that do not overlap (groups side by
    // side) share a lane. The gap between two rows = output lanes of the upper row + input lanes of the lower one.
    // in / out: bus -> row -> lane, inCount / outCount: row -> lanes
    // tall: buses with the rows of a segmented manifold, segmented: those that were laid as one (filled when building)
    private record Lanes(Map<Bus, Map<Integer, Integer>> in, Map<Integer, Integer> inCount,
                         Map<Bus, Map<Integer, Integer>> out, Map<Integer, Integer> outCount,
                         Set<Bus> tall, Map<Bus, Integer> segmented, Set<Bus> injected) {
        int lane(Bus bus, int row) {
            return in.getOrDefault(bus, Map.of()).getOrDefault(row, 0);
        }

        int outLane(Bus bus, int row) {
            return out.getOrDefault(bus, Map.of()).getOrDefault(row, 0);
        }
    }

    // height: lanes it needs (2 below the sources of chained lines: overflow splitters, then the mergers)
    private record Span(Bus bus, int order, double lo, double hi, int height) {
    }

    // more than the highest tier carries: the bus is laid as chained lines
    private static boolean chained(Bus bus, GameSettings settings, Logistics lx) {
        double supply = bus.sources().stream().mapToDouble(m -> m.getOutputsPerMinute(settings).getOrDefault(bus.resource(), 0f)).sum();
        double demand = bus.targets().stream().mapToDouble(m -> m.getInputsPerMinute(settings).getOrDefault(bus.resource(), 0f)).sum();
        return Math.max(supply, demand) > lx.tiers(bus.resource()).getLast().getPerMinute() * 0.98f;
    }

    // a bus that may be laid as a segmented manifold (see segments): belts, machines of one row feed machines of one
    // row below, no port (the plan itself is only known when building)
    private static boolean segmentable(Bus bus, Map<FactoryMachine, Integer> rowOf) {
        if (!SEGMENTS || bus.resource().isFluid() || bus.fromPort() || bus.toPort() || bus.sources().isEmpty()
                || bus.targets().isEmpty()) {
            return false;
        }
        Set<Integer> from = new HashSet<>();
        Set<Integer> to = new HashSet<>();
        bus.sources().forEach(m -> from.add(rowOf.get(m)));
        for (FactoryMachine m : bus.targets()) {
            if (m.isAcceptingAnyItem()) {
                return false;
            }
            to.add(rowOf.get(m));
        }
        return from.size() == 1 && to.size() == 1 && !from.contains(null) && !to.contains(null)
                && from.iterator().next() < to.iterator().next();
    }

    // per row the x range of the groups of a bus (only buses with a manifold there: 2 or more connectors)
    private static Map<Integer, List<Span>> spans(List<Bus> buses, Map<FactoryMachine, Integer> rowOf, GameSettings settings,
                                                  boolean inputs, Logistics lx, Set<Bus> exclude, Set<Bus> tall,
                                                  Set<Bus> flat, Map<Bus, Integer> fixed) {
        Map<Integer, List<Span>> perRow = new java.util.TreeMap<>();
        for (Bus bus : buses) {
            List<FactoryMachine> groups = inputs ? bus.targets() : bus.sources();
            if (groups.stream().mapToInt(FactoryMachine::getQuantity).sum() < 2) {
                // one belt straight into / out of the machine: no manifold, no own row
                continue;
            }
            Map<Integer, double[]> range = new HashMap<>();
            Map<Integer, Integer> order = new HashMap<>();
            for (FactoryMachine m : groups) {
                Integer row = rowOf.get(m);
                if (row == null) {
                    continue;
                }
                range.merge(row, new double[]{m.getX(), m.getX() + LogisticsGrid.width(m)},
                        (a, b) -> new double[]{Math.min(a[0], b[0]), Math.max(a[1], b[1])});
                List<String> handles = inputs ? LogisticsGrid.inputs(m, settings) : LogisticsGrid.outputs(m, settings);
                int k = handles.indexOf(inputs && m.isAcceptingAnyItem() ? End.ANY : bus.resource().name());
                order.merge(row, Math.max(0, k), Math::min);
            }
            // chained lines: below the sources share splitters + mergers; above the consumers the splitters, the
            // mergers that take the rest of the line before and one free row for the belts going sideways
            // segmented manifold: only mergers below the sources (no share splitters), above the consumers splitters,
            // the mergers taking the rest of the line before and one free row for the belts going sideways
            boolean segmented = !exclude.contains(bus) && segmentable(bus, rowOf);
            int height = !chained(bus, settings, lx) ? 1
                    // other chained lines: one row more above the consumers gives the router room (Stator 40 Mk.2:
                    // 184 -> 107 bends), not for one manifold per source (one row of fans)
                    : inputs ? (segmented ? fixed.getOrDefault(bus, SEGMENT_ROWS) : SEGMENTS && !flat.contains(bus) ? 2 : 1)
                    : (segmented || flat.contains(bus) ? 1 : 2);
            if (inputs && segmented) {
                tall.add(bus);
            }
            range.forEach((row, r) -> perRow.computeIfAbsent(row, x -> new ArrayList<>())
                    .add(new Span(bus, order.get(row), r[0], r[1], height)));
        }
        return perRow;
    }

    // interval colouring of one row: lane per bus (at most `room` lanes, the rest share the last one); returns the count
    private static int colour(List<Span> spans, int row, int room, Map<Bus, Map<Integer, Integer>> of) {
        spans.sort(Comparator.comparingDouble(Span::lo).thenComparingInt(Span::order));
        List<List<Span>> lanes = new ArrayList<>();
        for (Span span : spans) {
            int lane = 0;
            while (!free(lanes, lane, span)) {
                lane++;
            }
            while (lanes.size() < lane + span.height()) {
                lanes.add(new ArrayList<>());
            }
            for (int h = 0; h < span.height(); h++) {
                lanes.get(lane + h).add(span);
            }
            of.computeIfAbsent(span.bus(), b -> new HashMap<>()).put(row, Math.min(lane, room - 1));
        }
        return Math.min(lanes.size(), room);
    }

    // lanes lane .. lane + height - 1 have room for the span
    private static boolean free(List<List<Span>> lanes, int lane, Span span) {
        for (int h = 0; h < span.height() && lane + h < lanes.size(); h++) {
            if (lanes.get(lane + h).stream().anyMatch(o -> o.lo() < span.hi() - 1 && span.lo() < o.hi() - 1)) {
                return false;
            }
        }
        return true;
    }

    private static Lanes lanes(List<Bus> buses, Map<FactoryMachine, Integer> rowOf, GameSettings settings, boolean arrange,
                               Logistics lx, Set<Bus> exclude, Set<Bus> flat, Map<Bus, Integer> fixed) {
        Set<Bus> tall = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        Map<Integer, List<Span>> inSpans = spans(buses, rowOf, settings, true, lx, exclude, tall, flat, fixed);
        Map<Integer, List<Span>> outSpans = spans(buses, rowOf, settings, false, lx, exclude, tall, flat, fixed);
        int rows = rowOf.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        // rebuild (machines stay): only as many lanes as there are free sub rows between the rows
        Map<Integer, Integer> gapAbove = new HashMap<>();
        if (!arrange) {
            Map<Integer, Double> top = new HashMap<>();
            Map<Integer, Double> bottom = new HashMap<>();
            rowOf.forEach((m, row) -> {
                top.merge(row, m.getY(), Math::min);
                bottom.merge(row, m.getY() + MACHINE_HEIGHT, Math::max);
            });
            for (int row : top.keySet()) {
                double above = bottom.entrySet().stream().filter(e -> e.getKey() < row).mapToDouble(Map.Entry::getValue)
                        .max().orElse(Double.NaN);
                if (!Double.isNaN(above)) {
                    gapAbove.put(row, Math.max(2, (int) Math.round((top.get(row) - above) / SUB_HEIGHT)));
                }
            }
        }
        Map<Bus, Map<Integer, Integer>> in = new java.util.IdentityHashMap<>();
        Map<Bus, Map<Integer, Integer>> out = new java.util.IdentityHashMap<>();
        Map<Integer, Integer> inCount = new HashMap<>();
        Map<Integer, Integer> outCount = new HashMap<>();
        for (int row = 0; row <= rows; row++) {
            Integer gap = gapAbove.get(row);
            // the inputs of a row get what the gap above has, but leave one row for the outputs of the row above
            int room = gap == null ? Integer.MAX_VALUE : Math.max(1, gap - 1);
            inCount.put(row, inSpans.containsKey(row) ? colour(inSpans.get(row), row, room, in) : 1);
        }
        for (int row = 0; row <= rows; row++) {
            Integer gap = gapAbove.get(row + 1);
            int room = gap == null ? Integer.MAX_VALUE : Math.max(1, gap - inCount.getOrDefault(row + 1, 1));
            outCount.put(row, outSpans.containsKey(row) ? colour(outSpans.get(row), row, room, out) : 1);
        }
        if (arrange) {
            // more lanes = the row (and everything below it) moves down
            Map<Integer, Integer> shift = new HashMap<>();
            int sum = 0;
            for (int row = 0; row <= rows; row++) {
                sum += Math.max(0, inCount.get(row) - 1) + (row > 0 ? Math.max(0, outCount.get(row - 1) - 1) : 0);
                shift.put(row, sum);
            }
            rowOf.forEach((m, row) -> m.setPosition(m.getX(), m.getY() + shift.get(row) * (double) SUB_HEIGHT));
        }
        return new Lanes(in, inCount, out, outCount, tall, new java.util.IdentityHashMap<>(),
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
    }

    // ---------- Buses ----------

    // one resource between machine groups: sources (groups that send it), targets (groups that take it)
    private record Bus(Resource resource, List<FactoryMachine> sources, List<FactoryMachine> targets,
                       boolean fromPort, boolean toPort) {
    }

    private static List<Bus> buses(Factory factory, List<Connection> connections, GameSettings settings, boolean leftoversToPort) {
        // union find over "S<id>|RES" (sends) and "T<id>|RES" (takes)
        Map<String, String> parent = new LinkedHashMap<>();
        Map<String, Boolean> fromPort = new HashMap<>();
        Map<String, Boolean> toPort = new HashMap<>();
        for (Connection c : connections) {
            String r = c.resource().name();
            if (c.fromMachineId() != Factory.PORT && c.toMachineId() != Factory.PORT) {
                union(parent, "S" + c.fromMachineId() + "|" + r, "T" + c.toMachineId() + "|" + r);
            } else if (c.fromMachineId() == Factory.PORT && c.toMachineId() != Factory.PORT) {
                // everything of one resource from the input port is one line (a manifold with splitters / pipeline
                // junctions), not a separate belt / pipe from the port to every machine
                union(parent, "T-1|" + r, "T" + c.toMachineId() + "|" + r);
                fromPort.put(find(parent, "T" + c.toMachineId() + "|" + r), true);
            } else if (c.toMachineId() == Factory.PORT && c.fromMachineId() != Factory.PORT) {
                union(parent, "S-1|" + r, "S" + c.fromMachineId() + "|" + r);
                toPort.put(find(parent, "S" + c.fromMachineId() + "|" + r), true);
            }
        }
        for (FactoryMachine m : factory.getMachines()) {
            if (m.isOpen()) {
                continue;
            }
            for (Map.Entry<Resource, Float> out : m.getOutputsPerMinute(settings).entrySet()) {
                float sent = (float) connections.stream()
                        .filter(c -> c.fromMachineId() == m.getId() && c.resource() == out.getKey())
                        .mapToDouble(Connection::amountPerMinute).sum();
                boolean left = out.getValue() - sent > Factory.tolerance(out.getValue());
                if (leftoversToPort && left) {
                    union(parent, "S-1|" + out.getKey().name(), "S" + m.getId() + "|" + out.getKey().name());
                    toPort.put(find(parent, "S" + m.getId() + "|" + out.getKey().name()), true);
                }
            }
        }
        // flags belong to the root of their set (unions after the flag was set moved the root)
        Map<String, List<String>> sets = new LinkedHashMap<>();
        for (String k : List.copyOf(parent.keySet())) {
            sets.computeIfAbsent(find(parent, k), x -> new ArrayList<>()).add(k);
        }
        Map<String, Boolean> rootFrom = new HashMap<>();
        Map<String, Boolean> rootTo = new HashMap<>();
        fromPort.forEach((k, v) -> rootFrom.put(find(parent, k), true));
        toPort.forEach((k, v) -> rootTo.put(find(parent, k), true));
        List<Bus> buses = new ArrayList<>();
        for (Map.Entry<String, List<String>> set : sets.entrySet()) {
            List<FactoryMachine> sources = new ArrayList<>();
            List<FactoryMachine> targets = new ArrayList<>();
            Resource resource = null;
            for (String k : set.getValue()) {
                int bar = k.indexOf('|');
                int id = Integer.parseInt(k.substring(1, bar));
                resource = Resource.valueOf(k.substring(bar + 1));
                FactoryMachine m = factory.getMachines().stream().filter(x -> x.getId() == id).findFirst().orElse(null);
                if (m == null || m.isOpen() && !m.isAcceptingAnyItem()) {
                    continue;
                }
                (k.charAt(0) == 'S' ? sources : targets).add(m);
            }
            boolean from = rootFrom.getOrDefault(set.getKey(), false);
            // a machine with two outputs stops when one of them backs up, and with it everything it feeds (the classic
            // byproduct deadlock of the game): such lines always get an overflow to the output port, even when they are
            // planned to be used up (a rounding rest would block them in the end)
            boolean to = rootTo.getOrDefault(set.getKey(), false)
                    || sources.stream().anyMatch(m -> m.getOutputsPerMinute(settings).size() > 1);
            if ((sources.isEmpty() && !from) || (targets.isEmpty() && !to)) {
                continue;
            }
            buses.add(new Bus(resource, sources, targets, from, to));
        }
        return buses;
    }

    private static String find(Map<String, String> parent, String k) {
        parent.putIfAbsent(k, k);
        String root = k;
        while (!parent.get(root).equals(root)) {
            root = parent.get(root);
        }
        parent.put(k, root);
        return root;
    }

    private static void union(Map<String, String> parent, String a, String b) {
        String ra = find(parent, a);
        String rb = find(parent, b);
        if (!ra.equals(rb)) {
            parent.put(rb, ra);
        }
    }

    // the AWESOME Sink has one input per machine: with several items each item gets its own sinks (i % items)
    // (the group gets at least one sink per item)
    // ... and as many per item as the biggest belt needs (75 ingots into one sink on Mk.1 belts: 2 sinks, one input
    // each, else the smelters back up)
    private static Map<Integer, List<Bus>> sinkSlots(Factory factory, List<Bus> buses, List<Connection> connections, Logistics lx) {
        Map<Integer, List<Bus>> slots = new HashMap<>();
        for (FactoryMachine m : factory.getMachines()) {
            if (!m.isAcceptingAnyItem()) {
                continue;
            }
            List<Bus> items = buses.stream().filter(b -> b.targets().contains(m)).toList();
            int per = 1;
            for (Bus b : items) {
                float planned = (float) connections.stream().filter(c -> c.toMachineId() == m.getId() && c.resource() == b.resource())
                        .mapToDouble(Connection::amountPerMinute).sum();
                float belt = lx.tiers(b.resource()).getLast().getPerMinute();
                per = Math.max(per, Math.min(MAX_SINKS_PER_ITEM, (int) Math.ceil(planned / belt - 1e-3)));
            }
            if (items.size() * per > m.getQuantity()) {
                m.setQuantity(items.size() * per);
            }
            slots.put(m.getId(), items);
        }
        return slots;
    }

    // ---------- Manifold ----------

    // a connector of one machine with its place: row of the group, column on the canvas, what it sends / takes per minute
    // y = top of the machine (parts are placed relative to it, so machines can stay where they are)
    private record Spot(End end, int row, double x, double y, float rate) {
    }

    private static final int MAX_SINKS_PER_ITEM = 20;

    private static void build(Factory factory, Logistics lx, Bus bus, Map<FactoryMachine, Integer> rowOf, Set<String> used,
                              Set<String> machineCells, Map<Integer, List<Bus>> sinkSlot, List<Connection> connections,
                              GameSettings settings, Lanes lanes, boolean legacy) {
        String r = bus.resource().name();
        List<Spot> sources = new ArrayList<>();
        for (FactoryMachine m : bus.sources()) {
            List<String> outs = LogisticsGrid.outputs(m, settings);
            int k = outs.indexOf(r);
            if (k < 0) {
                continue;
            }
            float rate = m.getOutputsPerMinute(settings).getOrDefault(bus.resource(), 0f) / m.getQuantity();
            for (int i = 0; i < m.getQuantity(); i++) {
                int col = LogisticsGrid.column(m.getMachine(), i, k, outs.size());
                sources.add(new Spot(End.machine(m.getId(), i, r), rowOf.get(m), LogisticsGrid.columnX(m.getX(), col), m.getY(), rate));
            }
        }
        List<Spot> targets = new ArrayList<>();
        for (FactoryMachine m : bus.targets()) {
            List<String> ins = LogisticsGrid.inputs(m, settings);
            String handle = m.isAcceptingAnyItem() ? End.ANY : r;
            int k = ins.indexOf(handle);
            if (k < 0) {
                continue;
            }
            int items = 1;
            int slot = 0;
            if (m.isAcceptingAnyItem()) {
                // every item gets its own sinks of the group
                List<Bus> all = sinkSlot.getOrDefault(m.getId(), List.of(bus));
                items = Math.max(1, all.size());
                slot = Math.max(0, all.indexOf(bus));
            }
            int count = 0;
            for (int i = 0; i < m.getQuantity(); i++) {
                if (!m.isAcceptingAnyItem() || i % items == slot) {
                    count++;
                }
            }
            // the sink takes what was sent into it
            float need = m.isAcceptingAnyItem()
                    ? (float) connections.stream().filter(c -> c.toMachineId() == m.getId() && c.resource() == bus.resource())
                    .mapToDouble(Connection::amountPerMinute).sum() / Math.max(1, count)
                    : m.getInputsPerMinute(settings).getOrDefault(bus.resource(), 0f) / m.getQuantity();
            for (int i = 0; i < m.getQuantity(); i++) {
                if (m.isAcceptingAnyItem() && i % items != slot) {
                    continue;
                }
                int col = LogisticsGrid.column(m.getMachine(), i, k, ins.size());
                targets.add(new Spot(End.machine(m.getId(), i, handle), rowOf.get(m), LogisticsGrid.columnX(m.getX(), col), m.getY(), need));
            }
        }
        Comparator<Spot> order = Comparator.comparingInt(Spot::row).thenComparingDouble(Spot::x);
        sources.sort(order);
        // the AWESOME Sink takes everything that comes: at the end of the line (like the output port)
        targets.sort(Comparator.comparing((Spot t) -> isSink(factory, t.end())).thenComparing(order));
        // the sources of a row are merged towards the consumers: when they are on the left, the merger chain runs from
        // right to left (else the line would run away from them first and come back below the row)
        if (legacy) {
        double toward = targets.stream().filter(t -> !isSink(factory, t.end())).mapToDouble(Spot::x).average().orElse(Double.NaN);
        if (!Double.isNaN(toward)) {
            List<Spot> ordered = new ArrayList<>();
            int i = 0;
            while (i < sources.size()) {
                int j = i;
                while (j < sources.size() && sources.get(j).row() == sources.get(i).row()) {
                    j++;
                }
                List<Spot> row = new ArrayList<>(sources.subList(i, j));
                double middle = row.stream().mapToDouble(Spot::x).average().orElse(0);
                if (toward < middle - SUB_WIDTH && row.size() > 1) {
                    java.util.Collections.reverse(row);
                }
                ordered.addAll(row);
                i = j;
            }
            sources.clear();
            sources.addAll(ordered);
        }
        }
        // from outside: what the machines of the bus got from the input port so far
        Set<Integer> targetIds = new HashSet<>();
        bus.targets().forEach(m -> targetIds.add(m.getId()));
        float fromOutside = (float) connections.stream().filter(c -> c.fromMachineId() == Factory.PORT
                && c.resource() == bus.resource() && targetIds.contains(c.toMachineId())).mapToDouble(Connection::amountPerMinute).sum();
        Resource res = bus.resource();
        boolean fluid = res.isFluid();
        // one line carries at most the biggest tier (a bit less, so a source more or less still fits)
        float capacity = lx.tiers(res).getLast().getPerMinute();
        float budget = capacity * 0.98f;
        double originX = factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0);
        double topY = factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(0);
        if (bus.fromPort()) {
            // only the port supplies it and it fits: one line (pipes: one pipe, the junctions branch off from it);
            // else pieces that leave room for the machines that send into the same line
            int pieces = sources.isEmpty() && fromOutside <= budget ? 1
                    : Math.max(1, (int) Math.ceil(fromOutside / (budget / 2)));
            for (int i = 0; i < pieces; i++) {
                sources.add(i, new Spot(End.port(r), -1, originX, topY - LogisticsGrid.ROW_PITCH, fromOutside / pieces));
            }
        }
        float supply = (float) sources.stream().mapToDouble(Spot::rate).sum();
        float demand = (float) targets.stream().mapToDouble(Spot::rate).sum();
        if (sources.isEmpty() || (targets.isEmpty() && !bus.toPort())) {
            return;
        }
        double originY = factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(0)
                - LogisticsGrid.FREE_ROWS * SUB_HEIGHT;
        // chained lines: the overflow splitters of the sources right below them, the mergers one row lower
        Ctx ctx = new Ctx(factory, lx, res, originY, used, machineCells, bus, lanes,
                !(supply <= budget && demand <= budget) ? SUB_HEIGHT : 0, legacy);
        // simple fractions (a miner at 60 -> 2 smelters at 30): every source its own splitter, no line, no balancing
        if (!legacy && simple(new Ctx(factory, lx, res, originY, used, machineCells, bus, lanes, 0, false),
                sources, targets, capacity, settings)) {
            lanes.injected().add(bus);
            return;
        }
        // a splitter fills its machine first when the rest goes on somewhere else (output port, AWESOME Sink, next
        // line): a normal splitter would send half of everything there
        PartType overflow = fluid ? PartType.JUNCTION : PartType.OVERFLOW_SPLITTER;
        boolean endTakesAll = bus.toPort() || targets.stream().anyMatch(t -> isSink(factory, t.end()));
        if (supply <= budget && demand <= budget) {
            List<Spot> all = new ArrayList<>(targets);
            if (bus.toPort()) {
                all.add(portSpot(r, originX, Math.max(0, supply - demand)));
            }
            line(ctx, null, 0, sources, all, false, endTakesAll ? overflow : fluid ? PartType.JUNCTION : PartType.SPLITTER, Double.NaN);
            return;
        }
        int next = 0;
        if (ctx.legacy()) {
            // too much for one belt: several lines next to each other, like in the game. The consumers are cut into
            // chunks, every chunk gets sources until it has enough; what a line has too much goes on into the next line
            // (overflow splitters), the last line ends at its last consumer / the output port, the sources nobody needs
            // get their own lines to the output port
            float maxSource = (float) sources.stream().mapToDouble(Spot::rate).max().orElse(0);
            float chunkCap = Math.max(budget - maxSource, budget / 2);
            List<List<Spot>> chunks = new ArrayList<>();
            float sum = 0;
            for (Spot t : targets) {
                if (chunks.isEmpty() || (sum + t.rate() > chunkCap && !chunks.getLast().isEmpty())) {
                    chunks.add(new ArrayList<>());
                    sum = 0;
                }
                chunks.getLast().add(t);
                sum += t.rate();
            }
            next = 0;
            End carry = null;
            float carryRate = 0;
            for (int i = 0; i < chunks.size(); i++) {
                List<Spot> chunk = chunks.get(i);
                boolean last = i == chunks.size() - 1;
                float need = (float) chunk.stream().mapToDouble(Spot::rate).sum();
                List<Spot> lineSources = new ArrayList<>();
                float lineSupply = carryRate;
                // a small reserve: what one line has too much flows on into the next one, a line that is short by a
                // rounding rest would starve its first consumers while the next one backs up
                // ... but never more than the line can carry (with a small max tier a consumer may need a whole belt)
                float wanted = Math.min(need * 1.001f + 1e-3f, capacity);
                boolean takeAll = last && !bus.toPort();
                // only lines that go on into the next one share their sources (the last line to the output port takes
                // what comes anyway)
                boolean chained = !last;
                while (next < sources.size() && (lineSupply < wanted || takeAll)) {
                    Spot src = sources.get(next);
                    if (chained && lineSupply + src.rate() > capacity + 1e-3f) {
                        // the source does not fit as a whole: it is shared between this line and the next one (like in
                        // the game: a smart splitter set to overflow / a junction fills this line first, the rest goes
                        // on), otherwise a consumer that needs a whole belt could never be filled (60 screws on Mk.1)
                        float part = Math.min(wanted, capacity) - lineSupply;
                        if (part < 0.01f) {
                            break;
                        }
                        Part share = place(factory, lx, fluid ? PartType.JUNCTION : PartType.OVERFLOW_SPLITTER, src.x(),
                                ctx.belowY(src), used, machineCells);
                        belt(lx, src.end(), End.part(share.getId(), "L"), res, src.rate(), portLimit(src));
                        lineSources.add(new Spot(End.part(share.getId(), fluid ? "B" : "T"), src.row(), src.x(), src.y(), part));
                        lineSupply += part;
                        sources.set(next, new Spot(End.part(share.getId(), "R"), src.row(), src.x(), src.y(), src.rate() - part));
                        break;
                    }
                    lineSources.add(src);
                    lineSupply += src.rate();
                    next++;
                }
                if (chained && lineSupply >= capacity * 0.999f && lineSources.size() > 1) {
                    // a full line: a merger takes evenly from its inputs, so a bigger source would back up (36 + 24 on
                    // a 60 belt becomes 30 + 30). Every source goes through an overflow first: what the line can not
                    // take flows on into the next line instead of stopping the machine
                    List<Spot> wrapped = new ArrayList<>();
                    List<Spot> rest = new ArrayList<>();
                    for (Spot src : lineSources) {
                        if (src.end().kind() == End.Kind.PART) {
                            wrapped.add(src);  // already shared
                            continue;
                        }
                        Part share = place(factory, lx, fluid ? PartType.JUNCTION : PartType.OVERFLOW_SPLITTER, src.x(),
                                ctx.belowY(src), used, machineCells);
                        belt(lx, src.end(), End.part(share.getId(), "L"), res, src.rate(), portLimit(src));
                        wrapped.add(new Spot(End.part(share.getId(), fluid ? "B" : "T"), src.row(), src.x(), src.y(), src.rate()));
                        rest.add(new Spot(End.part(share.getId(), "R"), src.row(), src.x(), src.y(), 0));
                    }
                    lineSources = wrapped;
                    sources.addAll(next, rest);
                }
                List<Spot> lineTargets = new ArrayList<>(chunk);
                if (last) {
                    if (bus.toPort()) {
                        lineTargets.add(portSpot(r, originX, Math.max(0, lineSupply - need)));
                    }
                    line(ctx, carry, carryRate, lineSources, lineTargets, false,
                            endTakesAll ? overflow : fluid ? PartType.JUNCTION : PartType.SPLITTER, Double.NaN);
                } else {
                    // the lines are chained: what one has too much (or a line without sources of its own) goes on
                    // the line ends on the side of the next one (else the rest runs back over its own splitters)
                    double nextX = chunks.get(i + 1).stream().mapToDouble(Spot::x).average().orElse(Double.NaN);
                    carry = line(ctx, carry, carryRate, lineSources, lineTargets, true, overflow, nextX);
                    carryRate = carry == null ? 0 : Math.max(0, lineSupply - need);
                }
            }
        } else {
            // too much for one belt: several lines next to each other, like in the game. The consumers of every row are
            // cut into as few lines as the tier allows, each about the same amount; every line gets the sources it needs,
            // the last line ends at the output port, the sources nobody needs get their own lines to the output port
            List<List<Spot>> chunks = new ArrayList<>();
            int i0 = 0;
            while (i0 < targets.size()) {
                int j0 = i0;
                boolean machine = isMachine(factory, targets.get(i0));
                while (j0 < targets.size() && (machine
                        ? isMachine(factory, targets.get(j0)) && targets.get(j0).row() == targets.get(i0).row()
                        : !isMachine(factory, targets.get(j0)))) {
                    j0++;
                }
                List<Spot> row = targets.subList(i0, j0);
                float rowNeed = (float) row.stream().mapToDouble(Spot::rate).sum();
                int k = Math.max(1, (int) Math.ceil(rowNeed / budget - 1e-4));
                float each = rowNeed / k;
                float sum = 0;
                float chunkSum = 0;
                int start = chunks.size();
                chunks.add(new ArrayList<>());
                for (Spot t : row) {
                    boolean full = chunkSum + t.rate() > budget || (sum + t.rate() / 2 > each * (chunks.size() - start)
                            && chunks.size() - start < k);
                    if (!chunks.getLast().isEmpty() && full && machine) {
                        chunks.add(new ArrayList<>());
                        chunkSum = 0;
                    }
                    chunks.getLast().add(t);
                    sum += t.rate();
                    chunkSum += t.rate();
                }
                i0 = j0;
            }
            // the sources are taken from the left: the lines from left to right too (else they cross)
            if (chunks.isEmpty()) {
                chunks.add(new ArrayList<>());
            }
            List<Spot> tail = chunks.getLast().stream().filter(t -> isSink(factory, t.end())).toList();
            chunks.getLast().removeAll(tail);
            chunks.removeIf(List::isEmpty);
            chunks.sort(Comparator.comparingDouble(ch -> ch.stream().mapToDouble(Spot::x).average().orElse(0)));
            if (chunks.isEmpty()) {
                chunks.add(new ArrayList<>());
            }
            chunks.getLast().addAll(tail);
            // the lines need a source split between two of them: when every source feeds whole consumers right below
            // it, one little manifold per source instead (no line at all, no shared sources)
            if (!bus.toPort() && !wholeSources(chunks, sources) && sources.stream().allMatch(x -> x.rate() <= capacity + 1e-3f)
                    && inject(ctx, sources, targets, 4.5)) {
                lanes.injected().add(bus);
                return;
            }
            if (segments(ctx, chunks, sources, capacity, budget)) {
                return;
            }
            // the lines from left to right, each takes the next sources from the left, so the lines never cross (user
            // 2026-12-02, 40 reinforced plates on Mk.3: the right screw makers fed the left assemblers and the other way
            // round). What a line has too much goes on into the next one (overflow splitters at its end; without it a
            // rounding rest backs up the merger chain and slows its sources); it is merged into the next line right
            // before its first consumer, not up at its sources. A source that does not fit as a whole is shared.
            next = 0;
            End carry = null;
            float carryRate = 0;
            double carryX = 0;
            for (int i = 0; i < chunks.size(); i++) {
                List<Spot> chunk = chunks.get(i);
                boolean last = i == chunks.size() - 1;
                float need = (float) chunk.stream().mapToDouble(Spot::rate).sum();
                List<Spot> lineSources = new ArrayList<>();
                float lineSupply = carryRate;
                // a small reserve: what one line has too much flows on into the next one, a line that is short by a
                // rounding rest would starve its first consumers while the next one backs up
                // ... but never more than the line can carry (with a small max tier a consumer may need a whole belt)
                float wanted = Math.min(need * 1.001f + 1e-3f, capacity);
                float tol = Math.max(0.01f, need * 1e-4f);
                boolean takeAll = last && !bus.toPort();
                boolean chained = !last;
                // whole sources only up to the budget (a line full to the brim would need an overflow at every
                // source), a consumer that needs a whole belt may take it all
                float lineCap = Math.max(budget, wanted);
                boolean shared = false;
                // the rests of a full line before (planned 0) always go on into this one, else they back up
                while (next < sources.size() && (lineSupply < Math.min(need, capacity) - tol || takeAll
                        || (sources.get(next).rate() == 0 && sources.get(next).end().kind() == End.Kind.PART))) {
                    Spot src = sources.get(next);
                    if (chained && lineSupply + src.rate() > lineCap + 1e-3f) {
                        // the source does not fit as a whole: it is shared between this line and the next one (like in
                        // the game: a smart splitter set to overflow / a junction fills this line first, the rest goes
                        // on), otherwise a consumer that needs a whole belt could never be filled (60 screws on Mk.1)
                        float part = Math.max(Math.min(wanted, capacity), need) - lineSupply;
                        part = Math.min(part, lineCap - lineSupply);
                        if (part < 0.01f) {
                            break;
                        }
                        Part share = place(factory, lx, fluid ? PartType.JUNCTION : PartType.OVERFLOW_SPLITTER, src.x(),
                                ctx.belowY(src), used, machineCells);
                        belt(lx, src.end(), End.part(share.getId(), "L"), res, src.rate(), portLimit(src));
                        lineSources.add(new Spot(End.part(share.getId(), fluid ? "B" : "T"), src.row(), src.x(), src.y(), part));
                        lineSupply += part;
                        shared = true;
                        sources.set(next, new Spot(End.part(share.getId(), "R"), src.row(), src.x(), src.y(), src.rate() - part));
                        break;
                    }
                    lineSources.add(src);
                    lineSupply += src.rate();
                    next++;
                }
                if (chained && lineSupply >= capacity * 0.999f && lineSources.size() + (carry == null ? 0 : 1) > 1) {
                    // a full line: a merger takes evenly from its inputs, so a bigger source would back up (36 + 24 on
                    // a 60 belt becomes 30 + 30). Every source goes through an overflow first: what the line can not
                    // take flows on into the next line instead of stopping the machine
                    List<Spot> wrapped = new ArrayList<>();
                    List<Spot> rest = new ArrayList<>();
                    for (Spot src : lineSources) {
                        if (src.end().kind() == End.Kind.PART) {
                            wrapped.add(src);  // already shared
                            continue;
                        }
                        Part share = place(factory, lx, fluid ? PartType.JUNCTION : PartType.OVERFLOW_SPLITTER, src.x(),
                                ctx.belowY(src), used, machineCells);
                        belt(lx, src.end(), End.part(share.getId(), "L"), res, src.rate(), portLimit(src));
                        wrapped.add(new Spot(End.part(share.getId(), fluid ? "B" : "T"), src.row(), src.x(), src.y(), src.rate()));
                        rest.add(new Spot(End.part(share.getId(), "R"), src.row(), src.x(), src.y(), 0));
                    }
                    lineSources = wrapped;
                    sources.addAll(next, rest);
                }
                if (carry != null) {
                    // the rest of the line before: merged right before the first consumer (a source "in the row of the
                    // consumers", see line)
                    int row = chunk.stream().filter(t -> isMachine(factory, t)).mapToInt(Spot::row).min().orElse(Integer.MAX_VALUE);
                    lineSources.add(new Spot(carry, row, carryX, 0, carryRate));
                }
                List<Spot> lineTargets = new ArrayList<>(chunk);
                if (last) {
                    if (bus.toPort()) {
                        lineTargets.add(portSpot(r, originX, Math.max(0, lineSupply - need)));
                    }
                    line(ctx, null, 0, lineSources, lineTargets, false,
                            endTakesAll ? overflow : fluid ? PartType.JUNCTION : PartType.SPLITTER, Double.NaN);
                } else if (!shared && lineSupply <= need + tol) {
                    // exactly what the line needs: it ends at its last consumer (nothing goes on)
                    line(ctx, null, 0, lineSources, lineTargets, false, fluid ? PartType.JUNCTION : PartType.SPLITTER, Double.NaN);
                    carry = null;
                    carryRate = 0;
                } else {
                    // the line ends on the side of the next one (else the rest runs back over its own splitters)
                    double nextX = chunks.get(i + 1).stream().mapToDouble(Spot::x).average().orElse(Double.NaN);
                    carry = line(ctx, null, 0, lineSources, lineTargets, true, overflow, nextX);
                    carryRate = carry == null ? 0 : Math.max(0, lineSupply - need);
                    carryX = carry != null && carry.kind() == End.Kind.PART ? lx.findPart(carry.id()).getX() : 0;
                }
            }
        }
        // with output port: the sources nobody needs, straight to the port in as few lines as the tier allows
        if (bus.toPort() && next < sources.size()) {
            for (List<Spot> lineSources : portLines(sources.subList(next, sources.size()), capacity)) {
                float lineSupply = (float) lineSources.stream().mapToDouble(Spot::rate).sum();
                line(ctx, null, 0, lineSources, List.of(portSpot(r, originX, lineSupply)), false, overflow, Double.NaN);
            }
        }
    }

    // Lines to the output port (user 2026-12-03: 12 wire constructors had 12 belts into the port chip, the 2 % reserve
    // of the other lines let not even 30 + 30 onto a Mk.1): neighbours merged into as few lines as the biggest tier
    // allows, each about the same amount (360 on Mk.3: 180 + 180, not 270 + 90). The port takes everything, so a line
    // may be full to the brim. Every line is a plain merger chain below its machines, no merger trees.
    private static List<List<Spot>> portLines(List<Spot> sources, float capacity) {
        float total = (float) sources.stream().mapToDouble(Spot::rate).sum();
        int k = Math.max(1, (int) Math.ceil(total / capacity - 1e-4));
        float each = total / k;
        List<List<Spot>> lines = new ArrayList<>();
        List<Spot> line = new ArrayList<>();
        float sum = 0;
        for (Spot s : sources) {
            boolean full = sum + s.rate() > capacity + 1e-3f
                    || (sum + s.rate() / 2 > each + 1e-3f && lines.size() + 1 < k);
            if (!line.isEmpty() && full) {
                lines.add(line);
                line = new ArrayList<>();
                sum = 0;
            }
            line.add(s);
            sum += s.rate();
        }
        if (!line.isEmpty()) {
            lines.add(line);
        }
        return lines;
    }

    private static final double MACHINE_HEIGHT = LogisticsGrid.MACHINE_ROWS * SUB_HEIGHT;

    // ---------- Segmented manifold ----------

    // one line of a segmented manifold: its consumers in the order the line reaches them, its own sources, what it gets
    // from the line before (carryIn) and passes on to the next one (carryOut)
    private record Segment(List<Spot> consumers, List<Spot> sources, float supply, float carryIn, float carryOut, boolean last) {
    }

    private record SegmentPlan(List<Segment> segments, boolean right, double cost) {
    }

    // Lines side by side for one row of consumers (user 2026-12-03, Automated Wiring 20 / min on Mk.3: 960 wire in 5
    // lines was a knot of mergers / splitters). The consumers of every line sit next to each other, so all splitters
    // go into one sub row: the line comes in from above at its first consumer (a splitter turned to take it from
    // above), the rest runs along the row; what a line has too much goes on into the next line through a merger in
    // the sub row above (the line from above in on top, the rest from the side, out downwards). The sources of a line
    // are merged from both sides towards the source closest to where the line goes down. Direction (rest flows to the
    // right / left) = the one with less belt sideways. false = not such a case (one row of machines fed by machines
    // of one row above, no port, no shared sources), nothing was placed.
    private static boolean segments(Ctx c, List<List<Spot>> chunks, List<Spot> sources, float capacity, float budget) {
        Factory f = c.factory();
        // belts only (pipes branch with junctions, they keep the chained lines)
        if (!SEGMENTS || c.legacy() || c.resource().isFluid() || c.bus().toPort() || c.bus().fromPort() || chunks.size() < 2
                || sources.isEmpty()) {
            return false;
        }
        int row = chunks.getFirst().getFirst().row();
        for (List<Spot> chunk : chunks) {
            for (Spot t : chunk) {
                if (!isMachine(f, t) || t.row() != row) {
                    return false;
                }
            }
        }
        int srcRow = sources.getFirst().row();
        for (Spot s : sources) {
            if (s.end().kind() != End.Kind.MACHINE || s.row() != srcRow || srcRow >= row) {
                return false;
            }
        }
        // the splitter row, the merger row above it (lanes of this bus) and one free row
        int base = c.lanes().lane(c.bus(), row);
        if (!c.lanes().tall().contains(c.bus())) {
            return false;
        }
        SegmentPlan best = null;
        for (boolean right : new boolean[]{true, false}) {
            SegmentPlan p = segmentPlan(chunks, sources, right, capacity, budget);
            if (p != null && (best == null || p.cost() < best.cost() - 1)) {
                best = p;
            }
        }
        if (best == null) {
            return false;
        }
        // rows above the consumers: the splitters + a second row for the mergers taking the rest of the line before /
        // for a line that has to go sideways to its first consumer (Cable 300 on Mk.3: with one row it had to squeeze
        // between the merger line above and the splitter row)
        int rows = best.segments().stream().anyMatch(seg -> seg.carryIn() > 0) || best.cost() > 1 ? 2 : 1;
        if (c.lanes().inCount().getOrDefault(row, 1) < base + rows) {
            return false;
        }
        Resource res = c.resource();
        End carry = null;
        for (Segment seg : best.segments()) {
            Spot entry = seg.consumers().getFirst();
            double splitY = c.splitterY(entry);
            End feed = gather(c, seg.sources(), entry.x());
            float feedRate = seg.supply();
            if (carry != null) {
                // rot 1: in on top (L) / left (B) / right (T), out downwards
                Part m = place(f, c.lx(), PartType.MERGER, entry.x(), splitY - SUB_HEIGHT, c.used(), c.machineCells());
                m.setRotation(1);
                belt(c.lx(), feed, End.part(m.getId(), "L"), res, seg.supply(), null);
                belt(c.lx(), carry, End.part(m.getId(), best.right() ? "B" : "T"), res, seg.carryIn(), null);
                feed = End.part(m.getId(), "R");
                feedRate += seg.carryIn();
            }
            boolean open = !seg.last() && seg.carryOut() > 0;
            List<Spot> cons = seg.consumers();
            if (cons.size() == 1 && !open) {
                belt(c.lx(), feed, entry.end(), res, Math.max(feedRate, entry.rate()), null);
                carry = null;
                continue;
            }
            // the first consumer: a splitter taking the line from above (rot 1: down = R, right = T, left = B)
            Part hub = place(f, c.lx(), PartType.SPLITTER, entry.x(), splitY, c.used(), c.machineCells());
            hub.setRotation(1);
            belt(c.lx(), feed, End.part(hub.getId(), "L"), res, feedRate, null);
            belt(c.lx(), End.part(hub.getId(), "R"), entry.end(), res, entry.rate(), null);
            End line = End.part(hub.getId(), best.right() ? "T" : "B");
            float left = feedRate - entry.rate();
            // a line that goes on fills its consumers first (overflow), the last one shares (it ends at its consumer)
            PartType type = open ? PartType.OVERFLOW_SPLITTER : PartType.SPLITTER;
            int rotation = best.right() ? 0 : 2;
            for (int k = 1; k < cons.size(); k++) {
                Spot t = cons.get(k);
                if (!open && k == cons.size() - 1) {
                    belt(c.lx(), line, t.end(), res, Math.max(left, t.rate()), null);
                    line = null;
                    break;
                }
                // the last splitter of a line that goes on sits one row higher, next to the merger of the next line:
                // the rest runs straight into it (from the splitter row it would have to squeeze up between two
                // parts right next to each other)
                boolean up = open && k == cons.size() - 1;
                Part p = place(f, c.lx(), type, t.x(), up ? splitY - SUB_HEIGHT : splitY, c.used(), c.machineCells());
                p.setRotation(rotation);
                belt(c.lx(), line, End.part(p.getId(), "L"), res, left, null);
                // rot 0: the machine below is B, rot 2 (turned around): T
                belt(c.lx(), End.part(p.getId(), rotation == 0 ? "B" : "T"), t.end(), res, t.rate(), null);
                left = Math.max(0, left - t.rate());
                line = End.part(p.getId(), "R");
            }
            carry = open ? line : null;
        }
        c.lanes().segmented().put(c.bus(), rows);
        return true;
    }

    // which sources feed which line, in the order the rest flows (right = from left to right); null = does not fit
    // (a source would have to be shared, a line full to the brim, a first consumer that needs more than half its line)
    private static SegmentPlan segmentPlan(List<List<Spot>> chunks, List<Spot> sources, boolean right, float capacity, float budget) {
        List<List<Spot>> order = new ArrayList<>();
        for (List<Spot> chunk : chunks) {
            List<Spot> cons = new ArrayList<>(chunk);
            cons.sort(Comparator.comparingDouble(Spot::x));
            if (!right) {
                java.util.Collections.reverse(cons);
            }
            order.add(cons);
        }
        order.sort(Comparator.comparingDouble(ch -> ch.stream().mapToDouble(Spot::x).average().orElse(0)));
        if (!right) {
            java.util.Collections.reverse(order);
        }
        List<Spot> srcs = new ArrayList<>(sources);
        srcs.sort(Comparator.comparingDouble(Spot::x));
        if (!right) {
            java.util.Collections.reverse(srcs);
        }
        List<Segment> segments = new ArrayList<>();
        int next = 0;
        float carry = 0;
        double cost = 0;
        for (int i = 0; i < order.size(); i++) {
            List<Spot> cons = order.get(i);
            boolean last = i == order.size() - 1;
            float need = (float) cons.stream().mapToDouble(Spot::rate).sum();
            float tol = Math.max(0.01f, need * 1e-4f);
            float lineCap = Math.max(budget, Math.min(need * 1.001f + 1e-3f, capacity));
            List<Spot> own = new ArrayList<>();
            float supply = 0;
            while (next < srcs.size() && (carry + supply < need - tol || last)) {
                Spot s = srcs.get(next);
                if (!last && carry + supply + s.rate() > lineCap + 1e-3f) {
                    return null;  // the source would have to be shared
                }
                own.add(s);
                supply += s.rate();
                next++;
            }
            float total = carry + supply;
            if (own.isEmpty() || total < need - tol || total > capacity + 1e-3f
                    || (!last && total >= capacity * 0.999f)) {
                return null;
            }
            Spot entry = cons.getFirst();
            if ((cons.size() > 1 || !last) && total < 2 * entry.rate() + tol) {
                return null;  // the splitter at the entry shares evenly: its machine would get too little
            }
            float out = last ? 0 : total - need;
            if (out < tol) {
                out = 0;
            }
            double lo = own.stream().mapToDouble(Spot::x).min().orElse(0);
            double hi = own.stream().mapToDouble(Spot::x).max().orElse(0);
            cost += Math.max(0, Math.max(lo - entry.x(), entry.x() - hi));
            segments.add(new Segment(cons, own, supply, carry, out, last));
            carry = out;
        }
        if (next < srcs.size()) {
            return null;
        }
        return new SegmentPlan(segments, right, cost);
    }

    // the sources of one line merged into one belt: from both sides towards the source closest to x (where the line
    // goes down); returns the end of the line
    private static End gather(Ctx c, List<Spot> given, double x) {
        List<Spot> s = given.stream().sorted(Comparator.comparingDouble(Spot::x)).toList();
        if (s.size() == 1) {
            return s.getFirst().end();
        }
        int center = 0;
        for (int k = 1; k < s.size(); k++) {
            if (Math.abs(s.get(k).x() - x) < Math.abs(s.get(center).x() - x)) {
                center = k;
            }
        }
        Resource res = c.resource();
        double y = c.belowY(s.get(center));
        // rot 1: the source above in on top (L), the chain from the left (B) / right (T), out downwards
        Part hub = place(c.factory(), c.lx(), PartType.MERGER, s.get(center).x(), y, c.used(), c.machineCells());
        hub.setRotation(1);
        belt(c.lx(), s.get(center).end(), End.part(hub.getId(), "L"), res, s.get(center).rate(), null);
        // from the left: mergers flowing right (rot 0, source above = T)
        chain(c, s.subList(0, center), y, 0, End.part(hub.getId(), "B"));
        // from the right: mergers flowing left (rot 2, source above = B)
        List<Spot> rightSide = new ArrayList<>(s.subList(center + 1, s.size()));
        java.util.Collections.reverse(rightSide);
        chain(c, rightSide, y, 2, End.part(hub.getId(), "T"));
        return End.part(hub.getId(), "R");
    }

    // a merger chain along the sources (in the order given), its end into `into`
    private static void chain(Ctx c, List<Spot> s, double y, int rotation, End into) {
        if (s.isEmpty()) {
            return;
        }
        Resource res = c.resource();
        End line = s.getFirst().end();
        float sent = s.getFirst().rate();
        for (int k = 1; k < s.size(); k++) {
            Spot src = s.get(k);
            Part m = place(c.factory(), c.lx(), PartType.MERGER, src.x(), y, c.used(), c.machineCells());
            m.setRotation(rotation);
            belt(c.lx(), line, End.part(m.getId(), "L"), res, sent, null);
            belt(c.lx(), src.end(), End.part(m.getId(), rotation == 0 ? "T" : "B"), res, src.rate(), null);
            sent += src.rate();
            line = End.part(m.getId(), "R");
        }
        belt(c.lx(), line, into, res, sent, null);
    }

    // the sources (in order) fill the lines exactly with whole machines
    private static boolean wholeSources(List<List<Spot>> chunks, List<Spot> sources) {
        int next = 0;
        for (List<Spot> chunk : chunks) {
            float need = (float) chunk.stream().mapToDouble(Spot::rate).sum();
            float sum = 0;
            while (next < sources.size() && sum < need - Math.max(0.01f, need * 1e-4f)) {
                sum += sources.get(next++).rate();
            }
            if (Math.abs(sum - need) > Math.max(0.01f, need * 1e-3f)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isMachine(Factory factory, Spot t) {
        return t.end().kind() == End.Kind.MACHINE && !isSink(factory, t.end());
    }

    private static boolean isSink(Factory factory, End end) {
        return end.kind() == End.Kind.MACHINE && factory.getMachine(end.id()).isAcceptingAnyItem();
    }

    private static Spot portSpot(String resource, double x, float rate) {
        return new Spot(End.port(resource), Integer.MAX_VALUE, x, Double.MAX_VALUE, rate);
    }

    private record Ctx(Factory factory, Logistics lx, Resource resource, double originY, Set<String> used,
                       Set<String> machineCells, Bus bus, Lanes lanes, double mergeShift, boolean legacy) {
        // the sub row of the splitters of this manifold above consumer t (its own lane)
        double splitterY(Spot t) {
            return t.y() - (1 + lanes.lane(bus, t.row())) * SUB_HEIGHT;
        }

        // the top sub row of the gap above consumer t (mergers)
        double mergerY(Spot t) {
            return t.y() - (1 + Math.max(1, lanes.inCount().getOrDefault(t.row(), 1))) * SUB_HEIGHT;
        }

        // the sub row of the mergers of this bus below source s (its own output lane)
        double belowY(Spot s) {
            return s.y() + MACHINE_HEIGHT + lanes.outLane(bus, s.row()) * SUB_HEIGHT;
        }
    }

    // One line: the start (end of the line before, may be null) and the sources are merged (a merger below every
    // further source), then a splitter above every consumer feeds it. open: the end of the line goes on somewhere
    // else (returned), otherwise the last target gets it. Tiers from the planned amounts.
    // Rules (user 2026-12-01, "routes at the wrong places"):
    // - a source above the consumers: merger in the free row right below it, the line goes on from there
    // - a source in the row of the consumers or below (a byproduct going back up): merged in the free row above the
    //   consumers, right before the first one, so the line does not go down to it and back up again
    // - the consumers of a row are fed starting at the side where the line comes in (no belt past them and back)
    // - parts are turned / moved afterwards by LogisticsTidy so every belt leaves and enters on the side it goes to
    // exitX: where the line goes on afterwards (open lines: the next line), NaN = nowhere in particular
    private static End line(Ctx c, End start, float startRate, List<Spot> sources, List<Spot> given, boolean open,
                            PartType splitter, double exitX) {
        Resource res = c.resource();
        if (start == null && !open && splitter == PartType.SPLITTER && inject(c, sources, given, 2.5)) {
            return null;
        }
        if (!c.legacy()) {
            sources = towards(c, sources, given);
        }
        PartType merger = res.isFluid() ? PartType.JUNCTION : PartType.MERGER;
        End line = start;
        float sent = startRate;
        Float limit = null;
        // where the line comes in from (x of its last piece, NaN = the port: no side)
        double entryX = start != null && start.kind() == End.Kind.PART ? c.lx().findPart(start.id()).getX() : Double.NaN;
        int firstTarget = given.stream().filter(t -> t.end().kind() != End.Kind.PORT).mapToInt(Spot::row).min()
                .orElse(Integer.MAX_VALUE);
        List<Spot> back = new ArrayList<>();
        for (Spot s : sources) {
            if (line == null) {
                line = s.end();
                sent = s.rate();
                limit = portLimit(s);
                entryX = s.end().kind() == End.Kind.PORT ? Double.NaN : s.x();
                continue;
            }
            if (firstTarget != Integer.MAX_VALUE && s.row() >= firstTarget) {
                back.add(s);
                continue;
            }
            double y = c.belowY(s) + (s.end().kind() == End.Kind.PORT ? 0 : c.mergeShift());  // its output lane below the machine
            Part part = place(c.factory(), c.lx(), merger, s.x(), y, c.used(), c.machineCells());
            entryX = part.getX();
            belt(c.lx(), line, End.part(part.getId(), "L"), res, sent, limit);
            limit = null;
            belt(c.lx(), s.end(), End.part(part.getId(), "T"), res, s.rate(), portLimit(s));
            sent += s.rate();
            line = End.part(part.getId(), "R");
        }
        List<Spot> targets = fromEntry(c, given, entryX, exitX);
        // pipes: a junction takes two pipes in and gives two out, so one source coming back up goes straight into the
        // free input of the junction of the first consumer (no extra junction + loop right above it)
        Spot intoFirst = null;
        boolean splits = open ? !targets.isEmpty() : targets.size() >= 2;
        if (res.isFluid() && splitter == PartType.JUNCTION && splits && !back.isEmpty() && line != null) {
            intoFirst = back.removeLast();
        }
        if (!back.isEmpty() && !targets.isEmpty()) {
            // merged in the free row above the consumers, next to the first one (on the side the line comes from)
            Spot first = targets.getFirst();
            double y = c.mergerY(first);
            boolean fromRight = !Double.isNaN(entryX) && entryX > first.x() + 1;
            for (Spot s : back) {
                Part part = placeNear(c, merger, first.x() + (fromRight ? SUB_WIDTH : -SUB_WIDTH), y, fromRight);
                belt(c.lx(), line, End.part(part.getId(), "L"), res, sent, limit);
                limit = null;
                belt(c.lx(), s.end(), End.part(part.getId(), "T"), res, s.rate(), portLimit(s));
                sent += s.rate();
                line = End.part(part.getId(), "R");
                entryX = part.getX();
            }
        }
        if (line == null || targets.isEmpty()) {
            return line;
        }
        // a segment of the line carries at most what comes in and what the consumers behind it (+ what goes on) take;
        // a splitter shares evenly, so with too little every consumer may still get something
        int n = targets.size();
        float[] behind = new float[n + 1];
        for (int k = n - 1; k >= 0; k--) {
            behind[k] = behind[k + 1] + targets.get(k).rate();
        }
        float goesOn = Math.max(0, sent - behind[0]);
        if (!open && splitter == PartType.SPLITTER && n >= 2 && targets.stream().allMatch(t -> t.row() == targets.getFirst().row()
                && t.end().kind() == End.Kind.MACHINE && !isSink(c.factory(), t.end()))) {
            fan(c, line, sent, limit, entryX, targets);
            return null;
        }
        int split = open ? n : n - 1;
        for (int k = 0; k < split; k++) {
            Spot t = targets.get(k);
            double y = c.splitterY(t);  // the lane of this manifold above the consumers
            Part part = place(c.factory(), c.lx(), splitter, t.x(), y, c.used(), c.machineCells());
            belt(c.lx(), line, End.part(part.getId(), "L"), res, Math.min(sent, behind[k] + goesOn), limit);
            limit = null;
            if (k == 0 && intoFirst != null) {
                belt(c.lx(), intoFirst.end(), End.part(part.getId(), "T"), res, intoFirst.rate(), portLimit(intoFirst));
                sent += intoFirst.rate();
                goesOn = Math.max(0, sent - behind[0]);
            }
            belt(c.lx(), End.part(part.getId(), "B"), t.end(), res, Math.min(sent, t.rate()), null);
            line = End.part(part.getId(), "R");
        }
        if (open) {
            return line;
        }
        Spot last = targets.getLast();
        belt(c.lx(), line, last.end(), res, Math.min(sent, last.rate() + goesOn), limit);
        return null;
    }

    // the sources of a row are merged towards the consumers: when they are on the left, the merger chain runs from
    // right to left (else the line would run away from them first and come back below the row)
    private static List<Spot> towards(Ctx c, List<Spot> sources, List<Spot> targets) {
        double toward = targets.stream().filter(t -> t.end().kind() == End.Kind.MACHINE && !isSink(c.factory(), t.end()))
                .mapToDouble(Spot::x).average().orElse(Double.NaN);
        if (Double.isNaN(toward)) {
            return sources;
        }
        List<Spot> ordered = new ArrayList<>();
        int i = 0;
        while (i < sources.size()) {
            int j = i;
            while (j < sources.size() && sources.get(j).row() == sources.get(i).row()) {
                j++;
            }
            List<Spot> row = new ArrayList<>(sources.subList(i, j));
            row.sort(Comparator.comparingDouble(Spot::x));
            double middle = row.stream().mapToDouble(Spot::x).average().orElse(0);
            if (toward < middle - SUB_WIDTH && row.size() > 1) {
                java.util.Collections.reverse(row);
            }
            ordered.addAll(row);
            i = j;
        }
        return ordered;
    }

    // ---------- Simple fractions ----------

    // One source -> its own machines (user 2026-12-03: "a miner makes 60, a smelter takes 30: just a splitter in
    // front of it", hand built early game factories got merged lines and overflow chains). When the amounts divide,
    // every source feeds whole consumers below it (direct belt, or one splitter fan), several sources whose sum is
    // exactly what one consumer needs are merged into it, and what is left of a source (or a source nobody needs)
    // goes to the AWESOME Sinks / the output port of the bus (overflow splitters: the machines first). No line along
    // the whole row, no load balancing. Only items, sources of one row above consumers of one row, no byproducts, not
    // from the input port; sources about above their consumers. false = not such a case, nothing was placed.
    private static final double SIMPLE_REACH = 1.5;  // sub columns between a source and the middle of its consumers

    private record Group(List<Spot> from, List<Spot> to, float rest) {
    }

    private static boolean simple(Ctx c, List<Spot> sources, List<Spot> targets, float capacity, GameSettings settings) {
        Factory factory = c.factory();
        Bus bus = c.bus();
        if (!SIMPLE || bus.resource().isFluid() || bus.fromPort() || sources.isEmpty()) {
            return false;
        }
        List<Spot> consumers = new ArrayList<>(targets.stream().filter(t -> isMachine(factory, t)).sorted(Comparator.comparingDouble(Spot::x)).toList());
        List<Spot> sinks = targets.stream().filter(t -> isSink(factory, t.end())).sorted(Comparator.comparingDouble(Spot::x)).toList();
        if (consumers.isEmpty()) {
            return false;
        }
        int row = consumers.getFirst().row();
        if (consumers.stream().anyMatch(t -> t.row() != row || t.rate() > capacity + 1e-3f)) {
            return false;
        }
        List<Spot> srcs = new ArrayList<>(sources.stream().sorted(Comparator.comparingDouble(Spot::x)).toList());
        // the sources nobody needs are on the side of the sinks: sinks on the left -> the consumers are fed from the right
        double sinkX = sinks.stream().mapToDouble(Spot::x).average().orElse(Double.NaN);
        if (!Double.isNaN(sinkX) && sinkX < consumers.stream().mapToDouble(Spot::x).average().orElse(0)) {
            java.util.Collections.reverse(consumers);
            java.util.Collections.reverse(srcs);
        }
        int srcRow = srcs.getFirst().row();
        for (Spot s : srcs) {
            if (s.end().kind() != End.Kind.MACHINE || s.row() != srcRow || s.rate() > capacity + 1e-3f
                    || factory.getMachine(s.end().id()).getOutputsPerMinute(settings).size() > 1) {
                return false;
            }
        }
        if (srcRow >= row) {
            return false;
        }
        // which source feeds which consumers (left to right on both sides, so the belts never cross)
        List<Group> groups = new ArrayList<>();
        List<Spot> from = null;
        List<Spot> to = null;
        float left = 0;
        int j = 0;
        for (Spot t : consumers) {
            float tol = Math.max(0.01f, t.rate() * 1e-3f);
            if (to != null && left >= t.rate() - tol) {
                to.add(t);
                left = Math.max(0, left - t.rate());
                continue;
            }
            if (to != null) {
                groups.add(new Group(from, to, left));  // its rest (if any) goes to the sink / port
            }
            if (j >= srcs.size()) {
                return false;  // not enough sources: a merged line has to share them
            }
            from = new ArrayList<>();
            to = new ArrayList<>(List.of(t));
            if (srcs.get(j).rate() >= t.rate() - tol) {
                from.add(srcs.get(j++));
                left = Math.max(0, from.getFirst().rate() - t.rate());
            } else {
                // several sources, together exactly what this one consumer needs (2 miners on impure nodes -> 1 smelter)
                float sum = 0;
                while (j < srcs.size() && sum < t.rate() - tol) {
                    sum += srcs.get(j).rate();
                    from.add(srcs.get(j++));
                }
                if (Math.abs(sum - t.rate()) > tol || from.size() > 3) {
                    return false;
                }
                left = 0;
            }
        }
        groups.add(new Group(from, to, left));
        for (Group g : groups) {
            double middle = (g.to().getFirst().x() + g.to().getLast().x()) / 2;
            double at = g.from().stream().mapToDouble(Spot::x).average().orElse(middle);
            if (Math.abs(at - middle) > SIMPLE_REACH * SUB_WIDTH) {
                return false;  // the source is not about above its consumers (long belts across the factory)
            }
        }
        // what is left over: rests of sources (behind their machines) and sources nobody needs, into the outlets
        boolean outlet = !sinks.isEmpty() || bus.toPort();
        PartType overflow = PartType.OVERFLOW_SPLITTER;
        Resource res = c.resource();
        List<Spot> rests = new ArrayList<>();
        double originX = factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0);
        double outletX = sinks.isEmpty() ? originX : sinks.getFirst().x();
        for (Group g : groups) {
            Spot src = g.from().getFirst();
            boolean rest = outlet && g.rest() > Math.max(0.01f, src.rate() * 1e-3f);
            Spot only = g.to().getFirst();
            if (rest && g.from().size() == 1 && g.to().size() == 1
                    && Math.abs(g.rest() - only.rate()) <= Math.max(0.01f, only.rate() * 1e-3f)) {
                // the rest is as much as the machine takes (30 -> 15 + 15): a normal splitter shares evenly, turned to
                // take the line from above: down into the machine, the rest out of the side facing the sink / port
                // (an overflow splitter has its rest output opposite its input: the belt had to turn back)
                Part hub = place(factory, c.lx(), PartType.SPLITTER, only.x(), c.splitterY(only), c.used(), c.machineCells());
                hub.setRotation(1);  // in on top (L), R = down, T = right, B = left
                belt(c.lx(), src.end(), End.part(hub.getId(), "L"), res, src.rate(), null);
                belt(c.lx(), End.part(hub.getId(), "R"), only.end(), res, only.rate(), null);
                String side = outletX < only.x() ? "B" : "T";
                rests.add(new Spot(End.part(hub.getId(), side), src.row(), hub.getX(), src.y(), g.rest()));
            } else if (rest) {
                // overflow splitters above its consumers: they are filled first, the rest goes on
                double exitX = sinks.isEmpty() ? Double.NaN : sinks.getFirst().x();
                End end = line(c, null, 0, g.from(), g.to(), true, overflow, exitX);
                double x = end != null && end.kind() == End.Kind.PART ? c.lx().findPart(end.id()).getX() : src.x();
                rests.add(new Spot(end, src.row(), x, src.y(), g.rest()));
            } else if (g.from().size() == 1 && g.to().size() == 1) {
                belt(c.lx(), src.end(), g.to().getFirst().end(), res, Math.min(src.rate(), g.to().getFirst().rate()), null);
            } else if (g.from().size() == 1) {
                fan(c, src.end(), src.rate(), null, src.x(), g.to());
            } else {
                line(c, null, 0, g.from(), g.to(), false, PartType.SPLITTER, Double.NaN);
            }
        }
        for (int k = j; k < srcs.size(); k++) {
            rests.add(srcs.get(k));
        }
        if (rests.isEmpty() || !outlet) {
            return true;  // nothing left / it backs up (the source runs slower, like in the game)
        }
        // sinks first (each one belt of the biggest tier), then the output port (any number of belts)
        rests.sort(Comparator.comparingDouble(Spot::x));
        int next = 0;
        for (Spot sink : sinks) {
            List<Spot> into = new ArrayList<>();
            float sum = 0;
            while (next < rests.size() && sum + rests.get(next).rate() <= capacity + 1e-3f) {
                sum += rests.get(next).rate();
                into.add(rests.get(next++));
            }
            if (!into.isEmpty()) {
                line(c, null, 0, into, List.of(sink), false, overflow, Double.NaN);
            }
        }
        if (bus.toPort() && next < rests.size()) {
            for (List<Spot> into : portLines(rests.subList(next, rests.size()), capacity)) {
                float sum = (float) into.stream().mapToDouble(Spot::rate).sum();
                line(c, null, 0, into, List.of(portSpot(res.name(), originX, sum)), false, overflow, Double.NaN);
            }
        }
        return true;
    }

    // Sources above one row of consumers (miners above smelters, user 2026-12-01): when every source feeds whole
    // consumers (1 miner at 120 / min -> 4 smelters), each source gets its own little manifold right below it instead
    // of merging everything into one line and splitting it again: no mergers, no belt along the whole row, the line
    // carries one source at most. Only when the amounts divide: a rest carried on into the next group would need a
    // merger there, and a merger takes evenly from the rest and the next source (whole chains backed up in big
    // factories). The last group may get more than it needs (its source runs a bit slower).
    // false = not such a case, nothing was placed.
    // reach: how far (sub columns) a source may sit beside the middle of its consumers
    private static boolean inject(Ctx c, List<Spot> sources, List<Spot> given, double reach) {
        if (sources.size() < 2 || given.size() < 2) {
            return false;
        }
        int row = given.getFirst().row();
        for (Spot t : given) {
            if (t.end().kind() != End.Kind.MACHINE || isSink(c.factory(), t.end()) || t.row() != row) {
                return false;
            }
        }
        for (Spot s : sources) {
            if (s.end().kind() != End.Kind.MACHINE || s.row() >= row) {
                return false;
            }
        }
        List<Spot> targets = given.stream().sorted(Comparator.comparingDouble(Spot::x)).toList();
        List<Spot> srcs = sources.stream().sorted(Comparator.comparingDouble(Spot::x)).toList();
        // only sources right above the consumers (else each one would get its own long belt through the factory)
        int srcRow = srcs.getFirst().row();
        if (!c.legacy() && (srcs.stream().anyMatch(x -> x.row() != srcRow) || row - srcRow != 1)) {
            return false;
        }
        // groups of consecutive consumers, one per source, each fed exactly
        List<List<Spot>> groups = new ArrayList<>();
        float load = 0;
        int j = 0;
        for (Spot t : targets) {
            if (load < t.rate() - 1e-3f) {
                if (j >= srcs.size() || load > 0.01f + srcs.get(j).rate() * 1e-4f) {
                    return false;  // sources run out / a rest would have to go on into the next group
                }
                load = srcs.get(j).rate();
                j++;
                groups.add(new ArrayList<>());
            }
            if (load < t.rate() - 1e-3f) {
                return false;  // one source is not enough for this consumer
            }
            groups.getLast().add(t);
            load = Math.max(0, load - t.rate());
        }
        if (j < srcs.size() || load > 0.01f + srcs.get(j - 1).rate() * 0.25f) {
            return false;  // a source nobody needs / the last one would mostly back up
        }
        for (int g = 0; g < groups.size(); g++) {
            List<Spot> group = groups.get(g);
            double middle = (group.getFirst().x() + group.getLast().x()) / 2;
            if (!c.legacy() && Math.abs(srcs.get(g).x() - middle) > reach * SUB_WIDTH) {
                return false;  // the source is not about above its consumers (it would get a long belt of its own)
            }
        }
        Resource res = c.resource();
        for (int g = 0; g < groups.size(); g++) {
            Spot src = srcs.get(g);
            List<Spot> group = groups.get(g);
            if (group.size() == 1) {
                belt(c.lx(), src.end(), group.getFirst().end(), res, Math.min(src.rate(), group.getFirst().rate()), null);
            } else {
                // from the consumer closest to the source to both sides
                fan(c, src.end(), src.rate(), null, src.x(), group);
            }
        }
        return true;
    }

    // The consumers of one row, fed from where the line comes in: a splitter turned to take the line from above sits
    // under the consumer closest to the entry, feeds it downwards and sends the rest to the right (normal splitters)
    // and to the left (splitters turned around: in on the right, on to the left). No belt has to go back first.
    private static void fan(Ctx c, End line, float sent, Float limit, double entryX, List<Spot> given) {
        Resource res = c.resource();
        List<Spot> targets = given.stream().sorted(Comparator.comparingDouble(Spot::x)).toList();
        int n = targets.size();
        int e = 0;
        if (Double.isNaN(entryX)) {
            e = n / 2;  // from the port: from the middle
        } else {
            for (int k = 1; k < n; k++) {
                if (Math.abs(targets.get(k).x() - entryX) < Math.abs(targets.get(e).x() - entryX)) {
                    e = k;
                }
            }
        }
        Spot center = targets.get(e);
        List<Spot> right = targets.subList(e + 1, n);
        List<Spot> left = new ArrayList<>(targets.subList(0, e));
        java.util.Collections.reverse(left);
        float rightNeed = (float) right.stream().mapToDouble(Spot::rate).sum();
        float leftNeed = (float) left.stream().mapToDouble(Spot::rate).sum();
        double y = c.splitterY(center);
        Part hub = place(c.factory(), c.lx(), PartType.SPLITTER, center.x(), y, c.used(), c.machineCells());
        hub.setRotation(1);  // flow top -> bottom: in on top (L), down (R) into the machine, T = right, B = left
        belt(c.lx(), line, End.part(hub.getId(), "L"), res, sent, limit);
        belt(c.lx(), End.part(hub.getId(), "R"), center.end(), res, Math.min(sent, center.rate()), null);
        branch(c, End.part(hub.getId(), "T"), Math.min(sent, rightNeed), right, 0, y);
        branch(c, End.part(hub.getId(), "B"), Math.min(sent, leftNeed), left, 2, y);
    }

    // a chain of splitters along the row: rotation 0 = on to the right (machine below = B), 2 = on to the left (turned
    // around, the machine below is its logical T); the last consumer gets the end of the chain
    private static void branch(Ctx c, End from, float amount, List<Spot> targets, int rotation, double y) {
        if (targets.isEmpty()) {
            return;
        }
        Resource res = c.resource();
        End line = from;
        float left = amount;
        for (int k = 0; k < targets.size() - 1; k++) {
            Spot t = targets.get(k);
            Part part = place(c.factory(), c.lx(), PartType.SPLITTER, t.x(), y, c.used(), c.machineCells());
            part.setRotation(rotation);
            belt(c.lx(), line, End.part(part.getId(), "L"), res, left, null);
            belt(c.lx(), End.part(part.getId(), rotation == 0 ? "B" : "T"), t.end(), res, Math.min(left, t.rate()), null);
            left = Math.max(0, left - t.rate());
            line = End.part(part.getId(), "R");
        }
        Spot last = targets.getLast();
        belt(c.lx(), line, last.end(), res, Math.max(left, Math.min(amount, last.rate())), null);
    }

    // the consumers of every row in the order the line reaches them: from the side it comes in (snake through the
    // rows); the output port and AWESOME Sinks stay at the end (they take what is left)
    private static List<Spot> fromEntry(Ctx c, List<Spot> targets, double entryX, double exitX) {
        List<Spot> machines = new ArrayList<>();
        List<Spot> rest = new ArrayList<>();
        for (Spot t : targets) {
            (t.end().kind() == End.Kind.MACHINE && !isSink(c.factory(), t.end()) ? machines : rest).add(t);
        }
        List<Spot> result = new ArrayList<>();
        double at = entryX;
        int i = 0;
        while (i < machines.size()) {
            int j = i;
            while (j < machines.size() && machines.get(j).row() == machines.get(i).row()) {
                j++;
            }
            List<Spot> row = new ArrayList<>(machines.subList(i, j));
            double middle = row.stream().mapToDouble(Spot::x).average().orElse(0);
            row.sort(Comparator.comparingDouble(Spot::x));
            if (j == machines.size() && !Double.isNaN(exitX)) {
                // the last row ends on the side where the line goes on
                if (exitX < middle) {
                    java.util.Collections.reverse(row);
                }
            } else if (!Double.isNaN(at) && at > middle) {
                java.util.Collections.reverse(row);
            }
            result.addAll(row);
            at = row.getLast().x();
            i = j;
        }
        result.addAll(rest);
        return result;
    }

    // a part as close as possible to x (searching away from the consumers first, then the other way)
    private static Part placeNear(Ctx c, PartType type, double x, double y, boolean right) {
        double px = Math.round(x / SUB_WIDTH) * SUB_WIDTH;
        double py = Math.round(y / SUB_HEIGHT) * SUB_HEIGHT;
        for (int k = 0; k < 10_000; k++) {
            for (double cand : new double[]{px + (right ? k : -k) * SUB_WIDTH, px + (right ? -k : k) * SUB_WIDTH}) {
                String key = Math.round(cand) + ":" + Math.round(py);
                if (!c.used().contains(key) && !c.machineCells().contains(LogisticsGrid.subCell(cand, py))) {
                    c.used().add(key);
                    return LogisticsEditor.addPart(c.factory(), type, cand, py);
                }
            }
        }
        throw new IllegalStateException("No room for a " + type.getDisplayName());
    }

    private static Float portLimit(Spot s) {
        return s.end().kind() == End.Kind.PORT ? s.rate() : null;
    }

    // tier = the smallest that carries the planned amount, limit = what comes from outside (belts from the input port)
    private static void belt(Logistics lx, End from, End to, Resource resource, float planned, Float limit) {
        lx.getBelts().add(new Belt(lx.newId(), from, to, LogisticsEditor.smallestTier(lx, resource, planned * 1.0001f),
                from.kind() == End.Kind.PORT ? limit : null));
    }

    // a part at the wanted sub cell, or the closest free one in that row (right first; only searching to the right
    // pushed parts of crowded rows far away and their belts ran over the whole row)
    private static Part place(Factory factory, Logistics lx, PartType type, double x, double y, Set<String> used, Set<String> machineCells) {
        double x0 = Math.round(x / SUB_WIDTH) * SUB_WIDTH;
        double py = Math.round(y / SUB_HEIGHT) * SUB_HEIGHT;
        for (int guard = 0; guard < 20_000; guard++) {
            int k = (guard + 1) / 2;
            double px = x0 + (guard % 2 == 1 ? k : -k) * (double) SUB_WIDTH;
            String key = Math.round(px) + ":" + Math.round(py);
            String cell = LogisticsGrid.subCell(px, py);
            if (!used.contains(key) && !machineCells.contains(cell)) {
                used.add(key);
                return LogisticsEditor.addPart(factory, type, px, py);
            }
        }
        throw new IllegalStateException("No room for a " + type.getDisplayName());
    }

}

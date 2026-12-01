package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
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
import java.util.TreeMap;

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

    private LogisticsBuilder() {
    }

    // fromSimple: what a machine has left over (not connected) goes to the output port, otherwise it would stop
    public static void toLogistics(Factory factory, GameSettings settings, boolean leftoversToPort) {
        List<Connection> connections = List.copyOf(factory.getConnections());
        Logistics lx = new Logistics();
        factory.setLogistics(lx);
        if (factory.getMachines().isEmpty()) {
            return;
        }
        Map<FactoryMachine, Integer> rowOf = layout(factory);
        List<Bus> buses = buses(factory, connections, settings, leftoversToPort);
        Set<String> used = new HashSet<>();
        Set<String> machineCells = machineCells(factory);
        Map<Integer, List<Bus>> sinkSlot = sinkSlots(factory, buses);
        for (Bus bus : buses) {
            build(factory, lx, bus, rowOf, used, machineCells, sinkSlot, connections, settings);
        }
    }

    // back to the simple mode: the derived connections stay, the free rows between the machines go away
    public static void toSimple(Factory factory) {
        factory.setLogistics(null);
        compactRows(factory);
    }

    // rebuild the belts of a factory in the logistics mode (e.g. after more machines were added)
    public static void rebuild(Factory factory, GameSettings settings) {
        // the machines stay where they are (simple + logistics again would add a free row on top every time)
        double x = factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0);
        double y = factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(0);
        toSimple(factory);
        toLogistics(factory, settings, false);
        double dx = x - factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0);
        double dy = y - factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(0);
        if (dx != 0 || dy != 0) {
            factory.getMachines().forEach(m -> m.setPosition(m.getX() + dx, m.getY() + dy));
            factory.getLogistics().getParts().forEach(p -> {
                p.setX(p.getX() + dx);
                p.setY(p.getY() + dy);
            });
        }
    }

    // ---------- Layout ----------

    // machine rows: free row, machines, free row, machines, ..., free row; returns the machine row of every group
    private static Map<FactoryMachine, Integer> layout(Factory factory) {
        double originX = factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0);
        double originY = factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(0);
        TreeMap<Long, List<FactoryMachine>> rows = new TreeMap<>();
        for (FactoryMachine m : factory.getMachines()) {
            rows.computeIfAbsent(Math.round(m.getY()), k -> new ArrayList<>()).add(m);
        }
        Map<FactoryMachine, Integer> rowOf = new HashMap<>();
        int row = 0;
        for (List<FactoryMachine> line : rows.values()) {
            line.sort(Comparator.comparingDouble(FactoryMachine::getX));
            double x = originX;
            for (FactoryMachine m : line) {
                // free sub rows on top, then the machines; groups packed side by side on the sub grid
                m.setPosition(x, originY + row * LogisticsGrid.ROW_PITCH + LogisticsGrid.FREE_ROWS * SUB_HEIGHT);
                x += LogisticsGrid.width(m);
                rowOf.put(m, row);
            }
            row++;
        }
        return rowOf;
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
    private static Map<Integer, List<Bus>> sinkSlots(Factory factory, List<Bus> buses) {
        Map<Integer, List<Bus>> slots = new HashMap<>();
        for (FactoryMachine m : factory.getMachines()) {
            if (!m.isAcceptingAnyItem()) {
                continue;
            }
            List<Bus> items = buses.stream().filter(b -> b.targets().contains(m)).toList();
            if (items.size() > m.getQuantity()) {
                m.setQuantity(items.size());
            }
            slots.put(m.getId(), items);
        }
        return slots;
    }

    // ---------- Manifold ----------

    // a connector of one machine with its place: row of the group, column on the canvas, what it sends / takes per minute
    private record Spot(End end, int row, double x, float rate) {
    }

    private static void build(Factory factory, Logistics lx, Bus bus, Map<FactoryMachine, Integer> rowOf, Set<String> used,
                              Set<String> machineCells, Map<Integer, List<Bus>> sinkSlot, List<Connection> connections,
                              GameSettings settings) {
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
                sources.add(new Spot(End.machine(m.getId(), i, r), rowOf.get(m), LogisticsGrid.columnX(m.getX(), col), rate));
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
                targets.add(new Spot(End.machine(m.getId(), i, handle), rowOf.get(m), LogisticsGrid.columnX(m.getX(), col), need));
            }
        }
        Comparator<Spot> order = Comparator.comparingInt(Spot::row).thenComparingDouble(Spot::x);
        sources.sort(order);
        // the AWESOME Sink takes everything that comes: at the end of the line (like the output port)
        targets.sort(Comparator.comparing((Spot t) -> isSink(factory, t.end())).thenComparing(order));
        // from outside: what the machines of the bus got from the input port so far
        Set<Integer> targetIds = new HashSet<>();
        bus.targets().forEach(m -> targetIds.add(m.getId()));
        float fromOutside = (float) connections.stream().filter(c -> c.fromMachineId() == Factory.PORT
                && c.resource() == bus.resource() && targetIds.contains(c.toMachineId())).mapToDouble(Connection::amountPerMinute).sum();
        Resource res = bus.resource();
        boolean fluid = res.isFluid();
        // one line carries at most the biggest tier (a bit less, so a source more or less still fits)
        float budget = Transport.forResource(res).getLast().getPerMinute() * 0.98f;
        double originX = factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0);
        if (bus.fromPort()) {
            // only the port supplies it and it fits: one line (pipes: one pipe, the junctions branch off from it);
            // else pieces that leave room for the machines that send into the same line
            int pieces = sources.isEmpty() && fromOutside <= budget ? 1
                    : Math.max(1, (int) Math.ceil(fromOutside / (budget / 2)));
            for (int i = 0; i < pieces; i++) {
                sources.add(i, new Spot(End.port(r), -1, originX, fromOutside / pieces));
            }
        }
        float supply = (float) sources.stream().mapToDouble(Spot::rate).sum();
        float demand = (float) targets.stream().mapToDouble(Spot::rate).sum();
        if (sources.isEmpty() || (targets.isEmpty() && !bus.toPort())) {
            return;
        }
        double originY = factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(0)
                - LogisticsGrid.FREE_ROWS * SUB_HEIGHT;
        Ctx ctx = new Ctx(factory, lx, res, originY, used, machineCells);
        // a splitter fills its machine first when the rest goes on somewhere else (output port, AWESOME Sink, next
        // line): a normal splitter would send half of everything there
        PartType overflow = fluid ? PartType.JUNCTION : PartType.OVERFLOW_SPLITTER;
        boolean endTakesAll = bus.toPort() || targets.stream().anyMatch(t -> isSink(factory, t.end()));
        if (supply <= budget && demand <= budget) {
            List<Spot> all = new ArrayList<>(targets);
            if (bus.toPort()) {
                all.add(portSpot(r, originX, Math.max(0, supply - demand)));
            }
            line(ctx, null, 0, sources, all, false, endTakesAll ? overflow : fluid ? PartType.JUNCTION : PartType.SPLITTER);
            return;
        }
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
        int next = 0;
        End carry = null;
        float carryRate = 0;
        for (int i = 0; i < chunks.size(); i++) {
            List<Spot> chunk = chunks.get(i);
            boolean last = i == chunks.size() - 1;
            float need = (float) chunk.stream().mapToDouble(Spot::rate).sum();
            List<Spot> lineSources = new ArrayList<>();
            float lineSupply = carryRate;
            while (next < sources.size() && (lineSupply < need - 1e-4f || (last && !bus.toPort()))) {
                lineSources.add(sources.get(next));
                lineSupply += sources.get(next).rate();
                next++;
            }
            List<Spot> lineTargets = new ArrayList<>(chunk);
            if (last) {
                if (bus.toPort()) {
                    lineTargets.add(portSpot(r, originX, Math.max(0, lineSupply - need)));
                }
                line(ctx, carry, carryRate, lineSources, lineTargets, false,
                        endTakesAll ? overflow : fluid ? PartType.JUNCTION : PartType.SPLITTER);
            } else {
                // the lines are chained: what one has too much (or a line without sources of its own) goes on
                carry = line(ctx, carry, carryRate, lineSources, lineTargets, true, overflow);
                carryRate = carry == null ? 0 : Math.max(0, lineSupply - need);
            }
        }
        // with output port: the sources nobody needs, in lines of at most the budget, straight to the port
        while (bus.toPort() && next < sources.size()) {
            List<Spot> lineSources = new ArrayList<>();
            float lineSupply = 0;
            while (next < sources.size() && (lineSources.isEmpty() || lineSupply + sources.get(next).rate() <= budget)) {
                lineSources.add(sources.get(next));
                lineSupply += sources.get(next).rate();
                next++;
            }
            line(ctx, null, 0, lineSources, List.of(portSpot(r, originX, lineSupply)), false, overflow);
        }
    }

    private static boolean isSink(Factory factory, End end) {
        return end.kind() == End.Kind.MACHINE && factory.getMachine(end.id()).isAcceptingAnyItem();
    }

    private static Spot portSpot(String resource, double x, float rate) {
        return new Spot(End.port(resource), Integer.MAX_VALUE, x, rate);
    }

    private record Ctx(Factory factory, Logistics lx, Resource resource, double originY, Set<String> used,
                       Set<String> machineCells) {
    }

    // One line: the start (end of the line before, may be null) and the sources are merged (a merger below every
    // further source), then a splitter above every consumer feeds it. open: the end of the line goes on somewhere
    // else (returned), otherwise the last target gets it. Tiers from the planned amounts.
    private static End line(Ctx c, End start, float startRate, List<Spot> sources, List<Spot> targets, boolean open,
                            PartType splitter) {
        Resource res = c.resource();
        PartType merger = res.isFluid() ? PartType.JUNCTION : PartType.MERGER;
        End line = start;
        float sent = startRate;
        Float limit = null;
        // where the line comes in from (x of its last piece, NaN = the port: no side)
        double entryX = start != null && start.kind() == End.Kind.PART ? c.lx().findPart(start.id()).getX() : Double.NaN;
        for (Spot s : sources) {
            if (line == null) {
                line = s.end();
                sent = s.rate();
                limit = portLimit(s);
                entryX = s.end().kind() == End.Kind.PORT ? Double.NaN : s.x();
                continue;
            }
            double y = c.originY() + (s.row() + 1.0) * LogisticsGrid.ROW_PITCH;  // top sub row of the free rows below (port: the top row)
            double x = s.x();
            int firstTarget = targets.isEmpty() ? Integer.MAX_VALUE : targets.getFirst().row();
            String lineSide = "L";
            String sourceSide = "T";
            Part part;
            if (firstTarget != Integer.MAX_VALUE && s.row() >= firstTarget) {
                // a source in the row of the consumers or below (e.g. water a refinery further down gives back): it is
                // merged right before the first consumer, so the line does not go down to it and back up again. The
                // merger is turned (flow top -> bottom): out at the bottom towards the consumer, the line comes in on
                // the side it comes from (merger: L = top, T = right, B = left; junction: L = top, T = right)
                y = c.originY() + Math.max(0, firstTarget) * (double) LogisticsGrid.ROW_PITCH;
                x = targets.getFirst().x();
                part = place(c.factory(), c.lx(), merger, x, y, c.used(), c.machineCells());
                part.setRotation(1);
                boolean lineFromRight = !Double.isNaN(entryX) && entryX > part.getX() + 1;
                boolean lineFromLeft = !Double.isNaN(entryX) && entryX < part.getX() - 1;
                if (merger == PartType.MERGER) {
                    lineSide = lineFromRight ? "T" : lineFromLeft ? "B" : "L";
                    sourceSide = lineSide.equals("L") ? (s.x() < part.getX() ? "B" : "T") : "L";
                } else {
                    lineSide = lineFromRight ? "T" : "L";
                    sourceSide = lineSide.equals("T") ? "L" : "T";
                }
            } else {
                part = place(c.factory(), c.lx(), merger, x, y, c.used(), c.machineCells());
            }
            entryX = part.getX();
            belt(c.lx(), line, End.part(part.getId(), lineSide), res, sent, limit);
            limit = null;
            belt(c.lx(), s.end(), End.part(part.getId(), sourceSide), res, s.rate(), portLimit(s));
            sent += s.rate();
            line = End.part(part.getId(), "R");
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
            double y = c.originY() + Math.max(0, t.row()) * (double) LogisticsGrid.ROW_PITCH
                    + (LogisticsGrid.FREE_ROWS - 1) * SUB_HEIGHT;  // bottom sub row of the free rows above
            Part part = place(c.factory(), c.lx(), splitter, t.x(), y, c.used(), c.machineCells());
            belt(c.lx(), line, End.part(part.getId(), "L"), res, Math.min(sent, behind[k] + goesOn), limit);
            limit = null;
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

    // The consumers of one row, fed from where the line comes in: a splitter turned to take the line from above sits
    // under the consumer closest to the entry, feeds it downwards and sends the rest to the right (normal splitters)
    // and to the left (splitters turned around: in on the right, on to the left). No belt has to go back first.
    private static void fan(Ctx c, End line, float sent, Float limit, double entryX, List<Spot> targets) {
        Resource res = c.resource();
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
        double y = c.originY() + Math.max(0, center.row()) * (double) LogisticsGrid.ROW_PITCH
                + (LogisticsGrid.FREE_ROWS - 1) * SUB_HEIGHT;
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

    private static Float portLimit(Spot s) {
        return s.end().kind() == End.Kind.PORT ? s.rate() : null;
    }

    // tier = the smallest that carries the planned amount, limit = what comes from outside (belts from the input port)
    private static void belt(Logistics lx, End from, End to, Resource resource, float planned, Float limit) {
        lx.getBelts().add(new Belt(lx.newId(), from, to, LogisticsEditor.smallestTier(resource, planned * 1.0001f),
                from.kind() == End.Kind.PORT ? limit : null));
    }

    // a part at the wanted sub cell, or the next free one to the right
    private static Part place(Factory factory, Logistics lx, PartType type, double x, double y, Set<String> used, Set<String> machineCells) {
        double px = Math.round(x / SUB_WIDTH) * SUB_WIDTH;
        double py = Math.round(y / SUB_HEIGHT) * SUB_HEIGHT;
        for (int guard = 0; guard < 10_000; guard++) {
            String key = Math.round(px) + ":" + Math.round(py);
            String cell = LogisticsGrid.subCell(px, py);
            if (!used.contains(key) && !machineCells.contains(cell)) {
                used.add(key);
                return LogisticsEditor.addPart(factory, type, px, py);
            }
            px += SUB_WIDTH;
        }
        throw new IllegalStateException("No room for a " + type.getDisplayName());
    }

}

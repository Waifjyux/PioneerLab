package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Steady state of the belts of a factory in the logistics mode, like in the game:
 * - a machine runs as fast as its scarcest input allows and only as fast as its outputs can get rid of what it makes
 *   (an output without belt does not stop it: not connected yet = taken away, like the simple mode),
 * - a belt carries at most its tier,
 * - a splitter shares evenly between its outputs, what one output can not take goes to the others (backs up when
 *   none can take more), a merger takes evenly from its inputs, a pipeline junction does both,
 * - the input port gives as much as is wanted, the output port takes everything.
 * Solved by relaxation: per belt what the upstream could send (offer, as if the belt took everything) and what the
 * downstream could take (accept, as if unlimited came in); flow = min(offer, accept). Converges in a few rounds per
 * belt of the longest chain.
 * The connections of the factory (machine group -> machine group, per resource) are derived from the flow, so the rest
 * of the app sees what really arrives.
 */
public final class LogisticsSimulation {

    private static final float INF = Float.MAX_VALUE / 8;
    private static final int MAX_ROUNDS = 5000;
    private static final float DONE = 1e-5f;
    private static final long MAX_NANOS = 300_000_000L;  // 0.3 s per factory and change at most
    private static final int COUPLED = 0;
    private static final int OFFERS = 1;
    private static final int ACCEPTS = 2;
    static int lastRounds;  // for tests

    private LogisticsSimulation() {
    }

    // flow = what goes over the belt, wanted = what would go over it with an unlimited belt (> capacity = too small)
    public record BeltFlow(Resource resource, float flow, float wanted, float capacity) {
        public boolean tooSmall() {
            return wanted > capacity + Math.max(0.01f, capacity * 1e-4f);
        }
    }

    // instances: machine id -> how fast each machine of the group runs (0..1), parts: what flows through
    public record Result(Map<Integer, BeltFlow> belts, Map<Integer, float[]> instances, Map<Integer, Resource> partResources,
                         Map<Integer, Float> partFlows, List<Connection> connections) {
    }

    private record Port(String resource, float rate, int belt) {
    }

    private record Instance(FactoryMachine machine, int index, List<Port> inputs, List<Port> outputs, boolean sink) {
    }

    // a belt at a machine without recipe carries nothing (the machine takes / makes nothing yet)
    private static boolean atOpen(java.util.Set<Integer> open, End end) {
        return end.kind() == End.Kind.MACHINE && open.contains(end.id());
    }

    public static Result run(Factory factory, GameSettings settings) {
        Logistics lx = factory.getLogistics();
        List<Belt> belts = lx.getBelts();
        int n = belts.size();
        Map<Integer, Integer> index = new HashMap<>();
        for (int i = 0; i < n; i++) {
            index.put(belts.get(i).id(), i);
        }
        LogisticsEditor.Resolved resolved = LogisticsEditor.resolve(belts);
        float[] cap = new float[n];
        boolean[] dead = new boolean[n];   // resource unknown / mixed: nothing flows
        java.util.Set<Integer> open = new java.util.HashSet<>();
        factory.getMachines().stream().filter(LogisticsGrid::open).forEach(m -> open.add(m.getId()));
        for (int i = 0; i < n; i++) {
            Belt b = belts.get(i);
            cap[i] = b.tier() == null ? 0 : b.tier().getPerMinute();
            Resource r = resolved.belts().get(b.id());
            dead[i] = r == null || resolved.conflicts().contains(b.id()) || atOpen(open, b.from()) || atOpen(open, b.to());
        }

        // machines: one instance per machine of a group, a connector has at most one belt
        Map<String, Integer> byFrom = new HashMap<>();
        Map<String, Integer> byTo = new HashMap<>();
        List<Integer> portIn = new ArrayList<>();
        List<Integer> portOut = new ArrayList<>();
        Map<Integer, List<Integer>> partIn = new HashMap<>();
        Map<Integer, List<Integer>> partOut = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Belt b = belts.get(i);
            switch (b.from().kind()) {
                case MACHINE -> byFrom.put(key(b.from()), i);
                case PORT -> portIn.add(i);
                case PART -> partOut.computeIfAbsent(b.from().id(), k -> new ArrayList<>()).add(i);
            }
            switch (b.to().kind()) {
                case MACHINE -> byTo.put(key(b.to()), i);
                case PORT -> portOut.add(i);
                case PART -> partIn.computeIfAbsent(b.to().id(), k -> new ArrayList<>()).add(i);
            }
        }
        List<Instance> instances = new ArrayList<>();
        for (FactoryMachine m : factory.getMachines()) {
            if (m.isOpen() && !m.isAcceptingAnyItem()) {
                continue;
            }
            Map<Resource, Float> in = m.getInputsPerMinute(settings);
            Map<Resource, Float> out = m.getOutputsPerMinute(settings);
            int q = m.getQuantity();
            for (int kk = 0; kk < q; kk++) {
                final int k = kk;
                List<Port> inputs = new ArrayList<>();
                List<Port> outputs = new ArrayList<>();
                if (m.isAcceptingAnyItem()) {
                    inputs.add(new Port(End.ANY, INF, belt(byTo, End.machine(m.getId(), k, End.ANY))));
                } else {
                    in.forEach((r, rate) -> inputs.add(new Port(r.name(), rate / q, belt(byTo, End.machine(m.getId(), k, r.name())))));
                }
                out.forEach((r, rate) -> outputs.add(new Port(r.name(), rate / q, belt(byFrom, End.machine(m.getId(), k, r.name())))));
                instances.add(new Instance(m, k, inputs, outputs, m.isAcceptingAnyItem()));
            }
        }

        // optimistic start (everything runs, every belt full): a loop of machines (e.g. water of one refinery back
        // into the other) then settles where it runs, like in the game after the buffers filled up; starting empty it
        // would stay at 0 for ever
        float[] offer = cap.clone();
        float[] accept = cap.clone();
        float[] offerRaw = new float[n];
        float[] acceptRaw = new float[n];
        Arrays.fill(offerRaw, INF);
        Arrays.fill(acceptRaw, INF);
        for (int i = 0; i < n; i++) {
            if (dead[i]) {
                offer[i] = 0;
                accept[i] = 0;
                offerRaw[i] = 0;
                acceptRaw[i] = 0;
            }
        }
        // every machine / part is a node; nodes are updated in flow order (sources first) and then backwards, so
        // offers run down and accepts run up a whole chain in one round (cycles: in the order they come)
        // mode: COUPLED = the real rule, OFFERS / ACCEPTS = upper bounds first (see below)
        int[] mode = {COUPLED};
        List<java.util.function.Supplier<Float>> updates = new ArrayList<>();
        Map<String, Integer> nodeOf = new HashMap<>();
        for (Instance inst : instances) {
            nodeOf.put("m" + inst.machine().getId() + ":" + inst.index(), updates.size());
            updates.add(() -> machine(inst, offer, accept, offerRaw, acceptRaw, cap, dead, mode[0]));
        }
        for (Part part : lx.getParts()) {
            List<Integer> outs = partOut.getOrDefault(part.getId(), List.of());
            List<Integer> ins = partIn.getOrDefault(part.getId(), List.of());
            boolean[] priority = new boolean[outs.size()];
            for (int k = 0; k < outs.size(); k++) {
                priority[k] = part.getType().getPriority().contains(belts.get(outs.get(k)).from().handle());
            }
            if (part.getType() == PartType.JUNCTION) {
                // a junction has no favourite side in the game: the machines on it fill first, the line goes on with the
                // rest (so the builder can turn it and use either output side for the machine)
                boolean anyMachine = false;
                for (int k = 0; k < outs.size(); k++) {
                    priority[k] = belts.get(outs.get(k)).to().kind() == End.Kind.MACHINE;
                    anyMachine |= priority[k];
                }
                if (!anyMachine) {
                    for (int k = 0; k < outs.size(); k++) {
                        priority[k] = "B".equals(belts.get(outs.get(k)).from().handle());
                    }
                }
            }
            nodeOf.put("p" + part.getId(), updates.size());
            updates.add(() -> hub(ins, outs, priority, offer, accept, offerRaw, acceptRaw, cap, dead, mode[0]));
        }
        int[] order = order(belts, nodeOf, updates.size());
        for (int i : portIn) {
            Float limit = belts.get(i).limit();
            set(offer, offerRaw, cap, dead, i, limit == null ? INF : Math.max(0, limit));
        }
        for (int i : portOut) {
            set(accept, acceptRaw, cap, dead, i, INF);
        }
        // a loop of belts can settle slowly: stop after a moment, the result is then close enough
        long deadline = System.nanoTime() + MAX_NANOS;
        // Upper bounds first, each phase only goes down from the top (so loops through byproducts stay alive, like in
        // the game after the buffers filled up): what every belt could at most bring (nobody else takes anything,
        // machines as fast as their inputs allow), then what it could at most take (with those offers). The real
        // rule then starts from there; started from "everything full" a splitter would hand out too little for a
        // moment and a loop (A sends water to B and scrap to C, C needs B's silica) would starve itself to 0.
        mode[0] = OFFERS;
        for (int round = 0; round < MAX_ROUNDS && System.nanoTime() < deadline; round++) {
            float delta = 0;
            for (int node : order) {
                delta = Math.max(delta, updates.get(node).get());
            }
            if (delta < DONE) {
                break;
            }
        }
        mode[0] = ACCEPTS;
        for (int round = 0; round < MAX_ROUNDS && System.nanoTime() < deadline; round++) {
            float delta = 0;
            for (int k = order.length - 1; k >= 0; k--) {
                delta = Math.max(delta, updates.get(order[k]).get());
            }
            if (delta < DONE) {
                break;
            }
        }
        mode[0] = COUPLED;
        for (int round = 0; round < MAX_ROUNDS && System.nanoTime() < deadline; round++) {
            float delta = 0;
            for (int node : order) {
                delta = Math.max(delta, updates.get(node).get());
            }
            for (int k = order.length - 1; k >= 0; k--) {
                delta = Math.max(delta, updates.get(order[k]).get());
            }
            lastRounds = round;
            if (delta < DONE) {
                break;
            }
        }

        float[] flow = new float[n];
        float[] wantedOf = new float[n];
        for (int i = 0; i < n; i++) {
            flow[i] = dead[i] ? 0 : Math.max(0, Math.min(offer[i], accept[i]));
            wantedOf[i] = Math.min(offerRaw[i], acceptRaw[i]);
        }
        Map<Integer, BeltFlow> beltFlows = new LinkedHashMap<>();
        Map<Integer, Boolean> divertable = new HashMap<>();
        Map<Integer, PartType> types = new HashMap<>();
        lx.getParts().forEach(part -> types.put(part.getId(), part.getType()));
        for (int i = 0; i < n; i++) {
            float wanted = wantedOf[i];
            if (wanted >= INF / 2) {
                wanted = flow[i];  // port straight into a sink: no real demand
            }
            if (wanted > cap[i] && divertable(i, belts, partIn, types, flow, wantedOf, divertable, new java.util.HashSet<>())) {
                // full, but what it can not take goes elsewhere (overflow / splitter before it): nothing backs up
                wanted = flow[i];
            }
            beltFlows.put(belts.get(i).id(), new BeltFlow(resolved.belts().get(belts.get(i).id()), flow[i], dead[i] ? 0 : wanted, cap[i]));
        }
        Map<Integer, float[]> ratios = new HashMap<>();
        for (Instance inst : instances) {
            float f = 1;
            for (Port p : inst.inputs()) {
                if (!inst.sink()) {
                    f = Math.min(f, p.belt() < 0 ? 0 : flow[p.belt()] / p.rate());
                }
            }
            // an output without belt does not stop the machine (not connected yet = taken away, like the simple mode)
            for (Port p : inst.outputs()) {
                if (p.belt() >= 0) {
                    f = Math.min(f, flow[p.belt()] / p.rate());
                }
            }
            if (inst.sink()) {
                f = inst.inputs().getFirst().belt() < 0 ? 0 : 1;
            }
            ratios.computeIfAbsent(inst.machine().getId(), k -> new float[inst.machine().getQuantity()])[inst.index()] = Math.max(0, f);
        }
        Map<Integer, Float> partFlows = new HashMap<>();
        for (Part part : lx.getParts()) {
            float sum = 0;
            for (int i : partIn.getOrDefault(part.getId(), List.of())) {
                sum += flow[i];
            }
            partFlows.put(part.getId(), sum);
        }
        return new Result(beltFlows, ratios, resolved.parts(), partFlows,
                connections(belts, flow, resolved, partIn));
    }

    // topological order of the nodes along the belts (Kahn), nodes in cycles at the end in their order
    // a belt whose surplus is sent elsewhere before it (a splitter / overflow / junction output, or a merger fed only
    // by such belts) and nothing in front of those parts backs up: it is full, not too small (full lines that pass
    // the rest on to the next line)
    private static boolean divertable(int i, List<Belt> belts, Map<Integer, List<Integer>> partIn, Map<Integer, PartType> types,
                                      float[] flow, float[] wanted, Map<Integer, Boolean> memo, java.util.Set<Integer> visiting) {
        Boolean known = memo.get(i);
        if (known != null) {
            return known;
        }
        End from = belts.get(i).from();
        if (from.kind() != End.Kind.PART || !visiting.add(i)) {
            return false;
        }
        List<Integer> ins = partIn.getOrDefault(from.id(), List.of());
        boolean result = !ins.isEmpty();
        for (int k : ins) {
            result &= types.get(from.id()) == PartType.MERGER
                    ? divertable(k, belts, partIn, types, flow, wanted, memo, visiting)
                    : flow[k] >= Math.min(wanted[k], INF / 2) - Math.max(0.01f, flow[k] * 1e-4f)
                    || divertable(k, belts, partIn, types, flow, wanted, memo, visiting);
        }
        memo.put(i, result);
        return result;
    }

    private static int[] order(List<Belt> belts, Map<String, Integer> nodeOf, int count) {
        List<List<Integer>> next = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            next.add(new ArrayList<>());
        }
        int[] incoming = new int[count];
        for (Belt b : belts) {
            Integer from = node(b.from(), nodeOf);
            Integer to = node(b.to(), nodeOf);
            if (from != null && to != null && !from.equals(to)) {
                next.get(from).add(to);
                incoming[to]++;
            }
        }
        int[] order = new int[count];
        boolean[] placed = new boolean[count];
        java.util.ArrayDeque<Integer> ready = new java.util.ArrayDeque<>();
        for (int i = 0; i < count; i++) {
            if (incoming[i] == 0) {
                ready.add(i);
            }
        }
        int k = 0;
        while (!ready.isEmpty()) {
            int i = ready.poll();
            placed[i] = true;
            order[k++] = i;
            for (int j : next.get(i)) {
                if (--incoming[j] == 0) {
                    ready.add(j);
                }
            }
        }
        for (int i = 0; i < count; i++) {
            if (!placed[i]) {
                order[k++] = i;
            }
        }
        return order;
    }

    private static Integer node(End end, Map<String, Integer> nodeOf) {
        return switch (end.kind()) {
            case MACHINE -> nodeOf.get("m" + end.id() + ":" + end.instance());
            case PART -> nodeOf.get("p" + end.id());
            case PORT -> null;
        };
    }

    private static String key(End end) {
        return end.id() + ":" + end.instance() + ":" + end.handle();
    }

    private static int belt(Map<String, Integer> map, End end) {
        return map.getOrDefault(key(end), -1);
    }

    // sets the raw value and the capped one, returns the change
    private static float set(float[] capped, float[] raw, float[] cap, boolean[] dead, int i, float value) {
        float v = dead[i] ? 0 : Math.max(0, value);
        raw[i] = v;
        float c = Math.min(v, cap[i]);
        float delta = Math.abs(capped[i] - c);
        capped[i] = c;
        return delta;
    }

    // a machine runs at min(1, what each input offers / needs, what each output accepts / makes). An input accepts
    // what the machine would use if this input were unlimited, an output offers what it would make if it could get rid
    // of everything
    private static float machine(Instance inst, float[] offer, float[] accept, float[] offerRaw, float[] acceptRaw,
                                 float[] cap, boolean[] dead, int mode) {
        float delta = 0;
        int ni = inst.inputs().size();
        int no = inst.outputs().size();
        float[] inRatio = new float[ni];
        float[] outRatio = new float[no];
        for (int k = 0; k < ni; k++) {
            Port p = inst.inputs().get(k);
            inRatio[k] = inst.sink() ? 1 : p.belt() < 0 ? 0 : offer[p.belt()] / p.rate();
        }
        for (int k = 0; k < no; k++) {
            Port p = inst.outputs().get(k);
            outRatio[k] = p.belt() < 0 ? Float.MAX_VALUE : accept[p.belt()] / p.rate();
        }
        for (int k = 0; k < ni && mode != OFFERS; k++) {
            Port p = inst.inputs().get(k);
            if (p.belt() < 0) {
                continue;
            }
            if (inst.sink()) {
                delta = Math.max(delta, set(accept, acceptRaw, cap, dead, p.belt(), INF));
                continue;
            }
            float f = Math.min(1, Math.min(minExcept(inRatio, k), minExcept(outRatio, -1)));
            delta = Math.max(delta, set(accept, acceptRaw, cap, dead, p.belt(), p.rate() * f));
        }
        for (int k = 0; k < no && mode != ACCEPTS; k++) {
            Port p = inst.outputs().get(k);
            if (p.belt() < 0) {
                continue;
            }
            // upper bound: as fast as the inputs allow
            float outs = mode == OFFERS ? Float.MAX_VALUE : minExcept(outRatio, k);
            float f = Math.min(1, Math.min(minExcept(inRatio, -1), outs));
            delta = Math.max(delta, set(offer, offerRaw, cap, dead, p.belt(), p.rate() * f));
        }
        return delta;
    }

    private static float minExcept(float[] values, int except) {
        float min = Float.MAX_VALUE;
        for (int i = 0; i < values.length; i++) {
            if (i != except) {
                min = Math.min(min, values[i]);
            }
        }
        return min;
    }

    // splitter / merger / junction: everything that comes in is shared evenly between the outputs (an output that
    // takes less gets less, the rest goes to the others), the inputs are taken from evenly. Priority outputs
    // (overflow splitter, junction) are filled first, the others share what is left
    private static float hub(List<Integer> ins, List<Integer> outs, boolean[] priority, float[] offer, float[] accept,
                             float[] offerRaw, float[] acceptRaw, float[] cap, boolean[] dead, int mode) {
        float delta = 0;
        float supply = 0;
        float[] offers = new float[ins.size()];
        for (int k = 0; k < ins.size(); k++) {
            offers[k] = offer[ins.get(k)];
            supply += offers[k];
        }
        float demand = 0;
        float[] accepts = new float[outs.size()];
        for (int k = 0; k < outs.size(); k++) {
            accepts[k] = accept[outs.get(k)];
            demand += accepts[k];
        }
        // upper bounds: an output could get everything that comes in, an input could bring everything that is taken
        for (int k = 0; k < outs.size() && mode != ACCEPTS; k++) {
            float share;
            if (mode == OFFERS) {
                share = supply;
            } else {
                float[] limits = accepts.clone();
                limits[k] = INF;
                share = split(supply, limits, priority)[k];
            }
            delta = Math.max(delta, set(offer, offerRaw, cap, dead, outs.get(k), share));
        }
        for (int k = 0; k < ins.size() && mode != OFFERS; k++) {
            float share;
            if (mode == ACCEPTS) {
                share = demand;
            } else {
                float[] limits = offers.clone();
                limits[k] = INF;
                share = waterfill(demand, limits)[k];
            }
            delta = Math.max(delta, set(accept, acceptRaw, cap, dead, ins.get(k), share));
        }
        return delta;
    }

    // priority outputs first (evenly among them), what is left evenly to the others
    static float[] split(float total, float[] limits, boolean[] priority) {
        int n = limits.length;
        boolean any = false;
        for (boolean p : priority) {
            any |= p;
        }
        if (!any) {
            return waterfill(total, limits);
        }
        float[] first = new float[n];
        float[] rest = new float[n];
        for (int i = 0; i < n; i++) {
            first[i] = priority[i] ? limits[i] : 0;
            rest[i] = priority[i] ? 0 : limits[i];
        }
        float[] a = waterfill(total, first);
        float used = 0;
        for (float v : a) {
            used += v;
        }
        float[] b = waterfill(total - used, rest);
        for (int i = 0; i < n; i++) {
            a[i] += b[i];
        }
        return a;
    }

    // shares total evenly, nobody gets more than its limit, what is left goes to the others (max-min fair)
    static float[] waterfill(float total, float[] limits) {
        int n = limits.length;
        float[] alloc = new float[n];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Float.compare(limits[a], limits[b]));
        float remaining = Math.max(0, total);
        for (int k = 0; k < n; k++) {
            int i = order[k];
            float share = remaining / (n - k);
            if (limits[i] <= share) {
                alloc[i] = Math.max(0, limits[i]);
                remaining -= alloc[i];
            } else {
                for (int j = k; j < n; j++) {
                    alloc[order[j]] = share;
                }
                break;
            }
        }
        return alloc;
    }

    // which machine group (or the input port) the items on every belt come from: a part mixes its inputs by flow;
    // every belt into a machine / the output port becomes a connection per origin
    private static List<Connection> connections(List<Belt> belts, float[] flow, LogisticsEditor.Resolved resolved,
                                                Map<Integer, List<Integer>> partIn) {
        int n = belts.size();
        List<Map<Integer, Double>> origin = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Belt b = belts.get(i);
            origin.add(switch (b.from().kind()) {
                case MACHINE -> Map.of(b.from().id(), 1d);
                case PORT -> Map.of(Factory.PORT, 1d);
                case PART -> new HashMap<>();
            });
        }
        for (int round = 0; round < 200; round++) {
            boolean changed = false;
            for (int i = 0; i < n; i++) {
                Belt b = belts.get(i);
                if (b.from().kind() != End.Kind.PART) {
                    continue;
                }
                Map<Integer, Double> mix = new HashMap<>();
                double total = 0;
                for (int j : partIn.getOrDefault(b.from().id(), List.of())) {
                    total += flow[j];
                }
                if (total > 0) {
                    for (int j : partIn.getOrDefault(b.from().id(), List.of())) {
                        double weight = flow[j] / total;
                        origin.get(j).forEach((src, frac) -> mix.merge(src, frac * weight, Double::sum));
                    }
                }
                if (!close(mix, origin.get(i))) {
                    origin.set(i, mix);
                    changed = true;
                }
            }
            if (!changed) {
                break;
            }
        }
        Map<String, Float> sums = new LinkedHashMap<>();
        Map<String, Connection> keys = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            Belt b = belts.get(i);
            Resource r = resolved.belts().get(b.id());
            if (b.to().kind() == End.Kind.PART || r == null || flow[i] <= 0) {
                continue;
            }
            int to = b.to().kind() == End.Kind.PORT ? Factory.PORT : b.to().id();
            for (Map.Entry<Integer, Double> e : origin.get(i).entrySet()) {
                int from = e.getKey();
                if (from == to) {
                    continue;
                }
                String k = from + "|" + to + "|" + r.name();
                sums.merge(k, (float) (flow[i] * e.getValue()), Float::sum);
                keys.putIfAbsent(k, new Connection(from, to, r, 0));
            }
        }
        List<Connection> result = new ArrayList<>();
        sums.forEach((k, amount) -> {
            // a rounding rest at the output port (overflow of a byproduct line) is not shown as left over
            boolean toPort = keys.get(k).toMachineId() == Factory.PORT;
            if (amount > (toPort ? 0.01f : 0.0001f)) {
                Connection c = keys.get(k);
                result.add(new Connection(c.fromMachineId(), c.toMachineId(), c.resource(), amount));
            }
        });
        return result;
    }

    private static boolean close(Map<Integer, Double> a, Map<Integer, Double> b) {
        if (!a.keySet().equals(b.keySet())) {
            return false;
        }
        for (Map.Entry<Integer, Double> e : a.entrySet()) {
            if (Math.abs(e.getValue() - b.get(e.getKey())) > 1e-9) {
                return false;
            }
        }
        return true;
    }

}

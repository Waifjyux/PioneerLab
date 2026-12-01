package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Arranges the machines of a factory so the belts are short and cross as little as possible (both modes, Auto setup
 * and the switch to the logistics mode). Layered layout like a flow chart:
 * <ol>
 *     <li>Rows follow the flow: every belt goes down. Loops (a byproduct used again further up, e.g. water of the
 *     Blender back to the Alumina refinery) are cut at the byproduct belt, that one goes up.</li>
 *     <li>A machine sits right above the highest machine it feeds (miners / extractors too, so a coal miner is right
 *     above its generators and not in a row of ore far away); what feeds nothing in the factory (the product) is in
 *     the bottom row.</li>
 *     <li>Order inside a row: alternating sweeps down and up, every machine moves to the average place of its
 *     neighbours (at the connector the belt uses); the order with the fewest crossings + shortest belts wins.</li>
 *     <li>Columns: every machine as close as possible above / below its neighbours (straight belts), keeping the
 *     order and without overlap (isotonic regression), on whole units.</li>
 *     <li>Machines without belts: a Resource Well Pressurizer goes right of its well, the rest at the end of the top
 *     row.</li>
 * </ol>
 * Units: x in grid units (simple mode: cells, logistics mode: sub columns), rows numbered from 0.
 */
public final class FactoryLayout {

    private FactoryLayout() {
    }

    public record Place(int row, int x) {
    }

    /**
     * @param width   width of a group in units
     * @param span    width of one machine of the group in units (where its connectors are)
     * @param gap     free units between two groups of a row
     */
    public static Map<FactoryMachine, Place> arrange(List<FactoryMachine> machines, List<Connection> connections,
                                                     GameSettings settings, ToDoubleFunction<FactoryMachine> width,
                                                     ToDoubleFunction<FactoryMachine> span, int gap) {
        int n = machines.size();
        Map<Integer, Integer> index = new HashMap<>();
        for (int i = 0; i < n; i++) {
            index.put(machines.get(i).getId(), i);
        }
        // edges between two machines of the list, one per (from, to, resource)
        List<Edge> edges = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Connection c : connections) {
            Integer u = index.get(c.fromMachineId());
            Integer v = index.get(c.toMachineId());
            if (u == null || v == null || u.equals(v) || !seen.add(u + ">" + v + ">" + c.resource())) {
                continue;
            }
            FactoryMachine from = machines.get(u);
            FactoryMachine to = machines.get(v);
            edges.add(new Edge(u, v, c.resource(),
                    offset(from.getOutputsPerMinute(settings).keySet(), c.resource(), span.applyAsDouble(from)),
                    offset(to.getInputsPerMinute(settings).keySet(), c.resource(), span.applyAsDouble(to)),
                    main(from, c.resource(), settings)));
        }
        List<List<Edge>> out = new ArrayList<>();
        List<List<Edge>> in = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(new ArrayList<>());
            in.add(new ArrayList<>());
        }
        edges.forEach(e -> {
            out.get(e.u).add(e);
            in.get(e.v).add(e);
        });

        // 1. cut loops: the belts of the main products first (loops among them: depth first, the belt back into the
        // path goes up), then the byproduct belts that go furthest down, each one only if it closes no loop - so a
        // byproduct used again further up (water of the Blender) is the belt that goes up
        int[] state = new int[n];  // 0 new, 1 on the path, 2 done
        List<Integer> post = new ArrayList<>();
        Set<Edge> back = new HashSet<>();
        List<List<Edge>> mainOut = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            mainOut.add(out.get(i).stream().filter(Edge::main).toList());
        }
        for (int r = 0; r < n; r++) {
            if (state[r] == 0 && in.get(r).stream().noneMatch(Edge::main)) {
                dfs(r, mainOut, state, post, back);
            }
        }
        for (int r = 0; r < n; r++) {
            if (state[r] == 0) {
                dfs(r, mainOut, state, post, back);
            }
        }
        // rank in the main graph, byproduct belts that go down most first
        int[] rank = new int[n];
        for (int v : post.reversed()) {
            for (Edge e : mainOut.get(v)) {
                if (!back.contains(e)) {
                    rank[e.v] = Math.max(rank[e.v], rank[v] + 1);
                }
            }
        }
        List<List<Edge>> dag = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            List<Edge> keep = new ArrayList<>();
            for (Edge e : mainOut.get(i)) {
                if (!back.contains(e)) {
                    keep.add(e);
                }
            }
            dag.add(keep);
        }
        List<Edge> byproducts = new ArrayList<>(edges.stream().filter(e -> !e.main).toList());
        byproducts.sort(Comparator.comparingInt((Edge e) -> rank[e.u] - rank[e.v]).thenComparingInt(e -> e.u));
        for (Edge e : byproducts) {
            if (reaches(dag, e.v, e.u)) {
                back.add(e);
            } else {
                dag.get(e.u).add(e);
            }
        }
        // topological order of what is left
        state = new int[n];
        post.clear();
        Set<Edge> none = new HashSet<>();
        for (int r = 0; r < n; r++) {
            if (state[r] == 0 && in.get(r).stream().allMatch(back::contains)) {
                dfs(r, dag, state, post, none);
            }
        }
        for (int r = 0; r < n; r++) {
            if (state[r] == 0) {
                dfs(r, dag, state, post, none);
            }
        }
        List<Integer> topo = new ArrayList<>(post.reversed());
        List<Edge> forward = edges.stream().filter(e -> !back.contains(e)).toList();
        List<List<Edge>> fOut = new ArrayList<>();
        List<List<Edge>> fIn = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            fOut.add(new ArrayList<>());
            fIn.add(new ArrayList<>());
        }
        forward.forEach(e -> {
            fOut.get(e.u).add(e);
            fIn.get(e.v).add(e);
        });

        // 2. rows: longest path from the top, then everything as far down as its consumers allow, products at the bottom
        int[] row = new int[n];
        for (int v : topo) {
            for (Edge e : fIn.get(v)) {
                row[v] = Math.max(row[v], row[e.u] + 1);
            }
        }
        boolean[] lonely = new boolean[n];
        int bottom = 0;
        for (int i = 0; i < n; i++) {
            lonely[i] = out.get(i).isEmpty() && in.get(i).isEmpty();
            if (!lonely[i]) {
                bottom = Math.max(bottom, row[i]);
            }
        }
        for (int v : topo.reversed()) {
            if (lonely[v]) {
                continue;
            }
            if (fOut.get(v).isEmpty()) {
                row[v] = bottom;
            } else {
                int r = Integer.MAX_VALUE;
                for (Edge e : fOut.get(v)) {
                    r = Math.min(r, row[e.v] - 1);
                }
                row[v] = Math.max(row[v], r);
            }
        }
        // rows nobody uses (everything moved down) are removed
        List<Integer> usedRows = new ArrayList<>(new java.util.TreeSet<>(java.util.stream.IntStream.range(0, n)
                .filter(i -> !lonely[i]).map(i -> row[i]).boxed().toList()));
        for (int i = 0; i < n; i++) {
            row[i] = lonely[i] ? 0 : usedRows.indexOf(row[i]);
        }
        int rows = Math.max(1, usedRows.size());

        // 3. order inside the rows, start: order of the depth first search
        List<List<Integer>> layers = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            layers.add(new ArrayList<>());
        }
        for (int v : topo) {
            if (!lonely[v]) {
                layers.get(row[v]).add(v);
            }
        }
        double[] w = new double[n];
        for (int i = 0; i < n; i++) {
            w[i] = width.applyAsDouble(machines.get(i));
        }
        double[] x = new double[n];
        pack(layers, w, gap, x);
        double best = cost(edges, row, x, w);
        List<List<Integer>> bestLayers = copy(layers);
        for (int sweep = 0; sweep < 24; sweep++) {
            boolean down = sweep % 2 == 0;
            for (int k = 0; k < rows; k++) {
                int r = down ? k : rows - 1 - k;
                List<Integer> layer = layers.get(r);
                Map<Integer, Double> centre = new HashMap<>();
                for (int v : layer) {
                    centre.put(v, barycentre(v, out, in, row, x, w, r, down, x[v] + w[v] / 2));
                }
                layer.sort(Comparator.comparingDouble(centre::get));
                pack(layers, w, gap, x);
            }
            double c = cost(edges, row, x, w);
            if (c < best - 1e-9) {
                best = c;
                bestLayers = copy(layers);
            }
        }
        layers = bestLayers;
        pack(layers, w, gap, x);

        // 4. columns: as close to the neighbours as the order allows
        for (int round = 0; round < 12; round++) {
            boolean down = round % 2 == 0;
            for (int k = 0; k < rows; k++) {
                int r = down ? k : rows - 1 - k;
                List<Integer> layer = layers.get(r);
                double[] wanted = new double[layer.size()];
                for (int i = 0; i < layer.size(); i++) {
                    int v = layer.get(i);
                    wanted[i] = barycentre(v, out, in, row, x, w, -1, true, x[v] + w[v] / 2) - w[v] / 2;
                }
                place(layer, wanted, w, gap, x);
            }
        }
        // whole units, monotone rounding keeps order and gaps (widths are whole units)
        for (List<Integer> layer : layers) {
            double prefix = 0;
            int last = Integer.MIN_VALUE;
            for (int v : layer) {
                int y = (int) Math.round(x[v] - prefix);
                y = Math.max(y, last);
                last = y;
                x[v] = y + prefix;
                prefix += w[v] + gap;
            }
        }

        // 5. machines without belts: pressurizers right of their well (n-th to n-th), the rest in the top row
        List<Integer> wells = new ArrayList<>();
        for (int v : topo) {
            if (!lonely[v] && machines.get(v).getMachine() == Machines.RESOURCE_WELL_EXTRACTOR) {
                wells.add(v);
            }
        }
        wells.sort(Comparator.comparingInt(v -> machines.get(v).getId()));
        int nextWell = 0;
        for (int v = 0; v < n; v++) {
            if (!lonely[v]) {
                continue;
            }
            if (machines.get(v).getMachine() == Machines.RESOURCE_WELL_PRESSURIZER && nextWell < wells.size()) {
                int well = wells.get(nextWell++);
                row[v] = row[well];
                List<Integer> layer = layers.get(row[v]);
                layer.add(layer.indexOf(well) + 1, v);
            } else {
                row[v] = 0;
                layers.getFirst().add(v);
            }
            // everything right of it moves on if needed
            List<Integer> layer = layers.get(row[v]);
            for (int i = 0; i < layer.size(); i++) {
                int u = layer.get(i);
                double min = i == 0 ? Double.NEGATIVE_INFINITY : x[layer.get(i - 1)] + w[layer.get(i - 1)] + gap;
                if (u == v) {
                    x[u] = i == 0 ? 0 : min;
                } else if (x[u] < min) {
                    x[u] = min;
                }
            }
        }

        double minX = java.util.stream.IntStream.range(0, n).mapToDouble(i -> x[i]).min().orElse(0);
        Map<FactoryMachine, Place> result = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            result.put(machines.get(i), new Place(row[i], (int) Math.round(x[i] - minX)));
        }
        return result;
    }

    private record Edge(int u, int v, Resource resource, double fromOffset, double toOffset, boolean main) {
    }

    // where the connector of a resource sits relative to the middle of a machine (inputs / outputs in enum order)
    private static double offset(Set<Resource> ports, Resource resource, double span) {
        List<Resource> list = new ArrayList<>(ports);
        int k = list.indexOf(resource);
        return k < 0 || list.isEmpty() ? 0 : ((k + 0.5) / list.size() - 0.5) * span;
    }

    private static boolean reaches(List<List<Edge>> graph, int from, int to) {
        if (from == to) {
            return true;
        }
        boolean[] seen = new boolean[graph.size()];
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        queue.add(from);
        seen[from] = true;
        while (!queue.isEmpty()) {
            int v = queue.poll();
            for (Edge e : graph.get(v)) {
                if (e.v == to) {
                    return true;
                }
                if (!seen[e.v]) {
                    seen[e.v] = true;
                    queue.add(e.v);
                }
            }
        }
        return false;
    }

    private static boolean main(FactoryMachine m, Resource resource, GameSettings settings) {
        // the first output of the recipe is its main product (the outputs map is in enum order)
        if (m.getRecipe() != null && !m.getRecipe().getRecipe().outputs().isEmpty()) {
            return m.getRecipe().getRecipe().outputs().getFirst().resource() == resource;
        }
        return true;
    }

    private static void dfs(int start, List<List<Edge>> out, int[] state, List<Integer> post, Set<Edge> back) {
        // iterative (deep chains), main products first so a byproduct belt closes the loop
        record Frame(int v, List<Edge> edges, int[] next) {
        }
        java.util.ArrayDeque<Frame> stack = new java.util.ArrayDeque<>();
        state[start] = 1;
        stack.push(new Frame(start, sorted(out.get(start)), new int[1]));
        while (!stack.isEmpty()) {
            Frame f = stack.peek();
            if (f.next()[0] >= f.edges().size()) {
                state[f.v()] = 2;
                post.add(f.v());
                stack.pop();
                continue;
            }
            Edge e = f.edges().get(f.next()[0]++);
            if (state[e.v] == 1) {
                back.add(e);
            } else if (state[e.v] == 0) {
                state[e.v] = 1;
                stack.push(new Frame(e.v, sorted(out.get(e.v)), new int[1]));
            }
        }
    }

    private static List<Edge> sorted(List<Edge> edges) {
        List<Edge> list = new ArrayList<>(edges);
        list.sort(Comparator.comparing((Edge e) -> !e.main).thenComparingInt(e -> e.v));
        return list;
    }

    // average place of the neighbours (at the connector of the belt), seen from the middle of v. onlyRow >= 0: in a
    // sweep only the rows already placed count (above when going down, below when going up)
    private static double barycentre(int v, List<List<Edge>> out, List<List<Edge>> in, int[] row, double[] x, double[] w,
                                     int r, boolean down, double fallback) {
        double sum = 0;
        double weight = 0;
        for (Edge e : in.get(v)) {
            if (r >= 0 && (down ? row[e.u] >= r : row[e.u] <= r)) {
                continue;
            }
            double g = 1.0 / Math.max(1, Math.abs(row[e.u] - row[v]));
            sum += g * (x[e.u] + w[e.u] / 2 + e.fromOffset - e.toOffset);
            weight += g;
        }
        for (Edge e : out.get(v)) {
            if (r >= 0 && (down ? row[e.v] >= r : row[e.v] <= r)) {
                continue;
            }
            double g = 1.0 / Math.max(1, Math.abs(row[e.v] - row[v]));
            sum += g * (x[e.v] + w[e.v] / 2 + e.toOffset - e.fromOffset);
            weight += g;
        }
        return weight == 0 ? fallback : sum / weight;
    }

    private static void pack(List<List<Integer>> layers, double[] w, int gap, double[] x) {
        double widest = 0;
        for (List<Integer> layer : layers) {
            widest = Math.max(widest, width(layer, w, gap));
        }
        for (List<Integer> layer : layers) {
            double at = (widest - width(layer, w, gap)) / 2;
            for (int v : layer) {
                x[v] = at;
                at += w[v] + gap;
            }
        }
    }

    private static double width(List<Integer> layer, double[] w, int gap) {
        double sum = 0;
        for (int v : layer) {
            sum += w[v];
        }
        return sum + Math.max(0, layer.size() - 1) * gap;
    }

    // closest places to `wanted` keeping the order and the gaps: with y_i = x_i - (widths + gaps before i) the y must
    // not go down -> pool adjacent violators (least squares)
    private static void place(List<Integer> layer, double[] wanted, double[] w, int gap, double[] x) {
        int m = layer.size();
        double[] prefix = new double[m];
        for (int i = 1; i < m; i++) {
            prefix[i] = prefix[i - 1] + w[layer.get(i - 1)] + gap;
        }
        double[] value = new double[m];
        int[] size = new int[m];
        int blocks = 0;
        for (int i = 0; i < m; i++) {
            value[blocks] = wanted[i] - prefix[i];
            size[blocks] = 1;
            blocks++;
            while (blocks > 1 && value[blocks - 2] > value[blocks - 1]) {
                double merged = (value[blocks - 2] * size[blocks - 2] + value[blocks - 1] * size[blocks - 1])
                        / (size[blocks - 2] + size[blocks - 1]);
                size[blocks - 2] += size[blocks - 1];
                value[blocks - 2] = merged;
                blocks--;
            }
        }
        int i = 0;
        for (int b = 0; b < blocks; b++) {
            for (int k = 0; k < size[b]; k++, i++) {
                x[layer.get(i)] = value[b] + prefix[i];
            }
        }
    }

    // crossings of belts between the same two rows (weighted) + horizontal length of all belts
    private static double cost(List<Edge> edges, int[] row, double[] x, double[] w) {
        double length = 0;
        int crossings = 0;
        for (int i = 0; i < edges.size(); i++) {
            Edge a = edges.get(i);
            double ax0 = x[a.u] + w[a.u] / 2 + a.fromOffset;
            double ax1 = x[a.v] + w[a.v] / 2 + a.toOffset;
            length += Math.abs(ax0 - ax1) + 2.0 * Math.max(0, row[a.u] - row[a.v]);  // belts going up are long
            for (int j = i + 1; j < edges.size(); j++) {
                Edge b = edges.get(j);
                if (row[a.u] != row[b.u] || row[a.v] != row[b.v] || a.u == b.u || a.v == b.v) {
                    continue;
                }
                double bx0 = x[b.u] + w[b.u] / 2 + b.fromOffset;
                double bx1 = x[b.v] + w[b.v] / 2 + b.toOffset;
                if ((ax0 - bx0) * (ax1 - bx1) < 0) {
                    crossings++;
                }
            }
        }
        return crossings * 4.0 + length;
    }

    private static List<List<Integer>> copy(List<List<Integer>> layers) {
        List<List<Integer>> c = new ArrayList<>();
        layers.forEach(l -> c.add(new ArrayList<>(l)));
        return c;
    }

}

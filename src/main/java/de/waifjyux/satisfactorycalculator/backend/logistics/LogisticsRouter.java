package de.waifjyux.satisfactorycalculator.backend.logistics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Belt routing of the logistics mode (user 2026-12-01: "a pathing algorithm that keeps the anti clutter rules and
 * builds the shortest way from that"). All belts of a factory are routed together on an orthogonal grid of 5 x 5 nodes
 * per sub cell (13 x 16 px, the middle node of a sub column is the connector line).
 * <p>
 * Rules (hard, a route that breaks one is only taken when there is no other way at all):
 * <ul>
 *     <li>never through a machine box or a splitter / merger,</li>
 *     <li>never over a connector or a part side of another belt (also free ones: it would look connected),</li>
 *     <li>two belts never share a piece of lane (no belt on top of another),</li>
 *     <li>a belt never turns or ends on a spot another belt uses (it would look like a merger); two belts may only
 *     cross straight,</li>
 *     <li>a belt leaves its connector straight out and arrives straight in.</li>
 * </ul>
 * Within the rules: shortest length + few corners + few crossings. Negotiated congestion (PathFinder, McMurchie /
 * Ebeling): every belt first takes its shortest way, belts that break a rule are ripped up and routed again while
 * breaking a rule gets more expensive every round and spots that were fought over keep a history cost, so the belts
 * sort out who goes where instead of the first one taking the best lane.
 */
public final class LogisticsRouter {

    public static final double STEP_X = 13;
    public static final double STEP_Y = 16;
    public static final double ORIGIN_X = 6.5;   // node x = 6.5 + 13 i: the middle of a 65 px sub column is a node
    public static final double ORIGIN_Y = 8;     // node y = 8 + 16 j: the middle of an 80 px sub row is a node

    public static final int RIGHT = 0;
    public static final int DOWN = 1;
    public static final int LEFT = 2;
    public static final int UP = 3;
    private static final int[] DI = {1, 0, -1, 0};
    private static final int[] DJ = {0, 1, 0, -1};

    static final double BEND = 40;
    static final double CROSS = 18;
    private static final double EDGE_PENALTY = 150;  // sharing a lane, x pressure
    private static final double NODE_PENALTY = 150;  // turning / ending on a used spot, x pressure
    private static final double HISTORY = 40;        // added per round a spot / lane was fought over
    private static final double BLOCKED = 2000;      // per step through a box (only in the last fallback)
    private static final int ROUNDS = 14;
    private static final int WINDOW = 15;            // nodes around the ends searched first
    private static final int MAX_EXPANDED = 400_000;

    private LogisticsRouter() {
    }

    public static int nodeI(double x) {
        return (int) Math.round((x - ORIGIN_X) / STEP_X);
    }

    public static int nodeJ(double y) {
        return (int) Math.round((y - ORIGIN_Y) / STEP_Y);
    }

    public static double x(int i) {
        return ORIGIN_X + i * STEP_X;
    }

    public static double y(int j) {
        return ORIGIN_Y + j * STEP_Y;
    }

    static int opposite(int dir) {
        return (dir + 2) & 3;
    }

    /** a connector: the node right in front of it and the direction pointing away from it (out of the box / part) */
    public record Pin(int i, int j, int out) {
    }

    /** one belt from a source pin to a target pin */
    public record Request(int id, Pin from, Pin to) {
    }

    /** a route: the corners in px from the source pin node to the target pin node; clean = keeps every rule */
    public record Route(List<double[]> points, double cost, boolean clean) {
    }

    /** a box nothing may run through (px, the nodes strictly inside are blocked) */
    public record Box(double x1, double y1, double x2, double y2) {
    }

    // ---------- Grid ----------

    static final class Grid {
        final int i0;
        final int j0;
        final int nx;
        final int ny;
        final boolean[] blocked;
        final boolean[] reserved;   // connectors / part sides: only the belt that starts / ends there may use them
        final int[] edgeH;          // belts on the lane node -> node + 1
        final int[] edgeV;          // belts on the lane node -> node + nx
        final int[] straightH;      // belts going straight through a node, horizontal / vertical
        final int[] straightV;
        final int[] turns;          // belts turning / starting / ending on a node
        final float[] histNode;
        final float[] histH;
        final float[] histV;
        // A* work arrays (a stamp marks the entries of the current search: no clearing per belt)
        final double[] cost;
        final int[] prev;
        final int[] stamp;
        int run;

        Grid(int i0, int j0, int nx, int ny) {
            this.i0 = i0;
            this.j0 = j0;
            this.nx = nx;
            this.ny = ny;
            int n = nx * ny;
            blocked = new boolean[n];
            reserved = new boolean[n];
            edgeH = new int[n];
            edgeV = new int[n];
            straightH = new int[n];
            straightV = new int[n];
            turns = new int[n];
            histNode = new float[n];
            histH = new float[n];
            histV = new float[n];
            cost = new double[n * 4];
            prev = new int[n * 4];
            stamp = new int[n * 4];
        }

        int node(int i, int j) {
            int a = i - i0;
            int b = j - j0;
            return a < 0 || b < 0 || a >= nx || b >= ny ? -1 : b * nx + a;
        }

        int users(int n) {
            return straightH[n] + straightV[n] + turns[n];
        }

        boolean nodeConflict(int n) {
            int total = users(n);
            return total > 1 && !(turns[n] == 0 && straightH[n] <= 1 && straightV[n] <= 1);
        }
    }

    /** the grid around the boxes and pins, with a margin of free lanes around everything */
    static Grid grid(List<Box> boxes, List<Pin> reserved, List<Request> requests) {
        int minI = Integer.MAX_VALUE;
        int minJ = Integer.MAX_VALUE;
        int maxI = Integer.MIN_VALUE;
        int maxJ = Integer.MIN_VALUE;
        for (Box b : boxes) {
            minI = Math.min(minI, nodeI(b.x1()));
            minJ = Math.min(minJ, nodeJ(b.y1()));
            maxI = Math.max(maxI, nodeI(b.x2()));
            maxJ = Math.max(maxJ, nodeJ(b.y2()));
        }
        List<Pin> pins = new ArrayList<>(reserved);
        requests.forEach(r -> {
            pins.add(r.from());
            pins.add(r.to());
        });
        for (Pin p : pins) {
            minI = Math.min(minI, p.i());
            minJ = Math.min(minJ, p.j());
            maxI = Math.max(maxI, p.i());
            maxJ = Math.max(maxJ, p.j());
        }
        if (minI > maxI) {
            minI = maxI = minJ = maxJ = 0;
        }
        int margin = 10;
        Grid g = new Grid(minI - margin, minJ - margin, maxI - minI + 2 * margin + 1, maxJ - minJ + 2 * margin + 1);
        for (Box b : boxes) {
            int a1 = (int) Math.floor((b.x1() - ORIGIN_X) / STEP_X) + 1;
            int a2 = (int) Math.ceil((b.x2() - ORIGIN_X) / STEP_X) - 1;
            int c1 = (int) Math.floor((b.y1() - ORIGIN_Y) / STEP_Y) + 1;
            int c2 = (int) Math.ceil((b.y2() - ORIGIN_Y) / STEP_Y) - 1;
            for (int j = c1; j <= c2; j++) {
                for (int i = a1; i <= a2; i++) {
                    int n = g.node(i, j);
                    if (n >= 0) {
                        g.blocked[n] = true;
                    }
                }
            }
        }
        for (Pin p : pins) {
            int n = g.node(p.i(), p.j());
            if (n >= 0) {
                g.reserved[n] = true;
                g.blocked[n] = false;
            }
        }
        return g;
    }

    // ---------- Paths ----------

    /** a found way: states (node * 4 + direction it is travelled in) from source to target, + its cost */
    record Path(int[] states, double cost, boolean clean) {
    }

    static void add(Grid g, Path p, int sign) {
        int[] s = p.states();
        for (int k = 0; k < s.length; k++) {
            int n = s[k] >> 2;
            int in = s[k] & 3;
            if (k == 0 || k == s.length - 1) {
                g.turns[n] += sign;
            } else {
                int out = s[k + 1] & 3;
                if (in != out) {
                    g.turns[n] += sign;
                } else if (in == RIGHT || in == LEFT) {
                    g.straightH[n] += sign;
                } else {
                    g.straightV[n] += sign;
                }
            }
            if (k + 1 < s.length) {
                int m = s[k + 1] >> 2;
                int d = s[k + 1] & 3;
                if (d == RIGHT || d == LEFT) {
                    g.edgeH[Math.min(n, m)] += sign;
                } else {
                    g.edgeV[Math.min(n, m)] += sign;
                }
            }
        }
    }

    /** true if the path breaks a rule with what is on the grid (its own use included) */
    static boolean conflicts(Grid g, Path p) {
        int[] s = p.states();
        for (int k = 0; k < s.length; k++) {
            int n = s[k] >> 2;
            if (g.nodeConflict(n) || g.blocked[n]) {
                return true;
            }
            if (k + 1 < s.length) {
                int m = s[k + 1] >> 2;
                int d = s[k + 1] & 3;
                int use = d == RIGHT || d == LEFT ? g.edgeH[Math.min(n, m)] : g.edgeV[Math.min(n, m)];
                if (use > 1) {
                    return true;
                }
            }
        }
        return false;
    }

    static void addHistory(Grid g, Path p) {
        int[] s = p.states();
        for (int k = 0; k < s.length; k++) {
            int n = s[k] >> 2;
            if (g.nodeConflict(n)) {
                g.histNode[n] += 1;
            }
            if (k + 1 < s.length) {
                int m = s[k + 1] >> 2;
                int d = s[k + 1] & 3;
                if (d == RIGHT || d == LEFT) {
                    if (g.edgeH[Math.min(n, m)] > 1) {
                        g.histH[Math.min(n, m)] += 1;
                    }
                } else if (g.edgeV[Math.min(n, m)] > 1) {
                    g.histV[Math.min(n, m)] += 1;
                }
            }
        }
    }

    /** the cheapest way for one belt with the others as they are on the grid; null = no way at all */
    static Path find(Grid g, Request r, double pressure) {
        return find(g, r, pressure, false);
    }

    // quick: only the clean searches (for comparing candidates: a belt without a clean way just costs a lot)
    static Path find(Grid g, Request r, double pressure, boolean quick) {
        int s = g.node(r.from().i(), r.from().j());
        int t = g.node(r.to().i(), r.to().j());
        if (s < 0 || t < 0) {
            return null;
        }
        int startDir = r.from().out();
        int arriveDir = opposite(r.to().out());
        if (s == t) {
            // the target connector is right in front of the source (a part right below a machine output)
            return new Path(new int[]{s * 4 + startDir}, 0, startDir == arriveDir);
        }
        int si = s % g.nx;
        int sj = s / g.nx;
        int ti = t % g.nx;
        int tj = t / g.nx;
        // around the ends first, then wider, through boxes / connectors only when there is no other way
        Path p = null;
        for (int[] step : new int[][]{{WINDOW, 60_000, 0}, {3 * WINDOW, 200_000, 0}, {3 * WINDOW, 200_000, 1}, {100_000, MAX_EXPANDED, 1}}) {
            int w = step[0];
            int[] window = {Math.max(0, Math.min(si, ti) - w), Math.max(0, Math.min(sj, tj) - w),
                    Math.min(g.nx - 1, Math.max(si, ti) + w), Math.min(g.ny - 1, Math.max(sj, tj) + w)};
            if (quick && step[2] == 1) {
                break;
            }
            p = search(g, s, startDir, t, arriveDir, pressure, step[2] == 1, window, step[1]);
            if (p != null) {
                break;
            }
        }
        return p;
    }

    private static Path search(Grid g, int s, int sd, int t, int td, double pressure, boolean throughBoxes, int[] window,
                               int maxExpanded) {
        int run = ++g.run;
        if (run == Integer.MAX_VALUE) {
            Arrays.fill(g.stamp, 0);
            g.run = run = 1;
        }
        int ti = t % g.nx;
        int tj = t / g.nx;
        Heap heap = new Heap();
        int s0 = s * 4 + sd;
        g.stamp[s0] = run;
        g.cost[s0] = 0;
        g.prev[s0] = -1;
        heap.push(s0, heuristic(s % g.nx, s / g.nx, ti, tj));
        int found = -1;
        int expanded = 0;
        while (heap.size() > 0) {
            double prio = heap.topPriority();
            int st = heap.pop();
            int n = st >> 2;
            int d = st & 3;
            double base = g.cost[st];
            if (prio > base + heuristic(n % g.nx, n / g.nx, ti, tj) + 1e-6) {
                continue;  // stale entry
            }
            if (n == t) {
                found = st;
                break;
            }
            if (++expanded > maxExpanded) {
                return null;
            }
            int i = n % g.nx;
            int j = n / g.nx;
            boolean start = n == s;
            for (int nd = 0; nd < 4; nd++) {
                if (nd == opposite(d) || (start && nd != d)) {
                    continue;  // no u-turn, out of the connector straight
                }
                int ni = i + DI[nd];
                int nj = j + DJ[nd];
                if (ni < window[0] || nj < window[1] || ni > window[2] || nj > window[3]) {
                    continue;
                }
                int nn = nj * g.nx + ni;
                boolean reservedStep = g.reserved[nn] && nn != t;
                if (reservedStep && !throughBoxes) {
                    continue;  // another connector / part side
                }
                if (nn == t && nd != td) {
                    continue;  // into the connector straight
                }
                boolean horizontal = nd == RIGHT || nd == LEFT;
                double c = base + (horizontal ? STEP_X : STEP_Y);
                if (g.blocked[nn] && nn != t) {
                    if (!throughBoxes) {
                        continue;
                    }
                    c += BLOCKED;
                }
                if (reservedStep) {
                    c += BLOCKED;
                }
                // the spot we leave: start / turn / straight through
                if (start) {
                    c += NODE_PENALTY * pressure * g.users(n) + HISTORY * g.histNode[n];
                } else if (nd != d) {
                    c += BEND + NODE_PENALTY * pressure * g.users(n) + HISTORY * g.histNode[n];
                } else {
                    int same = horizontal ? g.straightH[n] : g.straightV[n];
                    int across = horizontal ? g.straightV[n] : g.straightH[n];
                    if (same + g.turns[n] > 0) {
                        c += NODE_PENALTY * pressure * (same + g.turns[n]) + HISTORY * g.histNode[n];
                    } else if (across > 0) {
                        c += CROSS;
                    }
                }
                int e = Math.min(n, nn);
                int use = horizontal ? g.edgeH[e] : g.edgeV[e];
                c += EDGE_PENALTY * pressure * use + HISTORY * (horizontal ? g.histH[e] : g.histV[e]);
                if (nn == t) {
                    c += NODE_PENALTY * pressure * g.users(nn);
                }
                int ns = nn * 4 + nd;
                if (g.stamp[ns] != run || c < g.cost[ns] - 1e-9) {
                    g.stamp[ns] = run;
                    g.cost[ns] = c;
                    g.prev[ns] = st;
                    heap.push(ns, c + heuristic(ni, nj, ti, tj));
                }
            }
        }
        if (found < 0) {
            return null;
        }
        int length = 0;
        for (int st = found; st >= 0; st = g.prev[st]) {
            length++;
        }
        int[] states = new int[length];
        int k = length;
        for (int st = found; st >= 0; st = g.prev[st]) {
            states[--k] = st;
        }
        return new Path(states, g.cost[found], !throughBoxes);
    }

    private static double heuristic(int i, int j, int ti, int tj) {
        return Math.abs(i - ti) * STEP_X + Math.abs(j - tj) * STEP_Y + (i != ti && j != tj ? BEND : 0);
    }

    // ---------- All belts together ----------

    /** routes of all requests (index like the list); null where there was no way at all or the time ran out */
    static final class Session {
        final Grid grid;
        final Request[] requests;
        final Path[] paths;

        Session(Grid grid, List<Request> requests) {
            this.grid = grid;
            this.requests = requests.toArray(new Request[0]);
            this.paths = new Path[requests.size()];
        }

        /** negotiated congestion: route, rip up what breaks a rule, route again with higher pressure */
        void negotiate(long deadline) {
            Integer[] order = new Integer[requests.length];
            for (int k = 0; k < order.length; k++) {
                order[k] = k;
            }
            // short belts first: they have the fewest ways to go
            Arrays.sort(order, (a, b) -> Integer.compare(span(requests[a]), span(requests[b])));
            boolean[] redo = new boolean[requests.length];
            Arrays.fill(redo, true);
            for (int round = 0; round < ROUNDS; round++) {
                double pressure = Math.pow(1.8, round);
                for (int k : order) {
                    if (!redo[k]) {
                        continue;
                    }
                    reroute(k, pressure);
                    if (System.nanoTime() > deadline) {
                        return;
                    }
                }
                boolean any = false;
                Arrays.fill(redo, false);
                for (int k = 0; k < paths.length; k++) {
                    if (paths[k] != null && conflicts(grid, paths[k])) {
                        redo[k] = true;
                        any = true;
                    }
                }
                if (!any) {
                    return;
                }
                for (int k = 0; k < paths.length; k++) {
                    if (redo[k]) {
                        addHistory(grid, paths[k]);
                    }
                }
            }
        }

        /** takes the belt off the grid and lays it again with the others as they are; returns its new cost */
        double reroute(int k, double pressure) {
            return reroute(k, pressure, false);
        }

        double reroute(int k, double pressure, boolean quick) {
            if (paths[k] != null) {
                add(grid, paths[k], -1);
            }
            paths[k] = find(grid, requests[k], pressure, quick);
            if (paths[k] != null) {
                add(grid, paths[k], 1);
                return paths[k].cost();
            }
            return 5000;
        }

        void remove(int k) {
            if (paths[k] != null) {
                add(grid, paths[k], -1);
                paths[k] = null;
            }
        }

        void put(int k, Path p) {
            remove(k);
            paths[k] = p;
            if (p != null) {
                add(grid, p, 1);
            }
        }

        /** px corners of a path */
        Route route(int k) {
            Path p = paths[k];
            if (p == null) {
                return null;
            }
            List<double[]> pts = new ArrayList<>();
            int[] s = p.states();
            for (int m = 0; m < s.length; m++) {
                int n = s[m] >> 2;
                double[] pt = {x(n % grid.nx + grid.i0), y(n / grid.nx + grid.j0)};
                if (pts.size() >= 2) {
                    double[] a = pts.get(pts.size() - 2);
                    double[] b = pts.getLast();
                    if ((a[0] == b[0] && b[0] == pt[0]) || (a[1] == b[1] && b[1] == pt[1])) {
                        pts.set(pts.size() - 1, pt);
                        continue;
                    }
                }
                pts.add(pt);
            }
            if (pts.size() == 1) {
                pts.add(pts.getFirst().clone());
            }
            return new Route(pts, p.cost(), p.clean() && !conflicts(grid, p));
        }
    }

    /** cost above the straight distance (detours, corners, rule breaks) */
    static double excess(Request r, Path p) {
        if (p == null) {
            return 5000;
        }
        return p.cost() - Math.abs(r.from().i() - r.to().i()) * STEP_X - Math.abs(r.from().j() - r.to().j()) * STEP_Y;
    }

    static int span(Request r) {
        return Math.abs(r.from().i() - r.to().i()) + Math.abs(r.from().j() - r.to().j());
    }

    /** routes every request (key = request id); belts without a way are left out */
    public static java.util.Map<Integer, Route> route(List<Box> boxes, List<Pin> reserved, List<Request> requests, long millis) {
        Session session = new Session(grid(boxes, reserved, requests), requests);
        session.negotiate(System.nanoTime() + millis * 1_000_000L);
        java.util.Map<Integer, Route> result = new java.util.HashMap<>();
        for (int k = 0; k < requests.size(); k++) {
            Route r = session.route(k);
            if (r != null) {
                result.put(requests.get(k).id(), r);
            }
        }
        return result;
    }

    // ---------- Heap ----------

    private static final class Heap {
        private int[] keys = new int[256];
        private double[] prio = new double[256];
        private int size;

        int size() {
            return size;
        }

        double topPriority() {
            return prio[0];
        }

        void push(int key, double p) {
            if (size == keys.length) {
                keys = Arrays.copyOf(keys, size * 2);
                prio = Arrays.copyOf(prio, size * 2);
            }
            int i = size++;
            while (i > 0) {
                int parent = (i - 1) >> 1;
                if (prio[parent] <= p) {
                    break;
                }
                keys[i] = keys[parent];
                prio[i] = prio[parent];
                i = parent;
            }
            keys[i] = key;
            prio[i] = p;
        }

        int pop() {
            int top = keys[0];
            int lastK = keys[--size];
            double lastP = prio[size];
            int i = 0;
            while (true) {
                int l = 2 * i + 1;
                if (l >= size) {
                    break;
                }
                int m = l + 1 < size && prio[l + 1] < prio[l] ? l + 1 : l;
                if (prio[m] >= lastP) {
                    break;
                }
                keys[i] = keys[m];
                prio[i] = prio[m];
                i = m;
            }
            keys[i] = lastK;
            prio[i] = lastP;
            return top;
        }
    }
}

package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.SUB_HEIGHT;
import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.SUB_WIDTH;

/**
 * Tidies the splitters / mergers / junctions the builder laid (user 2026-12-01: "routes at the wrong places, extra
 * pipe length and clutter"). Every part tries the free sub cells around it (and the ones right above / below the
 * connectors it serves), all four directions and which of its equal sides each belt uses (splitter outputs, merger
 * inputs, junction inputs / outputs, the two priority sides of an overflow splitter) and keeps the cheapest one.
 * Cost of a belt = estimated route: length + bends + going back (a belt that leaves a part away from where it goes
 * has to turn around it) + running through a machine. Only the drawing / place changes, never what is connected.
 */
final class LogisticsTidy {

    private static final String[] CLOCKWISE = {"L", "T", "R", "B"};
    private static final double[][] DIRECTION = {{-1, 0}, {0, -1}, {1, 0}, {0, 1}};
    private static final double BEND = 25;
    private static final double TURN_BACK = 90;
    private static final double THROUGH_MACHINE = 160;
    private static final double THROUGH_PART = 30;
    private static final double MOVE = 4;          // per sub cell: only move when it really helps
    private static final double TURN = 20;         // turning / swapping sides only when it clearly helps
    private static final double MACHINE_HEIGHT = LogisticsGrid.MACHINE_ROWS * SUB_HEIGHT;
    // a guard only: normally every round finishes long before (the result must not depend on how busy the server is)
    private static final long MAX_NANOS = 2_000_000_000L;

    static boolean REFINE = true;  // off only in the quality test (before / after)

    private LogisticsTidy() {
    }

    // sides of a part type that are interchangeable (a belt may move to any of them)
    private static List<List<String>> groups(PartType type) {
        return switch (type) {
            case SPLITTER -> List.of(List.of("L"), List.of("T", "R", "B"));
            case OVERFLOW_SPLITTER -> List.of(List.of("L"), List.of("T", "B"), List.of("R"));
            case MERGER -> List.of(List.of("L", "T", "B"), List.of("R"));
            case JUNCTION -> List.of(List.of("L", "T"), List.of("R", "B"));
        };
    }

    static void tidy(Factory factory, GameSettings settings) {
        tidy(factory, settings, null);
    }

    // only: the parts that may move / turn (sections laid again, the others stay as they are), null = all
    static void tidy(Factory factory, GameSettings settings, Set<Integer> only) {
        Logistics lx = factory.getLogistics();
        if (lx == null || lx.getParts().isEmpty() || (only != null && only.isEmpty())) {
            return;
        }
        Run run = new Run(factory, lx, settings);
        run.only = only;
        run.run();
    }

    private static final class Run {
        final Factory factory;
        final Logistics lx;
        final GameSettings settings;
        final Set<String> machineCells = new HashSet<>();
        final Map<String, Integer> partAt = new HashMap<>();  // sub cell -> part id
        final Set<Long> machineKeys = new HashSet<>();
        final Set<Long> partKeys = new HashSet<>();
        final Map<Integer, List<Integer>> beltsOf = new HashMap<>();
        final Map<Integer, Part> parts = new HashMap<>();
        final Map<Integer, List<String>> handles = new HashMap<>();  // machine id -> inputs / outputs cache
        double top;
        double bottom;
        Set<Integer> only;  // parts that may change, null = all

        Run(Factory factory, Logistics lx, GameSettings settings) {
            this.factory = factory;
            this.lx = lx;
            this.settings = settings;
        }

        void run() {
            top = Double.MAX_VALUE;
            bottom = -Double.MAX_VALUE;
            for (FactoryMachine m : factory.getMachines()) {
                machineCells.addAll(LogisticsGrid.subCells(m));
                for (int i = 0; i < LogisticsGrid.subColumns(m); i++) {
                    for (int j = 0; j < LogisticsGrid.MACHINE_ROWS; j++) {
                        machineKeys.add(key(Math.round(m.getX() / SUB_WIDTH) + i, Math.round(m.getY() / SUB_HEIGHT) + j));
                    }
                }
                top = Math.min(top, m.getY());
                bottom = Math.max(bottom, m.getY() + MACHINE_HEIGHT);
            }
            for (Part p : lx.getParts()) {
                parts.put(p.getId(), p);
                partAt.put(LogisticsGrid.subCell(p.getX(), p.getY()), p.getId());
                partKeys.add(key(Math.round(p.getX() / SUB_WIDTH), Math.round(p.getY() / SUB_HEIGHT)));
                top = Math.min(top, p.getY());
                bottom = Math.max(bottom, p.getY() + SUB_HEIGHT);
            }
            top -= SUB_HEIGHT;
            bottom += SUB_HEIGHT;
            for (int i = 0; i < lx.getBelts().size(); i++) {
                Belt b = lx.getBelts().get(i);
                if (b.from().kind() == End.Kind.PART) {
                    beltsOf.computeIfAbsent(b.from().id(), k -> new ArrayList<>()).add(i);
                }
                if (b.to().kind() == End.Kind.PART && !(b.from().kind() == End.Kind.PART && b.from().id() == b.to().id())) {
                    beltsOf.computeIfAbsent(b.to().id(), k -> new ArrayList<>()).add(i);
                }
            }
            long deadline = System.nanoTime() + MAX_NANOS;
            for (int round = 0; round < 4 && System.nanoTime() < deadline; round++) {
                boolean changed = false;
                for (Part p : lx.getParts()) {
                    if (System.nanoTime() > deadline) {
                        break;
                    }
                    if (!movable(p)) {
                        continue;
                    }
                    changed |= improve(p);
                }
                if (!changed) {
                    break;
                }
            }
            // two parts right next to each other (e.g. a merge junction above the junction of the machine): the belt
            // between them is only straight when both turn at once, which one part alone never finds
            for (int i = 0; i < lx.getBelts().size() && System.nanoTime() < deadline; i++) {
                Belt b = lx.getBelts().get(i);
                if (b.from().kind() == End.Kind.PART && b.to().kind() == End.Kind.PART && b.from().id() != b.to().id()) {
                    Part p = parts.get(b.from().id());
                    Part q = parts.get(b.to().id());
                    // stacked (one above the other): in a row the single steps already find the straight line
                    if (Math.abs(p.getX() - q.getX()) <= SUB_WIDTH && Math.abs(p.getY() - q.getY()) >= SUB_HEIGHT - 1
                            && Math.abs(p.getY() - q.getY()) <= 2 * SUB_HEIGHT && movable(p) && movable(q)) {
                        pair(p, q);
                    }
                }
            }
            // not above the logistics limit of the app (such factories stay simple there, only the tests build them)
            int machines = factory.getMachines().stream().mapToInt(FactoryMachine::getQuantity).sum();
            if (REFINE && machines <= de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_LOGISTICS_MACHINES) {
                refine(deadline);
            }
        }

        // ---------- Turned by the real routes (user 2026-12-01: "the rotation of splitters and mergers is fucked") ----------
        // The estimate above only knows straight L shapes; here every part is tried again with the belts really routed
        // (LogisticsRouter, the same routes the page draws): all belts of the factory are laid, then per part the best
        // directions / sides (the estimate picks the candidates) are found by taking its belts off and laying them
        // again for each candidate with everything else in place. A belt that would have to break a rule (on top of
        // another one, a corner on another belt, through a box) costs a lot, so parts turn to where their belts fit.
        private static final int CANDIDATES = 6;
        private static final int PAIR_CANDIDATES = 3;
        private static final double PRESSURE = 4;

        void refine(long deadline) {
            LogisticsSimulation.Result result = LogisticsSimulation.run(factory, settings);
            LogisticsRoutes.Drawing drawing = LogisticsRoutes.drawing(lx, result, LogisticsRoutes.shownFromFlow(lx, result));
            LogisticsRoutes.Input input = new LogisticsRoutes.Input(factory, settings, drawing);
            if (input.requests.isEmpty()) {
                return;
            }
            LogisticsRouter.Session session = new LogisticsRouter.Session(
                    LogisticsRouter.grid(input.boxes, input.reserved, input.requests), input.requests);
            session.negotiate(Math.min(deadline, System.nanoTime() + 600_000_000L));
            // requests at each part
            Map<Integer, List<Integer>> requestsOf = new HashMap<>();
            for (int r = 0; r < input.requests.size(); r++) {
                LogisticsRoutes.Drawn d = drawing.belts().get(input.drawnIndex.get(r));
                End a = lx.getBelts().get(d.from()).from();
                End b = lx.getBelts().get(d.to()).to();
                for (End e : new End[]{a, b}) {
                    if (e.kind() == End.Kind.PART && input.parts.containsKey(e.id())) {
                        List<Integer> list = requestsOf.computeIfAbsent(e.id(), k -> new ArrayList<>());
                        if (!list.contains(r)) {
                            list.add(r);
                        }
                    }
                }
            }
            for (int round = 0; round < 4; round++) {
                // worst parts first; a part whose belts all run straight / with at most two corners and keep every
                // rule is left as it is. Rounds 0 / 2: each part alone, rounds 1 / 3: with each part it is wired to
                // (two parts next to each other often only fit when both turn)
                List<Part> todo = new ArrayList<>(bad(requestsOf, session, input));
                todo.removeIf(x -> !movable(x));
                boolean changed = false;
                for (Part p : todo) {
                    if (System.nanoTime() > deadline) {
                        return;
                    }
                    if (round % 2 == 0) {
                        changed |= refineGroup(List.of(p), CANDIDATES, session, input, requestsOf);
                        continue;
                    }
                    for (Part q : neighbours(p, input)) {
                        if (System.nanoTime() > deadline) {
                            return;
                        }
                        if (!movable(q)) {
                            continue;
                        }
                        changed |= refineGroup(List.of(p, q), PAIR_CANDIDATES, session, input, requestsOf);
                    }
                }
                if (!changed && round > 0) {
                    return;
                }
            }
        }

        boolean movable(Part p) {
            return only == null || only.contains(p.getId());
        }

        // parts whose belts are not ideal yet, worst first
        List<Part> bad(Map<Integer, List<Integer>> requestsOf, LogisticsRouter.Session session, LogisticsRoutes.Input input) {
            List<Part> todo = new ArrayList<>();
            Map<Integer, Double> bad = new HashMap<>();
            for (Part p : lx.getParts()) {
                List<Integer> reqs = requestsOf.get(p.getId());
                if (reqs == null || !input.parts.containsKey(p.getId())) {
                    continue;
                }
                double sum = 0;
                boolean dirty = false;
                for (int r : reqs) {
                    LogisticsRouter.Path path = session.paths[r];
                    sum += LogisticsRouter.excess(session.requests[r], path);
                    dirty |= path == null || !path.clean() || LogisticsRouter.conflicts(session.grid, path);
                }
                if (dirty || sum > 2 * LogisticsRouter.BEND + 1) {
                    todo.add(p);
                    bad.put(p.getId(), sum + (dirty ? 10_000 : 0));
                }
            }
            todo.sort(java.util.Comparator.comparingDouble(p -> -bad.get(p.getId())));
            return todo;
        }

        // drawn parts wired to this one
        List<Part> neighbours(Part p, LogisticsRoutes.Input input) {
            List<Part> list = new ArrayList<>();
            for (int i : beltsOf.getOrDefault(p.getId(), List.of())) {
                Belt b = lx.getBelts().get(i);
                for (End e : new End[]{b.from(), b.to()}) {
                    // only parts close by: far apart, turning one does not change the other one's way
                    Part q = e.kind() == End.Kind.PART ? input.parts.get(e.id()) : null;
                    if (q != null && q != p && !list.contains(q) && Math.abs(q.getX() - p.getX()) <= 2.5 * SUB_WIDTH
                            && Math.abs(q.getY() - p.getY()) <= 2.5 * SUB_HEIGHT) {
                        list.add(q);
                    }
                }
            }
            return list;
        }

        record Option(int rotation, List<Belt> belts, double estimate) {
        }

        // the k best directions / sides of a part by the estimate (others as they are), the current one first
        List<Option> options(Part p, int k) {
            List<Integer> mine = beltsOf.getOrDefault(p.getId(), List.of());
            int r0 = p.getRotation();
            List<Belt> before = new ArrayList<>();
            mine.forEach(i -> before.add(lx.getBelts().get(i)));
            List<Option> all = new ArrayList<>();
            for (List<Belt> a : assignments(p, mine)) {
                for (int r = 0; r < 4; r++) {
                    p.setRotation(r);
                    apply(mine, a, p.getId());
                    if (r != r0 || !sameSides(mine, before, p.getId())) {
                        all.add(new Option(r, a, cost(mine)));
                    }
                }
            }
            p.setRotation(r0);
            apply(mine, before, p.getId());
            all.sort(java.util.Comparator.comparingDouble(Option::estimate));
            List<Option> result = new ArrayList<>(all.subList(0, Math.min(k - 1, all.size())));
            result.addFirst(new Option(r0, before, 0));
            return result;
        }

        boolean sameSides(List<Integer> mine, List<Belt> other, int part) {
            for (int k = 0; k < mine.size(); k++) {
                if (!side(lx.getBelts().get(mine.get(k)), part).equals(side(other.get(k), part))) {
                    return false;
                }
            }
            return true;
        }

        // the best combination of directions / sides of a few parts together, by their belts really routed
        boolean refineGroup(List<Part> group, int k, LogisticsRouter.Session session, LogisticsRoutes.Input input,
                            Map<Integer, List<Integer>> requestsOf) {
            List<List<Option>> opts = new ArrayList<>();
            List<Integer> reqs = new ArrayList<>();
            List<Integer> belts = new ArrayList<>();
            for (Part p : group) {
                opts.add(options(p, k));
                requestsOf.getOrDefault(p.getId(), List.of()).stream().filter(r -> !reqs.contains(r)).forEach(reqs::add);
                beltsOf.getOrDefault(p.getId(), List.of()).stream().filter(b -> !belts.contains(b)).forEach(belts::add);
            }
            int[] index = new int[group.size()];
            int[] bestIndex = null;
            double best = Double.MAX_VALUE;
            LogisticsRouter.Path[] keep = new LogisticsRouter.Path[reqs.size()];
            LogisticsRouter.Request[] keepReq = new LogisticsRouter.Request[reqs.size()];
            while (true) {
                int changedParts = 0;
                for (int g = 0; g < group.size(); g++) {
                    Option o = opts.get(g).get(index[g]);
                    group.get(g).setRotation(o.rotation());
                    apply(beltsOf.getOrDefault(group.get(g).getId(), List.of()), o.belts(), group.get(g).getId());
                    changedParts += index[g] == 0 ? 0 : 1;
                }
                reqs.forEach(session::remove);
                for (int r : reqs) {
                    session.requests[r] = input.request(input.drawnIndex.get(r));
                }
                double total = TURN * changedParts;
                // longer belts first: they have more ways, the short ones fill in around them afterwards
                List<Integer> order = new ArrayList<>(reqs);
                order.sort(java.util.Comparator.comparingInt(r -> -LogisticsRouter.span(session.requests[r])));
                for (int r : order) {
                    total += session.reroute(r, PRESSURE, true);
                }
                // belts to / from a port are not routed: their estimate
                for (int i : belts) {
                    Belt b = lx.getBelts().get(i);
                    if (b.from().kind() == End.Kind.PORT || b.to().kind() == End.Kind.PORT) {
                        total += (b.to().kind() == End.Kind.PORT && b.from().kind() == End.Kind.PART ? 0.25 : 1) * beltCost(b);
                    }
                }
                if (total < best - 0.01) {
                    best = total;
                    bestIndex = index.clone();
                    for (int r = 0; r < reqs.size(); r++) {
                        keep[r] = session.paths[reqs.get(r)];
                        keepReq[r] = session.requests[reqs.get(r)];
                    }
                }
                // next combination
                int g = 0;
                while (g < group.size() && ++index[g] == opts.get(g).size()) {
                    index[g] = 0;
                    g++;
                }
                if (g == group.size()) {
                    break;
                }
            }
            boolean changed = false;
            for (int g = 0; g < group.size(); g++) {
                Option o = opts.get(g).get(bestIndex[g]);
                group.get(g).setRotation(o.rotation());
                apply(beltsOf.getOrDefault(group.get(g).getId(), List.of()), o.belts(), group.get(g).getId());
                changed |= bestIndex[g] != 0;
            }
            for (int r = 0; r < reqs.size(); r++) {
                session.requests[reqs.get(r)] = keepReq[r];
                session.put(reqs.get(r), keep[r]);
            }
            return changed;
        }

        // the best directions / sides of two parts together (places stay)
        void pair(Part p, Part q) {
            List<Integer> pm = beltsOf.getOrDefault(p.getId(), List.of());
            List<Integer> qm = beltsOf.getOrDefault(q.getId(), List.of());
            List<Integer> all = new ArrayList<>(pm);
            qm.stream().filter(i -> !all.contains(i)).forEach(all::add);
            List<Belt> before = new ArrayList<>();
            all.forEach(i -> before.add(lx.getBelts().get(i)));
            int rp0 = p.getRotation();
            int rq0 = q.getRotation();
            List<List<Belt>> ap = assignments(p, pm);
            List<List<Belt>> aq = assignments(q, qm);
            double best = cost(all);
            int bestP = rp0;
            int bestQ = rq0;
            List<Belt> bestBelts = before;
            for (int rp = 0; rp < 4; rp++) {
                for (List<Belt> a : ap) {
                    for (int rq = 0; rq < 4; rq++) {
                        for (List<Belt> c : aq) {
                            for (int k = 0; k < all.size(); k++) {
                                lx.getBelts().set(all.get(k), before.get(k));
                            }
                            apply(pm, a, p.getId());
                            apply(qm, c, q.getId());
                            p.setRotation(rp);
                            q.setRotation(rq);
                            List<Belt> now = new ArrayList<>();
                            all.forEach(i -> now.add(lx.getBelts().get(i)));
                            double cost = cost(all) + (rp == rp0 && rq == rq0 && now.equals(before) ? 0 : 2 * TURN);
                            if (cost < best - 0.01) {
                                best = cost;
                                bestP = rp;
                                bestQ = rq;
                                bestBelts = now;
                            }
                        }
                    }
                }
            }
            p.setRotation(bestP);
            q.setRotation(bestQ);
            for (int k = 0; k < all.size(); k++) {
                lx.getBelts().set(all.get(k), bestBelts.get(k));
            }
        }

        // puts the sides of one part from an assignment onto the current belts (the other end stays as it is)
        void apply(List<Integer> mine, List<Belt> assignment, int part) {
            for (int k = 0; k < mine.size(); k++) {
                Belt current = lx.getBelts().get(mine.get(k));
                Belt chosen = assignment.get(k);
                End from = current.from().kind() == End.Kind.PART && current.from().id() == part ? chosen.from() : current.from();
                End to = current.to().kind() == End.Kind.PART && current.to().id() == part ? chosen.to() : current.to();
                lx.getBelts().set(mine.get(k), new Belt(current.id(), from, to, current.tier(), current.limit()));
            }
        }

        // the best place / direction / sides for one part, the others stay; true if something changed
        boolean improve(Part p) {
            List<Integer> mine = beltsOf.getOrDefault(p.getId(), List.of());
            if (mine.isEmpty()) {
                return false;
            }
            double x0 = p.getX();
            double y0 = p.getY();
            int r0 = p.getRotation();
            List<Belt> before = new ArrayList<>();
            mine.forEach(i -> before.add(lx.getBelts().get(i)));
            double best = cost(mine) + 0;
            double bestX = x0;
            double bestY = y0;
            int bestR = r0;
            List<Belt> bestBelts = before;
            List<List<Belt>> assignments = assignments(p, mine);
            String own = LogisticsGrid.subCell(x0, y0);
            // a part right above / below the connector it serves (manifold) stays where the builder put it
            List<double[]> cells = anchored(p, mine) ? List.of(new double[]{x0, y0}) : candidates(p, mine);
            for (double[] cell : cells) {
                String key = LogisticsGrid.subCell(cell[0], cell[1]);
                if (!key.equals(own) && (machineCells.contains(key) || partAt.containsKey(key))) {
                    continue;
                }
                double move = MOVE * (Math.abs(cell[0] - x0) / SUB_WIDTH + Math.abs(cell[1] - y0) / SUB_HEIGHT);
                p.setX(cell[0]);
                p.setY(cell[1]);
                for (int r = 0; r < 4; r++) {
                    p.setRotation(r);
                    for (List<Belt> a : assignments) {
                        for (int k = 0; k < mine.size(); k++) {
                            lx.getBelts().set(mine.get(k), a.get(k));
                        }
                        double c = cost(mine) + move + (r == r0 && a.equals(before) ? 0 : TURN);
                        if (c < best - 0.01) {
                            best = c;
                            bestX = cell[0];
                            bestY = cell[1];
                            bestR = r;
                            bestBelts = a;
                        }
                    }
                }
            }
            p.setX(bestX);
            p.setY(bestY);
            p.setRotation(bestR);
            for (int k = 0; k < mine.size(); k++) {
                lx.getBelts().set(mine.get(k), bestBelts.get(k));
            }
            boolean changed = bestX != x0 || bestY != y0 || bestR != r0 || bestBelts != before;
            if (bestX != x0 || bestY != y0) {
                partAt.remove(own);
                partAt.put(LogisticsGrid.subCell(bestX, bestY), p.getId());
                partKeys.remove(key(Math.round(x0 / SUB_WIDTH), Math.round(y0 / SUB_HEIGHT)));
                partKeys.add(key(Math.round(bestX / SUB_WIDTH), Math.round(bestY / SUB_HEIGHT)));
            }
            return changed;
        }

        boolean anchored(Part p, List<Integer> mine) {
            double cx = p.getX() + SUB_WIDTH / 2.0;
            for (int i : mine) {
                Belt b = lx.getBelts().get(i);
                for (End e : new End[]{b.from(), b.to()}) {
                    if (e.kind() == End.Kind.MACHINE && Math.abs(anchor(e, e == b.from(), 0)[0] - cx) < 5) {
                        return true;
                    }
                }
            }
            return false;
        }

        // the cell itself, the cells around it, and the cells right above / below the connectors it serves
        List<double[]> candidates(Part p, List<Integer> mine) {
            List<double[]> list = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            List<Double> xs = new ArrayList<>();
            for (int dx = -3; dx <= 3; dx++) {
                xs.add(p.getX() + dx * SUB_WIDTH);
            }
            for (int i : mine) {
                Belt b = lx.getBelts().get(i);
                for (End e : new End[]{b.from(), b.to()}) {
                    if (e.kind() == End.Kind.MACHINE) {
                        double[] a = anchor(e, e == b.from(), 0);
                        xs.add(Math.round((a[0] - SUB_WIDTH / 2.0) / SUB_WIDTH) * (double) SUB_WIDTH);
                    }
                }
            }
            for (double x : xs) {
                for (int dy = -1; dy <= 1; dy++) {
                    double y = p.getY() + dy * SUB_HEIGHT;
                    if (seen.add(Math.round(x) + ":" + Math.round(y))) {
                        list.add(new double[]{x, y});
                    }
                }
            }
            return list;
        }

        // every way to put the belts of the part on its sides (only among interchangeable sides)
        List<List<Belt>> assignments(Part p, List<Integer> mine) {
            List<List<String>> groups = groups(p.getType());
            if (p.getType() == PartType.JUNCTION && mine.stream().map(i -> lx.getBelts().get(i)).noneMatch(b ->
                    b.from().kind() == End.Kind.PART && b.from().id() == p.getId() && b.to().kind() == End.Kind.MACHINE)) {
                // without a machine on it the junction fills B first (LogisticsSimulation): R and B are not the same
                // then (an overflow junction would send the line into its rest and the rest into the line)
                groups = List.of(List.of("L", "T"), List.of("R"), List.of("B"));
            }
            List<List<Belt>> result = new ArrayList<>();
            result.add(new ArrayList<>());
            List<Belt> current = new ArrayList<>();
            mine.forEach(i -> current.add(lx.getBelts().get(i)));
            for (List<String> group : groups) {
                // belts of this part on a side of the group
                List<Integer> members = new ArrayList<>();
                for (int k = 0; k < current.size(); k++) {
                    if (group.contains(side(current.get(k), p.getId()))) {
                        members.add(k);
                    }
                }
                List<List<String>> perms = new ArrayList<>();
                permute(group, members.size(), new ArrayList<>(), perms);
                List<List<Belt>> next = new ArrayList<>();
                for (List<Belt> partial : result) {
                    for (List<String> perm : perms) {
                        List<Belt> copy = partial.isEmpty() ? new ArrayList<>(current) : new ArrayList<>(partial);
                        for (int j = 0; j < members.size(); j++) {
                            int k = members.get(j);
                            copy.set(k, withSide(copy.get(k), p.getId(), perm.get(j)));
                        }
                        next.add(copy);
                    }
                }
                result = next;
            }
            return result;
        }

        static void permute(List<String> sides, int count, List<String> chosen, List<List<String>> out) {
            if (chosen.size() == count) {
                out.add(new ArrayList<>(chosen));
                return;
            }
            for (String s : sides) {
                if (!chosen.contains(s)) {
                    chosen.add(s);
                    permute(sides, count, chosen, out);
                    chosen.removeLast();
                }
            }
        }

        static String side(Belt b, int part) {
            if (b.from().kind() == End.Kind.PART && b.from().id() == part) {
                return b.from().handle();
            }
            return b.to().handle();
        }

        static Belt withSide(Belt b, int part, String side) {
            End from = b.from().kind() == End.Kind.PART && b.from().id() == part ? End.part(part, side) : b.from();
            End to = b.to().kind() == End.Kind.PART && b.to().id() == part ? End.part(part, side) : b.to();
            return new Belt(b.id(), from, to, b.tier(), b.limit());
        }

        double cost(List<Integer> mine) {
            double sum = 0;
            for (int i : mine) {
                Belt b = lx.getBelts().get(i);
                // safety overflows to the output port are usually empty (not drawn): they count less
                double weight = b.to().kind() == End.Kind.PORT && b.from().kind() == End.Kind.PART ? 0.25 : 1;
                sum += weight * beltCost(b);
            }
            return sum;
        }

        double beltCost(Belt b) {
            double[] a;
            double[] z;
            if (b.from().kind() == End.Kind.PORT) {
                z = anchor(b.to(), false, 0);
                a = anchor(b.from(), true, z[0]);
            } else {
                a = anchor(b.from(), true, 0);
                z = anchor(b.to(), false, a[0]);
            }
            double dx = z[0] - a[0];
            double dy = z[1] - a[1];
            double cost = Math.abs(dx) + Math.abs(dy);
            // leaving / arriving on the side facing away: around the part / machine
            if (a[2] * dx + a[3] * dy < -1) {
                cost += TURN_BACK;
            }
            if (-(z[2] * dx + z[3] * dy) < -1) {
                cost += TURN_BACK;
            }
            boolean aHorizontal = a[2] != 0;
            boolean zHorizontal = z[2] != 0;
            if (Math.abs(dx) > 1 && Math.abs(dy) > 1) {
                cost += aHorizontal == zHorizontal ? 2 * BEND : BEND;
            } else if (Math.abs(dx) <= 1 && Math.abs(dy) <= 1) {
                cost += 0;
            } else {
                boolean along = Math.abs(dx) > 1;  // straight line horizontal
                if (aHorizontal != along || zHorizontal != along) {
                    cost += 2 * BEND;
                }
            }
            // the two L shapes: the cheaper one through the fewest machines / parts
            double hv = obstacles(a[0], a[1], z[0], a[1]) + obstacles(z[0], a[1], z[0], z[1]);
            double vh = obstacles(a[0], a[1], a[0], z[1]) + obstacles(a[0], z[1], z[0], z[1]);
            return cost + Math.min(hv, vh);
        }

        // what a straight piece runs through (machine boxes, other parts): the sub cells along it
        double obstacles(double x0, double y0, double x1, double y1) {
            long start = key(cell(x0, SUB_WIDTH), cell(y0, SUB_HEIGHT));
            long end = key(cell(x1, SUB_WIDTH), cell(y1, SUB_HEIGHT));
            long c0;
            long c1;
            long r0;
            long r1;
            if (Math.abs(y0 - y1) < 0.5) {
                r0 = r1 = cell(y0, SUB_HEIGHT);
                c0 = cell(Math.min(x0, x1) + 3, SUB_WIDTH);
                c1 = cell(Math.max(x0, x1) - 3, SUB_WIDTH);
            } else {
                c0 = c1 = cell(x0, SUB_WIDTH);
                r0 = cell(Math.min(y0, y1) + 3, SUB_HEIGHT);
                r1 = cell(Math.max(y0, y1) - 3, SUB_HEIGHT);
            }
            boolean machine = false;
            int crossed = 0;
            for (long c = c0; c <= c1; c++) {
                for (long r = r0; r <= r1; r++) {
                    long k = key(c, r);
                    if (machineKeys.contains(k)) {
                        machine = true;
                    } else if (k != start && k != end && partKeys.contains(k)) {
                        crossed++;
                    }
                }
            }
            return (machine ? THROUGH_MACHINE : 0) + crossed * THROUGH_PART;
        }

        static long cell(double v, int size) {
            return (long) Math.floor(v / size);
        }

        static long key(long c, long r) {
            return (c << 32) ^ (r & 0xffffffffL);
        }

        // point + direction a belt leaves / enters an end: {x, y, dirX, dirY}
        double[] anchor(End e, boolean leaving, double otherX) {
            switch (e.kind()) {
                case PART -> {
                    Part p = parts.get(e.id());
                    int k = java.util.Arrays.asList(CLOCKWISE).indexOf(e.handle());
                    double[] d = DIRECTION[(Math.max(0, k) + p.getRotation()) % 4];
                    double cx = p.getX() + SUB_WIDTH / 2.0;
                    double cy = p.getY() + SUB_HEIGHT / 2.0;
                    return new double[]{cx + d[0] * 22, cy + d[1] * 22, d[0], d[1]};
                }
                case MACHINE -> {
                    FactoryMachine m = factory.getMachine(e.id());
                    if (m == null) {
                        return new double[]{otherX, top, 0, 1};
                    }
                    List<String> list = handles.computeIfAbsent(leaving ? e.id() : -1 - e.id(), k -> leaving
                            ? LogisticsGrid.outputs(factory, m, settings) : LogisticsGrid.inputs(factory, m, settings));
                    int k = Math.max(0, list.indexOf(e.handle()));
                    int col = LogisticsGrid.column(m.getMachine(), e.instance(), k, Math.max(1, list.size()));
                    double x = LogisticsGrid.columnX(m.getX(), col) + SUB_WIDTH / 2.0;
                    return leaving ? new double[]{x, m.getY() + MACHINE_HEIGHT, 0, 1} : new double[]{x, m.getY(), 0, -1};
                }
                default -> {
                    // ports: chips above the box (input) / at its bottom (output), x unknown here: only the height counts
                    return leaving ? new double[]{otherX, top, 0, 1} : new double[]{otherX, bottom, 0, -1};
                }
            }
        }
    }

}

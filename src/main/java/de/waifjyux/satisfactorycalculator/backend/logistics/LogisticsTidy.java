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
        Logistics lx = factory.getLogistics();
        if (lx == null || lx.getParts().isEmpty()) {
            return;
        }
        new Run(factory, lx, settings).run();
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
                            && Math.abs(p.getY() - q.getY()) <= 2 * SUB_HEIGHT) {
                        pair(p, q);
                    }
                }
            }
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

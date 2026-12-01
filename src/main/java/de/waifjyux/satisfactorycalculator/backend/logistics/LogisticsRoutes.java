package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.SUB_HEIGHT;
import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.SUB_WIDTH;

/**
 * What of a logistics factory is drawn and how its belts run: the same for the drawing (CalculatorView) and for
 * turning the splitters / mergers (LogisticsTidy), so a part is turned for the route that is really drawn.
 * <ul>
 *     <li>a safety overflow to the output port where nothing flows is not drawn,</li>
 *     <li>a part that only passes on (one belt in, one drawn belt out, the rest idle overflows) is not drawn: one belt
 *     from where its input comes from to where its output goes.</li>
 * </ul>
 * Belts from / to a factory port are not routed here (the chips are placed by the page, it routes them itself around
 * the routes from here).
 */
public final class LogisticsRoutes {

    private static final String[] CLOCKWISE = {"L", "T", "R", "B"};
    // drawn side (after turning) -> direction away from the part
    private static final int[] OUT = {LogisticsRouter.LEFT, LogisticsRouter.UP, LogisticsRouter.RIGHT, LogisticsRouter.DOWN};

    private LogisticsRoutes() {
    }

    /** a drawn belt: from the source of belt `from` to the target of belt `to` (indices into the belts; equal = plain belt) */
    public record Drawn(int from, int to) {
    }

    /** what is drawn of a factory */
    public record Drawing(List<Drawn> belts, Set<Integer> hiddenParts) {
    }

    /** a safety overflow to the output port where nothing flows */
    public static boolean idleOverflow(Belt belt, LogisticsSimulation.Result result, Predicate<Resource> shownOutput) {
        if (belt.to().kind() != End.Kind.PORT || belt.from().kind() != End.Kind.PART || result == null) {
            return false;
        }
        LogisticsSimulation.BeltFlow f = result.belts().get(belt.id());
        Resource r = LogisticsGrid.resource(belt.to().handle());
        return f != null && f.flow() < 0.01f && r != null && !shownOutput.test(r);
    }

    /** port outputs from the simulated flow (for a factory whose connections are not derived yet) */
    public static Predicate<Resource> shownFromFlow(Logistics lx, LogisticsSimulation.Result result) {
        Map<Resource, Float> out = new HashMap<>();
        for (Belt b : lx.getBelts()) {
            LogisticsSimulation.BeltFlow f = result == null ? null : result.belts().get(b.id());
            Resource r = LogisticsGrid.resource(b.to().handle());
            if (b.to().kind() == End.Kind.PORT && f != null && r != null) {
                out.merge(r, f.flow(), Float::sum);
            }
        }
        return r -> out.getOrDefault(r, 0f) >= 0.01f;
    }

    public static Drawing drawing(Logistics lx, LogisticsSimulation.Result result, Predicate<Resource> shownOutput) {
        List<Belt> belts = lx.getBelts();
        Map<Integer, List<Integer>> in = new HashMap<>();
        Map<Integer, List<Integer>> out = new HashMap<>();
        Map<Integer, Integer> idle = new HashMap<>();
        boolean[] idleBelt = new boolean[belts.size()];
        for (int k = 0; k < belts.size(); k++) {
            Belt b = belts.get(k);
            if (b.to().kind() == End.Kind.PART) {
                in.computeIfAbsent(b.to().id(), x -> new ArrayList<>()).add(k);
            }
            if (b.from().kind() == End.Kind.PART) {
                if (idleOverflow(b, result, shownOutput)) {
                    idleBelt[k] = true;
                    idle.merge(b.from().id(), 1, Integer::sum);
                } else {
                    out.computeIfAbsent(b.from().id(), x -> new ArrayList<>()).add(k);
                }
            }
        }
        Map<Integer, Integer> passIn = new HashMap<>();  // hidden part -> index of its incoming belt
        for (Part p : lx.getParts()) {
            List<Integer> i = in.getOrDefault(p.getId(), List.of());
            List<Integer> o = out.getOrDefault(p.getId(), List.of());
            if (i.size() == 1 && o.size() == 1 && idle.getOrDefault(p.getId(), 0) > 0) {
                passIn.put(p.getId(), i.getFirst());
            }
        }
        List<Drawn> drawn = new ArrayList<>();
        for (int k = 0; k < belts.size(); k++) {
            Belt b = belts.get(k);
            if (idleBelt[k] || (b.to().kind() == End.Kind.PART && passIn.containsKey(b.to().id()))) {
                continue;
            }
            int from = k;
            for (int guard = 0; guard < 1000 && belts.get(from).from().kind() == End.Kind.PART
                    && passIn.containsKey(belts.get(from).from().id()); guard++) {
                from = passIn.get(belts.get(from).from().id());
            }
            drawn.add(new Drawn(from, k));
        }
        return new Drawing(drawn, passIn.keySet());
    }

    // ---------- Router input ----------

    /** the router input of a factory: boxes, all connectors / part sides, one request per drawn belt between machines / parts */
    static final class Input {
        final Factory factory;
        final GameSettings settings;
        final Logistics lx;
        final Drawing drawing;
        final Map<Integer, Part> parts = new HashMap<>();
        final Map<Long, List<String>> handles = new HashMap<>();
        final List<LogisticsRouter.Box> boxes = new ArrayList<>();
        final List<LogisticsRouter.Pin> reserved = new ArrayList<>();
        final List<LogisticsRouter.Request> requests = new ArrayList<>();
        final List<Integer> drawnIndex = new ArrayList<>();  // request -> index into drawing.belts

        Input(Factory factory, GameSettings settings, Drawing drawing) {
            this.factory = factory;
            this.settings = settings;
            this.lx = factory.getLogistics();
            this.drawing = drawing;
            for (Part p : lx.getParts()) {
                if (drawing.hiddenParts().contains(p.getId())) {
                    continue;
                }
                parts.put(p.getId(), p);
                double cx = p.getX() + SUB_WIDTH / 2.0;
                double cy = p.getY() + SUB_HEIGHT / 2.0;
                boxes.add(new LogisticsRouter.Box(cx - 24, cy - 24, cx + 24, cy + 24));
                for (String side : CLOCKWISE) {
                    reserved.add(partPin(p, side));
                }
            }
            for (FactoryMachine m : factory.getMachines()) {
                boxes.add(new LogisticsRouter.Box(m.getX(), m.getY(), m.getX() + LogisticsGrid.width(m),
                        m.getY() + LogisticsGrid.height()));
                for (int instance = 0; instance < m.getQuantity(); instance++) {
                    for (String h : handles(m, false)) {
                        reserved.add(machinePin(m, instance, h, false));
                    }
                    for (String h : handles(m, true)) {
                        reserved.add(machinePin(m, instance, h, true));
                    }
                }
            }
            for (int k = 0; k < drawing.belts().size(); k++) {
                LogisticsRouter.Request r = request(k);
                if (r != null) {
                    requests.add(r);
                    drawnIndex.add(k);
                }
            }
        }

        /** the request of a drawn belt as the parts are turned right now (null = a port end, not routed here) */
        LogisticsRouter.Request request(int drawnBelt) {
            Drawn d = drawing.belts().get(drawnBelt);
            Belt to = lx.getBelts().get(d.to());
            End a = lx.getBelts().get(d.from()).from();
            End b = to.to();
            LogisticsRouter.Pin from = pin(a, true);
            LogisticsRouter.Pin target = pin(b, false);
            return from == null || target == null ? null : new LogisticsRouter.Request(to.id(), from, target);
        }

        List<String> handles(FactoryMachine m, boolean source) {
            return handles.computeIfAbsent(m.getId() * 2L + (source ? 1 : 0), x -> source
                    ? LogisticsGrid.outputs(factory, m, settings) : LogisticsGrid.inputs(factory, m, settings));
        }

        LogisticsRouter.Pin pin(End e, boolean source) {
            return switch (e.kind()) {
                case PART -> parts.containsKey(e.id()) ? partPin(parts.get(e.id()), e.handle()) : null;
                case MACHINE -> {
                    FactoryMachine m = factory.getMachine(e.id());
                    yield m == null ? null : machinePin(m, e.instance(), e.handle(), source);
                }
                case PORT -> null;
            };
        }

        LogisticsRouter.Pin machinePin(FactoryMachine m, int instance, String handle, boolean source) {
            List<String> list = handles(m, source);
            int k = Math.max(0, list.indexOf(handle));
            int col = LogisticsGrid.column(m.getMachine(), instance, k, Math.max(1, list.size()));
            double x = LogisticsGrid.columnX(m.getX(), col) + SUB_WIDTH / 2.0;
            return source
                    ? new LogisticsRouter.Pin(LogisticsRouter.nodeI(x), LogisticsRouter.nodeJ(m.getY() + LogisticsGrid.height() + 8), LogisticsRouter.DOWN)
                    : new LogisticsRouter.Pin(LogisticsRouter.nodeI(x), LogisticsRouter.nodeJ(m.getY() - 8), LogisticsRouter.UP);
        }
    }

    /** the node right in front of a part side (as it is turned) */
    static LogisticsRouter.Pin partPin(Part p, String side) {
        int k = Math.max(0, java.util.Arrays.asList(CLOCKWISE).indexOf(side));
        int drawn = (k + p.getRotation()) % 4;
        double cx = p.getX() + SUB_WIDTH / 2.0;
        double cy = p.getY() + SUB_HEIGHT / 2.0;
        int dir = OUT[drawn];
        double x = cx + (dir == LogisticsRouter.LEFT ? -26 : dir == LogisticsRouter.RIGHT ? 26 : 0);
        double y = cy + (dir == LogisticsRouter.UP ? -32 : dir == LogisticsRouter.DOWN ? 32 : 0);
        return new LogisticsRouter.Pin(LogisticsRouter.nodeI(x), LogisticsRouter.nodeJ(y), dir);
    }

    /** routes of the drawn belts of a factory, key = id of the drawn belt (the belt into its target) */
    public static Map<Integer, LogisticsRouter.Route> route(Factory factory, GameSettings settings, Drawing drawing, long millis) {
        Input input = new Input(factory, settings, drawing);
        return LogisticsRouter.route(input.boxes, input.reserved, input.requests, millis);
    }

    /** a key of everything the routes depend on (to keep routes while nothing of it changed) */
    public static String key(Factory factory, GameSettings settings, Drawing drawing) {
        Input input = new Input(factory, settings, drawing);
        StringBuilder sb = new StringBuilder();
        input.boxes.forEach(b -> sb.append(b.x1()).append(',').append(b.y1()).append(',').append(b.x2()).append(',').append(b.y2()).append(';'));
        sb.append('#');
        input.reserved.forEach(p -> sb.append(p.i()).append(',').append(p.j()).append(';'));
        sb.append('#');
        input.requests.forEach(r -> sb.append(r.id()).append(':').append(r.from()).append(r.to()).append(';'));
        return sb.toString();
    }
}

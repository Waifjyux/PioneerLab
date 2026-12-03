package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

// Quality of the routed belts (LogisticsRouter) of auto setups in the logistics mode: length, corners, crossings and
// belts that had to break a rule (on top of another belt, corner on another belt, through a box).
class LogisticsRouteQualityTest {

    static final Object[][] CASES = {
            {Resource.REINFORCED_IRON_PLATE, 10f}, {Resource.MODULAR_FRAME, 20f}, {Resource.MOTOR, 5f},
            {Resource.COMPUTER, 2.5f}, {Resource.HEAVY_MODULAR_FRAME, 2f}, {Resource.PLASTIC, 30f},
            {Resource.BATTERY, 10f}, {Resource.CIRCUIT_BOARD, 10f}, {Resource.ALCLAD_ALUMINUM_SHEET, 20f},
    };

    record Metrics(int belts, int routed, int dirty, double length, int bends, int crossings, long ms) {
        Metrics plus(Metrics o) {
            return new Metrics(belts + o.belts, routed + o.routed, dirty + o.dirty, length + o.length, bends + o.bends,
                    crossings + o.crossings, ms + o.ms);
        }

        @Override
        public String toString() {
            return String.format("belts %d routed %d dirty %d length %.0f bends %d crossings %d route %d ms",
                    belts, routed, dirty, length, bends, crossings, ms);
        }
    }

    static Factory build(Resource target, float amount, GameSettings settings) {
        return build(target, amount, settings, null);
    }

    static Factory build(Resource target, float amount, GameSettings settings, de.waifjyux.satisfactorycalculator.backend.resource.Transport maxBelt) {
        ProductionPlanner.Plan plan = ProductionPlanner.plan(new ProductionPlanner.Request(target, amount, settings,
                Map.of(), Set.of(), Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of()));
        Factory f = new Factory("q", 0, 0);
        PlanBuilder.build(f, plan);
        f.connectPorts(settings);
        Logistics lx = new Logistics();
        lx.setMaxBelt(maxBelt);
        f.setLogistics(lx);
        LogisticsBuilder.toLogistics(f, settings, true);
        f.refresh(settings);
        return f;
    }

    static Metrics measure(Factory f, GameSettings settings) {
        LogisticsSimulation.Result result = f.getLogistics().getResult();
        LogisticsRoutes.Drawing drawing = LogisticsRoutes.drawing(f.getLogistics(), result, r -> f.getPortOutputs().getOrDefault(r, 0f) >= 0.01f);
        long t = System.nanoTime();
        Map<Integer, LogisticsRouter.Route> routes = LogisticsRoutes.route(f, settings, drawing, 3000);
        long ms = (System.nanoTime() - t) / 1_000_000;
        LogisticsRoutes.Input input = new LogisticsRoutes.Input(f, settings, drawing);
        int dirty = 0, bends = 0;
        double length = 0;
        List<double[]> segs = new ArrayList<>();
        for (Map.Entry<Integer, LogisticsRouter.Route> e : routes.entrySet()) {
            LogisticsRouter.Route r = e.getValue();
            if (!r.clean()) dirty++;
            bends += Math.max(0, r.points().size() - 2);
            for (int k = 0; k + 1 < r.points().size(); k++) {
                double[] a = r.points().get(k), b = r.points().get(k + 1);
                length += Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]);
                segs.add(new double[]{e.getKey(), a[0], a[1], b[0], b[1]});
            }
        }
        int crossings = 0;
        for (double[] h : segs) {
            if (h[2] != h[4]) continue;  // horizontal only
            for (double[] v : segs) {
                if (v[1] != v[3] || v[0] == h[0]) continue;
                double x = v[1], y = h[2];
                if (x > Math.min(h[1], h[3]) && x < Math.max(h[1], h[3]) && y > Math.min(v[2], v[4]) && y < Math.max(v[2], v[4])) crossings++;
            }
        }
        return new Metrics(input.requests.size(), routes.size(), dirty, length, bends, crossings, ms);
    }

    @Test
    void routesKeepTheRules() {
        GameSettings settings = new GameSettings();
        Metrics before = new Metrics(0, 0, 0, 0, 0, 0, 0), after = before;
        for (Object[] c : CASES) {
            LogisticsTidy.REFINE = false;
            long t0 = System.nanoTime();
            Factory f0 = build((Resource) c[0], (Float) c[1], settings);
            long buildMs0 = (System.nanoTime() - t0) / 1_000_000;
            Metrics a = measure(f0, settings);
            LogisticsTidy.REFINE = true;
            long t = System.nanoTime();
            Factory f = build((Resource) c[0], (Float) c[1], settings);
            long buildMs = (System.nanoTime() - t) / 1_000_000;
            Metrics b = measure(f, settings);
            System.out.println(c[0] + " @" + c[1] + " (" + f.getMachines().size() + " groups, build " + buildMs0 + " -> " + buildMs + " ms)");
            System.out.println("   estimate only: " + a);
            System.out.println("   routed turns:  " + b);
            before = before.plus(a);
            after = after.plus(b);
        }
        System.out.println("TOTAL estimate only: " + before);
        System.out.println("TOTAL routed turns:  " + after);
        assertTrue(after.routed() == after.belts(), "every belt routed");
    }

    // user 2026-12-02 (40 reinforced plates, belts up to Mk.3: "godless visual clutter"): the lines of a bus that is
    // too much for one belt run side by side (left sources -> left consumers) and never cross each other
    @Test
    void splitLinesStayApart() {
        GameSettings settings = new GameSettings();
        Factory f = build(Resource.REINFORCED_IRON_PLATE, 40, settings, de.waifjyux.satisfactorycalculator.backend.resource.Transport.BELT_MK3);
        Metrics m = measure(f, settings);
        System.out.println("REINFORCED_IRON_PLATE @40 Mk.3: " + m);
        f.getLogistics().getResult().instances().forEach((id, ratios) -> {
            for (float r : ratios) {
                assertTrue(r > 0.999f, "machine " + id + " runs at " + r);
            }
        });
        assertTrue(m.dirty() == 0, m.toString());
        assertTrue(m.crossings() <= 15, m.toString());
        assertTrue(m.bends() <= 50, m.toString());
    }

    // user 2026-12-03 (Automated Wiring 20 / min, belts up to Mk.3: 960 wire in 5 lines, "rotation of mergers and
    // splitters not there yet, cluttered"): segmented manifold - one splitter row, the rest of a line goes into the next
    // one through a merger right above its first consumer. Before: 6 rule breaks, 66 bends, length 18.2k
    @Test
    void segmentedLinesAreClean() {
        GameSettings settings = new GameSettings();
        Factory f = build(Resource.AUTOMATED_WIRING, 20, settings, de.waifjyux.satisfactorycalculator.backend.resource.Transport.BELT_MK3);
        Metrics m = measure(f, settings);
        System.out.println("AUTOMATED_WIRING @20 Mk.3: " + m);
        f.getLogistics().getResult().instances().forEach((id, ratios) -> {
            for (float r : ratios) {
                assertTrue(r > 0.999f, "machine " + id + " runs at " + r);
            }
        });
        assertTrue(m.dirty() == 0, m.toString());
        assertTrue(m.crossings() <= 15, m.toString());
        assertTrue(m.bends() <= 56, m.toString());
        assertTrue(m.length() <= 13000, m.toString());
    }
}

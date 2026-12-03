package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryLayout;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Debug tool (not run by the suite, no "Test" in the name): renders the routed belts of an auto setup in the logistics
// mode as svg (target/route-debug/<item>-<amount>-<max>.svg) and prints metrics, slow machines and starved inputs.
// ./mvnw test -Dtest=RouteDebug -Dsurefire.failIfNoSpecifiedTests=false -Ditem=MOTOR -Damount=5 -Dmax=BELT_MK3
// (-Dwhole=true whole machines, -Dnofallback=true only the tidy lines, -Ddump=WATER all belts of a resource)
class RouteDebug {

    static Factory build(Resource target, float amount, Transport max, GameSettings settings) {
        ProductionPlanner.Plan plan = ProductionPlanner.plan(new ProductionPlanner.Request(target, amount, settings,
                Map.of(), Set.of(), Machines.valueOf(System.getProperty("miner", "MINER_MK1")), ResourceQuality.NORMAL, !Boolean.getBoolean("whole"), Map.of()));
        Factory f = new Factory("q", 0, 0);
        PlanBuilder.buildAll(f, plan);
        f.connectPorts(settings);
        List<FactoryMachine> all = f.getMachines();
        Map<FactoryMachine, FactoryLayout.Place> places = FactoryLayout.arrange(all, f.getConnections(), settings, m -> 1, m -> 1, 0);
        places.forEach((m, p) -> m.setPosition(60 + p.x() * 260, 60 + p.row() * 240));
        Logistics lx = new Logistics();
        lx.setMaxBelt(max);
        f.setLogistics(lx);
        LogisticsBuilder.toLogistics(f, settings, true);
        f.refresh(settings);
        return f;
    }

    static String svg(Factory f, GameSettings settings, Map<Integer, LogisticsRouter.Route> routes) {
        LogisticsRoutes.Drawing drawing = LogisticsRoutes.drawing(f.getLogistics(), f.getLogistics().getResult(),
                r -> f.getPortOutputs().getOrDefault(r, 0f) >= 0.01f);
        LogisticsRoutes.Input in = new LogisticsRoutes.Input(f, settings, drawing);
        double maxX = 0, maxY = 0;
        StringBuilder sb = new StringBuilder();
        for (FactoryMachine m : f.getMachines()) {
            double w = LogisticsGrid.width(m), h = LogisticsGrid.height();
            maxX = Math.max(maxX, m.getX() + w);
            maxY = Math.max(maxY, m.getY() + h);
            sb.append(String.format(java.util.Locale.ROOT, "<rect x='%.1f' y='%.1f' width='%.1f' height='%.1f' fill='#2a3140' stroke='#555'/>", m.getX(), m.getY(), w, h));
            sb.append(String.format(java.util.Locale.ROOT, "<text x='%.1f' y='%.1f' fill='#ccc' font-size='14'>%d %dx %s</text>", m.getX() + 6, m.getY() + 20, m.getId(), m.getQuantity(), m.getMachine().name()));
        }
        String[] clockwise = {"L", "T", "R", "B"};
        for (Part p : f.getLogistics().getParts()) {
            if (drawing.hiddenParts().contains(p.getId())) continue;
            double cx = p.getX() + 32.5, cy = p.getY() + 40;
            maxX = Math.max(maxX, cx + 40);
            maxY = Math.max(maxY, cy + 40);
            String color = switch (p.getType()) {
                case MERGER -> "#2a8";
                case SPLITTER -> "#e80";
                case OVERFLOW_SPLITTER -> "#e33";
                case JUNCTION -> "#48f";
            };
            sb.append(String.format(java.util.Locale.ROOT, "<rect x='%.1f' y='%.1f' width='40' height='40' fill='none' stroke='%s' stroke-width='3'/>", cx - 20, cy - 20, color));
            // inputs of the part: little dot at the side
            for (String s : p.getType().getInputs()) {
                LogisticsRouter.Pin pin = LogisticsRoutes.partPin(p, s);
                sb.append(String.format(java.util.Locale.ROOT, "<circle cx='%.1f' cy='%.1f' r='3' fill='%s'/>", LogisticsRouter.x(pin.i()), LogisticsRouter.y(pin.j()), color));
            }
            sb.append(String.format(java.util.Locale.ROOT, "<text x='%.1f' y='%.1f' fill='#999' font-size='10'>%d</text>", cx - 6, cy + 4, p.getId()));
        }
        int k = 0;
        for (Map.Entry<Integer, LogisticsRouter.Route> e : routes.entrySet()) {
            LogisticsRouter.Route r = e.getValue();
            StringBuilder pts = new StringBuilder();
            for (double[] pt : r.points()) pts.append(pt[0]).append(',').append(pt[1]).append(' ');
            String c = r.clean() ? String.format(java.util.Locale.ROOT, "hsl(%d,80%%,65%%)", (k++ * 67) % 360) : "#f0f";
            sb.append(String.format(java.util.Locale.ROOT, "<polyline points='%s' fill='none' stroke='%s' stroke-width='%s'/>", pts, c, r.clean() ? "2.5" : "5"));
        }
        return String.format(java.util.Locale.ROOT, "<svg xmlns='http://www.w3.org/2000/svg' width='%.0f' height='%.0f' style='background:#151820'>", maxX + 60, maxY + 60) + sb + "</svg>";
    }

    @Test
    void render() throws Exception {
        GameSettings settings = new GameSettings();
        LogisticsBuilder.FALLBACK = !Boolean.getBoolean("nofallback");
        LogisticsBuilder.SEGMENTS = !Boolean.getBoolean("nosegments");
        LogisticsBuilder.SIMPLE = !Boolean.getBoolean("nosimple");
        String item = System.getProperty("item", "REINFORCED_IRON_PLATE");
        float amount = Float.parseFloat(System.getProperty("amount", "40"));
        Transport max = Transport.valueOf(System.getProperty("max", "BELT_MK3"));
        Factory f = build(Resource.valueOf(item), amount, max, settings);
        LogisticsRoutes.Drawing drawing = LogisticsRoutes.drawing(f.getLogistics(), f.getLogistics().getResult(),
                r -> f.getPortOutputs().getOrDefault(r, 0f) >= 0.01f);
        Map<Integer, LogisticsRouter.Route> routes = LogisticsRoutes.route(f, settings, drawing, 3000);
        System.out.println("METRICS " + item + " " + amount + " " + max + ": " + LogisticsRouteQualityTest.measure(f, settings));
        LogisticsRoutes.Input in = new LogisticsRoutes.Input(f, settings, drawing);
        for (int q = 0; q < in.requests.size(); q++) {
            LogisticsRouter.Request rq = in.requests.get(q);
            LogisticsRouter.Route rt = routes.get(rq.id());
            if (rt != null && !rt.clean()) {
                LogisticsRoutes.Drawn d = drawing.belts().get(in.drawnIndex.get(q));
                Belt b0 = f.getLogistics().getBelts().get(d.from()), b1 = f.getLogistics().getBelts().get(d.to());
                StringBuilder ps = new StringBuilder();
                for (double[] pt : rt.points()) ps.append(String.format(java.util.Locale.ROOT, "(%.1f,%.1f)", pt[0], pt[1]));
                System.out.println("DIRTY " + b0.from() + " -> " + b1.to() + " " + rq.from() + " " + rq.to() + " " + ps);
            }
        }
        f.getLogistics().getResult().instances().forEach((id, ratios) -> {
            for (int q = 0; q < ratios.length; q++) {
                if (ratios[q] < 0.999f) System.out.println("SLOW machine " + id + "/" + q + " " + f.getMachine(id).getMachine() + " " + ratios[q]);
            }
        });
        String dump = System.getProperty("dump");
        for (Belt b : f.getLogistics().getBelts()) {
            LogisticsSimulation.BeltFlow df = f.getLogistics().getResult().belts().get(b.id());
            if (dump != null && df != null && df.resource() != null && df.resource().name().equals(dump)
                    || dump != null && (df == null || df.resource() == null))
                System.out.println("BELT " + b.id() + " " + b.from() + " -> " + b.to() + " flow " + (df == null ? null : df.flow()) + " wanted " + (df == null ? null : df.wanted()));
        }
        for (Belt b : f.getLogistics().getBelts()) {
            LogisticsSimulation.BeltFlow fl = f.getLogistics().getResult().belts().get(b.id());
            if (b.to().kind() == End.Kind.MACHINE) {
                float[] rr = f.getLogistics().getResult().instances().get(b.to().id());
                if (rr != null && rr[b.to().instance()] < 0.999f) {
                    FactoryMachine m = f.getMachine(b.to().id());
                    float needIn = m.getInputsPerMinute(settings).getOrDefault(fl.resource(), 0f) / m.getQuantity();
                    System.out.println("IN " + b.to().id() + "/" + b.to().instance() + " " + m.getMachine() + " " + fl.resource() + " flow " + fl.flow() + " need " + needIn + " from " + b.from());
                }
            }
        }
        f.getLogistics().getResult().belts().forEach((id, b) -> { if (b.tooSmall()) System.out.println("SMALL belt " + id + " " + b); });
        Path out = Path.of("target/route-debug");
        Files.createDirectories(out);
        Files.writeString(out.resolve(item + "-" + System.getProperty("amount", "40") + "-" + max
                + (Boolean.getBoolean("nosimple") ? "-nosimple" : "") + ".svg"), svg(f, settings, routes));
    }

    // the user's hand built factory (2026-12-03): 2 miners (copper, normal) -> 4 smelters -> 3 wire constructors + a sink
    // for the rest, wire to the output port; then switched to logistics. -Dmax=BELT_MK1 (default: all tiers)
    static Factory copperWire(GameSettings settings) {
        Factory f = new Factory("w", 0, 0);
        fillCopperWire(f, settings);
        String max = System.getProperty("max");
        settings.setMaxBelt(max == null ? null : Transport.valueOf(max));
        LogisticsBuilder.toLogistics(f, settings, true);
        f.refresh(settings);
        return f;
    }

    // the same as a save (simple mode, max belt Mk.1) to load in the browser: target/route-debug/copper-wire.json
    @Test
    void manualSave() throws Exception {
        de.waifjyux.satisfactorycalculator.backend.ui.FactorySave save = new de.waifjyux.satisfactorycalculator.backend.ui.FactorySave("Copper wire");
        save.getSettings().setMaxBelt(Transport.BELT_MK1);
        Factory f = save.addFactory("Factory 1", 0, 0);
        fillCopperWire(f, save.getSettings());
        Files.createDirectories(Path.of("target/route-debug"));
        Files.writeString(Path.of("target/route-debug/copper-wire.json"), save.toJson());
    }

    static void fillCopperWire(Factory f, GameSettings settings) {
        FactoryMachine miners = f.addMachine(Machines.MINER_MK1);
        miners.setExtractedResource(Resource.COPPER_ORE);
        miners.setNodeQuality(ResourceQuality.NORMAL);
        miners.setQuantity(2);
        miners.setPosition(60, 60);
        FactoryMachine smelters = f.addMachine(Machines.SMELTER);
        smelters.setRecipe(de.waifjyux.satisfactorycalculator.backend.recipe.recipes.SmelterRecipes.COPPER_INGOT);
        smelters.setQuantity(4);
        smelters.setPosition(60, 300);
        FactoryMachine wire = f.addMachine(Machines.CONSTRUCTOR);
        wire.setRecipe(de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ConstructorRecipes.WIRE);
        wire.setQuantity(3);
        wire.setPosition(60, 540);
        FactoryMachine sink = f.addMachine(Machines.AWESOME_SINK);
        sink.setPosition(-200, 540);
        f.connect(miners.getId(), smelters.getId(), Resource.COPPER_ORE, settings);
        f.connect(smelters.getId(), wire.getId(), Resource.COPPER_INGOT, settings);
        f.connect(smelters.getId(), sink.getId(), Resource.COPPER_INGOT, settings);
        f.connectPorts(settings);
    }

    // the browser flow of flow-lx-keep.mjs: logistics, simple, 4 wire makers, back (sections laid again)
    @Test
    void manualSections() {
        GameSettings settings = new GameSettings();
        settings.setMaxBelt(Transport.BELT_MK1);
        Factory f = new Factory("w", 0, 0);
        fillCopperWire(f, settings);
        LogisticsBuilder.toLogistics(f, settings, true);
        f.refresh(settings);
        LogisticsBuilder.toSimple(f);
        FactoryMachine wire = f.getMachines().stream().filter(m -> m.getMachine() == Machines.CONSTRUCTOR).findFirst().orElseThrow();
        wire.setQuantity(4);
        f.getConnections().forEach(c -> System.out.println("SIMPLE " + c));
        System.out.println("CHANGED " + LogisticsSections.changed(f));
        LogisticsSections.restore(f, settings, LogisticsSections.Choice.RELAY);
        f.refresh(settings);
        for (Belt b : f.getLogistics().getBelts()) {
            LogisticsSimulation.BeltFlow fl = f.getLogistics().getResult().belts().get(b.id());
            System.out.println("BELT " + b.id() + " " + b.from() + " -> " + b.to() + " " + b.tier() + " flow " + (fl == null ? null : fl.flow()));
        }
        f.getLogistics().getParts().forEach(p -> System.out.println("PART " + p.getId() + " " + p.getType() + " " + p.getX() + "," + p.getY()));
        f.getMachines().forEach(m -> System.out.println("MACHINE " + m.getId() + " " + m.getMachine() + " x" + m.getQuantity() + " at " + m.getX() + "," + m.getY()));
        f.getLogistics().getResult().instances().forEach((id, r) -> System.out.println("RATIO " + f.getMachine(id).getMachine() + " " + java.util.Arrays.toString(r)));
    }

    @Test
    void manual() throws Exception {
        GameSettings settings = new GameSettings();
        LogisticsBuilder.FALLBACK = !Boolean.getBoolean("nofallback");
        Factory f = copperWire(settings);
        f.getConnections().forEach(c -> System.out.println("CONN " + c));
        for (Belt b : f.getLogistics().getBelts()) {
            LogisticsSimulation.BeltFlow fl = f.getLogistics().getResult().belts().get(b.id());
            System.out.println("BELT " + b.id() + " " + b.from() + " -> " + b.to() + " " + b.tier() + " flow " + (fl == null ? null : fl.flow()));
        }
        f.getLogistics().getParts().forEach(p -> System.out.println("PART " + p.getId() + " " + p.getType() + " " + p.getX() + "," + p.getY() + " rot " + p.getRotation()));
        f.getLogistics().getResult().instances().forEach((id, ratios) -> System.out.println("RATIO " + f.getMachine(id).getMachine() + " " + java.util.Arrays.toString(ratios)));
        LogisticsRoutes.Drawing drawing = LogisticsRoutes.drawing(f.getLogistics(), f.getLogistics().getResult(),
                r -> f.getPortOutputs().getOrDefault(r, 0f) >= 0.01f);
        Map<Integer, LogisticsRouter.Route> routes = LogisticsRoutes.route(f, settings, drawing, 3000);
        Path out = Path.of("target/route-debug");
        Files.createDirectories(out);
        Files.writeString(out.resolve("copper-wire-" + System.getProperty("max", "ALL") + ".svg"), svg(f, settings, routes));
    }

    // -Dtest=RouteDebug#compare -Dcases=AUTOMATED_WIRING:20:BELT_MK3,MOTOR:10:BELT_MK3 : metrics without / with segments
    @Test
    void compare() {
        String cases = System.getProperty("cases");
        if (cases == null) {
            return;
        }
        GameSettings settings = new GameSettings();
        for (String c : cases.split(",")) {
            String[] p = c.split(":");
            for (boolean seg : new boolean[]{false, true}) {
                // -Dtoggle=simple: without / with the simple fractions instead of the segments
                if ("simple".equals(System.getProperty("toggle"))) {
                    LogisticsBuilder.SIMPLE = seg;
                } else {
                    LogisticsBuilder.SEGMENTS = seg;
                }
                Factory f = build(Resource.valueOf(p[0]), Float.parseFloat(p[1]), Transport.valueOf(p[2]), settings);
                double worst = f.getLogistics().getResult().instances().values().stream()
                        .mapToDouble(r -> { double w = 1; for (float v : r) w = Math.min(w, v); return w; }).min().orElse(1);
                System.out.println("CMP " + c + (seg ? " new " : " old ") + LogisticsRouteQualityTest.measure(f, settings)
                        + String.format(java.util.Locale.ROOT, " worst %.4f", worst));
            }
        }
        LogisticsBuilder.SEGMENTS = true;
        LogisticsBuilder.SIMPLE = true;
    }
}

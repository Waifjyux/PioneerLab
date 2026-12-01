package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import org.junit.jupiter.api.Test;
import java.util.*;

// Belt layout quality of the builder (user 2026-12-01: "splitters still overlap in edge cases"): every craftable item at
// 5 and 30 / min with the highest belt Mk.1 / Mk.3 / Mk.6, counted: belts between two parts that run on top of each
// other in the same sub row, and line parts that send the line away from where it goes. Measured 2026-12-01:
// 1011 overlaps / 117 backwards before the fixes, 221 / 38 after (mostly Mk.1 at 30 / min = many chained lines).
class LogisticsOverlapTest {
    @Test
    void fewBeltsOnTopOfEachOther() {
        GameSettings settings = new GameSettings();
        int total = 0, factories = 0, backwards = 0;
        Map<String, Integer> worst = new TreeMap<>();
        for (Transport max : new Transport[]{Transport.BELT_MK1, Transport.BELT_MK3, Transport.BELT_MK6}) {
            for (Resource target : Resource.values()) {
                if (ProductionPlanner.options(target, settings).stream().allMatch(ProductionPlanner.Source::isExtractor)) continue;
                for (float amount : new float[]{5, 30}) {
                    Factory f;
                    try {
                        ProductionPlanner.Plan plan = ProductionPlanner.plan(new ProductionPlanner.Request(target, amount, settings,
                                Map.of(), Set.of(), Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of()));
                        f = new Factory("c", 0, 0);
                        PlanBuilder.build(f, plan);
                    } catch (RuntimeException e) { continue; }
                    if (f.getMachines().stream().mapToInt(FactoryMachine::getQuantity).sum() > 150) continue;
                    f.connectPorts(settings);
                    Logistics lx = new Logistics(); lx.setMaxBelt(max); f.setLogistics(lx);
                    LogisticsBuilder.toLogistics(f, settings, true);
                    factories++;
                    // horizontal part -> part belts in the same sub row: overlapping x spans
                    List<double[]> segs = new ArrayList<>();
                    for (Belt b : f.getLogistics().getBelts()) {
                        if (b.from().kind() != End.Kind.PART || b.to().kind() != End.Kind.PART) continue;
                        Part p = f.getLogistics().findPart(b.from().id()), q = f.getLogistics().findPart(b.to().id());
                        if (Math.abs(p.getY() - q.getY()) > 1) continue;
                        segs.add(new double[]{p.getY(), Math.min(p.getX(), q.getX()), Math.max(p.getX(), q.getX()), p.getId(), q.getId()});
                        // a line part that leaves on the side away from the next one
                        int k = List.of("L", "T", "R", "B").indexOf(b.from().handle());
                        int dir = (k + p.getRotation()) % 4;  // 0 left 1 up 2 right 3 down
                        if ((dir == 0 && q.getX() > p.getX() + 1) || (dir == 2 && q.getX() < p.getX() - 1)) backwards++;
                    }
                    int n = 0;
                    for (int i = 0; i < segs.size(); i++) for (int j = i + 1; j < segs.size(); j++) {
                        double[] a = segs.get(i), c = segs.get(j);
                        if (Math.abs(a[0] - c[0]) < 1 && Math.min(a[2], c[2]) - Math.max(a[1], c[1]) > 1) { n++;
                            }
                    }
                    if (n > 0) worst.merge(target + "@" + amount + " " + max.getShortName(), n, Integer::sum);
                    total += n;
                }
            }
        }
        System.out.println("Logistics layout: " + factories + " factories, " + total + " overlaps, " + backwards + " backwards");
        worst.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(5).forEach(e -> System.out.println("  " + e));
        org.junit.jupiter.api.Assertions.assertTrue(factories > 600, "factories " + factories);
        org.junit.jupiter.api.Assertions.assertTrue(total <= 260, "overlaps " + total);
        org.junit.jupiter.api.Assertions.assertTrue(backwards <= 50, "backwards " + backwards);
    }
}

package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.machine.BuildCost;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What it takes to build a set of machine groups (a factory or a selection): one step per kind of building
 * (in the order of {@link Machines}: extraction, production, power) and the total.
 * Besides the parts: power shards for an overclock (one per started 50 % above 100 %, at most 3 per building) and
 * somersloops (put into machines + the ones in the Augmenter's own recipe). Belts, pipes and foundations are not counted.
 */
public record BuildCostSummary(List<Step> steps, Map<Resource, Integer> total, int powerShards, int somersloops) {

    public record Step(Machines machine, int buildings, Map<Resource, Integer> items, int powerShards, int somersloops) {
    }

    public static BuildCostSummary of(Collection<FactoryMachine> machines) {
        Map<Machines, Step> byType = new EnumMap<>(Machines.class);
        for (FactoryMachine m : machines) {
            int count = Math.max(0, m.getQuantity());
            BuildCost cost = BuildCost.of(m.getMachine());
            Step before = byType.get(m.getMachine());
            Map<Resource, Integer> items = before == null ? new LinkedHashMap<>() : before.items();
            cost.items().forEach((r, a) -> items.merge(r, a * count, Integer::sum));
            int shards = powerShards(m.getClockSpeed()) * count;
            int sloops = (cost.somersloops() + m.getSomersloops()) * count;
            byType.put(m.getMachine(), before == null ? new Step(m.getMachine(), count, items, shards, sloops)
                    : new Step(m.getMachine(), before.buildings() + count, items,
                    before.powerShards() + shards, before.somersloops() + sloops));
        }
        List<Step> steps = new ArrayList<>(byType.values());
        Map<Resource, Integer> total = new LinkedHashMap<>();
        steps.forEach(s -> s.items().forEach((r, a) -> total.merge(r, a, Integer::sum)));
        return new BuildCostSummary(steps, total,
                steps.stream().mapToInt(Step::powerShards).sum(), steps.stream().mapToInt(Step::somersloops).sum());
    }

    public int buildings() {
        return steps.stream().mapToInt(Step::buildings).sum();
    }

    // one shard per started 50 % above 100 % (150 % = 1, 151 % = 2, 250 % = 3)
    static int powerShards(float clock) {
        if (clock <= 1f + 1e-6f) {
            return 0;
        }
        return Math.min(3, (int) Math.ceil((clock - 1f) / 0.5f - 1e-4));
    }
}

package de.waifjyux.satisfactorycalculator.backend.planner;

import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Plan;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Step;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Puts a plan into a factory: one machine group per built step, connected to the machines that need it. Machines
 * that were already in the factory and have something left are connected first. A Resource Well Pressurizer is added
 * for every Resource Well Extractor step (not in the returned map). Positions are set by the ui.
 */
public final class PlanBuilder {

    private static final float EPSILON = 0.001f;

    private PlanBuilder() {
    }

    // what the machines of a factory have left per item (machines without recipe do not count)
    public static Map<Resource, Float> existingSupply(Factory factory, GameSettings settings) {
        Map<Resource, Float> result = new EnumMap<>(Resource.class);
        for (FactoryMachine machine : factory.getMachines()) {
            if (machine.isOpen()) {
                continue;
            }
            machine.getOutputsPerMinute(settings).forEach((resource, produced) -> {
                float left = produced - factory.getOutgoing(machine.getId(), resource);
                if (left > Factory.tolerance(produced)) {
                    result.merge(resource, left, Float::sum);
                }
            });
        }
        return result;
    }

    /**
     * Adds the machines and connections of the plan. Returns the new machine group per item.
     */
    public static Map<Resource, FactoryMachine> build(Factory factory, Plan plan) {
        GameSettings settings = plan.request().settings();
        List<FactoryMachine> before = new ArrayList<>(factory.getMachines());
        Map<Resource, FactoryMachine> created = new EnumMap<>(Resource.class);
        for (Step step : plan.steps()) {
            if (step.isInput() || step.quantity() == 0) {
                continue;
            }
            FactoryMachine machine = factory.addMachine(step.source().machine());
            if (step.source().isExtractor()) {
                machine.setExtractedResource(step.item());
                if (step.source().machine() != de.waifjyux.satisfactorycalculator.backend.machine.Machines.WATER_EXTRACTOR) {
                    machine.setNodeQuality(plan.request().quality());
                }
            } else {
                machine.setRecipe(step.source().recipe());
            }
            machine.setQuantity(step.quantity());
            machine.setClockSpeed(step.clockSpeed());
            created.put(step.item(), machine);
            // Resource Well Extractors get their power from the Resource Well Pressurizer of the well (150 MW, its clock
            // speed sets what the extractors deliver): one pressurizer per well step, same clock speed
            if (step.source().machine() == de.waifjyux.satisfactorycalculator.backend.machine.Machines.RESOURCE_WELL_EXTRACTOR) {
                FactoryMachine pressurizer = factory.addMachine(
                        de.waifjyux.satisfactorycalculator.backend.machine.Machines.RESOURCE_WELL_PRESSURIZER);
                pressurizer.setClockSpeed(step.clockSpeed());
            }
        }

        // every new machine gets its inputs: first from the machines that were already there, then from the new ones
        for (Step step : plan.steps()) {
            FactoryMachine consumer = created.get(step.item());
            if (consumer == null) {
                continue;
            }
            for (Resource input : step.inputs().keySet()) {
                List<FactoryMachine> suppliers = new ArrayList<>();
                before.stream().filter(m -> !m.isOpen() && m.produces(input)).forEach(suppliers::add);
                if (created.containsKey(input)) {
                    suppliers.add(created.get(input));
                }
                for (FactoryMachine supplier : suppliers) {
                    if (factory.checkConnection(supplier.getId(), consumer.getId(), input) != null) {
                        continue;
                    }
                    float amount = factory.getSuggestedAmount(supplier.getId(), consumer.getId(), input, settings);
                    if (amount > EPSILON) {
                        factory.connect(supplier.getId(), consumer.getId(), input, amount);
                    }
                }
            }
        }
        return created;
    }

}

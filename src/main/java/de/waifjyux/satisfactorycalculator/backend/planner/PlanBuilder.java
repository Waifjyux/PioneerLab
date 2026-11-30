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
     * What was added: one machine group per item of the chain, the machines that use up left overs (same order as
     * {@link Plan#processing()}) and the AWESOME Sink (null if nothing is sunk).
     */
    public record Built(Map<Resource, FactoryMachine> steps, List<FactoryMachine> processing, FactoryMachine sink,
                        FactoryMachine generators) {
    }

    /**
     * Adds the machines and connections of the plan. Returns the new machine group per item.
     */
    public static Map<Resource, FactoryMachine> build(Factory factory, Plan plan) {
        return buildAll(factory, plan).steps();
    }

    /**
     * Adds the machines and connections of the plan, also the processing machines and the sink for left overs.
     */
    public static Built buildAll(Factory factory, Plan plan) {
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
                // a reused left over: first from the new machines that make it as byproduct / surplus
                if (plan.reused().containsKey(input)) {
                    created.values().stream().filter(m -> m != created.get(input) && m.produces(input))
                            .forEach(suppliers::add);
                }
                if (created.containsKey(input)) {
                    suppliers.add(created.get(input));
                }
                for (FactoryMachine supplier : suppliers) {
                    if (factory.checkConnection(supplier.getId(), consumer.getId(), input) != null) {
                        continue;
                    }
                    connect(factory, supplier, consumer, input, settings);
                }
            }
        }

        // left overs: the processing machines get them after everything else of the chain is connected, their other
        // inputs come from the steps (which were planned with that extra demand)
        List<FactoryMachine> all = new ArrayList<>(created.values());
        // the generators of a power target, fed like processing machines (their waste can be processed / sunk)
        FactoryMachine generators = null;
        List<ProductionPlanner.Processing> groups = new ArrayList<>();
        if (plan.generators() != null) {
            groups.add(plan.generators());
        }
        groups.addAll(plan.processing());
        List<FactoryMachine> processing = new ArrayList<>();
        for (ProductionPlanner.Processing p : groups) {
            boolean power = p == plan.generators();
            FactoryMachine machine = factory.addMachine(p.source().machine());
            machine.setRecipe(p.source().recipe());
            machine.setQuantity(p.quantity());
            machine.setClockSpeed(p.clockSpeed());
            for (Resource input : p.inputs().keySet()) {
                List<FactoryMachine> suppliers = new ArrayList<>();
                if (power || input != p.uses()) {
                    before.stream().filter(m -> !m.isOpen() && m.produces(input)).forEach(suppliers::add);
                }
                all.stream().filter(m -> m.produces(input)).forEach(suppliers::add);
                for (FactoryMachine supplier : suppliers) {
                    if (factory.checkConnection(supplier.getId(), machine.getId(), input) == null) {
                        connect(factory, supplier, machine, input, settings);
                    }
                }
            }
            all.add(machine);
            if (power) {
                generators = machine;
            } else {
                processing.add(machine);
            }
        }

        FactoryMachine sink = null;
        if (!plan.sunk().isEmpty()) {
            sink = factory.addMachine(de.waifjyux.satisfactorycalculator.backend.machine.Machines.AWESOME_SINK);
            for (Resource item : plan.sunk().keySet()) {
                for (FactoryMachine supplier : all) {
                    if (supplier.produces(item) && factory.checkConnection(supplier.getId(), sink.getId(), item) == null) {
                        connect(factory, supplier, sink, item, settings);
                    }
                }
            }
        }
        return new Built(created, processing, sink, generators);
    }

    private static void connect(Factory factory, FactoryMachine from, FactoryMachine to, Resource item,
                                GameSettings settings) {
        float amount = factory.getSuggestedAmount(from.getId(), to.getId(), item, settings);
        if (amount > EPSILON) {
            factory.connect(from.getId(), to.getId(), item, amount);
        }
    }

}

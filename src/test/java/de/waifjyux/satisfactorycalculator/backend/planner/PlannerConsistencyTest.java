package de.waifjyux.satisfactorycalculator.backend.planner;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Plan;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Request;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Step;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Auto setup for every item that can be made, with both rounding modes, with and without alternates: the built
 * factory must make the target, must get everything else from its own machines (only real factory inputs come from
 * outside), must not over-deliver anything and every well must have its pressurizer.
 */
class PlannerConsistencyTest {

    private static final float TOLERANCE = 0.01f;

    @Test
    void everyItemBuildsAConsistentFactory() {
        List<String> problems = new ArrayList<>();
        for (GameSettings.AltRecipes alternates : GameSettings.AltRecipes.values()) {
            if (alternates == GameSettings.AltRecipes.SELECTED) {
                continue;
            }
            for (boolean exactClock : new boolean[]{true, false}) {
                GameSettings settings = new GameSettings();
                settings.setAltRecipes(alternates);
                for (Resource target : Resource.values()) {
                    if (ProductionPlanner.options(target, settings).stream().allMatch(ProductionPlanner.Source::isExtractor)) {
                        continue;
                    }
                    check(target, 37.5f, settings, exactClock, problems);
                }
            }
        }
        assertEquals(List.of(), problems, problems.size() + " problems");
    }

    @Test
    void multipliersAndMinerTiersStayConsistent() {
        List<String> problems = new ArrayList<>();
        GameSettings settings = new GameSettings();
        settings.setRecipeCostMultiplier(2f);
        settings.setPowerConsumptionMultiplier(0.5f);
        for (Resource target : List.of(Resource.COOLING_SYSTEM, Resource.HEAVY_MODULAR_FRAME, Resource.COMPUTER,
                Resource.FUSED_MODULAR_FRAME, Resource.BATTERY, Resource.TURBO_MOTOR, Resource.SUPERCOMPUTER)) {
            for (Machines miner : List.of(Machines.MINER_MK1, Machines.MINER_MK2, Machines.MINER_MK3)) {
                for (ResourceQuality quality : ResourceQuality.values()) {
                    check(target, 12.5f, settings, true, problems, miner, quality);
                }
            }
        }
        assertEquals(List.of(), problems, problems.size() + " problems");
    }

    private static void check(Resource target, float amount, GameSettings settings, boolean exactClock, List<String> problems) {
        check(target, amount, settings, exactClock, problems, Machines.MINER_MK1, ResourceQuality.NORMAL);
    }

    private static void check(Resource target, float amount, GameSettings settings, boolean exactClock,
                              List<String> problems, Machines miner, ResourceQuality quality) {
        String name = target + " (" + settings.getAltRecipes() + ", " + (exactClock ? "exact" : "whole") + ", "
                + miner + " " + quality + ", cost x" + settings.getRecipeCostMultiplier() + ")";
        Plan plan = ProductionPlanner.plan(new Request(target, amount, settings, Map.of(), Set.of(), miner, quality,
                exactClock, Map.of()));
        Factory factory = new Factory("check", 0, 0);
        PlanBuilder.build(factory, plan);

        // the target comes out (whole machines: at least the amount)
        float made = factory.getOutputs(settings).getOrDefault(target, 0f);
        // (exact clock: not more, except byproducts of other steps that are the target too and the 1 % minimum)
        float byproduct = plan.leftovers().getOrDefault(target, 0f);
        if (made < amount - TOLERANCE
                || (exactClock && made > amount * 1.0001f + byproduct + TOLERANCE && !clampedToMinimum(plan))) {
            problems.add(name + ": makes " + made + " instead of " + amount);
        }
        // nothing is missing inside, apart from the real factory inputs of the plan
        factory.getInputs(settings).forEach((resource, missing) -> {
            float allowed = plan.inputs().getOrDefault(resource, 0f);
            if (missing > allowed + TOLERANCE) {
                problems.add(name + ": " + resource + " missing " + missing + " (plan input " + allowed + ")");
            }
        });
        // no machine gets more than it needs / sends more than it makes
        factory.getProblems(settings).forEach(p -> problems.add(name + ": " + p));
        // every machine is complete (recipe / resource / quality)
        for (FactoryMachine machine : factory.getMachines()) {
            if (machine.isOpen()) {
                problems.add(name + ": " + machine.getMachine() + " has no recipe");
            }
            if (machine.getMachine() != Machines.RESOURCE_WELL_PRESSURIZER && machine.getRecipe() == null
                    && machine.getOutputsPerMinute(settings).isEmpty()) {
                problems.add(name + ": " + machine.getMachine() + " makes nothing");
            }
        }
        // a pressurizer for every well step
        long wells = plan.steps().stream().filter(s -> s.quantity() > 0 && s.source() != null
                && s.source().machine() == Machines.RESOURCE_WELL_EXTRACTOR).count();
        long pressurizers = factory.getMachines().stream().filter(m -> m.getMachine() == Machines.RESOURCE_WELL_PRESSURIZER).count();
        if (wells != pressurizers) {
            problems.add(name + ": " + wells + " well steps but " + pressurizers + " pressurizers");
        }
        // machine counts / clocks match the amounts of the steps
        for (Step step : plan.steps()) {
            if (step.quantity() > 0 && (step.clockSpeed() < 0.01f - 1e-6 || step.clockSpeed() > 2.5f)) {
                problems.add(name + ": " + step.item() + " clock " + step.clockSpeed());
            }
        }
    }

    // a clock speed can not go below 1 %: tiny amounts are then a bit more than asked
    private static boolean clampedToMinimum(Plan plan) {
        return plan.steps().stream().anyMatch(s -> s.quantity() > 0 && Math.abs(s.clockSpeed() - 0.01f) < 1e-6);
    }

}

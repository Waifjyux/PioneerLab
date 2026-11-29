package de.waifjyux.satisfactorycalculator.backend.planner;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Plan;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Request;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Source;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Step;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.AssemblerRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ConstructorRecipes;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ProductionPlannerTest {

    private static Request request(Resource target, float amount, GameSettings settings, Set<Resource> asInput,
                                   Map<Resource, Float> existing, boolean exactClock) {
        return new Request(target, amount, settings, Map.of(), asInput, Machines.MINER_MK1, ResourceQuality.NORMAL,
                exactClock, existing);
    }

    @Test
    void reinforcedIronPlatesWithBaseRecipes() {
        GameSettings settings = new GameSettings();
        Plan plan = ProductionPlanner.plan(request(Resource.REINFORCED_IRON_PLATE, 5, settings, Set.of(), Map.of(), true));

        Step rip = plan.step(Resource.REINFORCED_IRON_PLATE);
        assertEquals(AssemblerRecipes.REINFORCED_IRON_PLATE, rip.source().recipe());
        assertEquals(1, rip.quantity());
        assertEquals(30f, plan.step(Resource.IRON_PLATE).amountPerMinute(), 0.001f);
        assertEquals(ConstructorRecipes.IRON_PLATE, plan.step(Resource.IRON_PLATE).source().recipe());
        assertEquals(2, plan.step(Resource.IRON_PLATE).quantity());
        assertEquals(0.75f, plan.step(Resource.IRON_PLATE).clockSpeed(), 0.000001f);
        assertEquals(60f, plan.step(Resource.SCREW).amountPerMinute(), 0.001f);
        assertEquals(15f, plan.step(Resource.IRON_ROD).amountPerMinute(), 0.001f);
        assertEquals(60f, plan.step(Resource.IRON_INGOT).amountPerMinute(), 0.001f);
        Step ore = plan.step(Resource.IRON_ORE);
        assertTrue(ore.source().isExtractor());
        assertEquals(Machines.MINER_MK1, ore.source().machine());
        assertEquals(1, ore.quantity());                      // normal node, Mk.1 = 60 ore
        assertTrue(plan.inputs().isEmpty());
        // rows: ore 0, ingot 1, plate / rod 2, screw 3, rip 4
        assertEquals(0, ore.depth());
        assertEquals(4, rip.depth());

        // built into a factory: no problems, makes exactly the 5 plates, needs nothing from outside
        Factory factory = new Factory("Plan", 0, 0);
        PlanBuilder.build(factory, plan);
        assertEquals(6, factory.getMachines().size());
        assertTrue(factory.getProblems(settings).isEmpty(), factory.getProblems(settings).toString());
        assertTrue(factory.getInputs(settings).isEmpty(), factory.getInputs(settings).toString());
        assertEquals(Map.of(Resource.REINFORCED_IRON_PLATE, 5f).keySet(), factory.getOutputs(settings).keySet());
        assertEquals(5f, factory.getOutputs(settings).get(Resource.REINFORCED_IRON_PLATE), 0.01f);
    }

    @Test
    void stagesCanBeFactoryInputs() {
        GameSettings settings = new GameSettings();
        Plan plan = ProductionPlanner.plan(request(Resource.REINFORCED_IRON_PLATE, 5, settings,
                Set.of(Resource.IRON_INGOT), Map.of(), false));
        assertTrue(plan.step(Resource.IRON_INGOT).isInput());
        assertNull(plan.step(Resource.IRON_ORE));            // nothing above an input
        // whole machines at 100 % use what they can: 2 plate constructors (60 ingot) + 2 rod constructors for the
        // 2 screw constructors (30 ingot), not the exact 60 of the plan with clock speeds
        assertEquals(90f, plan.inputs().get(Resource.IRON_INGOT), 0.001f);
        assertEquals(1f, plan.step(Resource.IRON_PLATE).clockSpeed());
    }

    @Test
    void existingMachinesAreUsedFirst() {
        GameSettings settings = new GameSettings();
        Factory factory = new Factory("Existing", 0, 0);
        FactoryMachine miner = factory.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.IRON_ORE);
        miner.setNodeQuality(ResourceQuality.NORMAL);         // 60 ore, exactly what 5 rip need

        Map<Resource, Float> existing = PlanBuilder.existingSupply(factory, settings);
        Plan plan = ProductionPlanner.plan(request(Resource.REINFORCED_IRON_PLATE, 5, settings, Set.of(), existing, true));
        assertEquals(0, plan.step(Resource.IRON_ORE).quantity());
        assertEquals(60f, plan.step(Resource.IRON_ORE).fromExisting(), 0.001f);

        PlanBuilder.build(factory, plan);
        assertEquals(6, factory.getMachines().size());       // the miner + 5 new groups
        assertEquals(60f, factory.getOutgoing(miner.getId(), Resource.IRON_ORE), 0.001f);
        assertTrue(factory.getProblems(settings).isEmpty());
        assertTrue(factory.getInputs(settings).isEmpty());
    }

    @Test
    void alternatesOnlyWhenAllowedAndChosen() {
        GameSettings settings = new GameSettings();
        settings.setAltRecipes(GameSettings.AltRecipes.NONE);
        assertTrue(ProductionPlanner.options(Resource.SCREW, settings).stream().noneMatch(s -> s.recipe() != null
                && s.recipe().getRecipe().isAltRecipe()));

        settings.setAltRecipes(GameSettings.AltRecipes.ALL);
        Source cast = new Source(Machines.CONSTRUCTOR, ConstructorRecipes.ALT_CAST_SCREWS);
        assertTrue(ProductionPlanner.options(Resource.SCREW, settings).contains(cast));
        Plan plan = ProductionPlanner.plan(new Request(Resource.SCREW, 50, settings, Map.of(Resource.SCREW, cast),
                Set.of(), Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of()));
        assertEquals(cast, plan.step(Resource.SCREW).source());
        assertNull(plan.step(Resource.IRON_ROD));            // cast screws skip the rods
        // default without a choice is the base recipe
        Plan base = ProductionPlanner.plan(request(Resource.SCREW, 50, settings, Set.of(), Map.of(), true));
        assertEquals(ConstructorRecipes.SCREWS, base.step(Resource.SCREW).source().recipe());
    }

    @Test
    void everyItemWithARecipeCanBePlanned() {
        GameSettings settings = new GameSettings();
        for (Resource resource : Resource.values()) {
            if (ProductionPlanner.options(resource, settings).isEmpty()) {
                continue;
            }
            Plan plan = ProductionPlanner.plan(request(resource, 10, settings, Set.of(), Map.of(), true));
            Factory factory = new Factory("All", 0, 0);
            PlanBuilder.build(factory, plan);
            assertNotNull(plan.step(resource), resource.name());
        }
    }
}

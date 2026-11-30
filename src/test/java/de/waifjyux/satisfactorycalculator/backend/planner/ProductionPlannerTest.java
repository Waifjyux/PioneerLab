package de.waifjyux.satisfactorycalculator.backend.planner;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Plan;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Request;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Source;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Step;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.AssemblerRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.CoalGeneratorFuels;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.RefineryRecipes;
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

    // Plastic leaves Heavy Oil Residue: made into Petroleum Coke, the coke burnt in Coal Generators (need water)
    @Test
    void leftoversAreProcessedAndBurnt() {
        GameSettings settings = new GameSettings();
        Map<Resource, Source> process = Map.of(
                Resource.HEAVY_OIL_RESIDUE, new Source(Machines.REFINERY, RefineryRecipes.PETROLEUM_COKE),
                Resource.PETROLEUM_COKE, new Source(Machines.COAL_GENERATOR, CoalGeneratorFuels.PETROLEUM_COKE));
        Plan plan = ProductionPlanner.plan(new Request(Resource.PLASTIC, 20, settings, Map.of(), Set.of(),
                Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of(), process, Set.of(), Set.of()));

        assertEquals(10f, plan.offered().get(Resource.HEAVY_OIL_RESIDUE), 0.001f);
        assertEquals(30f, plan.offered().get(Resource.PETROLEUM_COKE), 0.001f);
        assertEquals(2, plan.processing().size());
        assertEquals(0.25f, plan.processing().get(0).clockSpeed(), 0.000001f);
        assertEquals(2, plan.processing().get(1).quantity());
        assertEquals(0.6f, plan.processing().get(1).clockSpeed(), 0.000001f);
        assertTrue(plan.leftovers().isEmpty(), plan.leftovers().toString());
        // the generators need 54 m³ water: planned like the rest of the chain
        assertEquals(54f, plan.step(Resource.WATER).amountPerMinute(), 0.001f);

        Factory factory = new Factory("Plan", 0, 0);
        PlanBuilder.Built built = PlanBuilder.buildAll(factory, plan);
        assertEquals(2, built.processing().size());
        assertNull(built.sink());
        assertTrue(factory.getProblems(settings).isEmpty(), factory.getProblems(settings).toString());
        assertTrue(factory.getInputs(settings).isEmpty(), factory.getInputs(settings).toString());
        assertEquals(Set.of(Resource.PLASTIC), factory.getOutputs(settings).keySet());
        assertEquals(90f, factory.getPowerProduction(settings), 0.01f);
    }

    @Test
    void leftoversIntoTheSink() {
        GameSettings settings = new GameSettings();
        Map<Resource, Source> process = Map.of(
                Resource.HEAVY_OIL_RESIDUE, new Source(Machines.REFINERY, RefineryRecipes.PETROLEUM_COKE));
        // fluids can not be sunk: Heavy Oil Residue in the sink set is ignored
        Plan plan = ProductionPlanner.plan(new Request(Resource.PLASTIC, 20, settings, Map.of(), Set.of(),
                Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of(), process,
                Set.of(Resource.PETROLEUM_COKE, Resource.HEAVY_OIL_RESIDUE), Set.of()));
        assertEquals(Map.of(Resource.PETROLEUM_COKE, 30f), plan.sunk());

        Factory factory = new Factory("Plan", 0, 0);
        PlanBuilder.Built built = PlanBuilder.buildAll(factory, plan);
        assertNotNull(built.sink());
        assertEquals(30f, factory.getIncoming(built.sink().getId(), Resource.PETROLEUM_COKE), 0.001f);
        assertTrue(factory.getProblems(settings).isEmpty(), factory.getProblems(settings).toString());
        assertEquals(Set.of(Resource.PLASTIC), factory.getOutputs(settings).keySet());
    }

    // every left over of every craftable item can be processed with its first option without problems
    @Test
    void everyLeftoverCanBeProcessed() {
        GameSettings settings = new GameSettings();
        java.util.List<String> problems = new java.util.ArrayList<>();
        for (Resource target : Resource.values()) {
            if (ProductionPlanner.options(target, settings).stream().allMatch(Source::isExtractor)) {
                continue;
            }
            Plan first = ProductionPlanner.plan(request(target, 10, settings, Set.of(), Map.of(), true));
            Map<Resource, Source> process = new java.util.EnumMap<>(Resource.class);
            first.offered().keySet().forEach(r -> ProductionPlanner.processOptions(r, settings).stream()
                    .filter(s -> s.machine() != Machines.NUCLEAR_POWER_PLANT).findFirst()
                    .ifPresent(s -> process.put(r, s)));
            if (process.isEmpty()) {
                continue;
            }
            Plan plan = ProductionPlanner.plan(new Request(target, 10, settings, Map.of(), Set.of(),
                    Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of(), process, Set.of(), Set.of()));
            Factory factory = new Factory("Plan", 0, 0);
            PlanBuilder.buildAll(factory, plan);
            factory.getProblems(settings).forEach(p -> problems.add(target + ": " + p));
            factory.getInputs(settings).forEach((r, missing) -> {
                if (missing > plan.inputs().getOrDefault(r, 0f) + 0.01f) {
                    problems.add(target + ": " + r + " missing " + missing);
                }
            });
        }
        assertEquals(java.util.List.of(), problems, problems.size() + " problems");
    }

    // Aluminum: the water of the Aluminum Scrap goes to the Alumina Solution, the silica of the Alumina Solution to
    // the Aluminum Ingot -> less water extracted, less quartz mined, nothing goes out but the ingots
    @Test
    void aluminumReusesItsByproducts() {
        GameSettings settings = new GameSettings();
        Plan plan = ProductionPlanner.plan(new Request(Resource.ALUMINUM_INGOT, 60, settings, Map.of(), Set.of(),
                Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of(), Map.of(), Set.of(),
                Set.of(Resource.WATER, Resource.SILICA)));
        assertEquals(Set.of(Resource.WATER, Resource.SILICA), plan.reusable());
        assertEquals(30f, plan.reused().get(Resource.WATER), 0.001f);
        assertEquals(25f, plan.reused().get(Resource.SILICA), 0.001f);
        assertTrue(plan.leftovers().isEmpty(), plan.leftovers().toString());
        assertEquals(30f, plan.step(Resource.WATER).fromLeftover(), 0.001f);
        assertEquals(60f, plan.step(Resource.WATER).built(), 0.001f);       // 90 needed, 30 from the scrap
        assertEquals(50f, plan.step(Resource.SILICA).built(), 0.001f);      // 75 needed, 25 from the solution

        Factory factory = new Factory("Plan", 0, 0);
        PlanBuilder.build(factory, plan);
        assertTrue(factory.getProblems(settings).isEmpty(), factory.getProblems(settings).toString());
        assertTrue(factory.getInputs(settings).isEmpty(), factory.getInputs(settings).toString());
        assertEquals(Map.of(Resource.ALUMINUM_INGOT, 60f), factory.getOutputs(settings));
    }

    // every reusable left over of every craftable item, both clock modes, alternates off / all
    @Test
    void everyLeftoverCanBeReused() {
        java.util.List<String> problems = new java.util.ArrayList<>();
        for (GameSettings.AltRecipes alternates : GameSettings.AltRecipes.values()) {
            GameSettings settings = new GameSettings();
            settings.setAltRecipes(alternates);
            for (boolean exact : new boolean[]{true, false}) {
                for (Resource target : Resource.values()) {
                    if (ProductionPlanner.options(target, settings).stream().allMatch(Source::isExtractor)) {
                        continue;
                    }
                    Plan first = ProductionPlanner.plan(request(target, 10, settings, Set.of(), Map.of(), exact));
                    if (first.reusable().isEmpty()) {
                        continue;
                    }
                    Plan plan = ProductionPlanner.plan(new Request(target, 10, settings, Map.of(), Set.of(),
                            Machines.MINER_MK1, ResourceQuality.NORMAL, exact, Map.of(), Map.of(), Set.of(),
                            first.reusable()));
                    String name = target + " " + alternates + (exact ? " exact" : " whole");
                    Factory factory = new Factory("Plan", 0, 0);
                    PlanBuilder.build(factory, plan);
                    factory.getProblems(settings).forEach(p -> problems.add(name + ": " + p));
                    factory.getInputs(settings).forEach((r, missing) -> {
                        if (missing > plan.inputs().getOrDefault(r, 0f) + 0.01f) {
                            problems.add(name + ": " + r + " missing " + missing);
                        }
                    });
                    if (factory.getOutputs(settings).getOrDefault(target, 0f) < 10 - 0.01f) {
                        problems.add(name + ": makes " + factory.getOutputs(settings).get(target));
                    }
                }
            }
        }
        assertEquals(java.util.List.of(), problems, problems.size() + " problems");
    }

    // ---------- Power target ----------

    private static Plan power(Source fuel, float megawatts, boolean exactClock) {
        return ProductionPlanner.plan(new Request(null, 0, new GameSettings(), Map.of(), Set.of(), Machines.MINER_MK1,
                ResourceQuality.NORMAL, exactClock, Map.of(), Map.of(), Set.of(), Set.of(),
                new ProductionPlanner.Power(fuel, megawatts)));
    }

    // 300 MW from coal: 4 generators burn 60 coal (1 miner on a normal node) and 180 m3 water (2 extractors at 75 %)
    @Test
    void powerFromCoal() {
        GameSettings settings = new GameSettings();
        Plan plan = power(new Source(Machines.COAL_GENERATOR, CoalGeneratorFuels.COAL), 300, true);
        assertEquals(4, plan.generators().quantity());
        assertEquals(1f, plan.generators().clockSpeed(), 0.000001f);
        assertEquals(60f, plan.step(Resource.COAL).amountPerMinute(), 0.001f);
        assertEquals(1, plan.step(Resource.COAL).quantity());
        assertEquals(2, plan.step(Resource.WATER).quantity());
        assertEquals(0.75f, plan.step(Resource.WATER).clockSpeed(), 0.000001f);
        assertTrue(plan.inputs().isEmpty());
        assertTrue(plan.offered().isEmpty());

        Factory factory = new Factory("Power", 0, 0);
        PlanBuilder.Built built = PlanBuilder.buildAll(factory, plan);
        assertNotNull(built.generators());
        assertTrue(factory.getProblems(settings).isEmpty(), factory.getProblems(settings).toString());
        assertTrue(factory.getInputs(settings).isEmpty(), factory.getInputs(settings).toString());
        assertTrue(factory.getOutputs(settings).isEmpty(), factory.getOutputs(settings).toString());
        assertEquals(300f, factory.getPowerProduction(settings), 0.01f);
    }

    // 100 MW = 1.33 generators: 2 at 66.6667 % (never less than asked), or 2 at 100 % with whole machines
    @Test
    void powerClockSpeed() {
        Source coal = new Source(Machines.COAL_GENERATOR, CoalGeneratorFuels.COAL);
        Plan exact = power(coal, 100, true);
        assertEquals(2, exact.generators().quantity());
        assertEquals(0.666667f, exact.generators().clockSpeed(), 0.000001f);
        Plan whole = power(coal, 100, false);
        assertEquals(2, whole.generators().quantity());
        assertEquals(1f, whole.generators().clockSpeed(), 0.000001f);
        assertEquals(30f, whole.step(Resource.COAL).amountPerMinute(), 0.001f);
    }

    // nuclear waste is a left over that can be sunk / processed like the others; leaves can not be made (from outside)
    @Test
    void powerWasteAndInputs() {
        Plan nuclear = power(new Source(Machines.NUCLEAR_POWER_PLANT,
                de.waifjyux.satisfactorycalculator.backend.recipe.recipes.NuclearPowerPlantFuels.URANIUM_FUEL_ROD), 2500, true);
        assertEquals(10f, nuclear.offered().get(Resource.URANIUM_WASTE), 0.001f);
        assertEquals(10f, nuclear.leftovers().get(Resource.URANIUM_WASTE), 0.001f);
        Plan leaves = power(new Source(Machines.BIOMASS_BURNER,
                de.waifjyux.satisfactorycalculator.backend.recipe.recipes.BiomassBurnerFuels.LEAVES), 60, true);
        assertEquals(2, leaves.generators().quantity());
        assertTrue(leaves.inputs().containsKey(Resource.LEAVES));
    }

    // every fuel: built without problems, makes at least the asked power
    @Test
    void everyFuelCanBePlanned() {
        GameSettings settings = new GameSettings();
        java.util.List<String> problems = new java.util.ArrayList<>();
        for (Source fuel : ProductionPlanner.powerOptions()) {
            for (boolean exact : new boolean[]{true, false}) {
                Plan plan = power(fuel, 500, exact);
                Factory factory = new Factory("Power", 0, 0);
                PlanBuilder.buildAll(factory, plan);
                factory.connectPorts(settings);
                if (!factory.getProblems(settings).isEmpty()) {
                    problems.add(fuel.name() + ": " + factory.getProblems(settings));
                }
                if (factory.getPowerProduction(settings) < 500 - 0.01f) {
                    problems.add(fuel.name() + ": only " + factory.getPowerProduction(settings) + " MW");
                }
            }
        }
        assertEquals(java.util.List.of(), problems, problems.size() + " problems");
    }
}

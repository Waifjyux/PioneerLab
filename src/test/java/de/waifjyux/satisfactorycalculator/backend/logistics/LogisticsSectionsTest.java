package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ConstructorRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.SmelterRecipes;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import de.waifjyux.satisfactorycalculator.backend.ui.LogisticsSave;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// user 2026-12-03: switching to simple keeps the logistics layout, switching back lays only the changed sections again
// (or keeps the belts and cleans up, or goes back to the layout as it was left)
class LogisticsSectionsTest {

    // two chains side by side: iron (miner -> 2 smelters -> 2 plate constructors) and copper (miner -> 2 smelters ->
    // 4 wire constructors), both to the output port, switched to the logistics mode
    private static Factory twoChains(GameSettings settings) {
        Factory f = new Factory("two", 0, 0);
        FactoryMachine ironMiner = miner(f, Resource.IRON_ORE, 60);
        FactoryMachine ironSmelters = machine(f, Machines.SMELTER, 2, 60, 300);
        ironSmelters.setRecipe(SmelterRecipes.IRON_INGOT);
        FactoryMachine plates = machine(f, Machines.CONSTRUCTOR, 2, 60, 540);
        plates.setRecipe(ConstructorRecipes.IRON_PLATE);
        FactoryMachine copperMiner = miner(f, Resource.COPPER_ORE, 60 + 3 * 260);
        FactoryMachine copperSmelters = machine(f, Machines.SMELTER, 2, 60 + 3 * 260, 300);
        copperSmelters.setRecipe(SmelterRecipes.COPPER_INGOT);
        FactoryMachine wire = machine(f, Machines.CONSTRUCTOR, 4, 60 + 3 * 260, 540);
        wire.setRecipe(ConstructorRecipes.WIRE);
        f.connect(ironMiner.getId(), ironSmelters.getId(), Resource.IRON_ORE, settings);
        f.connect(ironSmelters.getId(), plates.getId(), Resource.IRON_INGOT, settings);
        f.connect(copperMiner.getId(), copperSmelters.getId(), Resource.COPPER_ORE, settings);
        f.connect(copperSmelters.getId(), wire.getId(), Resource.COPPER_INGOT, settings);
        f.connectPorts(settings);
        LogisticsBuilder.toLogistics(f, settings, true);
        f.refresh(settings);
        return f;
    }

    private static FactoryMachine miner(Factory f, Resource ore, double x) {
        FactoryMachine m = machine(f, Machines.MINER_MK1, 1, x, 60);
        m.setExtractedResource(ore);
        m.setNodeQuality(ResourceQuality.NORMAL);
        return m;
    }

    private static FactoryMachine machine(Factory f, Machines type, int quantity, double x, double y) {
        FactoryMachine m = f.addMachine(type);
        m.setQuantity(quantity);
        m.setPosition(x, y);
        return m;
    }

    private static FactoryMachine of(Factory f, Object recipe) {
        return f.getMachines().stream().filter(m -> recipe.equals(m.getRecipe())).findFirst().orElseThrow();
    }

    // the parts (type, place, turn) and belts (ends, tier) of the lines that carry these resources
    private static Set<String> layout(Factory f, Set<Resource> resources) {
        Logistics lx = f.getLogistics();
        Map<Integer, Resource> res = LogisticsEditor.resolve(lx.getBelts()).belts();
        Set<String> out = new TreeSet<>();
        Set<Integer> parts = new HashSet<>();
        for (Belt b : lx.getBelts()) {
            if (resources.contains(res.get(b.id()))) {
                out.add("belt " + b.from() + " -> " + b.to() + " " + b.tier());
                for (End e : List.of(b.from(), b.to())) {
                    if (e.kind() == End.Kind.PART) {
                        parts.add(e.id());
                    }
                }
            }
        }
        for (int id : parts) {
            Part p = lx.findPart(id);
            out.add("part " + id + " " + p.getType() + " " + p.getX() + "," + p.getY() + " r" + p.getRotation());
        }
        return out;
    }

    private static Map<Integer, String> places(Factory f) {
        Map<Integer, String> map = new java.util.HashMap<>();
        f.getMachines().forEach(m -> map.put(m.getId(), m.getX() + "," + m.getY() + " x" + m.getQuantity()));
        return map;
    }

    private static void allRun(Factory f) {
        f.getLogistics().getResult().instances().forEach((id, ratios) -> {
            for (float r : ratios) {
                assertEquals(1f, r, 1e-3, f.getMachine(id).getMachine() + " " + f.getMachine(id).getRecipe() + " runs at " + r);
            }
        });
    }

    @Test
    void switchingBackAndForthKeepsEverything() {
        GameSettings settings = new GameSettings();
        Factory f = twoChains(settings);
        Set<Resource> all = Set.of(Resource.values());
        Set<String> before = layout(f, all);
        Map<Integer, String> logisticsPlaces = places(f);
        Map<Integer, double[]> simplePlaces = f.getLogistics().getSimplePlaces();
        assertNotNull(simplePlaces);
        LogisticsBuilder.toSimple(f);
        assertNull(f.getLogistics());
        assertNotNull(f.getLogisticsSave());
        // the machines are where they were in the simple mode
        f.getMachines().forEach(m -> assertEquals(simplePlaces.get(m.getId())[0], m.getX(), 1e-6));
        assertFalse(LogisticsSections.hasChanges(f));
        LogisticsSections.restore(f, settings, LogisticsSections.Choice.RELAY);
        f.refresh(settings);
        assertEquals(before, layout(f, all));
        assertEquals(logisticsPlaces, places(f));
        assertNull(f.getLogisticsSave());
        allRun(f);
        // and again (simple places kept through the round trip)
        LogisticsBuilder.toSimple(f);
        f.getMachines().forEach(m -> assertEquals(simplePlaces.get(m.getId())[1], m.getY(), 1e-6));
        LogisticsSections.restore(f, settings, LogisticsSections.Choice.RELAY);
        f.refresh(settings);
        assertEquals(before, layout(f, all));
    }

    @Test
    void onlyTheChangedSectionIsLaidAgain() {
        GameSettings settings = new GameSettings();
        Factory f = twoChains(settings);
        Set<Resource> iron = Set.of(Resource.IRON_ORE, Resource.IRON_INGOT, Resource.IRON_PLATE);
        Set<String> ironBefore = layout(f, iron);
        assertFalse(ironBefore.isEmpty());
        LogisticsBuilder.toSimple(f);
        // simple mode: only 2 wire constructors, the rest of the ingots go out of the factory
        FactoryMachine wire = of(f, ConstructorRecipes.WIRE);
        wire.setQuantity(2);
        Connection c = f.getConnections().stream().filter(x -> x.toMachineId() == wire.getId()
                && x.resource() == Resource.COPPER_INGOT).findFirst().orElseThrow();
        f.changeConnectionAmount(c, 30, settings);
        f.getConnections().removeIf(x -> x.fromMachineId() == wire.getId() && x.toMachineId() == Factory.PORT);
        f.connectPorts(settings);
        Set<Integer> changed = LogisticsSections.changed(f);
        assertTrue(changed.contains(wire.getId()));
        assertFalse(changed.contains(of(f, SmelterRecipes.IRON_INGOT).getId()));
        LogisticsSections.restore(f, settings, LogisticsSections.Choice.RELAY);
        f.refresh(settings);
        // the iron chain is exactly as it was, copper runs with 2 wire makers, the rest of the ingots goes out
        assertEquals(ironBefore, layout(f, iron));
        assertEquals(2, f.getLogistics().getResult().instances().get(wire.getId()).length);
        allRun(f);
        assertEquals(60, f.getPortOutputs().get(Resource.WIRE), 1e-2);
        assertEquals(30, f.getPortOutputs().get(Resource.COPPER_INGOT), 1e-2);
    }

    @Test
    void newMachineGetsAPlaceAndItsSection() {
        GameSettings settings = new GameSettings();
        Factory f = twoChains(settings);
        Set<Resource> copper = Set.of(Resource.COPPER_ORE, Resource.COPPER_INGOT, Resource.WIRE);
        Set<String> copperBefore = layout(f, copper);
        LogisticsBuilder.toSimple(f);
        // one more plate constructor next to the others (the ingots are shared)
        FactoryMachine plates = of(f, ConstructorRecipes.IRON_PLATE);
        FactoryMachine more = machine(f, Machines.CONSTRUCTOR, 1, plates.getX() + 260, plates.getY());
        more.setRecipe(ConstructorRecipes.IRON_PLATE);
        f.connect(of(f, SmelterRecipes.IRON_INGOT).getId(), more.getId(), Resource.IRON_INGOT, settings);
        f.connectPorts(settings);
        LogisticsSections.restore(f, settings, LogisticsSections.Choice.RELAY);
        f.refresh(settings);
        assertEquals(copperBefore, layout(f, copper));
        // the new constructor is in the row of the plates (logistics view), right of them, and gets its belts
        FactoryMachine platesNow = f.getMachine(plates.getId());
        FactoryMachine moreNow = f.getMachine(more.getId());
        assertEquals(platesNow.getY(), moreNow.getY(), 1e-6);
        assertTrue(moreNow.getX() >= platesNow.getX() + LogisticsGrid.width(platesNow));
        assertTrue(f.getLogistics().getBelts().stream().anyMatch(b -> b.to().kind() == End.Kind.MACHINE && b.to().id() == more.getId()));
    }

    @Test
    void keepCleansUpAndResetGoesBack() {
        GameSettings settings = new GameSettings();
        Factory f = twoChains(settings);
        Set<String> before = layout(f, Set.of(Resource.values()));
        Map<Integer, String> placesBefore = places(f);
        LogisticsBuilder.toSimple(f);
        FactoryMachine wire = of(f, ConstructorRecipes.WIRE);
        f.removeMachine(wire.getId());
        f.connectPorts(settings);
        Factory simple = f.copy();
        // keep: the copper ingot line led to the wire makers, it goes; nothing hangs in the air
        LogisticsSections.restore(f, settings, LogisticsSections.Choice.KEEP);
        f.refresh(settings);
        Logistics lx = f.getLogistics();
        for (Part p : lx.getParts()) {
            assertTrue(lx.getBelts().stream().anyMatch(b -> b.to().kind() == End.Kind.PART && b.to().id() == p.getId()));
            assertTrue(lx.getBelts().stream().anyMatch(b -> b.from().kind() == End.Kind.PART && b.from().id() == p.getId()));
        }
        assertTrue(lx.getBelts().stream().noneMatch(b -> b.to().kind() == End.Kind.MACHINE && b.to().id() == wire.getId()));
        // reset: exactly as the logistics mode was left, the wire makers are back
        f.replaceContent(simple.copy());
        LogisticsSections.restore(f, settings, LogisticsSections.Choice.RESET);
        f.refresh(settings);
        assertEquals(before, layout(f, Set.of(Resource.values())));
        assertEquals(placesBefore, places(f));
        allRun(f);
    }

    @Test
    void keptLayoutIsSavedAndPreparedInTheBackground() {
        GameSettings settings = new GameSettings();
        FactorySave save = new FactorySave("w");
        Factory f = twoChains(save.getSettings());
        save.getFactories().add(f);
        Set<Resource> iron = Set.of(Resource.IRON_ORE, Resource.IRON_INGOT, Resource.IRON_PLATE);
        Set<String> ironBefore = layout(f, iron);
        LogisticsBuilder.toSimple(f);
        FactorySave loaded = FactorySave.fromJson(save.toJson());
        Factory g = loaded.getFactories().getFirst();
        assertNotNull(g.getLogisticsSave());
        assertEquals(f.getLogisticsSave().getId(), g.getLogisticsSave().getId());
        // a change, prepared on a copy (what the background does), then used when switching back
        FactoryMachine wire = of(g, ConstructorRecipes.WIRE);
        wire.setClockSpeed(0.5f);
        LogisticsSections.Prepared prepared = LogisticsSections.prepare(LogisticsSave.simpleCopy(g), loaded.getSettings());
        g.setPrepared(prepared);
        assertEquals(prepared.key(), LogisticsSave.fingerprint(g, loaded.getSettings()));
        LogisticsSections.restore(g, loaded.getSettings(), LogisticsSections.Choice.RELAY);
        assertSame(prepared.logistics(), g.getLogistics());
        g.refresh(loaded.getSettings());
        assertEquals(ironBefore, layout(g, iron));
        // a factory moved in the simple mode: the kept layout moves along
        Factory h = twoChains(settings);
        LogisticsBuilder.toSimple(h);
        double x0 = h.getLogisticsSave().getMachines().getFirst().getX();
        h.shiftKept(260, 0);
        assertEquals(x0 + 260, h.getLogisticsSave().getMachines().getFirst().getX(), 1e-6);
    }
}

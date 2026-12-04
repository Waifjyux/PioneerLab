package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ConstructorRecipes;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.SmelterRecipes;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// Factory.follow: a change at the top goes down the belts (user 2026-12-04: miner on copper connected to a smelter
// could not be changed any more)
class FollowTest {

    private final GameSettings settings = new GameSettings();

    @Test
    void minerChangeGoesDownTheChain() {
        Factory f = new Factory("F", 0, 0);
        FactoryMachine miner = f.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.COPPER_ORE);
        miner.setNodeQuality(ResourceQuality.NORMAL);
        FactoryMachine smelter = f.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.COPPER_INGOT);
        FactoryMachine wire = f.addMachine(Machines.CONSTRUCTOR);
        wire.setRecipe(ConstructorRecipes.WIRE);
        FactoryMachine cable = f.addMachine(Machines.CONSTRUCTOR);
        cable.setRecipe(ConstructorRecipes.CABLE);
        f.connect(miner.getId(), smelter.getId(), Resource.COPPER_ORE, 30f);
        f.connect(smelter.getId(), wire.getId(), Resource.COPPER_INGOT, 15f);
        f.connect(wire.getId(), cable.getId(), Resource.WIRE, 30f);

        miner.setExtractedResource(Resource.IRON_ORE);
        Set<Integer> changed = f.follow(miner.getId(), settings);
        f.removeInvalidConnections();

        assertEquals(SmelterRecipes.IRON_INGOT, smelter.getRecipe(), "one smelter recipe takes iron ore");
        assertTrue(wire.isOpen(), "plate / rod both take iron ingots: the constructor is open to pick again");
        assertEquals(Set.of(smelter.getId(), wire.getId()), changed);
        assertTrue(f.getConnections().stream().anyMatch(c -> c.fromMachineId() == miner.getId() && c.resource() == Resource.IRON_ORE));
        assertTrue(f.getConnections().stream().anyMatch(c -> c.fromMachineId() == smelter.getId() && c.resource() == Resource.IRON_INGOT));
        // the open constructor could still make wire from iron ingots (Iron Wire alternate): the belt stays until a
        // recipe is picked, cable keeps its recipe
        assertTrue(f.getConnections().stream().anyMatch(c -> c.resource() == Resource.WIRE));
        wire.setRecipe(ConstructorRecipes.IRON_PLATE);
        f.follow(wire.getId(), settings);
        f.removeInvalidConnections();
        assertTrue(f.getConnections().stream().noneMatch(c -> c.resource() == Resource.WIRE), "cable takes no plates");
        assertEquals(ConstructorRecipes.CABLE, cable.getRecipe());
    }

    @Test
    void openTargetJustTakesTheNewProduct() {
        Factory f = new Factory("F", 0, 0);
        FactoryMachine miner = f.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.COPPER_ORE);
        miner.setNodeQuality(ResourceQuality.NORMAL);
        FactoryMachine smelter = f.addMachine(Machines.SMELTER);
        f.connect(miner.getId(), smelter.getId(), Resource.COPPER_ORE, 30f);

        miner.setExtractedResource(Resource.CATERIUM_ORE);
        f.follow(miner.getId(), settings);
        f.removeInvalidConnections();
        assertEquals(1, f.getConnections().size());
        assertEquals(Resource.CATERIUM_ORE, f.getConnections().getFirst().resource());
        assertTrue(smelter.isOpen(), "an open machine stays open (it picks with autoChoose when connected)");
    }

    @Test
    void noFittingRecipeKeepsTheTargetAndRemovesTheBelt() {
        Factory f = new Factory("F", 0, 0);
        FactoryMachine miner = f.addMachine(Machines.MINER_MK1);
        miner.setExtractedResource(Resource.COPPER_ORE);
        miner.setNodeQuality(ResourceQuality.NORMAL);
        FactoryMachine smelter = f.addMachine(Machines.SMELTER);
        smelter.setRecipe(SmelterRecipes.COPPER_INGOT);
        f.connect(miner.getId(), smelter.getId(), Resource.COPPER_ORE, 30f);

        miner.setExtractedResource(Resource.COAL);  // nothing in a smelter takes coal
        assertTrue(f.follow(miner.getId(), settings).isEmpty());
        assertEquals(1, f.removeInvalidConnections());
        assertEquals(SmelterRecipes.COPPER_INGOT, smelter.getRecipe());
    }

    @Test
    void newWorldStartsWithMk1BeltsAndPipes() {
        FactorySave save = FactorySave.newWorld("W");
        assertEquals(Transport.BELT_MK1, save.getSettings().beltLimit());
        assertEquals(Transport.PIPE_MK1, save.getSettings().pipeLimit());
        assertEquals(Machines.MINER_MK1, save.getSettings().minerTier());
        FactorySave loaded = FactorySave.fromJson(save.toJson());
        assertEquals(Transport.BELT_MK1, loaded.getSettings().beltLimit());
        // old saves without tiers keep everything
        assertEquals(Transport.BELT_MK6, new FactorySave("Old").getSettings().beltLimit());
    }
}

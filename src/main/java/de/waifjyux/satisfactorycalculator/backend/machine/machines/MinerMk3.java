package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.Arrays;
import java.util.List;

public class MinerMk3 extends Machine implements MachineOutput, MachinePowerConsumption, MachineResourceExtraction {

    // All solid resources with a resource node
    private static final List<Resource> VALID_RESOURCES = Arrays.stream(Resource.values())
            .filter(resource -> resource.hasResourceNode() && !resource.isFluid())
            .toList();

    public MinerMk3() {
        super("Miner Mk.3");
    }

    @Override
    public boolean hasOutputFluid() {
        return false;
    }

    @Override
    public boolean hasOutputItem() {
        return true;
    }

    @Override
    public int getPowerConsumption() {
        return -45;
    }

    @Override
    public List<Resource> getValidResources() {
        return VALID_RESOURCES;
    }

    @Override
    public float getExtractionMultiplier(Resource resource) {
        return 4f;
    }

}

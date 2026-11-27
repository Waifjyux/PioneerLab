package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.Arrays;
import java.util.List;

public class MinerMk2 extends Machine implements MachineOutput, MachinePowerConsumption, MachineResourceExtraction {

    // All solid resources with a resource node
    private static final List<Resource> VALID_RESOURCES = Arrays.stream(Resource.values())
            .filter(resource -> resource.hasResourceNode() && !resource.isFluid())
            .toList();

    public MinerMk2() {
        super("Miner Mk.2");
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
        return -15;
    }

    @Override
    public List<Resource> getValidResources() {
        return VALID_RESOURCES;
    }

    @Override
    public float getExtractionMultiplier(Resource resource) {
        return 2f;
    }

}

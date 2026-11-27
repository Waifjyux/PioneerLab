package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

public class OilExtractor extends Machine implements MachineOutput, MachinePowerConsumption, MachineResourceExtraction {

    private static final List<Resource> VALID_RESOURCES = List.of(Resource.CRUDE_OIL);

    public OilExtractor() {
        super("Oil Extractor");
    }

    @Override
    public boolean hasOutputFluid() {
        return true;
    }

    @Override
    public boolean hasOutputItem() {
        return false;
    }

    @Override
    public int getPowerConsumption() {
        return -40;
    }

    @Override
    public List<Resource> getValidResources() {
        return VALID_RESOURCES;
    }

    @Override
    public float getExtractionMultiplier(Resource resource) {
        return 1f;
    }

}

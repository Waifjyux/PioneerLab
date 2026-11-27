package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

public class AwesomeSink extends Machine implements MachineItemInput, MachinePowerConsumption {

    public AwesomeSink() {
        super("AWESOME Sink");
    }

    @Override
    public int getInputItemAmount() {
        return 1;
    }

    @Override
    public int getPowerConsumption() {
        return -30;
    }

}

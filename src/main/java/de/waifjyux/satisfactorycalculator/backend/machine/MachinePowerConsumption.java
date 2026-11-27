package de.waifjyux.satisfactorycalculator.backend.machine;

public interface MachinePowerConsumption {

    // Returns the power consumption of the machine in MW
    // Negative values for Machines and positive values for generators
    int getPowerConsumption();

}

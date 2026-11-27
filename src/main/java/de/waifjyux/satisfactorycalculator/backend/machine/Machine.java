package de.waifjyux.satisfactorycalculator.backend.machine;

import lombok.Getter;

@Getter
public class Machine {

    private final String name;

    protected Machine(String name) {
        this.name = name;
    }

}

package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

// A belt / pipe inside a factory: fromMachineId sends amountPerMinute of resource to toMachineId
public record Connection(int fromMachineId, int toMachineId, Resource resource, float amountPerMinute) {

    public String toJson() {
        return Json.write(this);
    }

    public static Connection fromJson(String json) {
        return Json.read(json, Connection.class);
    }

}

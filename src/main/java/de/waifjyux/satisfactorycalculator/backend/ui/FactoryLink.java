package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

// Transport between two factories (index in FactorySave.factories): what fromFactory has left goes to what toFactory
// still needs. Inside a factory it is a pool, no machine is named (belt / train / drone is not modelled yet).
public record FactoryLink(int fromFactory, int toFactory, Resource resource, float amountPerMinute) {
}

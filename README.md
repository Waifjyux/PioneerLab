# PioneerLab

A production calculator for **Satisfactory 1.2**. Plan your factories on a grid, connect machines and see what goes in,
what comes out and how much power everything needs. Saves are stored as plain json, so they can be shared as a file
or as text.

> Work in progress: the backend (game data, calculations, save format) is in place, the ui is next.

## Features

- **All game data of Satisfactory 1.2**
  - every item and fluid that is used or produced by a machine
  - all 276 machine recipes (standard + alternate), one enum per machine
  - all machines: extractors, production buildings and generators, incl. power values
  - generator fuels (Biomass Burner, Coal / Fuel Generator, Nuclear Power Plant, Alien Power Augmenter)
  - resource nodes (impure / normal / pure) and extraction rates per miner / extractor tier
  - data verified against the game's own `CommunityResources/Docs/en-US.json`
- **Calculations**
  - inputs / outputs per minute of a machine group
  - overclocking (1 % – 250 %) and Somersloops (production amplifier)
  - power consumption incl. overclock exponent, recipe-dependent power (Particle Accelerator, Converter,
    Quantum Encoder) and geyser-dependent power (Geothermal Generator)
  - game settings: recipe cost multiplier and power consumption multiplier
- **Factories**
  - machines are connected via connections (belts / pipes) with an amount per minute
  - factory **inputs** = everything that is consumed but not delivered by another machine
  - factory **outputs** = everything that is produced but not used by another machine
  - power balance per factory and per save
- **Saves** – `FactorySave → Factory → FactoryMachine / Connection`, every part can be converted to / from json

## Example

```java
FactorySave save = new FactorySave("My World");
Factory factory = save.addFactory("Iron", 0, 0);

FactoryMachine miner = factory.addMachine(Machines.MINER_MK1);
miner.setExtractedResource(Resource.IRON_ORE);
miner.setNodeQuality(ResourceQuality.NORMAL);

FactoryMachine smelter = factory.addMachine(Machines.SMELTER);
smelter.setRecipe(SmelterRecipes.IRON_INGOT);

factory.connect(miner.getId(), smelter.getId(), Resource.IRON_ORE, 30f);

factory.getOutputs(save.getSettings());   // {IRON_ORE=30.0, IRON_INGOT=30.0}
save.save(Path.of("my-world.json"));
```

## Tech stack

- Java 21, Spring Boot 4, Vaadin, Lombok
- Jackson 3 for json

## Build & run

```bash
./mvnw compile        # build
./mvnw test           # run tests
./mvnw spring-boot:run
```

## Roadmap

- [ ] Vaadin ui: factory grid, machine and connection editor
- [ ] belt / pipe limits
- [ ] recipe lookup / solver ("what do I need for 10 Heavy Modular Frames per minute?")
- [ ] connections between factories

## Disclaimer

PioneerLab is a fan project and not affiliated with Coffee Stain Studios. Satisfactory is a trademark of
Coffee Stain Studios.

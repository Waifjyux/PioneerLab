package de.waifjyux.satisfactorycalculator.backend.resource;

import lombok.Getter;

/**
 * Every item and fluid in Satisfactory (1.2) that goes into or comes out of a machine
 * (extractors, production buildings, generators).
 */
@Getter
public enum Resource {

    // ---------- Raw resources ----------
    // Node amounts per minute at 100% clock speed (impure, normal, pure), measured with the lowest tier machine:
    // ores & SAM -> Miner Mk.1, crude oil -> Oil Extractor, water & nitrogen gas -> Resource Well Extractor.
    // Water Extractors need no node (fixed 120 m³/min).
    IRON_ORE("Iron Ore", new ResourceNode(30, 60, 120)),
    COPPER_ORE("Copper Ore", new ResourceNode(30, 60, 120)),
    LIMESTONE("Limestone", new ResourceNode(30, 60, 120)),
    COAL("Coal", new ResourceNode(30, 60, 120)),
    CATERIUM_ORE("Caterium Ore", new ResourceNode(30, 60, 120)),
    RAW_QUARTZ("Raw Quartz", new ResourceNode(30, 60, 120)),
    SULFUR("Sulfur", new ResourceNode(30, 60, 120)),
    BAUXITE("Bauxite", new ResourceNode(30, 60, 120)),
    URANIUM("Uranium", new ResourceNode(30, 60, 120)),
    SAM("SAM", new ResourceNode(30, 60, 120)),
    WATER("Water", true, new ResourceNode(30, 60, 120)),
    CRUDE_OIL("Crude Oil", true, new ResourceNode(60, 120, 240)),
    NITROGEN_GAS("Nitrogen Gas", true, new ResourceNode(30, 60, 120)),

    // ---------- Biomass / alien organics ----------
    LEAVES("Leaves"),
    WOOD("Wood"),
    MYCELIA("Mycelia"),
    HOG_REMAINS("Hog Remains"),
    SPITTER_REMAINS("Spitter Remains"),
    STINGER_REMAINS("Stinger Remains"),
    HATCHER_REMAINS("Hatcher Remains"),
    ALIEN_PROTEIN("Alien Protein"),
    ALIEN_DNA_CAPSULE("Alien DNA Capsule"),
    BIOMASS("Biomass"),
    SOLID_BIOFUEL("Solid Biofuel"),
    FABRIC("Fabric"),
    BLUE_POWER_SLUG("Blue Power Slug"),
    YELLOW_POWER_SLUG("Yellow Power Slug"),
    PURPLE_POWER_SLUG("Purple Power Slug"),
    POWER_SHARD("Power Shard"),

    // ---------- Ingots ----------
    IRON_INGOT("Iron Ingot"),
    COPPER_INGOT("Copper Ingot"),
    CATERIUM_INGOT("Caterium Ingot"),
    STEEL_INGOT("Steel Ingot"),
    ALUMINUM_INGOT("Aluminum Ingot"),
    FICSITE_INGOT("Ficsite Ingot"),

    // ---------- Minerals ----------
    CONCRETE("Concrete"),
    QUARTZ_CRYSTAL("Quartz Crystal"),
    SILICA("Silica"),
    COPPER_POWDER("Copper Powder"),
    POLYMER_RESIN("Polymer Resin"),
    PETROLEUM_COKE("Petroleum Coke"),
    COMPACTED_COAL("Compacted Coal"),
    ALUMINUM_SCRAP("Aluminum Scrap"),
    DIAMONDS("Diamonds"),
    TIME_CRYSTAL("Time Crystal"),
    DARK_MATTER_CRYSTAL("Dark Matter Crystal"),
    REANIMATED_SAM("Reanimated SAM"),
    SAM_FLUCTUATOR("SAM Fluctuator"),

    // ---------- Standard parts ----------
    IRON_PLATE("Iron Plate"),
    IRON_ROD("Iron Rod"),
    SCREW("Screws"),
    REINFORCED_IRON_PLATE("Reinforced Iron Plate"),
    MODULAR_FRAME("Modular Frame"),
    HEAVY_MODULAR_FRAME("Heavy Modular Frame"),
    FUSED_MODULAR_FRAME("Fused Modular Frame"),
    STEEL_BEAM("Steel Beam"),
    STEEL_PIPE("Steel Pipe"),
    ENCASED_INDUSTRIAL_BEAM("Encased Industrial Beam"),
    COPPER_SHEET("Copper Sheet"),
    ALCLAD_ALUMINUM_SHEET("Alclad Aluminum Sheet"),
    ALUMINUM_CASING("Aluminum Casing"),
    FICSITE_TRIGON("Ficsite Trigon"),
    PLASTIC("Plastic"),
    RUBBER("Rubber"),

    // ---------- Industrial parts ----------
    ROTOR("Rotor"),
    STATOR("Stator"),
    MOTOR("Motor"),
    TURBO_MOTOR("Turbo Motor"),
    BATTERY("Battery"),
    HEAT_SINK("Heat Sink"),
    COOLING_SYSTEM("Cooling System"),
    RADIO_CONTROL_UNIT("Radio Control Unit"),

    // ---------- Electronics ----------
    WIRE("Wire"),
    CABLE("Cable"),
    QUICKWIRE("Quickwire"),
    CIRCUIT_BOARD("Circuit Board"),
    AI_LIMITER("AI Limiter"),
    HIGH_SPEED_CONNECTOR("High-Speed Connector"),
    CRYSTAL_OSCILLATOR("Crystal Oscillator"),
    COMPUTER("Computer"),
    SUPERCOMPUTER("Supercomputer"),
    SUPERPOSITION_OSCILLATOR("Superposition Oscillator"),
    NEURAL_QUANTUM_PROCESSOR("Neural-Quantum Processor"),

    // ---------- Space Elevator parts ----------
    SMART_PLATING("Smart Plating"),
    VERSATILE_FRAMEWORK("Versatile Framework"),
    AUTOMATED_WIRING("Automated Wiring"),
    MODULAR_ENGINE("Modular Engine"),
    ADAPTIVE_CONTROL_UNIT("Adaptive Control Unit"),
    ASSEMBLY_DIRECTOR_SYSTEM("Assembly Director System"),
    MAGNETIC_FIELD_GENERATOR("Magnetic Field Generator"),
    THERMAL_PROPULSION_ROCKET("Thermal Propulsion Rocket"),
    NUCLEAR_PASTA("Nuclear Pasta"),
    BIOCHEMICAL_SCULPTOR("Biochemical Sculptor"),
    BALLISTIC_WARP_DRIVE("Ballistic Warp Drive"),
    AI_EXPANSION_SERVER("AI Expansion Server"),

    // ---------- Quantum technology ----------
    SINGULARITY_CELL("Singularity Cell"),
    ALIEN_POWER_MATRIX("Alien Power Matrix"),
    EXCITED_PHOTONIC_MATTER("Excited Photonic Matter", true),
    DARK_MATTER_RESIDUE("Dark Matter Residue", true),

    // ---------- Nuclear ----------
    ELECTROMAGNETIC_CONTROL_ROD("Electromagnetic Control Rod"),
    ENCASED_URANIUM_CELL("Encased Uranium Cell"),
    URANIUM_FUEL_ROD("Uranium Fuel Rod"),
    URANIUM_WASTE("Uranium Waste"),
    NON_FISSILE_URANIUM("Non-Fissile Uranium"),
    PLUTONIUM_PELLET("Plutonium Pellet"),
    ENCASED_PLUTONIUM_CELL("Encased Plutonium Cell"),
    PLUTONIUM_FUEL_ROD("Plutonium Fuel Rod"),
    PLUTONIUM_WASTE("Plutonium Waste"),
    FICSONIUM("Ficsonium"),
    FICSONIUM_FUEL_ROD("Ficsonium Fuel Rod"),

    // ---------- Fluids ----------
    HEAVY_OIL_RESIDUE("Heavy Oil Residue", true),
    FUEL("Fuel", true),
    TURBOFUEL("Turbofuel", true),
    ROCKET_FUEL("Rocket Fuel", true),
    IONIZED_FUEL("Ionized Fuel", true),
    LIQUID_BIOFUEL("Liquid Biofuel", true),
    ALUMINA_SOLUTION("Alumina Solution", true),
    SULFURIC_ACID("Sulfuric Acid", true),
    NITRIC_ACID("Nitric Acid", true),
    DISSOLVED_SILICA("Dissolved Silica", true),

    // ---------- Containers / packaged fluids ----------
    EMPTY_CANISTER("Empty Canister"),
    EMPTY_FLUID_TANK("Empty Fluid Tank"),
    PRESSURE_CONVERSION_CUBE("Pressure Conversion Cube"),
    PACKAGED_WATER("Packaged Water"),
    PACKAGED_OIL("Packaged Oil"),
    PACKAGED_HEAVY_OIL_RESIDUE("Packaged Heavy Oil Residue"),
    PACKAGED_FUEL("Packaged Fuel"),
    PACKAGED_TURBOFUEL("Packaged Turbofuel"),
    PACKAGED_ROCKET_FUEL("Packaged Rocket Fuel"),
    PACKAGED_IONIZED_FUEL("Packaged Ionized Fuel"),
    PACKAGED_LIQUID_BIOFUEL("Packaged Liquid Biofuel"),
    PACKAGED_ALUMINA_SOLUTION("Packaged Alumina Solution"),
    PACKAGED_SULFURIC_ACID("Packaged Sulfuric Acid"),
    PACKAGED_NITRIC_ACID("Packaged Nitric Acid"),
    PACKAGED_NITROGEN_GAS("Packaged Nitrogen Gas"),

    // ---------- Consumables / ammo ----------
    BLACK_POWDER("Black Powder"),
    SMOKELESS_POWDER("Smokeless Powder"),
    GAS_FILTER("Gas Filter"),
    IODINE_INFUSED_FILTER("Iodine-Infused Filter"),
    IRON_REBAR("Iron Rebar"),
    STUN_REBAR("Stun Rebar"),
    SHATTER_REBAR("Shatter Rebar"),
    EXPLOSIVE_REBAR("Explosive Rebar"),
    RIFLE_AMMO("Rifle Ammo"),
    HOMING_RIFLE_AMMO("Homing Rifle Ammo"),
    TURBO_RIFLE_AMMO("Turbo Rifle Ammo"),
    NOBELISK("Nobelisk"),
    GAS_NOBELISK("Gas Nobelisk"),
    PULSE_NOBELISK("Pulse Nobelisk"),
    CLUSTER_NOBELISK("Cluster Nobelisk"),
    NUKE_NOBELISK("Nuke Nobelisk"),

    // ---------- Equipment ----------
    PORTABLE_MINER("Portable Miner");

    private final String displayName;
    private final boolean fluid;
    private final ResourceNode resourceNode;

    Resource(String displayName) {
        this(displayName, false);
    }

    Resource(String displayName, boolean fluid) {
        this.displayName = displayName;
        this.fluid = fluid;
        this.resourceNode = null;
    }

    Resource(String displayName, ResourceNode resourceNode) {
        this(displayName, false, resourceNode);
    }

    Resource(String displayName, boolean fluid, ResourceNode resourceNode) {
        this.displayName = displayName;
        this.fluid = fluid;
        this.resourceNode = resourceNode;
    }

    public boolean hasResourceNode() {
        return resourceNode != null;
    }

}

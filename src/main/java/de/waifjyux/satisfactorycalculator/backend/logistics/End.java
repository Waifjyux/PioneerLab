package de.waifjyux.satisfactorycalculator.backend.logistics;

/**
 * One end of a belt / pipe in the logistics mode:
 * MACHINE = connector of one machine of a group (id = machine id, instance = 0 .. quantity - 1, handle = resource name,
 * "ANY" for the AWESOME Sink), PART = side of a part (id = part id, handle = L / T / R / B),
 * PORT = factory port (handle = resource name; as source = input port, as target = output port).
 */
public record End(Kind kind, int id, int instance, String handle) {

    public enum Kind { MACHINE, PART, PORT }

    public static final String ANY = "ANY";

    public static End machine(int id, int instance, String resource) {
        return new End(Kind.MACHINE, id, instance, resource);
    }

    public static End part(int id, String side) {
        return new End(Kind.PART, id, 0, side);
    }

    public static End port(String resource) {
        return new End(Kind.PORT, 0, 0, resource);
    }

    public boolean sameHandle(End other) {
        return kind == other.kind && id == other.id && instance == other.instance && handle.equals(other.handle);
    }

}

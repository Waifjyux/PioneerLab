package de.waifjyux.satisfactorycalculator.backend.resource;

public class ResourceNode {

    private final int impureAmount;
    private final int normalAmount;
    private final int pureAmount;

    public ResourceNode(int impureAmount, int normalAmount, int pureAmount) {
        this.impureAmount = impureAmount;
        this.normalAmount = normalAmount;
        this.pureAmount = pureAmount;
    }

    public int getAmount(ResourceQuality quality) {
        return switch (quality) {
            case IMPURE -> impureAmount;
            case NORMAL -> normalAmount;
            case PURE -> pureAmount;
        };
    }

}

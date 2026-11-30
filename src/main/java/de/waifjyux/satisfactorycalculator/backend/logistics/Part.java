package de.waifjyux.satisfactorycalculator.backend.logistics;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// a splitter / merger / pipeline junction, (x, y) = top left corner of its sub cell on the canvas.
// rotation = quarter turns clockwise (0 = flow left -> right). Belts keep their logical sides (L = input of a
// splitter, R = output of a merger), only the drawing turns, so turning a part never breaks its belts.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Part {

    private int id;
    private PartType type;
    private double x;
    private double y;
    private int rotation;

    public Part(int id, PartType type, double x, double y) {
        this(id, type, x, y, 0);
    }

    public void setRotation(int rotation) {
        this.rotation = Math.floorMod(rotation, 4);
    }

}

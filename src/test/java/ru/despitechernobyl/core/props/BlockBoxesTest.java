package ru.despitechernobyl.core.props;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

public class BlockBoxesTest {

    private static final double[] BOX = {0.2, 0.0, 0.1, 1.0, 0.8, 0.9};

    @Test
    public void zeroTurnsKeepsBox() {
        assertArrayEquals(BOX, BlockBoxes.rotateY(BOX, 0), 1e-9);
        assertArrayEquals(BOX, BlockBoxes.rotateY(BOX, 4), 1e-9);
    }

    @Test
    public void quarterTurnMovesPlusXToPlusZ() {
        // коробка, прижатая к краю +X, после поворота на 90 градусов прижата к краю +Z
        double[] r = BlockBoxes.rotateY(BOX, 1);
        assertArrayEquals(new double[] {0.1, 0.0, 0.2, 0.9, 0.8, 1.0}, r, 1e-9);
    }

    @Test
    public void halfTurnMirrorsThroughCenter() {
        double[] r = BlockBoxes.rotateY(BOX, 2);
        assertArrayEquals(new double[] {0.0, 0.0, 0.1, 0.8, 0.8, 0.9}, r, 1e-9);
        assertArrayEquals(BOX, BlockBoxes.rotateY(BlockBoxes.rotateY(BOX, 3), 1), 1e-9);
    }

    @Test
    public void partOffsetFollowsRotation() {
        assertArrayEquals(new int[] {1, 0}, BlockBoxes.partOffset(0));
        assertArrayEquals(new int[] {0, 1}, BlockBoxes.partOffset(1));
        assertArrayEquals(new int[] {-1, 0}, BlockBoxes.partOffset(2));
        assertArrayEquals(new int[] {0, -1}, BlockBoxes.partOffset(3));
        assertArrayEquals(new int[] {0, 1}, BlockBoxes.partOffset(-3));
    }
}

package de.waifjyux.satisfactorycalculator.backend.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnapshotHistoryTest {

    @Test
    void roundTripAndLimits() {
        SnapshotHistory h = new SnapshotHistory(3, 1_000_000);
        for (int i = 0; i < 5; i++) {
            h.push("{\"step\":" + i + ",\"text\":\"äöü " + "x".repeat(1000) + "\"}");
        }
        assertEquals(3, h.size());
        assertTrue(h.pop().startsWith("{\"step\":4,\"text\":\"äöü"));
    }

    @Test
    void theNewestStepStaysEvenWhenItIsBiggerThanTheLimit() {
        // random text does not compress: one step is far over the byte limit
        StringBuilder big = new StringBuilder();
        java.util.Random random = new java.util.Random(1);
        for (int i = 0; i < 200_000; i++) {
            big.append((char) ('a' + random.nextInt(26)));
        }
        SnapshotHistory h = new SnapshotHistory(100, 10_000);
        h.push("old");
        h.push(big.toString());
        assertEquals(1, h.size());
        assertEquals(big.toString(), h.pop());
    }
}

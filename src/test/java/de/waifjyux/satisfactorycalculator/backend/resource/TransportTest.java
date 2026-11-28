package de.waifjyux.satisfactorycalculator.backend.resource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TransportTest {

    @Test
    void capacities() {
        assertEquals(6, Transport.forResource(Resource.IRON_ORE).size());
        assertEquals(2, Transport.forResource(Resource.WATER).size());
        assertEquals(1200f, Transport.BELT_MK6.getPerMinute());
        assertEquals(600f, Transport.PIPE_MK2.getPerMinute());
    }

    @Test
    void countAndUtilization() {
        assertEquals(1, Transport.BELT_MK1.count(30));
        assertEquals(0.5f, Transport.BELT_MK1.utilization(30), 0.0001f);
        assertEquals(1, Transport.BELT_MK1.count(60));          // exactly full still fits
        assertEquals(2, Transport.BELT_MK1.count(61));
        assertEquals(3, Transport.BELT_MK2.count(300));
        assertEquals(300f / 360f, Transport.BELT_MK2.utilization(300), 0.0001f);
        assertEquals(1, Transport.PIPE_MK1.count(240));
    }

}

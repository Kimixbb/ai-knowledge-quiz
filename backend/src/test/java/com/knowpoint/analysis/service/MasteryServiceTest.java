package com.knowpoint.analysis.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MasteryServiceTest {

    @Test
    void masteryStatusThresholds() {
        assertEquals("WEAK", MasteryService.status(0));
        assertEquals("WEAK", MasteryService.status(59.9));
        assertEquals("CONSOLIDATING", MasteryService.status(60));
        assertEquals("CONSOLIDATING", MasteryService.status(79.9));
        assertEquals("MASTERED", MasteryService.status(80));
        assertEquals("MASTERED", MasteryService.status(100));
    }
}

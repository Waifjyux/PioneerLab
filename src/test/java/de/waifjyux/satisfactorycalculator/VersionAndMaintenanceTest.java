package de.waifjyux.satisfactorycalculator;

import de.waifjyux.satisfactorycalculator.backend.ui.AppVersion;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class VersionAndMaintenanceTest {

    @Test
    void savesCarryTheVersion() {
        FactorySave save = FactorySave.fromJson(new FactorySave("v").toJson());
        assertEquals(AppVersion.CURRENT, save.getVersion());
        assertNull(AppVersion.mismatch(AppVersion.CURRENT));
        // a save without version (before 0.1.0) gets a warning
        assertNotNull(AppVersion.mismatch(null));
        if (!AppVersion.CURRENT.equals("dev")) {
            assertNotNull(AppVersion.mismatch("99.0.0"));
        }
    }

    @Test
    void maintenanceTimes() {
        assertEquals(Instant.parse("2026-12-01T02:00:00Z"), Maintenance.parse("2026-12-01T03:00+01:00"));
        assertNotNull(Maintenance.parse("2026-12-01 03:00"));
        assertNotNull(Maintenance.parse("2026-12-01T03:00"));
    }
}

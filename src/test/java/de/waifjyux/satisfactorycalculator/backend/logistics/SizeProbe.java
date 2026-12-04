package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits;
import org.junit.jupiter.api.Test;

// throwaway probe (no "Test" in the name): size / time of big logistics factories
class SizeProbe {
    @Test
    void probe() {
        GameSettings settings = new GameSettings();
        String[] cases = System.getProperty("cases", "MOTOR:30,COMPUTER:15,HEAVY_MODULAR_FRAME:10,AI_EXPANSION_SERVER:1").split(",");
        for (String c : cases) {
            String[] p = c.split(":");
            long t0 = System.nanoTime();
            Factory f = RouteDebug.build(Resource.valueOf(p[0]), Float.parseFloat(p[1]), Transport.BELT_MK6, settings);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            FactorySave save = new FactorySave();
            save.getFactories().add(f);
            String text = save.toJson(); int json = text.length(); if (System.getProperty("dump") != null) try { java.nio.file.Files.writeString(java.nio.file.Path.of("target/size-probe.json"), text); } catch (Exception e) { throw new RuntimeException(e); }
            int maxBox = f.getMachines().stream().mapToInt(m -> m.getQuantity()).max().orElse(0);
            long t1 = System.nanoTime();
            f.refresh(settings);
            long refresh = (System.nanoTime() - t1) / 1_000_000;
            System.out.println("SIZE " + c + " machines " + SaveLimits.machines(f) + " boxes " + f.getMachines().size() + " maxBox " + maxBox
                    + " belts " + f.getLogistics().getBelts().size() + " parts " + f.getLogistics().getParts().size()
                    + " json " + json + " build " + ms + " ms refresh " + refresh + " ms");
        }
    }
}

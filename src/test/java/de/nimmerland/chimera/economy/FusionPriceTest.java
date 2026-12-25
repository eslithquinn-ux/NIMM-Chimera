/*
 * NIMM Chimera - price band tests. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.economy;

import de.nimmerland.chimera.genetics.FusionMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FusionPriceTest {

    @Test
    void eachTierStaysInItsBand() {
        FusionPrice.Prices p = new FusionPrice.Prices();
        for (double strength : new double[] {0, 1, 5_000, 250_000, 999_999, 5_000_000}) {
            long base = FusionPrice.inBand(strength, FusionMode.BASE, p);
            long chimera = FusionPrice.inBand(strength, FusionMode.CHIMERA, p);
            long chaos = FusionPrice.inBand(strength, FusionMode.CHAOS, p);
            assertTrue(base >= 0 && base <= 100_000, "base " + base);
            assertTrue(chimera >= 100_000 && chimera <= 500_000, "chimera " + chimera);
            assertTrue(chaos >= 500_000 && chaos <= 1_000_000, "chaos " + chaos);
        }
        assertEquals(0, FusionPrice.inBand(0, FusionMode.BASE, p));
        assertEquals(1_000_000, FusionPrice.inBand(1e9, FusionMode.CHAOS, p));
        assertEquals(300_000, FusionPrice.inBand(500_000, FusionMode.CHIMERA, p));
    }
}

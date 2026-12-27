package name.ulbricht.blockout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class PitTest {

    @Test
    void fullLayerIsRemovedAndUpperLayersFall() {
        final var pit = new Pit(3, 3, 6);
        fillLayer(pit, 5);
        pit.set(new Point(1, 1, 4), true);
        assertEquals(1, pit.removeFullLayers());
        assertTrue(pit.filled(1, 1, 5));
        assertFalse(pit.filled(0, 0, 5));
        assertTrue(pit.layerEmpty(4));
        assertFalse(pit.isEmpty());
    }

    @Test
    void severalFullLayersAreRemovedAtOnce() {
        final var pit = new Pit(3, 3, 6);
        List.of(2, 4, 5).forEach(z -> fillLayer(pit, z));
        pit.set(new Point(0, 0, 1), true);
        pit.set(new Point(1, 1, 3), true);
        assertEquals(3, pit.removeFullLayers());
        assertTrue(pit.filled(1, 1, 5));
        assertTrue(pit.filled(0, 0, 4));
        assertFalse(pit.filled(0, 0, 5));
        assertTrue(pit.layerEmpty(3));
    }

    private static void fillLayer(final Pit pit, final int z) {
        for (var x = 0; x < pit.width(); x++) {
            for (var y = 0; y < pit.height(); y++) {
                pit.set(new Point(x, y, z), true);
            }
        }
    }
}

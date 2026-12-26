package io.github.floatingpointmc.client.nextgen.media;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverArtTest {
    @Test
    void roundingPreservesSourcePixelsAndScalesTheirAlpha() {
        int[] pixels = new int[64];
        Arrays.fill(pixels, 0x804488CC);
        var art = new MediaService.CoverArt(1L, 8, 8, pixels);

        assertEquals(0x804488CC, art.pixelAt(0, 0, 0));
        assertEquals(0, art.pixelAt(0, 0, 4) >>> 24);
        assertEquals(0x804488CC, art.pixelAt(3, 3, 4));
        int edge = art.pixelAt(1, 0, 4);
        assertTrue((edge >>> 24) > 0 && (edge >>> 24) < 128);
        assertEquals(0x4488CC, edge & 0xFFFFFF);
        assertEquals(edge, art.pixelAt(6, 7, 4));
        assertEquals(0x804488CC, art.pixelAt(0, 0, 0));
    }
}

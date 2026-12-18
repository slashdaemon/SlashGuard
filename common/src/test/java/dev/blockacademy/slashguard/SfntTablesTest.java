package dev.blockacademy.slashguard;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.blockacademy.slashguard.alert.SfntTables;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * The sfnt table-directory reader decides one thing: does this font carry a hinting program. It reads
 * untrusted bytes from a resource pack, so the malformed inputs matter as much as the real ones.
 */
class SfntTablesTest {
    private static byte[] sfnt(String... tables) {
        int n = tables.length;
        int dir = 12 + n * 16;
        byte[] out = new byte[dir + n * 4];
        put32(out, 0, 0x00010000);
        put16(out, 4, n);
        for (int i = 0; i < n; i++) {
            int e = 12 + i * 16;
            byte[] tag = tables[i].getBytes(StandardCharsets.US_ASCII);
            System.arraycopy(tag, 0, out, e, 4);
            put32(out, e + 12, 4); // non-empty program
        }
        return out;
    }

    private static byte[] withLength(byte[] header, String tag, int length) {
        for (int e = 12; e + 16 <= header.length; e += 16) {
            String t = new String(header, e, 4, StandardCharsets.US_ASCII);
            if (t.equals(tag)) {
                put32(header, e + 12, length);
            }
        }
        return header;
    }

    private static void put16(byte[] b, int at, int v) {
        b[at] = (byte) (v >>> 8);
        b[at + 1] = (byte) v;
    }

    private static void put32(byte[] b, int at, long v) {
        b[at] = (byte) (v >>> 24);
        b[at + 1] = (byte) (v >>> 16);
        b[at + 2] = (byte) (v >>> 8);
        b[at + 3] = (byte) v;
    }

    private static boolean check(byte[] bytes) {
        return SfntTables.hasHintingProgram(new ByteArrayInputStream(bytes));
    }

    @Test
    void plainFontWithoutHintingTablesIsNotHinted() {
        assertFalse(check(sfnt("head", "glyf", "loca", "cmap")));
    }

    @Test
    void fontProgramTableMeansHinted() {
        assertTrue(check(sfnt("head", "fpgm", "glyf")));
    }

    @Test
    void controlValueProgramTableMeansHinted() {
        assertTrue(check(sfnt("head", "prep", "glyf")));
    }

    @Test
    void emptyHintingTableIsNotHinted() {
        // A zero-length fpgm carries no bytecode, so there is nothing to neutralise.
        assertFalse(check(withLength(sfnt("head", "fpgm", "glyf"), "fpgm", 0)));
    }

    @Test
    void openTypeWrapperIsAccepted() {
        byte[] otto = sfnt("head", "prep");
        put32(otto, 0, 0x4F54544F); // 'OTTO'
        assertTrue(check(otto));
    }

    @Test
    void garbageAndTruncationAreJustNotHinted() {
        assertFalse(check(new byte[0]));
        assertFalse(check(new byte[] {1, 2, 3}));
        assertFalse(check(sfnt("fpgm").length == 0 ? new byte[0] : java.util.Arrays.copyOf(sfnt("fpgm"), 20)));
    }

    @Test
    void absurdTableCountIsRejected() {
        byte[] header = new byte[12];
        put32(header, 0, 0x00010000);
        put16(header, 4, 0xFFFF);
        assertFalse(check(header));
    }

    @Test
    void nonSfntMagicIsNotHinted() {
        byte[] ttcf = new byte[32];
        put32(ttcf, 0, 0x74746366); // 'ttcf', a font collection
        put16(ttcf, 4, 1);
        assertFalse(check(ttcf));
    }

    @Test
    void realFontsFromTheTestPacks() throws IOException {
        // hint-canary.ttf carries fpgm and prep; plain.ttf is the same font with both stripped
        // (tools/strip_hint_programs.py), the smoke run's false-alarm pack
        try (InputStream canary = SfntTablesTest.class.getResourceAsStream("/hint-canary.ttf");
                InputStream plain = SfntTablesTest.class.getResourceAsStream("/plain.ttf")) {
            assertTrue(SfntTables.hasHintingProgram(canary), "canary is hinted");
            assertFalse(SfntTables.hasHintingProgram(plain), "plain has no font or control-value program");
        }
    }

    @Test
    void failingStreamIsNotHinted() {
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("pack closed mid-read");
            }
        };
        assertFalse(SfntTables.hasHintingProgram(broken));
    }
}

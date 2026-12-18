package dev.blockacademy.slashguard.alert;

import java.io.IOException;
import java.io.InputStream;

/**
 * Reads only as much of a TrueType/OpenType file as the sfnt table directory, and answers the one
 * question the alert layer needs: does this font carry a hinting program?
 *
 * <p>Why we parse rather than ask FreeType: FreeType reports {@code FT_FACE_FLAG_HINTER} for every
 * scalable face, so it cannot separate a font with a hinting program from one without. The tables are
 * {@code fpgm} (font program) and {@code prep} (control-value program); a font with either a non-empty
 * {@code fpgm} or a non-empty {@code prep} is one whose bytecode the guard is stopping.
 *
 * <p><b>Untrusted input.</b> These bytes come from a resource pack, so they are attacker-supplied. Every
 * read is length-checked, the table count is capped, and the whole thing is bounded: we never read more
 * than {@link #MAX_HEADER}, never allocate from a count we did not cap, and any malformed or absurd input
 * is reported as "no hinting program" rather than thrown. Attribution is best-effort and must never
 * break font loading, so this class cannot throw.
 */
public final class SfntTables {
    /** Table-directory cap. Real fonts are far below this; a larger count is malformed. */
    private static final int MAX_TABLES = 256;
    /** Bytes needed for the dir: 12-byte header plus 16 per table entry (tag, checksum, offset, length). */
    private static final int MAX_HEADER = 12 + MAX_TABLES * 16;
    private static final int TRUETYPE_OUTLINES = 0x00010000; // 0x74727565 ('true') is also seen
    private static final int SFNT_TRUE = 0x74727565;
    private static final int OPENTYPE_CFF = 0x4F54544F; // 'OTTO'

    /**
     * Whether {@code open} refers to a TrueType/OpenType font that carries a hinting program.
     * Never throws; unreadable or malformed input is {@code false}.
     */
    public static boolean hasHintingProgram(InputStream fontBytes) {
        try (InputStream in = fontBytes) {
            return hasHintingProgram(in.readNBytes(MAX_HEADER), MAX_HEADER);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * The same test against an in-memory prefix of the file. Package-visible so it can be unit-tested
     * without a file. {@code available} is how many bytes of the file {@code header} represents.
     */
    static boolean hasHintingProgram(byte[] h, int available) {
        if (available < 12 || h.length < 12) {
            return false;
        }
        int version = u32(h, 0);
        if (version != TRUETYPE_OUTLINES && version != SFNT_TRUE && version != OPENTYPE_CFF) {
            return false; // not sfnt (e.g. 'ttcf' collections are not what the game loads here)
        }
        int numTables = u16(h, 4);
        if (numTables <= 0 || numTables > MAX_TABLES) {
            return false;
        }
        int need = 12 + numTables * 16;
        if (available < need || h.length < need) {
            return false; // truncated directory: not enough to trust
        }
        boolean hinted = false;
        for (int i = 0; i < numTables; i++) {
            int e = 12 + i * 16;
            if (h[e] == 'f' && h[e + 1] == 'p' && h[e + 2] == 'g' && h[e + 3] == 'm'
                    || h[e] == 'p' && h[e + 1] == 'r' && h[e + 2] == 'e' && h[e + 3] == 'p') {
                long length = u32(h, e + 12) & 0xFFFFFFFFL;
                if (length > 0) {
                    hinted = true;
                }
            }
        }
        return hinted;
    }

    private static int u16(byte[] b, int at) {
        return (b[at] & 0xFF) << 8 | (b[at + 1] & 0xFF);
    }

    private static int u32(byte[] b, int at) {
        return (b[at] & 0xFF) << 24 | (b[at + 1] & 0xFF) << 16 | (b[at + 2] & 0xFF) << 8 | (b[at + 3] & 0xFF);
    }

    private SfntTables() {
    }
}

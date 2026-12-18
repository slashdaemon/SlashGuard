package dev.blockacademy.slashguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.util.freetype.FreeType.FT_Done_Face;
import static org.lwjgl.util.freetype.FreeType.FT_Done_FreeType;
import static org.lwjgl.util.freetype.FreeType.FT_Get_Char_Index;
import static org.lwjgl.util.freetype.FreeType.FT_Init_FreeType;
import static org.lwjgl.util.freetype.FreeType.FT_Library_Version;
import static org.lwjgl.util.freetype.FreeType.FT_Load_Glyph;
import static org.lwjgl.util.freetype.FreeType.FT_New_Memory_Face;
import static org.lwjgl.util.freetype.FreeType.FT_Set_Pixel_Sizes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;

/**
 * Runs the real FreeType that Minecraft 1.20.5 through 1.21.11 ship (LWJGL 3.3.3, FreeType 2.13.2), with
 * the same load flags as Minecraft's two FT_Load_Glyph call sites, with and without this mod's flags, on:
 * <ul>
 *   <li>{@code hint-canary.ttf}: its glyph moves 100 px up only if its prep (writes the distance), fpgm
 *       (defines the shifting function) and glyph program (calls it) all ran;</li>
 *   <li>{@code plain.ttf}: the same font with fpgm and prep removed, so the same glyph program alone
 *       cannot move it.</li>
 * </ul>
 * The pair proves Minecraft's flags run all three kinds of program and SlashGuard's flags run none of
 * their effects. See tools/make_test_font.py.
 */
class HintFlagsFreeTypeTest {
    // Minecraft 1.21.1's flags (decompiled TrueTypeGlyphProvider.getGlyph / NativeImage.copyFromFont)
    private static final int MC_METRICS = 0x400008; // FT_LOAD_BITMAP_METRICS_ONLY | FT_LOAD_NO_BITMAP
    private static final int MC_RENDER = 0x4;       // FT_LOAD_RENDER
    private static final int PIXEL_SIZE = 16;
    private static final int CANARY_SHIFT_PX = 100;

    private static long library;
    private static final List<ByteBuffer> buffers = new ArrayList<>();
    private static FT_Face canary;
    private static FT_Face plain;

    record Glyph(int error, int left, int top, int width, int rows) {
    }

    @BeforeAll
    static void open() throws IOException {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer pp = stack.mallocPointer(1);
            check(FT_Init_FreeType(pp), "FT_Init_FreeType");
            library = pp.get(0);

            IntBuffer major = stack.mallocInt(1), minor = stack.mallocInt(1), patch = stack.mallocInt(1);
            FT_Library_Version(library, major, minor, patch);
            String version = major.get(0) + "." + minor.get(0) + "." + patch.get(0);
            System.out.println("FreeType " + version);
            assertEquals("2.13.2", version, "tests must run on the FreeType Minecraft 1.20.5-1.21.11 ship");
        }
        canary = face("/hint-canary.ttf");
        plain = face("/plain.ttf");
    }

    private static FT_Face face(String resource) throws IOException {
        byte[] bytes;
        try (InputStream in = HintFlagsFreeTypeTest.class.getResourceAsStream(resource)) {
            bytes = in.readAllBytes();
        }
        ByteBuffer data = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
        buffers.add(data);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer pp = stack.mallocPointer(1);
            check(FT_New_Memory_Face(library, data, 0, pp), "FT_New_Memory_Face " + resource);
            FT_Face face = FT_Face.create(pp.get(0));
            check(FT_Set_Pixel_Sizes(face, PIXEL_SIZE, PIXEL_SIZE), "FT_Set_Pixel_Sizes " + resource);
            assertTrue(FT_Get_Char_Index(face, 'A') > 0, resource + " maps 'A'");
            return face;
        }
    }

    @AfterAll
    static void close() {
        if (canary != null) FT_Done_Face(canary);
        if (plain != null) FT_Done_Face(plain);
        if (library != 0) FT_Done_FreeType(library);
        buffers.forEach(MemoryUtil::memFree);
    }

    private static void check(int error, String what) {
        assertEquals(0, error, what + " failed with FreeType error " + error);
    }

    /** Loads 'A' and reports the error code rather than failing on one, so a test can decide. */
    private static Glyph load(FT_Face face, int flags) {
        int error = FT_Load_Glyph(face, FT_Get_Char_Index(face, 'A'), flags);
        FT_GlyphSlot slot = face.glyph();
        FT_Bitmap bitmap = slot.bitmap();
        Glyph g = new Glyph(error, slot.bitmap_left(), slot.bitmap_top(), bitmap.width(), bitmap.rows());
        System.out.println((face == canary ? "canary" : "plain") + " flags 0x" + Integer.toHexString(flags) + " -> " + g);
        return g;
    }

    private static Glyph loadOk(FT_Face face, int flags) {
        Glyph g = load(face, flags);
        check(g.error(), "FT_Load_Glyph(0x" + Integer.toHexString(flags) + ")");
        return g;
    }

    /** Outline is 600 units tall at 1000 units/em: about 10 px at 16 px, sitting on the baseline. */
    private static boolean unmoved(Glyph g) {
        return g.top() >= 8 && g.top() <= 12;
    }

    @Test
    void vanillaFlagsRunAllThreePrograms() {
        Glyph guarded = loadOk(canary, HintFlags.guard(MC_METRICS));
        Glyph metrics = loadOk(canary, MC_METRICS);
        Glyph render = loadOk(canary, MC_RENDER);
        // The shift needs prep's distance, fpgm's function and the glyph program's call, in both passes
        assertTrue(metrics.top() - guarded.top() >= CANARY_SHIFT_PX - 2, "metrics pass ran bytecode");
        assertTrue(render.top() - guarded.top() >= CANARY_SHIFT_PX - 2, "render pass ran bytecode");
    }

    @Test
    void withoutFpgmAndPrepTheGlyphProgramAloneCannotMoveIt() {
        // Same glyph program, no font or control-value program: an error (call to an undefined function)
        // or an unmoved glyph, never the 100 px shift. So the canary's shift above is evidence that
        // fpgm and prep executed under Minecraft's flags, not just the glyph program.
        for (int flags : new int[] {MC_METRICS, MC_RENDER}) {
            Glyph g = load(plain, flags);
            assertTrue(g.error() != 0 || unmoved(g), "plain font moved with flags 0x" + Integer.toHexString(flags));
        }
    }

    @Test
    void guardedFlagsRunNoBytecode() {
        for (FT_Face face : new FT_Face[] {canary, plain}) {
            Glyph metrics = loadOk(face, HintFlags.guard(MC_METRICS));
            Glyph render = loadOk(face, HintFlags.guard(MC_RENDER));
            assertTrue(unmoved(metrics), "glyph not moved: top=" + metrics.top());
            // Minecraft's copyFromFont requires the two passes to agree on the bitmap size
            assertEquals(metrics.width(), render.width(), "width matches between passes");
            assertEquals(metrics.rows(), render.rows(), "rows match between passes");
            assertEquals(metrics.top(), render.top(), "top matches between passes");
        }
    }

    @Test
    void flagsAreNoHintingAndNoAutohint() {
        assertEquals(0x8002, HintFlags.DISABLE_HINTING);
        assertEquals(0x400008 | 0x8002, HintFlags.guard(MC_METRICS));
    }
}

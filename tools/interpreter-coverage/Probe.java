import static org.lwjgl.util.freetype.FreeType.*;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;

/**
 * Loads glyphs the way Minecraft 1.20.5-1.21.11 does, with either Minecraft's load flags or SlashGuard's,
 * so a coverage-instrumented FreeType can count whether its bytecode interpreter ever ran.
 *
 * <p>Per font: FT_New_Memory_Face, FT_Select_Charmap(UNICODE), FT_Set_Pixel_Sizes, then for up to
 * {@code GLYPHS} mapped characters the metrics pass (FT_LOAD_BITMAP_METRICS_ONLY | FT_LOAD_NO_BITMAP)
 * followed by the render pass (FT_LOAD_RENDER), as TrueTypeGlyphProvider and NativeImage.copyFromFont do.
 *
 * <p>Usage: java -Dorg.lwjgl.freetype.libname=&lt;libfreetype.so&gt; -cp &lt;lwjgl jars&gt; Probe.java
 * vanilla|guarded &lt;font&gt;...
 */
public class Probe {
    static final int MC_METRICS = 0x400008;
    static final int MC_RENDER = 0x4;
    static final int GUARD = 0x8002; // FT_LOAD_NO_HINTING | FT_LOAD_NO_AUTOHINT, as SlashGuard adds
    static final int GLYPHS = 256;

    public static void main(String[] args) throws Exception {
        boolean guarded = switch (args[0]) {
            case "vanilla" -> false;
            case "guarded" -> true;
            default -> throw new IllegalArgumentException("mode: vanilla|guarded");
        };
        int extra = guarded ? GUARD : 0;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer pp = stack.mallocPointer(1);
            check(FT_Init_FreeType(pp), "init");
            long library = pp.get(0);
            IntBuffer a = stack.mallocInt(1), b = stack.mallocInt(1), c = stack.mallocInt(1);
            FT_Library_Version(library, a, b, c);
            System.out.println("FreeType " + a.get(0) + "." + b.get(0) + "." + c.get(0) + ", mode " + args[0]);
            long loads = 0, errors = 0;
            for (int i = 1; i < args.length; i++) {
                byte[] bytes = Files.readAllBytes(Path.of(args[i]));
                ByteBuffer data = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
                try {
                    if (FT_New_Memory_Face(library, data, 0, pp) != 0) {
                        System.out.println("skip (not loadable): " + args[i]);
                        continue;
                    }
                    FT_Face face = FT_Face.create(pp.get(0));
                    FT_Select_Charmap(face, FT_ENCODING_UNICODE);
                    check(FT_Set_Pixel_Sizes(face, 16, 16), "size");
                    IntBuffer index = stack.mallocInt(1);
                    long code = FT_Get_First_Char(face, index);
                    int n = 0;
                    while (index.get(0) != 0 && n < GLYPHS) {
                        int glyph = index.get(0);
                        for (int flags : new int[] {MC_METRICS | extra, MC_RENDER | extra}) {
                            loads++;
                            if (FT_Load_Glyph(face, glyph, flags) != 0) {
                                errors++;
                            }
                        }
                        n++;
                        code = FT_Get_Next_Char(face, code, index);
                    }
                    FT_Done_Face(face);
                    System.out.println(n + " glyphs: " + args[i]);
                } finally {
                    MemoryUtil.memFree(data);
                }
            }
            FT_Done_FreeType(library);
            System.out.println("glyph loads " + loads + ", errors " + errors);
        }
    }

    static void check(int error, String what) {
        if (error != 0) {
            throw new IllegalStateException(what + " failed: FreeType error " + error);
        }
    }
}

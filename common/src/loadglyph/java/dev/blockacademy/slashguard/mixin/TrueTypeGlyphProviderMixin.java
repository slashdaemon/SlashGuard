package dev.blockacademy.slashguard.mixin;

import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import dev.blockacademy.slashguard.HintFlags;
import dev.blockacademy.slashguard.guard.GuardedFontHint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The metrics pass, Minecraft 1.21.2 through 1.21.11: getGlyph caches glyphs and the private
 * loadGlyph(int, FT_Face, int) does the FT_Load_Glyph call with FT_LOAD_BITMAP_METRICS_ONLY |
 * FT_LOAD_NO_BITMAP to size it. It must use the same hinting mode as the render pass in NativeImage,
 * or the bitmap sizes differ and NativeImage.copyFromFont throws. 1.20.5 through 1.21.1: see
 * common/src/getglyph.
 */
@Mixin(TrueTypeGlyphProvider.class)
public abstract class TrueTypeGlyphProviderMixin implements GuardedFontHint {
    @ModifyArg(
            method = "loadGlyph",
            at = @At(value = "INVOKE",
                    target = "Lorg/lwjgl/util/freetype/FreeType;FT_Load_Glyph(Lorg/lwjgl/util/freetype/FT_Face;II)I"),
            index = 2)
    private int slashguard$noHinting(int flags) {
        return HintFlags.guard(flags);
    }
}

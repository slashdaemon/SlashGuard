package dev.blockacademy.slashguard.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.blockacademy.slashguard.HintFlags;
import dev.blockacademy.slashguard.guard.GuardedFontHint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The render pass: copyFromFont loads the glyph with FT_LOAD_RENDER into a grayscale bitmap. */
@Mixin(NativeImage.class)
public abstract class NativeImageMixin implements GuardedFontHint {
    @ModifyArg(
            method = "copyFromFont",
            at = @At(value = "INVOKE",
                    target = "Lorg/lwjgl/util/freetype/FreeType;FT_Load_Glyph(Lorg/lwjgl/util/freetype/FT_Face;II)I"),
            index = 2)
    private int slashguard$noHinting(int flags) {
        return HintFlags.guard(flags);
    }
}

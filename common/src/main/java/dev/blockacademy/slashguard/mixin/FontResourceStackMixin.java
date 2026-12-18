package dev.blockacademy.slashguard.mixin;

import dev.blockacademy.slashguard.alert.FontAttribution;
import java.util.List;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Attribution hook, one copy for every supported version.
 *
 * <p>{@code FontManager.loadResourceStack(List<Resource>, <font id>)} receives one {@link Resource} per pack
 * that supplies a font definition. The font id's type is {@code ResourceLocation} through 1.21.10 and
 * {@code Identifier} from 1.21.11 (Mojang names), and Mixin validates an {@code @Inject} handler's full
 * descriptor, so naming that type would need a copy per side of the rename, and the NeoForge jar spanning
 * 1.21.2-1.21.11 could not carry either one. A {@code @ModifyVariable} on the list parameter alone names no
 * location type, so this single file is valid on both sides. It returns the list unchanged.
 *
 * <p>All the work is in {@link FontAttribution}, which never throws.
 */
@Mixin(FontManager.class)
public abstract class FontResourceStackMixin {
    @ModifyVariable(method = "loadResourceStack", at = @At("HEAD"), argsOnly = true, require = 1)
    private static List<Resource> slashguard$attribute(List<Resource> stack) {
        FontAttribution.attribute(stack);
        return stack;
    }
}

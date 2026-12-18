package dev.blockacademy.slashguard.mixin;

import dev.blockacademy.slashguard.SlashGuard;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Drives the alert layer from the game's own client tick: Fabric API is deliberately not a dependency,
 * and {@code Minecraft.tick()} is stable across the whole supported range. See {@link SlashGuard#tick()}.
 */
@Mixin(Minecraft.class)
public abstract class ClientTickMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void slashguard$tickAlert(CallbackInfo ci) {
        SlashGuard.tick();
    }
}

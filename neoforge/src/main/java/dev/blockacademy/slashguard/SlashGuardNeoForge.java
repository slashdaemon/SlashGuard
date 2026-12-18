package dev.blockacademy.slashguard;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/**
 * NeoForge client-only entry point. On a dedicated server this class is never constructed and the jar
 * does nothing.
 */
@Mod(value = SlashGuard.MOD_ID, dist = Dist.CLIENT)
public final class SlashGuardNeoForge {
    public SlashGuardNeoForge() {
        SlashGuard.init();
    }
}

package dev.blockacademy.slashguard;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * MinecraftForge entry point. Forge's {@code @Mod} has no client-only form, so the jar is marked
 * {@code clientSideOnly} in mods.toml and the guards run only on a client: on a dedicated server this
 * constructor does nothing. Registers no event listeners, so it is the same on EventBus 6 and 7.
 */
@Mod(SlashGuard.MOD_ID)
public final class SlashGuardForge {
    public SlashGuardForge() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            SlashGuard.init();
        }
    }
}

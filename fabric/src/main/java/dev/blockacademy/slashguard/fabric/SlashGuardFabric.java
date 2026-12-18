package dev.blockacademy.slashguard.fabric;

import dev.blockacademy.slashguard.SlashGuard;
import net.fabricmc.api.ClientModInitializer;

/** Fabric client entry point. fabric.mod.json marks the mod client-only. */
public final class SlashGuardFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SlashGuard.init();
    }
}

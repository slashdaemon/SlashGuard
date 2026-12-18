package dev.blockacademy.slashguard.guard.fonthint;

import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import com.mojang.blaze3d.platform.NativeImage;
import dev.blockacademy.slashguard.HintFlags;
import dev.blockacademy.slashguard.guard.Guard;
import dev.blockacademy.slashguard.guard.GuardResult;
import dev.blockacademy.slashguard.guard.GuardedFontHint;
import java.util.ArrayList;
import java.util.List;

/** The font-hinting guard: proves both mixins are in place. */
public final class FontHintGuard implements Guard {
    @Override
    public String id() {
        return "font-hinting";
    }

    @Override
    public boolean applies() {
        return true; // every jar built from this tree ships only for 1.20.5-1.21.11
    }

    @Override
    public String skipReason() {
        return "this jar does not cover the running Minecraft version";
    }

    /**
     * Proves both patched classes carry the marker and returns a result naming any that do not. The
     * detail is the startup line: TrueType hinting disabled at both FT_Load_Glyph sites, so a font's
     * bytecode never reaches FreeType's hinting interpreter.
     */
    @Override
    public GuardResult check() {
        List<String> missing = missing();
        if (!missing.isEmpty()) {
            return GuardResult.failed(id(), "patch not applied to " + String.join(", ", missing));
        }
        return GuardResult.applied(id(), "applied (2 sites, flags 0x"
                + Integer.toHexString(HintFlags.DISABLE_HINTING) + ")");
    }

    /**
     * The two classes that call FT_Load_Glyph in Minecraft 1.20.5 through 1.21.11. Class literals,
     * so Loom remaps them to the runtime (intermediary) names on Fabric. Loading them here also makes
     * a missing patch fail at startup, not when a font first loads.
     */
    private static List<String> missing() {
        Class<?>[] targets = {NativeImage.class, TrueTypeGlyphProvider.class};
        List<String> missing = new ArrayList<>();
        for (Class<?> target : targets) {
            if (!GuardedFontHint.class.isAssignableFrom(target)) {
                missing.add(target.getName());
            }
        }
        return missing;
    }
}

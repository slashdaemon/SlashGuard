package dev.blockacademy.slashguard.alert;

import com.mojang.logging.LogUtils;
import dev.blockacademy.slashguard.SlashGuard;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

/**
 * Notes which pack supplied each TrueType font that carries a hinting program.
 *
 * <p>Called from the {@code FontManager.loadResourceStack} mixin on font-loading worker threads, once per
 * font definition stack. For every {@code ttf} provider in every definition, the font file is resolved
 * through the game's resource manager, which returns the file the game will actually open (the top pack's),
 * and the pack reported is <em>that</em> resource's pack: the one that supplied the bytes, not the one
 * that happened to write the definition.
 *
 * <p>Nothing here may throw: attribution is a report and must never break font loading.
 */
public final class FontAttribution {
    private static final Logger LOG = LogUtils.getLogger();

    public static void attribute(List<Resource> stack) {
        try {
            ResourceManager manager = Minecraft.getInstance().getResourceManager();
            for (Resource definition : stack) {
                List<String> files;
                try (BufferedReader reader = definition.openAsReader()) {
                    files = FontDefinitionFile.ttfFiles(reader);
                }
                for (String file : files) {
                    attributeFile(manager, file);
                }
            }
        } catch (IOException | ReflectiveOperationException | RuntimeException e) {
            LOG.warn("{} font attribution failed: {}", SlashGuard.LOG_PREFIX, e.toString());
        }
    }

    private static void attributeFile(ResourceManager manager, String file) throws IOException,
            ReflectiveOperationException {
        String id = FontDefinitionFile.fontFilePath(file);
        Optional<Resource> found = FontLocations.resource(manager, id);
        if (found.isEmpty()) {
            LOG.debug("{} {} did not resolve to a resource", SlashGuard.LOG_PREFIX, id);
            return;
        }
        String pack = found.get().sourcePackId();
        boolean hinted;
        try (InputStream in = found.get().open()) {
            hinted = SfntTables.hasHintingProgram(in);
        }
        LOG.debug("{} {} supplies {} {}", SlashGuard.LOG_PREFIX, pack, id,
                hinted ? "with a hinting program" : "with no hinting program");
        if (hinted) {
            FontScan.note(pack, id);
        }
    }

    private FontAttribution() {
    }
}

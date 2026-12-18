package dev.blockacademy.slashguard.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.blockacademy.slashguard.alert.FontScan.Attribution;
import dev.blockacademy.slashguard.alert.FontScan.Source;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Classification, order and wording of the summary the player reads. */
class FontScanTest {
    @BeforeEach
    void clear() {
        FontScan.drain();
    }

    @Test
    void sourcesFollowTheGamesPackIds() {
        // server/%08X/<id> since 1.20.3 (DownloadedPackSource), file/<name> for the resourcepacks folder,
        // mod_resources and mod/<ids> on NeoForge
        assertEquals(Source.SERVER, Source.of("server/00000000/1b2c3d4e-0000-0000-0000-000000000000"));
        assertEquals(Source.USER, Source.of("file/fhg-canary"));
        assertEquals(Source.USER, Source.of("file/Some Pack.zip"));
        assertEquals(Source.OTHER, Source.of("mod_resources"));
        assertEquals(Source.OTHER, Source.of("mod/examplemod"));
        assertEquals(Source.OTHER, Source.of("server"));
    }

    @Test
    void vanillaIsNeverReported() {
        FontScan.note("vanilla", "minecraft:font/x.ttf");
        assertTrue(FontScan.drain().isEmpty());
    }

    @Test
    void serverFirstThenUserThenOtherEachAlphabetical() {
        FontScan.note("mod_resources", "a:font/m.ttf");
        FontScan.note("file/zeta", "minecraft:font/z.ttf");
        FontScan.note("server/00000001/b", "minecraft:font/b.ttf");
        FontScan.note("file/alpha", "minecraft:font/a.ttf");
        FontScan.note("server/00000000/a", "minecraft:font/a.ttf");
        List<String> order = FontScan.drain().stream().map(Attribution::packId).toList();
        assertEquals(List.of("server/00000000/a", "server/00000001/b", "file/alpha", "file/zeta", "mod_resources"),
                order);
    }

    @Test
    void drainForgetsSoTheNextReloadStartsClean() {
        FontScan.note("file/a", "minecraft:font/a.ttf");
        FontScan.note("file/a", "minecraft:font/b.ttf");
        List<Attribution> first = FontScan.drain();
        assertEquals(1, first.size());
        assertEquals(2, first.get(0).fonts().size());
        assertTrue(FontScan.drain().isEmpty());
    }

    @Test
    void summaryWordingIsExact() {
        FontScan.note("file/fhg-canary", "minecraft:font/hint-canary.ttf");
        FontScan.note("server/00000000/x", "minecraft:font/y.ttf");
        FontScan.note("mod_resources", "m:font/z.ttf");
        assertEquals("Neutralised font hinting in 3 pack(s): server/00000000/x [from the server], "
                + "file/fhg-canary [installed by you], mod_resources", FontScan.summary(FontScan.drain()));
    }

    @Test
    void formattingCodesInPackNamesAreDropped() {
        FontScan.note("file/\u00a7cRed\u00a7r.zip", "minecraft:font/x.ttf");
        assertEquals("Neutralised font hinting in 1 pack(s): file/cRedr.zip [installed by you]",
                FontScan.summary(FontScan.drain()));
    }
}

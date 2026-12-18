package dev.blockacademy.slashguard.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The font definition reader and the resource id built for each TrueType file. The end-to-end path failed
 * silently twice on this id ({@code font/minecraft:x.ttf}, then {@code minecraft:minecraftfont/x.ttf}),
 * each time showing up only as a client that reported nothing, so the rules are pinned here.
 */
class FontDefinitionFileTest {
    private static List<String> files(String json) {
        return FontDefinitionFile.ttfFiles(new StringReader(json));
    }

    @Test
    void fullIdFileIsPlacedUnderFontDirectory() {
        assertEquals("minecraft:font/hint-canary.ttf", FontDefinitionFile.fontFilePath("minecraft:hint-canary.ttf"));
    }

    @Test
    void relativeFileGetsTheCodecDefaultNamespace() {
        // The location codec defaults to "minecraft", whatever namespace the definition itself is in
        assertEquals("minecraft:font/custom.ttf", FontDefinitionFile.fontFilePath("custom.ttf"));
    }

    @Test
    void foreignNamespaceAndSubdirectoryAreKept() {
        assertEquals("other:font/sub/shared.ttf", FontDefinitionFile.fontFilePath("other:sub/shared.ttf"));
    }

    @Test
    void canaryDefinitionNamesItsFont() {
        assertEquals(List.of("minecraft:hint-canary.ttf"), files("""
                {"providers": [
                  {"type": "ttf", "file": "minecraft:hint-canary.ttf", "size": 16.0},
                  {"type": "reference", "id": "minecraft:include/default"}
                ]}"""));
    }

    @Test
    void everyTtfProviderIsReturned() {
        assertEquals(List.of("a.ttf", "x:b.ttf"), files("""
                {"providers": [
                  {"type": "ttf", "file": "a.ttf"},
                  {"type": "bitmap", "file": "minecraft:font/ascii.png", "chars": ["a"]},
                  {"type": "ttf", "file": "x:b.ttf"}
                ]}"""));
    }

    @Test
    void malformedInputYieldsNothingAndNeverThrows() {
        assertTrue(files("").isEmpty());
        assertTrue(files("{").isEmpty());
        assertTrue(files("[]").isEmpty());
        assertTrue(files("{\"providers\": 3}").isEmpty());
        assertTrue(files("{\"providers\": [1, \"x\", null]}").isEmpty());
        assertTrue(files("{\"providers\": [{\"type\": \"ttf\", \"file\": 5}]}").isEmpty());
        assertTrue(files("{\"providers\": [{\"type\": \"ttf\", \"file\": {\"a\": 1}}]}").isEmpty());
        assertTrue(files("{\"providers\": [{\"type\": [\"ttf\"], \"file\": \"a.ttf\"}]}").isEmpty());
    }
}

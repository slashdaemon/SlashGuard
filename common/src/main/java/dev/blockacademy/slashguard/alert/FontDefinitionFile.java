package dev.blockacademy.slashguard.alert;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the TrueType files a font definition JSON names, and turns each into the resource id the game
 * opens. Plain Java plus Gson (a Minecraft dependency with stable names), no Minecraft classes, so it is
 * unit-tested directly.
 *
 * <p>A definition describes a whole font: it may mix bitmap, space and reference providers with any number
 * of {@code ttf} providers. Every {@code ttf} provider's {@code file} is returned. Anything unreadable or
 * unexpected yields fewer entries, never an exception: vanilla parses the same definition right after and
 * logs its own error for a malformed one.
 */
public final class FontDefinitionFile {
    /** Vanilla's default namespace: the location codec gives it to a {@code file} without one. */
    private static final String DEFAULT_NAMESPACE = "minecraft";

    /** The {@code file} of every {@code ttf} provider, as written, e.g. {@code minecraft:a.ttf} or {@code a.ttf}. */
    public static List<String> ttfFiles(Reader definition) {
        List<String> files = new ArrayList<>();
        try {
            JsonElement root = JsonParser.parseReader(definition);
            if (!root.isJsonObject()) {
                return files;
            }
            JsonElement providers = root.getAsJsonObject().get("providers");
            if (providers == null || !providers.isJsonArray()) {
                return files;
            }
            for (JsonElement provider : providers.getAsJsonArray()) {
                if (!provider.isJsonObject()) {
                    continue;
                }
                JsonObject object = provider.getAsJsonObject();
                if (isString(object.get("type")) && "ttf".equals(object.get("type").getAsString())
                        && isString(object.get("file"))) {
                    files.add(object.get("file").getAsString());
                }
            }
        } catch (RuntimeException e) {
            // malformed JSON: whatever was collected so far
        }
        return files;
    }

    /**
     * The resource id the game opens for a {@code ttf} provider's {@code file}: the namespace is the
     * file's own, or {@code minecraft} when it has none (the location codec's default, not the
     * definition's namespace), and {@code font/} goes in front of the <em>path</em>.
     */
    public static String fontFilePath(String file) {
        int colon = file.indexOf(':');
        String namespace = colon >= 0 ? file.substring(0, colon) : DEFAULT_NAMESPACE;
        String path = colon >= 0 ? file.substring(colon + 1) : file;
        return namespace + ":font/" + path;
    }

    private static boolean isString(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString();
    }

    private FontDefinitionFile() {
    }
}

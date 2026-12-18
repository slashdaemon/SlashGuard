package dev.blockacademy.slashguard.alert;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * The packs that supplied a TrueType font with a hinting program during the current resource reload, and
 * the text that reports them. Plain Java, no Minecraft classes, so it is unit-tested directly.
 *
 * <p>{@link #note} is called from font-loading worker threads; {@link #drain} from the game thread once
 * the reload has finished.
 */
public final class FontScan {
    /** Where a pack came from, read from its pack id (formats checked against 1.21.1 and 1.21.11). */
    public enum Source {
        /** {@code server/<serial>/<id>}: sent by the server the player is joining or on. */
        SERVER("from the server"),
        /** {@code file/<name>}: a pack in the player's resourcepacks folder. */
        USER("installed by you"),
        /** Anything else: mod resources ({@code mod_resources}, {@code mod/...}, Fabric API), built-in packs. */
        OTHER(null);

        private final String label;

        Source(String label) {
            this.label = label;
        }

        public static Source of(String packId) {
            if (packId.startsWith("server/")) {
                return SERVER;
            }
            if (packId.startsWith("file/")) {
                return USER;
            }
            return OTHER;
        }
    }

    /** A pack that supplied at least one hinted TrueType font during this reload. */
    public record Attribution(String packId, Source source, Set<String> fonts) {
    }

    /** Vanilla's pack id: never reported. It is the population SlashGuard protects, not a threat. */
    private static final String VANILLA = "vanilla";

    /** Exact text the smoke harness asserts for the summary. Keep in sync with smoke/run.sh. */
    public static final String NEUTRALISED_MARKER = "Neutralised font hinting";

    private static final Map<String, Attribution> PACKS = new ConcurrentHashMap<>();

    /** Records that {@code packId} supplied {@code fontResource}, a TrueType font with a hinting program. */
    public static void note(String packId, String fontResource) {
        if (VANILLA.equals(packId)) {
            return;
        }
        PACKS.computeIfAbsent(packId,
                        id -> new Attribution(id, Source.of(id), Collections.synchronizedSet(new LinkedHashSet<>())))
                .fonts()
                .add(fontResource);
    }

    /**
     * Ends a reload: removes and returns what was noted, server packs first, then the player's, then the
     * rest, each alphabetical. Notes are removed one by one, so one that lands during the drain is either
     * returned now or kept for the next reload, never lost.
     */
    public static List<Attribution> drain() {
        List<Attribution> out = new ArrayList<>();
        for (String id : new ArrayList<>(PACKS.keySet())) {
            Attribution a = PACKS.remove(id);
            if (a != null) {
                out.add(a);
            }
        }
        out.sort(Comparator.comparing(Attribution::source).thenComparing(Attribution::packId));
        return out;
    }

    /** {@code Neutralised font hinting in 2 pack(s): server/0000/x [from the server], file/y [installed by you]}. */
    public static String summary(List<Attribution> packs) {
        return NEUTRALISED_MARKER + " in " + packs.size() + " pack(s): "
                + packs.stream().map(FontScan::describe).collect(Collectors.joining(", "));
    }

    static String describe(Attribution a) {
        String id = plain(a.packId());
        return a.source().label == null ? id : id + " [" + a.source().label + "]";
    }

    /** Drops section signs, so a pack's file name cannot inject chat formatting codes. */
    static String plain(String s) {
        return s.replace("\u00a7", "");
    }

    private FontScan() {
    }
}

package dev.blockacademy.slashguard;

import com.mojang.logging.LogUtils;
import dev.blockacademy.slashguard.alert.AlertReporter;
import dev.blockacademy.slashguard.guard.Guard;
import dev.blockacademy.slashguard.guard.GuardRegistry;
import dev.blockacademy.slashguard.guard.GuardResult;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

/**
 * Entry-agnostic startup, called from each loader's client entry point. Runs every applicable guard,
 * logs one greppable line per guard and throws if any applicable guard failed: an applicable guard
 * is required, and a half-applied SlashGuard must crash, never run silently.
 */
public final class SlashGuard {
    public static final String MOD_ID = "slashguard";
    public static final String LOG_PREFIX = "[SlashGuard]";
    private static final Logger LOGGER = LogUtils.getLogger();

    // Game-thread state, touched only from tick(). The startup reload is in progress before the first tick.
    private static boolean wasLoading = true;
    private static boolean tickFailureLogged;

    /** Runs the guards. Each loader calls this once, from the client entry point only. */
    public static void init() {
        List<GuardResult> results = new ArrayList<>();
        for (Guard guard : GuardRegistry.guards()) {
            results.add(guard.applies() ? guard.check() : GuardResult.skipped(guard.id(), guard.skipReason()));
        }
        for (GuardResult result : results) {
            LOGGER.info("{} {}: {}", LOG_PREFIX, result.guardId(), result.detail());
        }
        List<String> failures = results.stream()
                .filter(r -> !r.ok())
                .map(r -> r.guardId() + " (" + r.detail() + ")")
                .toList();
        if (!failures.isEmpty()) {
            throw new IllegalStateException(LOG_PREFIX + " guard not applied: " + String.join(", ", failures));
        }
        long applied = results.stream().filter(r -> r.status() == GuardResult.Status.APPLIED).count();
        if (applied == 0) {
            LOGGER.info("{} no applicable guards for this game version; nothing to do", LOG_PREFIX);
        }
        AlertReporter.confirmActive((int) applied);
    }

    /**
     * Called once per client tick, on the game thread ({@code ClientTickMixin}).
     *
     * <p>Reports each resource reload when it finishes, detected as the loading overlay going away. Every
     * reload (startup, F3+T, changing packs, a server's resource pack) goes through
     * {@code Minecraft.reloadResourcePacks}, which shows a {@code LoadingOverlay} and removes it only after
     * the reload, and so all font loading, has completed. This needs no reload listener: NeoForge 21.4+
     * freezes {@code ReloadableResourceManager}'s listener list, so registering one directly throws, and
     * the startup reload begins before any listener of ours could be added anyway.
     *
     * <p>Then delivers queued chat once the player is in a world. Nothing here may crash the game: the
     * alert layer is a report, and the guards are already verified by {@link #init()}.
     */
    public static void tick() {
        try {
            Minecraft mc = Minecraft.getInstance();
            boolean loading = mc.getOverlay() != null;
            if (wasLoading && !loading) {
                AlertReporter.reloadFinished();
            }
            wasLoading = loading;
            AlertReporter.deliver(mc);
        } catch (RuntimeException e) {
            if (!tickFailureLogged) {
                tickFailureLogged = true;
                LOGGER.warn("{} alert layer failed: {}", LOG_PREFIX, e.toString());
            }
        }
    }

    /** The one logger every SlashGuard component shares. */
    public static Logger logger() {
        return LOGGER;
    }

    private SlashGuard() {
    }
}

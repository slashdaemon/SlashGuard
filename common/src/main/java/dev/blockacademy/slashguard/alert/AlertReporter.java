package dev.blockacademy.slashguard.alert;

import com.mojang.logging.LogUtils;
import dev.blockacademy.slashguard.SlashGuard;
import dev.blockacademy.slashguard.alert.FontScan.Attribution;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

/**
 * Tells the player what SlashGuard did, in the log and in chat. Nothing leaves the machine.
 *
 * <ul>
 *   <li>Startup: {@code protection active} in the log at once.</li>
 *   <li>After every resource reload: if a pack other than vanilla supplied a TrueType font with a hinting
 *       program, one {@code Neutralised font hinting ...} line in the log.</li>
 *   <li>Chat: the first time the player is in a world each launch, one message with the protection line
 *       and the latest summary, if any; after that, one message per reload that has a summary. Chat is
 *       held until the player is in a world because the title screen's chat is cleared on joining.</li>
 * </ul>
 *
 * <p>There is deliberately no on-screen badge: {@code GuiGraphics.drawString} returns {@code int} through
 * 1.21.4 and {@code void} from 1.21.8, which one jar cannot call across.
 *
 * <p>Wording rule: say only what was observed. A pack is named only when it supplied a TrueType font that
 * carries a hinting program. All methods run on the game thread.
 */
public final class AlertReporter {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Exact prefix the smoke harness asserts for the startup line. Keep in sync with smoke/run.sh. */
    public static final String ACTIVE_MARKER = "protection active";

    private static String activeLine;
    private static boolean activeDelivered;
    /** The latest summary not yet shown in chat; a newer reload's summary replaces it. */
    private static String pendingSummary;

    /** Guards that applied this launch: logged now, shown in chat on first world join. */
    public static void confirmActive(int applied) {
        activeLine = SlashGuard.LOG_PREFIX + " " + ACTIVE_MARKER + " (" + applied + " guard(s))";
        LOGGER.info(activeLine);
    }

    /** A resource reload finished: logs the packs whose hinting was neutralised and queues the chat line. */
    public static void reloadFinished() {
        List<Attribution> packs = FontScan.drain();
        if (packs.isEmpty()) {
            return;
        }
        String summary = FontScan.summary(packs);
        LOGGER.warn("{} {}", SlashGuard.LOG_PREFIX, summary);
        pendingSummary = SlashGuard.LOG_PREFIX + " " + summary;
    }

    /** Called every client tick: sends queued chat once the player is in a world. */
    public static void deliver(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        String message = null;
        if (!activeDelivered && activeLine != null) {
            activeDelivered = true;
            message = pendingSummary == null ? activeLine : activeLine + ". " + stripPrefix(pendingSummary);
        } else if (pendingSummary != null) {
            message = pendingSummary;
        }
        pendingSummary = null;
        if (message != null) {
            mc.gui.getChat().addMessage(Component.literal(message));
        }
    }

    private static String stripPrefix(String line) {
        return line.substring(SlashGuard.LOG_PREFIX.length() + 1);
    }

    private AlertReporter() {
    }
}

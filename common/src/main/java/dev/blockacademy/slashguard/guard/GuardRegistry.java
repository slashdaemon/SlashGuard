package dev.blockacademy.slashguard.guard;

import java.util.List;
import java.util.function.Supplier;

/**
 * The ordered list of guards SlashGuard runs at startup. Adding a guard to {@link #GUARDS} is the
 * whole registration step; no other code needs to know about it.
 */
public final class GuardRegistry {
    private static final List<Supplier<Guard>> GUARDS = List.of(
            dev.blockacademy.slashguard.guard.fonthint.FontHintGuard::new);

    /** Every guard, in a stable order (the order shown in the startup summary). */
    public static List<Guard> guards() {
        return GUARDS.stream().map(Supplier::get).toList();
    }

    private GuardRegistry() {
    }
}

package dev.blockacademy.slashguard.guard;

/**
 * One unpatched issue SlashGuard neutralises. Guards are independent in code, run by
 * {@link GuardRegistry} at startup, and are never configurable: an applicable guard must apply or
 * the game stops ({@link dev.blockacademy.slashguard.SlashGuard#init()}), so SlashGuard can never
 * run half-protected.
 */
public interface Guard {
    /** Stable id, used in log lines, e.g. {@code font-hinting}. */
    String id();

    /**
     * Whether this guard applies to the running Minecraft/loader. A guard that does not apply is
     * logged as {@code skipped (<reason>)} and never fails startup.
     */
    boolean applies();

    /** Why {@link #applies()} said no, for the skip line. Only called when it did. */
    String skipReason();

    /**
     * Proves the guard is in place. Called only when {@link #applies()} is true; the result's detail
     * goes into the startup log line, and a failed result fails startup.
     */
    GuardResult check();
}

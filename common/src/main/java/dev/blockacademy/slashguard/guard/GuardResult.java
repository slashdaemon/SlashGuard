package dev.blockacademy.slashguard.guard;

/**
 * Outcome of running one {@link Guard} at startup. {@code detail} is the human-readable part of the
 * log line ({@code "applied (2 sites, flags 0x8002)"}), {@code error} the failure if there was one.
 */
public record GuardResult(String guardId, Status status, String detail) {
    public enum Status { APPLIED, SKIPPED, FAILED }

    public static GuardResult applied(String guardId, String detail) {
        return new GuardResult(guardId, Status.APPLIED, detail);
    }

    public static GuardResult skipped(String guardId, String reason) {
        return new GuardResult(guardId, Status.SKIPPED, "skipped (" + reason + ")");
    }

    public static GuardResult failed(String guardId, String error) {
        return new GuardResult(guardId, Status.FAILED, error);
    }

    public boolean ok() {
        return status != Status.FAILED;
    }
}

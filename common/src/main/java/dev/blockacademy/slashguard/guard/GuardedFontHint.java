package dev.blockacademy.slashguard.guard;

/**
 * Marker the font-hinting mixins add to each class they patch, so startup can prove the patch
 * applied. One marker per guard: with several guards, a shared marker could not tell us which
 * guard's patch is present, and a guard would "verify" on another guard's class.
 */
public interface GuardedFontHint {
}

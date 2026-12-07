package br.com.cajuz.tv

internal object HomeSleepStatus {
    /** A Home-only fallback. The existing overlay owns the countdown when permitted. */
    fun visibleMinutes(showRemaining: Boolean, canOverlay: () -> Boolean, minutesLeft: () -> Int): Int =
        if (showRemaining && !canOverlay()) minutesLeft().coerceAtLeast(0) else 0
}

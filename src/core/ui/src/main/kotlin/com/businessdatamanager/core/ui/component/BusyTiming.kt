package com.businessdatamanager.core.ui.component

/** Timing of the busy indicator (`claude/features/progress-feedback.md`, *Busy indicator*). */
object BusyTiming {
    /** The indicator appears only when the action is still running after this time. */
    const val SHOW_DELAY_MS = 300L

    /** Once shown, the indicator stays at least this long. */
    const val MIN_VISIBLE_MS = 500L

    /** After this time a moderate action also says that it is still working. */
    const val STILL_WORKING_MS = 10_000L
}

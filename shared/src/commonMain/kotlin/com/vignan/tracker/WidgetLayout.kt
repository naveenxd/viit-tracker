package com.vignan.tracker

/**
 * How much detail the home-screen widget shows. The widget still shrinks
 * further on small hosts; this preset only removes rows the user does not
 * want even when there is room.
 */
enum class WidgetLayout(val id: String, val label: String, val detail: String) {
    FULL("full", "Full", "Percentage, today's periods, progress and roll number"),
    STANDARD("standard", "Standard", "Percentage, today's periods and progress"),
    MINIMAL("minimal", "Minimal", "Percentage and verdict only");

    companion object {
        fun fromId(raw: String?): WidgetLayout =
            entries.firstOrNull { it.id == raw } ?: FULL
    }
}

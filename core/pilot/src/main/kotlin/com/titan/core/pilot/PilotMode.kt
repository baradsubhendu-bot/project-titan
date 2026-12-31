package com.titan.core.pilot

/**
 * Pilot operating modes inspired by Freefall (MIT) + OpenUltron (Apache-2.0).
 * - DRIVE: actively taps/types/scrolls on screen with Safety Gate & Yes/No prompts.
 * - GUIDE: never clicks — draws a glowing highlight ring & bubble telling YOU where to tap.
 * - DRY_RUN: never clicks — plans and logs exact actions safely so you can inspect first.
 */
enum class PilotMode(val shortLabel: String, val displayName: String, val description: String) {
    DRIVE("D", "Drive", "Operates apps for you with Yes/No safety prompts."),
    GUIDE("G", "Guide", "Highlights where to tap with a glowing ring. Never clicks."),
    DRY_RUN("R", "Dry-run", "Plans and previews steps safely. Never clicks."),
    ;

    companion object {
        fun fromStored(value: String?): PilotMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: DRY_RUN
    }
}

enum class QueueTaskStatus { QUEUED, RUNNING, PAUSED, DONE, FAILED, CANCELLED }

data class TaskQueueItem(
    val id: String,
    val title: String,
    val mode: PilotMode,
    val status: QueueTaskStatus = QueueTaskStatus.QUEUED,
    val summary: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

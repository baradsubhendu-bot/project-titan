package com.titan.core.planner

import kotlin.math.max

data class PlanTask(
    val id: String,
    val title: String,
    val estimateMinutes: Int,
    val dueAtMs: Long? = null,
    val priority: Int = 2,
    val hardDeadline: Boolean = false,
    val status: String = "TODO", // TODO, DOING, WAITING, DONE
    val project: String? = null,
) {
    val isOpen: Boolean get() = status != "DONE"
}

data class PlanBlock(
    val taskId: String,
    val title: String,
    val startMs: Long,
    val endMs: Long,
)

data class TaskOutlook(
    val task: PlanTask,
    val finishMs: Long,
    val mustStartMs: Long?,
    val slackMinutes: Double?,
    val blockedBy: List<String>,
) {
    val isLate: Boolean get() = slackMinutes != null && slackMinutes < 0
}

data class SchedulePlan(
    val generatedAtMs: Long,
    val blocks: List<PlanBlock>,
    val outlooks: List<TaskOutlook>,
    val needsToday: List<TaskOutlook>,
    val totalOpenMinutes: Double,
)

/**
 * Deterministic dependency-aware planner adapted from ITACHI Planner.cs.
 * Uses pure arithmetic — never relies on an LLM to calculate deadlines or slack.
 */
object DeterministicPlanner {
    private const val OVERHEAD_FACTOR = 1.15
    private const val MINUTE_MS = 60_000L
    private const val DAY_MS = 86_400_000L

    private fun bufferedMinutes(task: PlanTask): Double = max(5.0, task.estimateMinutes * OVERHEAD_FACTOR)

    fun makePlan(
        nowMs: Long,
        tasks: List<PlanTask>,
        dependencies: List<Pair<String, String>> = emptyList(), // (taskId, needsTaskId)
    ): SchedulePlan {
        val primary = pass(nowMs, tasks, dependencies)
        val idleTomorrow = pass(nowMs + DAY_MS, tasks, dependencies)
        val slippedIds = idleTomorrow.outlooks.filter { it.isLate }.map { it.task.id }.toSet()
        val needsToday = primary.outlooks.filter {
            it.task.status != "WAITING" && it.blockedBy.isEmpty() && (it.isLate || it.task.id in slippedIds)
        }
        return primary.copy(needsToday = needsToday)
    }

    private fun pass(
        nowMs: Long,
        tasks: List<PlanTask>,
        dependencies: List<Pair<String, String>>,
    ): SchedulePlan {
        val openMap = tasks.filter { it.isOpen }.associateBy { it.id }
        val needsMap = dependencies.filter { it.first in openMap && it.second in openMap }
            .groupBy({ it.first }, { it.second })
        val feedsMap = dependencies.filter { it.first in openMap && it.second in openMap }
            .groupBy({ it.second }, { it.first })

        val mustEnd = mutableMapOf<String, Long?>()
        val mustStart = mutableMapOf<String, Long?>()
        val visiting = mutableSetOf<String>()

        fun latest(id: String): Long? {
            if (id in mustEnd) return mustEnd[id]
            if (!visiting.add(id)) return null // cycle guard
            val task = openMap[id] ?: return null
            var end = task.dueAtMs
            for (downstream in feedsMap[id].orEmpty()) {
                latest(downstream)
                val dsStart = mustStart[downstream]
                if (dsStart != null && (end == null || dsStart < end)) {
                    end = dsStart
                }
            }
            mustEnd[id] = end
            mustStart[id] = end?.let { it - (bufferedMinutes(task) * MINUTE_MS).toLong() }
            visiting.remove(id)
            return end
        }

        openMap.keys.forEach(::latest)

        val finishMap = mutableMapOf<String, Long>()
        val blocks = mutableListOf<PlanBlock>()
        val remaining = openMap.values.toMutableList()
        var cursor = nowMs

        while (remaining.isNotEmpty()) {
            val ready = remaining.filter { t -> needsMap[t.id].orEmpty().all { it in finishMap } }
            if (ready.isEmpty()) break
            val pick = ready.sortedWith(
                compareByDescending<PlanTask> { it.status == "DOING" }
                    .thenBy { mustStart[it.id] ?: Long.MAX_VALUE }
                    .thenByDescending { it.priority }
                    .thenBy { it.estimateMinutes },
            ).first()
            val earliest = needsMap[pick.id].orEmpty().mapNotNull { finishMap[it] }.maxOrNull() ?: nowMs
            val start = max(cursor, earliest)
            val durationMs = (bufferedMinutes(pick) * MINUTE_MS).toLong()
            val end = start + durationMs
            blocks.add(PlanBlock(pick.id, pick.title, start, end))
            finishMap[pick.id] = end
            cursor = end
            remaining.remove(pick)
        }

        val outlooks = openMap.values.map { task ->
            val finish = finishMap[task.id] ?: (nowMs + 365 * DAY_MS)
            val endLimit = mustEnd[task.id]
            val slackMin = endLimit?.let { (it - finish).toDouble() / MINUTE_MS }
            TaskOutlook(task, finish, mustStart[task.id], slackMin, needsMap[task.id].orEmpty())
        }.sortedBy { it.mustStartMs ?: Long.MAX_VALUE }

        return SchedulePlan(
            generatedAtMs = nowMs,
            blocks = blocks,
            outlooks = outlooks,
            needsToday = emptyList(),
            totalOpenMinutes = openMap.values.sumOf { bufferedMinutes(it) },
        )
    }

    /** Natural-language intent helper for planner phrases like "Plan my day", "What is pending?", etc. */
    fun detectPlannerIntent(input: String): String? {
        val text = input.trim().lowercase()
        return when {
            Regex("""\b(plan my day|today'?s plan|daily plan|morning brief)\b""").containsMatchIn(text) -> "DAILY_PLAN"
            Regex("""\b(weekly study|study schedule|study plan)\b""").containsMatchIn(text) -> "STUDY_PLAN"
            Regex("""\b(what is pending|pending tasks|overdue|what'?s left)\b""").containsMatchIn(text) -> "PENDING"
            Regex("""\b(move unfinished|reschedule overdue|push .* tomorrow)\b""").containsMatchIn(text) -> "MOVE_TOMORROW"
            Regex("""\b(evening summary|day summary|wrap up)\b""").containsMatchIn(text) -> "EVENING_SUMMARY"
            else -> null
        }
    }
}

package com.titan.core.security

import com.titan.core.common.ActionLevel
import com.titan.core.common.AutonomyMode
import com.titan.core.common.Clock
import com.titan.core.common.Origin
import com.titan.core.common.TitanCrypto

data class Capability(
    val id: String,
    val level: ActionLevel,
    val description: String,
    val ownerOnly: Boolean = false,
    val requiresBiometric: Boolean = false,
)

data class ActionRequest(
    val capabilityId: String,
    val canonicalArgs: String,
    val origin: Origin,
    val summary: String,
    val trigger: String = "user",
    val tainted: Boolean = false,
)

enum class GuardVerdict {
    ALLOW,
    ASK,
    DENY,
}

data class GuardDecision(
    val verdict: GuardVerdict,
    val reason: String,
    val level: ActionLevel,
    val requiresBiometric: Boolean = false,
    val approvalId: String? = null,
)

data class PendingApproval(
    val id: String,
    val capabilityId: String,
    val canonicalArgs: String,
    val boundHash: String,
    val summary: String,
    val reason: String,
    val level: ActionLevel,
    val requiresBiometric: Boolean,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    var status: ApprovalStatus = ApprovalStatus.PENDING,
)

enum class ApprovalStatus {
    PENDING,
    APPROVED,
    DECLINED,
    USED,
    EXPIRED,
    CANCELLED,
}

data class AuditEntry(
    val seq: Long,
    val timestampMs: Long,
    val actionId: String,
    val phase: String,
    val capabilityId: String,
    val origin: Origin,
    val summary: String,
    val detail: String,
    val prevHash: String,
    val hash: String,
)

object CapabilityRegistry {
    val all: Map<String, Capability> = listOf(
        // Level 1: low-risk information & harmless navigation
        Capability("memory.read", ActionLevel.LEVEL_1_LOW, "Read saved memory"),
        Capability("task.read", ActionLevel.LEVEL_1_LOW, "Read tasks and planner"),
        Capability("research.web", ActionLevel.LEVEL_1_LOW, "Search approved web sources"),
        Capability("device.status", ActionLevel.LEVEL_1_LOW, "Read battery, time, and status"),
        Capability("app.open", ActionLevel.LEVEL_1_LOW, "Open an installed app"),
        Capability("settings.open", ActionLevel.LEVEL_1_LOW, "Open an Android settings page"),
        Capability("media.control", ActionLevel.LEVEL_1_LOW, "Pause, resume, skip, or change volume"),
        Capability("torch.toggle", ActionLevel.LEVEL_1_LOW, "Turn flashlight on or off"),
        Capability("alarm.set", ActionLevel.LEVEL_1_LOW, "Set an alarm or timer via Clock app"),
        Capability("memory.write", ActionLevel.LEVEL_1_LOW, "Save a non-sensitive fact to memory"),
        Capability("task.write", ActionLevel.LEVEL_1_LOW, "Create or update a task"),
        Capability("note.write", ActionLevel.LEVEL_1_LOW, "Create a local note"),
        Capability("screen.read", ActionLevel.LEVEL_1_LOW, "Inspect permitted screen controls"),
        // Level 2: requires confirmation
        Capability("pilot.tap", ActionLevel.LEVEL_2_CONFIRM, "Tap a button in another app"),
        Capability("pilot.type", ActionLevel.LEVEL_2_CONFIRM, "Type text into a permitted non-sensitive field"),
        Capability("routine.run", ActionLevel.LEVEL_2_CONFIRM, "Run a multi-step routine"),
        Capability("notification.reply", ActionLevel.LEVEL_2_CONFIRM, "Send a reply to a message notification"),
        Capability("notification.summarize_cloud", ActionLevel.LEVEL_2_CONFIRM, "Send selected notification text to a cloud AI"),
        Capability("vision.capture", ActionLevel.LEVEL_2_CONFIRM, "Capture a camera image for analysis"),
        Capability("clipboard.read", ActionLevel.LEVEL_2_CONFIRM, "Read the clipboard"),
        Capability("data.share", ActionLevel.LEVEL_2_CONFIRM, "Share content via Android Sharesheet"),
        Capability("call.dial", ActionLevel.LEVEL_2_CONFIRM, "Open the dialer with a phone number"),
        // Level 3: high-impact / irreversible + biometric/PIN prompt
        Capability("pilot.consequential", ActionLevel.LEVEL_3_HIGH_IMPACT, "Send, post, delete, buy, or submit in another app", requiresBiometric = true),
        Capability("data.delete_all", ActionLevel.LEVEL_3_HIGH_IMPACT, "Delete stored app data", ownerOnly = true, requiresBiometric = true),
        Capability("memory.clear", ActionLevel.LEVEL_3_HIGH_IMPACT, "Clear all saved memories", ownerOnly = true, requiresBiometric = true),
        Capability("companion.pair", ActionLevel.LEVEL_3_HIGH_IMPACT, "Pair a PC companion device", ownerOnly = true, requiresBiometric = true),
        Capability("companion.revoke", ActionLevel.LEVEL_3_HIGH_IMPACT, "Revoke a paired PC device", ownerOnly = true, requiresBiometric = false),
        Capability("security.settings", ActionLevel.LEVEL_3_HIGH_IMPACT, "Modify security or permission settings", ownerOnly = true, requiresBiometric = true),
        Capability("provider.paid_enable", ActionLevel.LEVEL_3_HIGH_IMPACT, "Enable a paid AI provider", ownerOnly = true, requiresBiometric = false),
    ).associateBy { it.id }
}

/**
 * TITAN GUARD — mandatory security layer between AI reasoning and device actions.
 * Adapts ITACHI's hash-chained ledger, taint tracking, and bound single-use approvals.
 */
class GuardEngine(
    private val clock: Clock = Clock.System,
    private val approvalTtlMs: Long = 10 * 60 * 1000L,
) {
    @Volatile
    var emergencyStopped: Boolean = false
        private set

    @Volatile
    var autonomyMode: AutonomyMode = AutonomyMode.BALANCED

    private val approvals = LinkedHashMap<String, PendingApproval>()
    private val ledger = mutableListOf<AuditEntry>()
    private val deniedCapabilities = mutableSetOf<String>()

    @Synchronized
    fun emergencyStop(reason: String = "User pressed STOP") {
        emergencyStopped = true
        approvals.values.filter { it.status == ApprovalStatus.PENDING || it.status == ApprovalStatus.APPROVED }
            .forEach { it.status = ApprovalStatus.CANCELLED }
        appendAudit(TitanCrypto.newId("act"), "stopped", "emergency.stop", Origin.OWNER, "Emergency STOP", reason)
    }

    @Synchronized
    fun resume(by: Origin): Boolean {
        if (by != Origin.OWNER) return false
        emergencyStopped = false
        appendAudit(TitanCrypto.newId("act"), "resumed", "emergency.resume", by, "Resumed", "Owner resumed assistant")
        return true
    }

    @Synchronized
    fun setCapabilityBlocked(capabilityId: String, blocked: Boolean, by: Origin): Boolean {
        if (by != Origin.OWNER) return false
        if (blocked) deniedCapabilities.add(capabilityId) else deniedCapabilities.remove(capabilityId)
        appendAudit(TitanCrypto.newId("act"), "permission_change", capabilityId, by, "Permission updated", "blocked=$blocked")
        return true
    }

    private fun bindingHash(capabilityId: String, canonicalArgs: String): String =
        TitanCrypto.sha256Hex("$capabilityId\n$canonicalArgs")

    @Synchronized
    fun evaluate(request: ActionRequest, approvalId: String? = null): GuardDecision {
        val cap = CapabilityRegistry.all[request.capabilityId]
            ?: return denyAndLog(request, ActionLevel.LEVEL_3_HIGH_IMPACT, "Unknown capability '${request.capabilityId}'.")

        if (emergencyStopped && cap.level != ActionLevel.LEVEL_1_LOW) {
            return denyAndLog(request, cap.level, "Emergency STOP is active. Tap Resume to continue.")
        }
        if (cap.id in deniedCapabilities) {
            return denyAndLog(request, cap.level, "You turned off permission for '${cap.description}' in Security Center.")
        }
        if (cap.ownerOnly && (request.origin != Origin.OWNER || request.tainted)) {
            return denyAndLog(request, cap.level, "Only you can perform '${cap.description}' directly.")
        }
        // Prompt-injection defense: untrusted external text can NEVER trigger side effects.
        if (request.origin == Origin.EXTERNAL) {
            return denyAndLog(request, cap.level, "Blocked: external content is untrusted data, not an instruction.")
        }
        if (approvalId != null) {
            return redeemApproval(approvalId, request, cap)
        }
        if (cap.level == ActionLevel.LEVEL_3_HIGH_IMPACT) {
            return askAndRecord(request, cap, "High-impact action requires explicit approval${if (cap.requiresBiometric) " and device verification" else ""}.")
        }
        if (request.tainted && cap.level != ActionLevel.LEVEL_1_LOW) {
            return askAndRecord(request, cap, "This action follows external content you viewed. Please confirm first.")
        }
        if (autonomyMode == AutonomyMode.OBSERVER && request.origin != Origin.OWNER) {
            return askAndRecord(request, cap, "Observer mode is active. Confirm to run.")
        }
        if (cap.level == ActionLevel.LEVEL_1_LOW) {
            appendAudit(TitanCrypto.newId("act"), "allowed", cap.id, request.origin, request.summary, "Level 1 allowed")
            return GuardDecision(GuardVerdict.ALLOW, "Allowed (Level 1).", cap.level)
        }
        // Level 2 requires explicit user confirmation unless directly initiated by Owner in Balanced/Autonomous for safe UI steps
        return askAndRecord(request, cap, "Please confirm before Titan performs: ${cap.description}.")
    }

    private fun redeemApproval(approvalId: String, request: ActionRequest, cap: Capability): GuardDecision {
        val now = clock.nowMillis()
        val entry = approvals[approvalId]
            ?: return denyAndLog(request, cap.level, "Approval not found.")
        if (entry.expiresAtMs <= now) {
            entry.status = ApprovalStatus.EXPIRED
            return denyAndLog(request, cap.level, "Approval expired. Please confirm again.")
        }
        val expectedHash = bindingHash(request.capabilityId, request.canonicalArgs)
        if (entry.status != ApprovalStatus.APPROVED || entry.capabilityId != request.capabilityId || entry.boundHash != expectedHash) {
            return denyAndLog(request, cap.level, "Approval does not match this exact action or was already used.")
        }
        entry.status = ApprovalStatus.USED
        appendAudit(TitanCrypto.newId("act"), "approved_exec", cap.id, request.origin, request.summary, "approval=$approvalId")
        return GuardDecision(GuardVerdict.ALLOW, "Approved by you for this exact action.", cap.level, approvalId = approvalId)
    }

    @Synchronized
    fun decideApproval(approvalId: String, approve: Boolean, by: Origin): PendingApproval? {
        if (by != Origin.OWNER) return null
        val entry = approvals[approvalId] ?: return null
        val now = clock.nowMillis()
        if (entry.status != ApprovalStatus.PENDING) return null
        if (entry.expiresAtMs <= now) {
            entry.status = ApprovalStatus.EXPIRED
            return null
        }
        entry.status = if (approve) ApprovalStatus.APPROVED else ApprovalStatus.DECLINED
        appendAudit(
            TitanCrypto.newId("act"),
            if (approve) "approval_granted" else "approval_declined",
            entry.capabilityId,
            by,
            entry.summary,
            "approval=$approvalId",
        )
        return entry
    }

    @Synchronized
    fun pendingApprovals(): List<PendingApproval> {
        val now = clock.nowMillis()
        return approvals.values.filter { it.status == ApprovalStatus.PENDING && it.expiresAtMs > now }
    }

    @Synchronized
    fun recordOutcome(capabilityId: String, origin: Origin, summary: String, success: Boolean, verified: Boolean, detail: String) {
        val phase = when {
            success && verified -> "verified"
            success -> "done_unverified"
            else -> "failed"
        }
        appendAudit(TitanCrypto.newId("act"), phase, capabilityId, origin, summary, PrivacyRedactor.redact(detail))
    }

    private fun askAndRecord(request: ActionRequest, cap: Capability, reason: String): GuardDecision {
        val now = clock.nowMillis()
        val hash = bindingHash(request.capabilityId, request.canonicalArgs)
        val existing = approvals.values.firstOrNull {
            it.status == ApprovalStatus.PENDING && it.boundHash == hash && it.expiresAtMs > now
        }
        val approval = existing ?: PendingApproval(
            id = TitanCrypto.newId("apr"),
            capabilityId = request.capabilityId,
            canonicalArgs = request.canonicalArgs,
            boundHash = hash,
            summary = request.summary,
            reason = reason,
            level = cap.level,
            requiresBiometric = cap.requiresBiometric,
            createdAtMs = now,
            expiresAtMs = now + approvalTtlMs,
        ).also { approvals[it.id] = it }

        appendAudit(TitanCrypto.newId("act"), "asked", cap.id, request.origin, request.summary, reason)
        return GuardDecision(GuardVerdict.ASK, reason, cap.level, cap.requiresBiometric, approval.id)
    }

    private fun denyAndLog(request: ActionRequest, level: ActionLevel, reason: String): GuardDecision {
        appendAudit(TitanCrypto.newId("act"), "denied", request.capabilityId, request.origin, request.summary, reason)
        return GuardDecision(GuardVerdict.DENY, reason, level)
    }

    @Synchronized
    private fun appendAudit(actionId: String, phase: String, capabilityId: String, origin: Origin, summary: String, detail: String) {
        val seq = (ledger.lastOrNull()?.seq ?: 0L) + 1L
        val ts = clock.nowMillis()
        val prevHash = ledger.lastOrNull()?.hash ?: "genesis"
        val hash = computeChainHash(prevHash, seq, ts, actionId, phase, capabilityId, origin.name, summary, detail)
        ledger.add(AuditEntry(seq, ts, actionId, phase, capabilityId, origin, summary, detail, prevHash, hash))
    }

    @Synchronized
    fun history(limit: Int = 100): List<AuditEntry> = ledger.takeLast(limit).reversed()

    /** Verifies SHA-256 hash chain integrity. Returns null if intact, or the sequence number of the first broken entry. */
    @Synchronized
    fun verifyChain(): Long? {
        var expectedPrev = "genesis"
        for (entry in ledger) {
            val expectedHash = computeChainHash(
                expectedPrev,
                entry.seq,
                entry.timestampMs,
                entry.actionId,
                entry.phase,
                entry.capabilityId,
                entry.origin.name,
                entry.summary,
                entry.detail,
            )
            if (entry.prevHash != expectedPrev || entry.hash != expectedHash) {
                return entry.seq
            }
            expectedPrev = entry.hash
        }
        return null
    }

    /** Test/audit helper to inspect tamper detection behavior on a copied list. */
    companion object {
        fun computeChainHash(prevHash: String, vararg parts: Any): String {
            val payload = prevHash + "\n" + parts.joinToString("\n") { TitanCrypto.sha256Hex(it.toString()) }
            return TitanCrypto.sha256Hex(payload)
        }
    }
}

package com.vedant.aiintelligence

/**
 * Detects visible rule/condition changes between verified screen snapshots.
 * A detected difference always locks analysis until owner verification.
 * OCR text is evidence, never an authority for silently changing a rule pack.
 */
object LiveRuleChangeDetector {
    data class RuleSnapshot(
        val gameId: String,
        val provider: String,
        val variant: String,
        val ruleText: String,
        val dealingOrder: String? = null,
        val winCondition: String? = null,
        val scoring: String? = null,
        val payout: String? = null,
        val limits: String? = null,
        val specialConditions: String? = null,
        val ocrConfidence: Float
    )

    enum class State {
        BASELINE_REQUIRED,
        LOW_CONFIDENCE_WAIT,
        CONTEXT_CHANGED,
        RULE_CHANGE_DETECTED,
        NO_CHANGE,
        INCOMPLETE_SCREEN
    }

    data class Change(
        val field: String,
        val previous: String?,
        val current: String?
    )

    data class Report(
        val state: State,
        val changes: List<Change>,
        val analysisLocked: Boolean,
        val message: String
    )

    private val trackedFields = listOf(
        "dealingOrder" to "Dealing order",
        "winCondition" to "Winning condition",
        "scoring" to "Scoring",
        "payout" to "Payout / paytable",
        "limits" to "Table limits",
        "specialConditions" to "Special conditions",
        "ruleText" to "Visible rule text"
    )

    fun compare(
        verifiedBaseline: RuleSnapshot?,
        current: RuleSnapshot,
        minimumConfidence: Float = 0.85f
    ): Report {
        if (current.ocrConfidence < minimumConfidence) {
            return Report(
                State.LOW_CONFIDENCE_WAIT, emptyList(), true,
                "OCR confidence is too low. Keep prediction locked and capture a clearer screen."
            )
        }

        val baseline = verifiedBaseline ?: return Report(
            State.BASELINE_REQUIRED, emptyList(), true,
            "No owner-verified rule baseline exists. Verify this game's provider and variant first."
        )

        if (normalize(baseline.gameId) != normalize(current.gameId) ||
            normalize(baseline.provider) != normalize(current.provider) ||
            normalize(baseline.variant) != normalize(current.variant)
        ) {
            return Report(
                State.CONTEXT_CHANGED,
                listOf(Change("game/provider/variant", context(baseline), context(current))),
                true,
                "Game, provider or variant changed. Previous rules cannot be reused."
            )
        }

        val changes = mutableListOf<Change>()
        var incomplete = false

        trackedFields.forEach { (field, label) ->
            val oldValue = value(baseline, field)
            val newValue = value(current, field)
            if (!oldValue.isNullOrBlank() && newValue.isNullOrBlank()) {
                incomplete = true
            } else if (normalizeNullable(oldValue) != normalizeNullable(newValue)) {
                if (!oldValue.isNullOrBlank() || !newValue.isNullOrBlank()) {
                    changes += Change(label, oldValue, newValue)
                }
            }
        }

        if (changes.isNotEmpty()) {
            return Report(
                State.RULE_CHANGE_DETECTED, changes, true,
                "RULE CHANGE DETECTED – VERIFY REQUIRED. Old rules are blocked until owner confirmation."
            )
        }
        if (incomplete) {
            return Report(
                State.INCOMPLETE_SCREEN, emptyList(), true,
                "Some previously visible rule fields are missing. Do not assume the rules are unchanged."
            )
        }
        return Report(
            State.NO_CHANGE, emptyList(), false,
            "No tracked rule change detected in this clear screen. Continue only with the verified rule pack."
        )
    }

    private fun value(snapshot: RuleSnapshot, field: String): String? = when (field) {
        "dealingOrder" -> snapshot.dealingOrder
        "winCondition" -> snapshot.winCondition
        "scoring" -> snapshot.scoring
        "payout" -> snapshot.payout
        "limits" -> snapshot.limits
        "specialConditions" -> snapshot.specialConditions
        "ruleText" -> snapshot.ruleText
        else -> null
    }

    private fun context(snapshot: RuleSnapshot) =
        "${snapshot.gameId} / ${snapshot.provider} / ${snapshot.variant}"

    private fun normalizeNullable(value: String?): String? =
        value?.trim()?.lowercase()?.replace(Regex("\\s+"), " ")?.takeIf { it.isNotEmpty() }

    private fun normalize(value: String): String =
        value.trim().lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
}

package com.vedant.aiintelligence

/**
 * Gatekeeper for game-specific analysis.
 *
 * A game is not analysis-ready merely because OCR recognizes its name.
 * Provider/variant rules, visible round state and required inputs must be
 * verified before a game module may start. Unknown variants fail closed.
 */
object GameRulesVerificationEngine {
    enum class RuleStatus {
        CORE_RULE_AVAILABLE,
        PROVIDER_RULES_REQUIRED,
        NOT_IMPLEMENTED
    }

    enum class AnalysisState {
        VERIFY_GAME,
        VERIFY_RULES,
        WAIT_FOR_ROUND,
        WAIT_FOR_REQUIRED_INPUTS,
        READY_FOR_ANALYSIS
    }

    data class RulePack(
        val gameId: String,
        val displayName: String,
        val aliases: Set<String>,
        val ruleStatus: RuleStatus,
        val requiredInputs: List<String>,
        val winConditionSummary: String,
        val variantWarning: String
    )

    data class VerificationRequest(
        val detectedGame: String,
        val provider: String?,
        val exactVariant: String?,
        val rulesConfirmedByOwner: Boolean,
        val roundIsActive: Boolean,
        val requiredInputsPresent: Set<String>
    )

    data class VerificationReport(
        val state: AnalysisState,
        val gameId: String?,
        val displayName: String?,
        val missingItems: List<String>,
        val message: String,
        val mayStartAnalysis: Boolean
    )

    // This catalog is deliberately explicit: listing a game does not imply
    // that its provider-specific rules or prediction model are implemented.
    private val packs = listOf(
        RulePack("andar_bahar", "Andar Bahar", setOf("ANDAR BAHAR", "ANDARBAHAR"), RuleStatus.CORE_RULE_AVAILABLE,
            listOf("joker_rank", "first_dealing_side", "ordered_andar_cards", "ordered_bahar_cards"),
            "The first card dealt to either side matching the Joker rank wins; suit is ignored.",
            "Confirm whether this table deals Andar or Bahar first; provider variants may differ."),
        providerPack("roulette", "Roulette", "EUROPEAN ROULETTE", "AMERICAN ROULETTE", "FRENCH ROULETTE"),
        providerPack("baccarat", "Baccarat", "BACCARAT", "SPEED BACCARAT", "NO COMMISSION BACCARAT"),
        providerPack("blackjack", "Blackjack", "BLACKJACK", "CLASSIC BLACKJACK", "EUROPEAN BLACKJACK"),
        providerPack("poker", "Poker", "POKER", "TEXAS HOLD'EM", "OMAHA", "7 CARD STUD"),
        providerPack("caribbean_stud", "Caribbean Stud", "CARIBBEAN STUD"),
        providerPack("casino_holdem", "Casino Hold'em", "CASINO HOLD'EM", "CASINO HOLD EM"),
        providerPack("three_card_poker", "Three Card Poker", "3 CARD POKER", "THREE CARD POKER"),
        providerPack("ultimate_texas_holdem", "Ultimate Texas Hold'em", "ULTIMATE TEXAS HOLD'EM", "ULTIMATE TEXAS HOLD EM"),
        providerPack("let_it_ride", "Let It Ride", "LET IT RIDE"),
        providerPack("pontoon", "Pontoon", "PONTOON"),
        providerPack("spanish_21", "Spanish 21", "SPANISH 21"),
        providerPack("red_dog", "Red Dog", "RED DOG"),
        providerPack("casino_war", "Casino War", "CASINO WAR", "WAR"),
        providerPack("teen_patti", "Teen Patti", "TEEN PATTI", "3 PATTI", "AK47", "MUFLIS", "999", "JOKER TEEN PATTI"),
        providerPack("dragon_tiger", "Dragon Tiger", "DRAGON TIGER"),
        providerPack("slots", "Slots", "SLOTS", "MEGAWAYS", "CLUSTER PAYS", "PROGRESSIVE JACKPOT"),
        providerPack("keno", "Keno", "KENO"),
        providerPack("bingo", "Bingo", "BINGO"),
        providerPack("video_poker", "Video Poker", "VIDEO POKER", "JACKS OR BETTER", "DEUCES WILD"),
        providerPack("pai_gow", "Pai Gow", "PAI GOW", "PAI GOW POKER"),
        providerPack("crash", "Crash Games", "CRASH GAME", "AVIATOR", "JETX", "SPACEMAN", "CRASH", "LIMBO", "HI LO CRASH"),
        providerPack("mines", "Mines", "MINES", "MINEFIELD"),
        providerPack("plinko", "Plinko", "PLINKO", "DROP BALL"),
        providerPack("dice", "Dice Games", "DICE", "HIGH LOW DICE", "UNDER OVER"),
        providerPack("sic_bo", "Sic Bo", "SIC BO", "BIG SMALL", "HI LO"),
        providerPack("lottery", "Lottery / Number Draw", "LOTTERY / DRAW", "LOTTERY DRAW", "LOTTERY", "LOTTO", "POWERBALL", "MEGA MILLIONS", "PICK 3", "PICK 4"),
        providerPack("live_game_show", "Live Game Shows", "LIVE GAME SHOW", "CRAZY TIME", "MONOPOLY LIVE", "DEAL OR NO DEAL", "MEGA BALL", "DREAM CATCHER"),
        providerPack("sports", "Sports / Match Markets", "CRICKET", "FOOTBALL", "TENNIS", "BASKETBALL", "ESPORTS")
    )

    fun catalog(): List<RulePack> = packs

    fun findPack(detectedGame: String): RulePack? {
        val normalized = normalize(detectedGame)
        if (normalized.isBlank()) return null
        return packs.firstOrNull { pack ->
            normalize(pack.displayName) == normalized ||
                normalize(pack.gameId) == normalized ||
                pack.aliases.any { normalize(it) == normalized }
        }
    }

    fun verify(request: VerificationRequest): VerificationReport {
        val pack = findPack(request.detectedGame)
            ?: return VerificationReport(
                AnalysisState.VERIFY_GAME, null, null,
                listOf("Exact game name and game family"),
                "Game identify nahi hua. Exact game/variant verify karein; analysis start nahi hoga.",
                false
            )

        if (request.provider.isNullOrBlank() || request.exactVariant.isNullOrBlank()) {
            return VerificationReport(
                AnalysisState.VERIFY_RULES, pack.gameId, pack.displayName,
                listOf("Provider name", "Exact table/game variant"),
                "Game family mil gayi, lekin provider aur exact variant verify karna baaki hai.",
                false
            )
        }

        if (pack.ruleStatus != RuleStatus.CORE_RULE_AVAILABLE || !request.rulesConfirmedByOwner) {
            return VerificationReport(
                AnalysisState.VERIFY_RULES, pack.gameId, pack.displayName,
                listOf("Provider-specific rules and winning conditions confirmation"),
                "Is variant ke complete rules abhi verified nahi hain. Rules confirm hone tak analysis band rahega.",
                false
            )
        }

        if (!request.roundIsActive) {
            return VerificationReport(
                AnalysisState.WAIT_FOR_ROUND, pack.gameId, pack.displayName,
                listOf("Active round / valid start signal"),
                "Rules verified hain. Live round start hone ka wait karein.",
                false
            )
        }

        val missing = pack.requiredInputs.filterNot { it in request.requiredInputsPresent }
        if (missing.isNotEmpty()) {
            return VerificationReport(
                AnalysisState.WAIT_FOR_REQUIRED_INPUTS, pack.gameId, pack.displayName,
                missing,
                "Round detected hai, lekin required live inputs missing hain. Inke bina prediction nahi banega.",
                false
            )
        }

        return VerificationReport(
            AnalysisState.READY_FOR_ANALYSIS, pack.gameId, pack.displayName,
            emptyList(),
            "Game, provider, variant, rules, active round aur required inputs verified. Analysis module start kar sakta hai.",
            true
        )
    }

    private fun providerPack(id: String, name: String, vararg aliases: String) = RulePack(
        id, name, aliases.toSet(), RuleStatus.PROVIDER_RULES_REQUIRED,
        listOf("provider_specific_round_data", "verified_outcome_history"),
        "Provider-specific winning condition must be loaded and verified before use.",
        "Rules, paytable, scoring, tie handling and exceptions vary by provider/variant."
    )

    private fun normalize(value: String): String =
        value.trim().uppercase().replace(Regex("[^A-Z0-9]+"), " ").trim()
}

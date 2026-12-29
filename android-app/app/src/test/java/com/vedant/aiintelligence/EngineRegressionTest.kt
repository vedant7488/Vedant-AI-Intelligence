package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class EngineRegressionTest {
    @Test
    fun mathStatisticsCalculatesKnownValues() {
        val result = MathAnalysisEngine.analyze("10, 20, 30").getOrThrow()
        assertEquals(3, result.count)
        assertEquals(60.0, result.sum, 0.000001)
        assertEquals(20.0, result.mean, 0.000001)
        assertEquals(20.0, result.median, 0.000001)
        assertEquals(20.0, result.range, 0.000001)
    }

    @Test
    fun mathRejectsNonFiniteAndEmptyInput() {
        assertTrue(MathAnalysisEngine.analyze("").isFailure)
        assertTrue(MathAnalysisEngine.analyze("10, NaN").isFailure)
    }

    @Test
    fun tradingRiskSizingStaysWithinRiskBudget() {
        val result = RiskManagementEngine.trading(
            capital = 10_000.0, riskPercent = 1.0,
            entry = 100.0, stop = 95.0, target = 110.0, isLong = true
        ).getOrThrow()
        assertEquals(20L, result.quantity)
        assertEquals(100.0, result.plannedLoss, 0.000001)
        assertTrue(result.plannedLoss <= result.capitalRiskLimit)
    }

    @Test
    fun tradingRiskRejectsWrongStopDirectionAndExcessRisk() {
        assertTrue(RiskManagementEngine.trading(10_000.0, 1.0, 100.0, 105.0, 110.0, true).isFailure)
        assertTrue(RiskManagementEngine.trading(10_000.0, 6.0, 100.0, 95.0, 110.0, true).isFailure)
    }

    @Test
    fun stockAnalysisCalculatesIndicatorsFromSuppliedCandles() {
        val candles = (1..15).map { index ->
            val close = 100.0 + index
            StockOptionsAnalysisEngine.Candle(
                open = close - 0.5, high = close + 1.0,
                low = close - 1.0, close = close, volume = 1000.0
            )
        }
        val report = StockOptionsAnalysisEngine.analyze(candles).getOrThrow()
        assertEquals(15, report.candlesUsed)
        assertEquals(115.0, report.lastClose, 0.000001)
        assertEquals(100.0, report.rsi14!!, 0.000001)
        assertNotNull(report.averageTrueRange14)
        assertNull(report.sma20)
    }

    @Test
    fun stockAnalysisRejectsInvalidOhlc() {
        val invalid = listOf(StockOptionsAnalysisEngine.Candle(100.0, 99.0, 98.0, 101.0))
        assertTrue(StockOptionsAnalysisEngine.analyze(invalid).isFailure)
    }

    @Test
    fun coreAiHandlesBasicPercentageOffline() {
        val reply = CoreAiEngine.respond("What is 10% of 200?").getOrThrow()
        assertEquals("Percentage calculation", reply.intent)
        assertTrue(reply.answer.contains("20.0"))
        assertFalse(reply.usedScreenContext)
    }

    @Test
    fun universalSearchBuildsNewsUrl() {
        val url = UniversalSearchEngine.buildUrl(
            "NIFTY", UniversalSearchEngine.Provider.GOOGLE,
            UniversalSearchEngine.Category.NEWS
        )
        assertTrue(url.startsWith("https://www.google.com/search?tbm=nws&q="))
        assertTrue(url.contains("NIFTY"))
    }

    @Test
    fun stockOcrParserRequiresConsistentLabeledPrices() {
        val parsed = StockScreenParser.parse("Open: 100 High: 110 Low: 95 Close: 105").getOrThrow()
        assertNotNull(parsed.candle)
        val rejected = StockScreenParser.parse("Open: 100 High: 90 Low: 95 Close: 105").getOrThrow()
        assertNull(rejected.candle)
    }

    @Test
    fun bettingScreenParserExtractsCandidatesButRequiresOwnerVerification() {
        val parsed = BettingScreenParser.parse(
            "Manchester United vs Arsenal\nHome 2.10\nAway 3.25\nDraw 3.40"
        ).getOrThrow()
        assertTrue(parsed.matchCandidates.any { it.contains("Manchester United", ignoreCase = true) })
        assertEquals(listOf(2.10, 3.25, 3.40), parsed.decimalOddsCandidates)
        assertTrue(parsed.notes.any { it.contains("not verified", ignoreCase = true) })
        assertTrue(BettingScreenParser.parse("").isFailure)
    }

    @Test
    fun gameAnalysisNeverLabelsPastFrequencyAsPrediction() {
        val report = UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.CARD,
            listOf(
                UniversalGameAnalysisEngine.Observation("A", 2.0),
                UniversalGameAnalysisEngine.Observation("B", 2.0),
                UniversalGameAnalysisEngine.Observation("A", 2.0)
            )
        ).getOrThrow()
        assertEquals(3, report.sampleSize)
        assertTrue(report.decision.contains("NO BET"))
        assertTrue(report.limitations.contains("Past results"))
    }

    @Test
    fun universalGameAnalysisSupportsAllRequestedGameTypes() {
        val expected = setOf(
            "Andar Bahar", "Roulette", "Baccarat", "Blackjack", "Poker",
            "Teen Patti", "Dragon Tiger", "Slots", "Dice / Sic Bo", "Keno",
            "Bingo", "Video Poker", "Pai Gow", "Crash Games", "Other Casino Game"
        )
        val available = UniversalGameAnalysisEngine.Category.values().map { it.displayName }.toSet()
        assertTrue("Missing game categories: ${expected - available}", available.containsAll(expected))
    }

    @Test
    fun gameAnalysisCalculatesFrequencyStreakAndMarketOverround() {
        val report = UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.WHEEL,
            listOf(
                UniversalGameAnalysisEngine.Observation("RED", 2.0),
                UniversalGameAnalysisEngine.Observation("BLACK", 2.0),
                UniversalGameAnalysisEngine.Observation("RED", 2.0),
                UniversalGameAnalysisEngine.Observation("RED", 2.0)
            )
        ).getOrThrow()
        assertEquals(4, report.sampleSize)
        assertEquals(75.0, report.frequenciesPercent["RED"]!!, 0.000001)
        assertEquals(2, report.latestStreak)
        assertEquals(0.0, report.oddsOverroundPercent!!, 0.000001)
        assertTrue(report.decision.contains("NO BET"))
    }

    @Test
    fun bettingRiskCalculatorRejectsImpossibleInputsAndShowsFullStakeLoss() {
        val risk = RiskManagementEngine.betting(
            bankroll = 1000.0, stake = 100.0, decimalOdds = 2.5,
            estimatedWinProbabilityPercent = 40.0
        ).getOrThrow()
        assertEquals(100.0, risk.lossIfLose, 0.000001)
        assertEquals(150.0, risk.netWin, 0.000001)
        assertEquals(-0.0, risk.expectedValue, 0.000001)
        assertEquals(10.0, risk.bankrollExposurePercent, 0.000001)
        assertTrue(RiskManagementEngine.betting(1000.0, 1100.0, 2.0, 50.0).isFailure)
    }


    @Test
    fun screenResultParserExtractsOnlyExplicitResultLabels() {
        val parsed = ScreenResultCandidateParser.parse(
            "Baccarat\nWinner: PLAYER\nPrevious round\nResult: BANKER"
        ).getOrThrow()
        assertEquals(listOf("PLAYER", "BANKER"), parsed.candidates)
        val noLabel = ScreenResultCandidateParser.parse(
            "ANDAR BAHAR PLAYER BANKER 2.10"
        ).getOrThrow()
        assertTrue(noLabel.candidates.isEmpty())
        assertTrue(ScreenResultCandidateParser.parse("").isFailure)
    }

    @Test
    fun predictionLedgerRoundTripsAndCalculatesSettledAccuracy() {
        val first = PredictionResultTracker.add(emptyList(), "Baccarat", "PLAYER", 1000L)
        val second = PredictionResultTracker.add(first, "Sports", "HOME_WIN", 2000L)
        val restored = PredictionResultTracker.decode(PredictionResultTracker.encode(second))
        assertEquals(2, restored.size)
        assertEquals("Baccarat", restored[0].category)
        val settled = PredictionResultTracker.settleLatest(restored, "home_win", 3000L)
        val summary = PredictionResultTracker.summary(settled)
        assertEquals(2, summary.total)
        assertEquals(1, summary.settled)
        assertEquals(1, summary.correct)
        assertEquals(100.0, summary.accuracyPercent!!, 0.000001)
        assertFalse(settled[0].isSettled)
    }

    @Test
    fun predictionLedgerCreatesUniqueIdsForForecastsSavedInSameMillisecond() {
        val first = PredictionResultTracker.add(emptyList(), "Roulette", "RED", 100L)
        val second = PredictionResultTracker.add(first, "Baccarat", "PLAYER", 100L)
        assertNotEquals(second[0].id, second[1].id)
        assertEquals(100L, second[0].createdAt)
        assertEquals(100L, second[1].createdAt)
    }

    @Test
    fun predictionLedgerSettlesTheSelectedForecastNotJustTheLatest() {
        val first = PredictionResultTracker.add(emptyList(), "Roulette", "RED", 100L)
        val second = PredictionResultTracker.add(first, "Baccarat", "PLAYER", 200L)
        val settled = PredictionResultTracker.settleById(second, first.first().id, "RED", 300L)
        assertTrue(settled.first().isSettled)
        assertFalse(settled.last().isSettled)
        assertEquals(1, PredictionResultTracker.summary(settled).correct)
        assertTrue(runCatching {
            PredictionResultTracker.settleById(settled, first.first().id, "BLACK", 400L)
        }.isFailure)
    }

    @Test
    fun predictionLedgerRejectsBlankAndUnmatchedResults() {
        assertTrue(runCatching { PredictionResultTracker.add(emptyList(), " ", "PLAYER", 1L) }.isFailure)
        assertTrue(runCatching { PredictionResultTracker.settleLatest(emptyList(), "PLAYER", 2L) }.isFailure)
        val saved = PredictionResultTracker.add(emptyList(), "Roulette", "RED", 1L)
        assertTrue(runCatching { PredictionResultTracker.settleLatest(saved, " ", 2L) }.isFailure)
    }

    @Test
    fun predictionLedgerReportsExactForecastComparisonAndPerCategoryAccuracy() {
        var entries = PredictionResultTracker.add(emptyList(), "Roulette", "RED", 100L)
        entries = PredictionResultTracker.add(entries, "roulette", "BLACK", 200L)
        entries = PredictionResultTracker.add(entries, "Baccarat", "PLAYER", 300L)
        entries = PredictionResultTracker.settleById(entries, entries[0].id, "red", 400L)
        entries = PredictionResultTracker.settleById(entries, entries[1].id, "RED", 500L)

        assertEquals("WIN", PredictionResultTracker.outcomeLabel(entries[0]))
        assertEquals("LOSS", PredictionResultTracker.outcomeLabel(entries[1]))
        assertEquals("PENDING", PredictionResultTracker.outcomeLabel(entries[2]))

        val categories = PredictionResultTracker.categorySummaries(entries)
        val roulette = categories.first { it.category.equals("Roulette", ignoreCase = true) }
        val baccarat = categories.first { it.category == "Baccarat" }
        assertEquals(2, roulette.total)
        assertEquals(2, roulette.settled)
        assertEquals(1, roulette.correct)
        assertEquals(50.0, roulette.accuracyPercent!!, 0.000001)
        assertEquals(1, baccarat.total)
        assertEquals(0, baccarat.settled)
        assertEquals(null, baccarat.accuracyPercent)
    }


    @Test
    fun gameRulesGateRequiresExactProviderVariantAndVerifiedRulesBeforeStart() {
        val unknown = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "UNKNOWN TABLE",
                provider = null,
                exactVariant = null,
                rulesConfirmedByOwner = false,
                roundIsActive = false,
                requiredInputsPresent = emptySet()
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.VERIFY_GAME, unknown.state)
        assertFalse(unknown.mayStartAnalysis)

        val needsProvider = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "ANDAR BAHAR",
                provider = null,
                exactVariant = null,
                rulesConfirmedByOwner = false,
                roundIsActive = true,
                requiredInputsPresent = emptySet()
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.VERIFY_RULES, needsProvider.state)
        assertFalse(needsProvider.mayStartAnalysis)
    }

    @Test
    fun andarBaharRulesGateStartsOnlyAfterAllInputsAndRoundAreVerified() {
        val notReady = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "ANDAR BAHAR",
                provider = "Example provider",
                exactVariant = "Standard table",
                rulesConfirmedByOwner = true,
                roundIsActive = true,
                requiredInputsPresent = setOf("joker_rank", "first_dealing_side")
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.WAIT_FOR_REQUIRED_INPUTS, notReady.state)
        assertFalse(notReady.mayStartAnalysis)

        val ready = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "ANDAR BAHAR",
                provider = "Example provider",
                exactVariant = "Standard table",
                rulesConfirmedByOwner = true,
                roundIsActive = true,
                requiredInputsPresent = setOf(
                    "joker_rank", "first_dealing_side",
                    "ordered_andar_cards", "ordered_bahar_cards"
                )
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.READY_FOR_ANALYSIS, ready.state)
        assertTrue(ready.mayStartAnalysis)
    }

    @Test
    fun otherCasinoGamesRemainBlockedUntilProviderRulesAreImplementedAndVerified() {
        val result = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "EUROPEAN ROULETTE",
                provider = "Example provider",
                exactVariant = "European single-zero",
                rulesConfirmedByOwner = true,
                roundIsActive = true,
                requiredInputsPresent = setOf("provider_specific_round_data", "verified_outcome_history")
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.VERIFY_RULES, result.state)
        assertFalse(result.mayStartAnalysis)
    }

    @Test
    fun andarBaharWinnerIsFirstSideToReceiveJokerRankAndIgnoresSuit() {
        val andarWins = AndarBaharScreenParser.evaluateRound(
            jokerRank = "5 of Spades",
            andarCards = listOf("5 of hearts", "8"),
            baharCards = listOf("K", "5 of diamonds"),
            firstSide = "ANDAR"
        ).getOrThrow()!!
        assertEquals("ANDAR", andarWins.winnerSide)
        assertEquals(1, andarWins.cardsDealtBeforeMatch)

        val baharWins = AndarBaharScreenParser.evaluateRound(
            jokerRank = "5",
            andarCards = listOf("8", "Q"),
            baharCards = listOf("5 of clubs", "A"),
            firstSide = "ANDAR"
        ).getOrThrow()!!
        assertEquals("BAHAR", baharWins.winnerSide)
        assertEquals(2, baharWins.cardsDealtBeforeMatch)
    }

    @Test
    fun andarBaharEvaluatorRequiresConfirmedOpeningSideAndDoesNotGuessMissingMatch() {
        assertNull(
            AndarBaharScreenParser.evaluateRound(
                "5", listOf("8", "Q"), listOf("K", "A"), "ANDAR"
            ).getOrThrow()
        )
        assertTrue(
            AndarBaharScreenParser.evaluateRound(
                "5", listOf("8"), listOf("K"), "UNKNOWN"
            ).isFailure
        )
    }

    private fun assertParsedResult(screen: String, expectedGame: String, expectedResult: String?) {
        val parsed = GameRoundScreenParser.parse(screen)
        assertNotNull("Game was not identified: $screen", parsed)
        assertEquals(expectedGame, parsed!!.game)
        assertEquals("Unexpected resultCandidate for screen: $screen", expectedResult, parsed.resultCandidate)
    }

    @Test
    fun parserAndarBaharIgnoresGenericWinnerLabel() {
        assertParsedResult("ANDAR BAHAR\nWINNER: BAHAR\nNEXT ROUND", "ANDAR BAHAR", null)
    }

    @Test
    fun parserAndarBaharAcceptsExplicitResultLabelOnSameLine() {
        assertParsedResult("ANDAR BAHAR\nRESULT: BAHAR\nNEXT ROUND", "ANDAR BAHAR", "BAHAR")
    }

    @Test
    fun parserRouletteReadsExplicitWinningNumber() {
        assertParsedResult("LIVE ROULETTE\nWINNING NUMBER: 17\nPLACE YOUR BETS", "ROULETTE", "NUMBER 17")
    }

    @Test
    fun parserBaccaratReadsBankerWins() {
        assertParsedResult("BACCARAT\nBANKER WINS\nBETTING OPEN", "BACCARAT", "BANKER")
    }

    @Test
    fun parserDragonTigerReadsDragonWins() {
        assertParsedResult("DRAGON TIGER\nDRAGON WINS\nNEW ROUND", "DRAGON TIGER", "DRAGON")
    }

    @Test
    fun parserTeenPattiReadsExplicitPlayerWinner() {
        assertParsedResult("TEEN PATTI\nWINNER: PLAYER", "TEEN PATTI", "PLAYER")
    }

    @Test
    fun parserBlackjackReadsDealerWins() {
        assertParsedResult("BLACKJACK\nDEALER WINS", "BLACKJACK", "DEALER")
    }

    @Test
    fun parserKeepsGameHistoriesSeparateAndRejectsAmbiguousScreens() {
        assertTrue(GameRoundScreenParser.parse("ANDAR BAHAR\nBLACKJACK") == null)
        val ocrVariants = listOf(
            "ANDARBAHAR" to "ANDAR BAHAR",
            "DRAGON VS TIGER" to "DRAGON TIGER",
            "TEENPATTI" to "TEEN PATTI",
            "3 PATTI" to "TEEN PATTI",
            "BLACK JACK" to "BLACKJACK",
            "TWENTY ONE" to "BLACKJACK"
        )
        ocrVariants.forEach { (screen, expectedGame) ->
            assertEquals(expectedGame, GameRoundScreenParser.parse(screen)?.game)
        }
        assertNull(GameRoundScreenParser.parse("21"))
        assertNull(GameRoundScreenParser.parse("GAME TABLE"))
        val nextRound = GameRoundScreenParser.parse("BACCARAT\nNEW ROUND")
        assertTrue(nextRound!!.nextRoundDetected)
    }

    @Test
    fun casinoScreenParserRecognizesMultipleGameFamiliesWithoutClaimingPrediction() {
        val parsed = CasinoScreenParser.parse(
            "LIVE ROULETTE TABLE\nBACCARAT PLAYER BANKER\nDragon Tiger\nOdds 2.10"
        ).getOrThrow()
        assertTrue(parsed.gameCandidates.contains("Roulette"))
        assertTrue(parsed.gameCandidates.contains("Baccarat"))
        assertTrue(parsed.gameCandidates.contains("Dragon Tiger"))
        assertEquals(listOf(2.10), parsed.decimalOddsCandidates)
        assertTrue(parsed.notes.any { it.contains("cannot establish a predictive edge") })
        assertTrue(CasinoScreenParser.parse("").isFailure)
    }

    @Test
    fun labelledGameHistoryExtractorReadsOnlySupportedGameHistoryRows() {
        val andar = GameHistorySequenceExtractor.extract(
            "ANDAR BAHAR\nLAST RESULTS: A B B A A B",
            "ANDAR BAHAR"
        )
        assertEquals(listOf("ANDAR", "BAHAR", "BAHAR", "ANDAR", "ANDAR", "BAHAR"), andar!!.outcomes)

        val baccarat = GameHistorySequenceExtractor.extract(
            "BACCARAT\nRecent Results: PLAYER BANKER TIE PLAYER",
            "BACCARAT"
        )
        assertEquals(listOf("PLAYER", "BANKER", "TIE", "PLAYER"), baccarat!!.outcomes)

        val roulette = GameHistorySequenceExtractor.extract(
            "ROULETTE\nHistory: 0 17 32 4 36",
            "ROULETTE"
        )
        assertEquals(listOf("NUMBER 0", "NUMBER 17", "NUMBER 32", "NUMBER 4", "NUMBER 36"), roulette!!.outcomes)
    }

    @Test
    fun labelledGameHistoryExtractorDoesNotGuessFromUnlabelledScreenText() {
        assertNull(GameHistorySequenceExtractor.extract("ANDAR BAHAR\nA B B A", "ANDAR BAHAR"))
        assertNull(GameHistorySequenceExtractor.extract("BACCARAT\nPLAYER BANKER TIE", "BACCARAT"))
        assertNull(GameHistorySequenceExtractor.extract("UNKNOWN GAME\nHistory: A B", "UNKNOWN GAME"))
    }

    @Test
    fun universalScreenParserRecognizesSportsAndDrawCategoriesWithoutGuessingResults() {
        val cases = listOf(
            "LIVE CRICKET MATCH\nIndia vs Australia\nOvers 12.3\nScore 98/2" to "CRICKET",
            "FOOTBALL LIVE\nArsenal vs Chelsea\nPossession 54%" to "FOOTBALL",
            "TENNIS LIVE\nPlayer A vs Player B\nSet 2 Game 4" to "TENNIS",
            "LIVE BASKETBALL\nTeam A vs Team B\nQuarter 3" to "BASKETBALL",
            "BADMINTON LIVE\nPlayer A vs Player B\nSet 1" to "BADMINTON",
            "LOTTERY DRAW\nWinning Numbers" to "LOTTERY / DRAW",
            "KENO\nDraw Results" to "KENO",
            "BINGO\nNext Game" to "BINGO",
            "AVIATOR\nCurrent Multiplier 1.42x" to "CRASH GAME"
        )
        cases.forEach { (screen, expected) ->
            val parsed = GameRoundScreenParser.parse(screen)
            assertNotNull("Expected category $expected for: $screen", parsed)
            assertEquals(expected, parsed!!.game)
            assertNull("OCR must not invent a result for $expected", parsed.resultCandidate)
        }
    }

    @Test
    fun universalScreenParserRejectsMixedLobbyAndWeakSportMentions() {
        assertNull(GameRoundScreenParser.parse("CRICKET FOOTBALL TENNIS LIVE SPORTS"))
        assertNull(GameRoundScreenParser.parse("Cricket news and team history"))
        assertNull(GameRoundScreenParser.parse("21"))
        assertNull(GameRoundScreenParser.parse("Lotto247"))
    }

}

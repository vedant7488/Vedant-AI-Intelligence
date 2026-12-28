package com.vedant.aiintelligence

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Local-first command router for Vedant AI.
 * Transparent rule-based assistant, not a generative language model.
 * It orchestrates offline modules and never sends data over the network.
 */
object CoreAiEngine {
    data class Reply(
        val intent: String,
        val answer: String,
        val usedScreenContext: Boolean
    )

    private fun arithmeticExpression(prompt: String): String? {
        val cleaned = prompt.trim()
            .replace(Regex("(?i)^(calculate|solve|what is|compute)\\s+"), "")
            .replace(Regex("^(गणना|हल करें)\\s*"), "")
        if (cleaned.length !in 1..256) return null
        if (!cleaned.any { it.isDigit() } || !cleaned.any { it in "+-*/%" }) return null
        return cleaned.takeIf { it.matches(Regex("[0-9+\\-*/%().\\s]+")) }
    }

    fun respond(prompt: String, screenText: String = ""): Result<Reply> = runCatching {
        val question = prompt.trim()
        require(question.isNotEmpty()) { "अपना सवाल लिखें।" }
        require(question.length <= 2000) { "सवाल 2,000 characters से छोटा रखें।" }
        val q = question.lowercase()
        val context = screenText.trim()
        val hasScreen = context.isNotEmpty()

        fun reply(intent: String, answer: String, used: Boolean = false) =
            Reply(intent, answer, used)

        val number = """-?\d+(?:\.\d+)?"""
        val percentageOf = Regex("""(?i)(?:what\s+is\s+)?($number)\s*%?\s*(?:of)\s*($number)""")
            .find(question)
        val hindiPercentageOf = Regex("""(?i)($number)\s*(?:ka|की|का)\s*($number)\s*(?:percent|प्रतिशत|%)""")
            .find(question)
        val percentMatch = percentageOf ?: hindiPercentageOf
        val factorialMatch = Regex("""(?i)factorial\s+(\d+)""").find(question)
        val chooseMatch = Regex("""(?i)(?:combination|choose|ncr)\s+(\d+)\s+(?:choose|of|from)\s+(\d+)""").find(question)
            ?: Regex("""(?i)(\d+)\s+choose\s+(\d+)""").find(question)
        val permutationMatch = Regex("""(?i)(?:permutation|npr)\s+(\d+)\s+(?:choose|of|from)\s+(\d+)""").find(question)
            ?: Regex("""(?i)(\d+)\s+permutations?\s+(\d+)""").find(question)
        val probabilityMatch = Regex("""(?i)probability\s+(\d+(?:\.\d+)?)\s+(?:out\s+of|/|from)\s+(\d+(?:\.\d+)?)""").find(question)
        val oddsMatch = Regex("""(?i)(?:decimal\s+)?odds\s+(\d+(?:\.\d+)?)""").find(question)
        val evMatch = Regex("""(?i)(?:ev|expected\s+value)\s+(?:p=)?(\d+(?:\.\d+)?)\s+(?:odds=)?(\d+(?:\.\d+)?)\s+(?:stake=)?(\d+(?:\.\d+)?)""").find(question)
        val andarBaharBaselineCommand = q.contains("andar bahar") && listOf("odds", "probability", "chance", "baseline").any { q.contains(it) }
        val physicsNumbers = Regex("""-?\d+(?:\.\d+)?""").findAll(question).map { it.value.toDouble() }.toList()
        val physicsCommand = listOf("speed", "acceleration", "force", "work", "kinetic energy", "potential energy", "power", "density", "pressure")
            .firstOrNull { q.startsWith(it) }

        val molarMassMatch = Regex("""(?i)molar mass\s+([A-Za-z0-9()]+)""").find(question)
        val chemistryNumbers = Regex("""-?\d+(?:\.\d+)?""").findAll(question).map { it.value.toDouble() }.toList()
        val chemistryCommand = listOf("gas pressure", "molarity", "dilution", "moles")
            .firstOrNull { q.startsWith(it) }

        val comparisonMatch = Regex("""(?i)compare\s+(-?\d+(?:\.\d+)?)\s*(>=|<=|==|!=|>|<)\s*(-?\d+(?:\.\d+)?)""").find(question)
        val booleanTokens = q.split(Regex("""\s+""")).drop(1)
        val logicCommand = listOf("implies", "and", "not", "xor", "or", "trend")
            .firstOrNull { q.startsWith("$it ") }

        when {

            q.matches(Regex("^(hi|hello|hey|namaste|नमस्ते|हेलो|नमस्कार)[.! ]*$")) ->
                reply("Greeting", "नमस्ते! मैं Vedant AI का Offline Core Assistant हूँ। आप Maths, percentage, screen OCR या stock text के बारे में पूछ सकते हैं।")

            percentMatch != null -> {
                val a = percentMatch.groupValues[1].toDouble()
                val b = percentMatch.groupValues[2].toDouble()
                val result = if (percentageOf != null) a / 100.0 * b else b / 100.0 * a
                require(result.isFinite()) { "Calculation result बहुत बड़ा है।" }
                reply(
                    "Percentage calculation",
                    "Percentage calculation (offline):\n" +
                        if (percentageOf != null) "$a% of $b = $result" else "$b% of $a = $result"
                )
            }

            listOf("summar", "screen", "ocr", "स्क्रीन", "सारांश", "समरी", "पढ़ो", "explain this", "iska matlab", "इसका मतलब", "समझाओ").any { q.contains(it) } -> {
                require(hasScreen) { "पहले START MANUAL SCREEN SCAN से स्क्रीन का text capture करें।" }
                val clean = context.replace(Regex("\\s+"), " ").trim()
                val sentences = clean.split(Regex("(?<=[.!?।])\\s+")).filter { it.isNotBlank() }
                val summary = sentences.take(6).joinToString(" ")
                val numeric = Regex("""(?<![A-Za-z])(?:₹|\$)?\d[\d,]*(?:\.\d+)?%?""")
                    .findAll(clean).map { it.value }.distinct().take(15).toList()
                val output = buildString {
                    append("स्क्रीन का offline सारांश:\n")
                    append(if (summary.length > 1100) summary.take(1100) + "…" else summary)
                    append("\n\nText length: ").append(clean.length).append(" characters")
                    append("\nDetected numbers: ").append(numeric.joinToString(", ").ifBlank { "कोई स्पष्ट संख्या नहीं" })
                    append("\n\nयह OCR text का सार है; महत्वपूर्ण जानकारी और गलत OCR को manually verify करें।")
                }
                reply("Screen summary", output, true)
            }

            factorialMatch != null -> {
                val n = factorialMatch.groupValues[1].toInt()
                val result = GameMathematicsEngine.factorial(n).getOrThrow()
                reply("Mathematics • Factorial", "$n! = $result")
            }

            chooseMatch != null -> {
                val n = chooseMatch.groupValues[1].toInt()
                val r = chooseMatch.groupValues[2].toInt()
                val result = GameMathematicsEngine.combinations(n, r).getOrThrow()
                reply("Game Mathematics • Combinations", "C($n, $r) = $result\nPossible unordered selections.")
            }

            permutationMatch != null -> {
                val n = permutationMatch.groupValues[1].toInt()
                val r = permutationMatch.groupValues[2].toInt()
                val result = GameMathematicsEngine.permutations(n, r).getOrThrow()
                reply("Mathematics • Permutations", "P($n, $r) = $result\nOrder matters.")
            }

            probabilityMatch != null -> {
                val favourable = probabilityMatch.groupValues[1].toDouble()
                val total = probabilityMatch.groupValues[2].toDouble()
                val pct = GameMathematicsEngine.probabilityPercent(favourable, total).getOrThrow()
                val formattedPct = String.format(java.util.Locale.US, "%.4f", pct)
                reply("Game Mathematics • Probability", "Probability = " + formattedPct + "%\nFavourable outcomes: $favourable / $total\nThis is a mathematical baseline, not a prediction.")
            }

            oddsMatch != null -> {
                val odds = oddsMatch.groupValues[1].toDouble()
                val pct = GameMathematicsEngine.decimalOddsToProbabilityPercent(odds).getOrThrow()
                val formattedPct = String.format(java.util.Locale.US, "%.4f", pct)
                reply("Game Mathematics • Odds", "Decimal odds: $odds\nRaw implied probability: " + formattedPct + "%\nThis excludes bookmaker margin and is not proof of a real edge.")
            }

            evMatch != null -> {
                val probability = evMatch.groupValues[1].toDouble().let { if (it > 1.0) it / 100.0 else it }
                val odds = evMatch.groupValues[2].toDouble()
                val stake = evMatch.groupValues[3].toDouble()
                val report = GameMathematicsEngine.expectedValue(probability, odds, stake).getOrThrow()
                reply("Game Mathematics • Expected Value", "Win probability: ${report.winProbability * 100.0}%\nBreak-even probability: ${report.breakEvenProbability * 100.0}%\nExpected net per opportunity: ${report.expectedNet}\nExpected net % of stake: ${report.expectedNetPercent}\nThis is only as reliable as the supplied probability; it does not predict the next result.")
            }

            andarBaharBaselineCommand -> {
                val report = GameMathematicsEngine.andarBaharBaseline().getOrThrow()
                val first = String.format(java.util.Locale.US, "%.4f", report.firstDealingSideWinPercent)
                val second = String.format(java.util.Locale.US, "%.4f", report.secondDealingSideWinPercent)
                reply(
                    "Game Mathematics • Andar Bahar baseline",
                    "Exact combinatorial baseline (standard-deck assumptions):\n" +
                        "First dealing side: " + first + "%\n" +
                        "Second dealing side: " + second + "%\n" +
                        "If Andar is dealt first, Andar uses the first-side figure; if Bahar is first, Bahar uses it.\n" +
                        "Arrangements: " + report.firstSideFavourableArrangements + " / " + report.totalArrangements + " for the first side.\n" +
                        "Assumptions: " + report.assumptions + "\n" +
                        "Provider rules, payout, shuffle quality and dealing procedure may differ. This is a baseline only—not a next-round prediction or a betting signal."
                )
            }

            comparisonMatch != null -> {
                val report = LogicAnalysisEngine.compare(
                    comparisonMatch.groupValues[1].toDouble(),
                    comparisonMatch.groupValues[2],
                    comparisonMatch.groupValues[3].toDouble()
                ).getOrThrow()
                reply("Logic AI • Comparison", report.left.toString() + " " + report.operator + " " + report.right + " = " + report.result)
            }

            logicCommand != null -> {
                if (logicCommand == "trend") {
                    val values = Regex(number).findAll(question).map { it.value.toDouble() }.toList()
                    val report = LogicAnalysisEngine.analyzeSequence(values).getOrThrow()
                    reply("Logic AI • Sequence analysis", "Values checked: " + report.count + "\nPattern description: " + report.classification + "\nDifferences: " + report.differences.joinToString(", ") + "\nThis describes past values; it does not predict the next value.")
                } else {
                    val first = booleanTokens.getOrNull(0)?.toBooleanStrictOrNull()
                        ?: throw IllegalArgumentException("Use true or false values. Example: and true false")
                    val second = booleanTokens.getOrNull(1)?.toBooleanStrictOrNull()
                    val result = LogicAnalysisEngine.boolean(logicCommand, first, second).getOrThrow()
                    reply("Logic AI • " + logicCommand.uppercase(), "Result: " + result)
                }
            }

            molarMassMatch != null -> {
                val formula = molarMassMatch.groupValues[1]
                val result = ChemistryCalculationEngine.molarMass(formula).getOrThrow()
                reply("Chemistry AI • " + result.name, "Result: " + result.value + " " + result.unit + "\nFormula: " + result.formula)
            }

            chemistryCommand != null -> {
                val values = chemistryNumbers
                val result = when (chemistryCommand) {
                    "moles" -> { require(values.size == 2) { "Use: moles mass_grams molar_mass_g_per_mol" }; ChemistryCalculationEngine.moles(values[0], values[1]).getOrThrow() }
                    "molarity" -> { require(values.size == 2) { "Use: molarity moles volume_litres" }; ChemistryCalculationEngine.molarity(values[0], values[1]).getOrThrow() }
                    "dilution" -> { require(values.size == 3) { "Use: dilution initial_concentration initial_volume_ml final_volume_ml" }; ChemistryCalculationEngine.dilution(values[0], values[1], values[2]).getOrThrow() }
                    else -> { require(values.size == 3) { "Use: gas pressure moles temperature_kelvin volume_m3" }; ChemistryCalculationEngine.idealGasPressure(values[0], values[1], values[2]).getOrThrow() }
                }
                reply("Chemistry AI • " + result.name, "Result: " + result.value + " " + result.unit + "\nFormula: " + result.formula + "\nCheck units and assumptions.")
            }

            physicsCommand != null -> {
                val values = physicsNumbers
                val calc = when (physicsCommand) {
                    "speed" -> { require(values.size == 2) { "Use: speed distance_metres time_seconds" }; PhysicsCalculationEngine.speed(values[0], values[1]).getOrThrow() }
                    "acceleration" -> { require(values.size == 3) { "Use: acceleration final_velocity initial_velocity time_seconds" }; PhysicsCalculationEngine.acceleration(values[0], values[1], values[2]).getOrThrow() }
                    "force" -> { require(values.size == 2) { "Use: force mass_kg acceleration_mps2" }; PhysicsCalculationEngine.force(values[0], values[1]).getOrThrow() }
                    "work" -> { require(values.size == 2) { "Use: work force_newtons distance_metres" }; PhysicsCalculationEngine.work(values[0], values[1]).getOrThrow() }
                    "kinetic energy" -> { require(values.size == 2) { "Use: kinetic energy mass_kg velocity_mps" }; PhysicsCalculationEngine.kineticEnergy(values[0], values[1]).getOrThrow() }
                    "potential energy" -> { require(values.size in 2..3) { "Use: potential energy mass_kg height_metres [gravity]" }; PhysicsCalculationEngine.potentialEnergy(values[0], values[1], values.getOrElse(2) { 9.80665 }).getOrThrow() }
                    "power" -> { require(values.size == 2) { "Use: power work_joules time_seconds" }; PhysicsCalculationEngine.power(values[0], values[1]).getOrThrow() }
                    "density" -> { require(values.size == 2) { "Use: density mass_kg volume_m3" }; PhysicsCalculationEngine.density(values[0], values[1]).getOrThrow() }
                    else -> { require(values.size == 2) { "Use: pressure force_newtons area_m2" }; PhysicsCalculationEngine.pressure(values[0], values[1]).getOrThrow() }
                }
                reply("Physics AI • " + calc.name, "Result: " + calc.value + " " + calc.unit + "\nFormula: " + calc.formula + "\nSI units are assumed. Check your input units.")
            }

            listOf("square root", "sqrt", "वर्गमूल").any { q.contains(it) } -> {
                val value = Regex(number).findAll(question).lastOrNull()?.value?.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Square root के लिए number लिखें। उदाहरण: square root 144")
                require(value >= 0.0) { "Real number का square root निकालने के लिए non-negative number दें।" }
                reply("Math quick calculation", "√$value = ${sqrt(value)}")
            }

            listOf("absolute", "modulus", "absolute value", "मापांक").any { q.contains(it) } -> {
                val value = Regex(number).findAll(question).lastOrNull()?.value?.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Absolute value के लिए number लिखें।")
                reply("Math quick calculation", "|$value| = ${abs(value)}")
            }

            arithmeticExpression(question) != null -> {
                val expression = arithmeticExpression(question)!!
                val result = ArithmeticExpressionEngine.evaluate(expression).getOrThrow()
                reply("Mathematics • Arithmetic", "$expression = $result\\nOffline calculation; verify inputs and units.")
            }

            listOf("mean", "average", "median", "sum", "total", "standard deviation", "calculate", "math", "गणना", "औसत", "जोड़", "कुल", "माध्य", "मध्यिका").any { q.contains(it) } -> {
                val values = Regex(number).findAll(question)
                    .mapNotNull { it.value.toDoubleOrNull() }.toList()
                require(values.isNotEmpty()) { "Maths के लिए सवाल में numbers भी लिखें। उदाहरण: calculate mean 10, 20, 30" }
                val s = MathAnalysisEngine.analyze(values.joinToString(", ")).getOrThrow()
                reply(
                    "Maths & statistics",
                    "Offline calculation result:\nCount: ${s.count}\nSum: ${s.sum}\nMean: ${s.mean}\nMedian: ${s.median}\nMinimum: ${s.minimum}\nMaximum: ${s.maximum}\nRange: ${s.range}\nPopulation SD: ${s.populationStdDev}\n\nयह दिए गए numbers की गणना है।"
                )
            }

            listOf("stock", "share", "nifty", "sensex", "trading", "market", "rsi", "शेयर", "स्टॉक", "बाजार", "निफ्टी", "सेंसेक्स").any { q.contains(it) } -> {
                val source = if (hasScreen) context else question
                val report = OfflineScreenAnalysisEngine.analyze(source).getOrThrow()
                reply(
                    "Stock / market text inspection",
                    report.findings.joinToString("\n") + "\n\n" + report.caution,
                    hasScreen
                )
            }

            listOf("bet", "betting", "casino", "roulette", "andar", "bahar", "teen patti", "blackjack", "baccarat", "जुआ", "सट्टा").any { q.contains(it) } ->
                reply(
                    "Game risk information",
                    "मैं game history और odds का descriptive analysis कर सकता हूँ, लेकिन random game का अगला result reliably predict नहीं कर सकता। कोई guaranteed win या betting signal नहीं दूँगा। Historical data हो तो Universal Game Analysis में उसे oldest-to-newest enter करें।"
                )

            listOf("what can", "help", "capabilities", "क्या कर", "मदद", "features", "kya kar sakte", "तुम क्या कर").any { q.contains(it) } ->
                reply(
                    "Assistant help",
                    "अभी उपलब्ध offline काम:\n• Captured screen text का सारांश और keyword inspection\n• Percentage, square root और दिए गए numbers पर Maths/Statistics\n• Stock/market OCR text की basic inspection\n• Game history के risk और frequency analysis की दिशा\n\nInternet search अलग Universal Search module से browser में खुलता है। Advanced generative AI model अभी integrate नहीं हुआ है।"
                )

            else -> reply(
                "Question not recognised",
                "मैंने आपका सवाल समझने की कोशिश की, लेकिन अभी इस command का offline handler उपलब्ध नहीं है। Percentage, square root, Maths/Statistics, screen summary, stock text या game-history analysis से जुड़ा स्पष्ट सवाल पूछें। Advanced generative AI model अभी उपलब्ध नहीं है।"
            )
        }
    }
}
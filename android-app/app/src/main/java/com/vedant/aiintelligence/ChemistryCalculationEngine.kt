package com.vedant.aiintelligence

/** Offline chemistry calculations. Formula parser supports element symbols and nested parentheses. */
object ChemistryCalculationEngine {
    private val atomicMass = mapOf(
        "H" to 1.008, "He" to 4.0026, "Li" to 6.94, "Be" to 9.0122, "B" to 10.81,
        "C" to 12.011, "N" to 14.007, "O" to 15.999, "F" to 18.998, "Ne" to 20.180,
        "Na" to 22.990, "Mg" to 24.305, "Al" to 26.982, "Si" to 28.085, "P" to 30.974,
        "S" to 32.06, "Cl" to 35.45, "Ar" to 39.948, "K" to 39.098, "Ca" to 40.078,
        "Cr" to 51.996, "Mn" to 54.938, "Fe" to 55.845, "Co" to 58.933, "Ni" to 58.693,
        "Cu" to 63.546, "Zn" to 65.38, "Br" to 79.904, "Ag" to 107.868, "I" to 126.904,
        "Ba" to 137.327, "Au" to 196.967, "Hg" to 200.592, "Pb" to 207.2
    )

    data class Calculation(val name: String, val value: Double, val unit: String, val formula: String)

    fun molarMass(formula: String): Result<Calculation> = runCatching {
        val parser = FormulaParser(formula)
        val mass = parser.parse()
        require(mass.isFinite() && mass > 0.0)
        Calculation("Molar mass of $formula", mass, "g/mol", "sum of atomic masses × atom counts")
    }

    fun moles(massGrams: Double, molarMassGramsPerMol: Double): Result<Calculation> = runCatching {
        require(massGrams.isFinite() && massGrams >= 0.0)
        require(molarMassGramsPerMol.isFinite() && molarMassGramsPerMol > 0.0)
        val value = massGrams / molarMassGramsPerMol
        require(value.isFinite())
        Calculation("Amount of substance", value, "mol", "mass / molar mass")
    }

    fun molarity(moles: Double, volumeLitres: Double): Result<Calculation> = runCatching {
        require(moles.isFinite() && moles >= 0.0)
        require(volumeLitres.isFinite() && volumeLitres > 0.0)
        val value = moles / volumeLitres
        require(value.isFinite())
        Calculation("Molar concentration", value, "mol/L", "moles / solution volume in litres")
    }

    fun dilution(initialConcentration: Double, initialVolumeMl: Double, finalVolumeMl: Double): Result<Calculation> = runCatching {
        require(initialConcentration.isFinite() && initialConcentration >= 0.0)
        require(initialVolumeMl.isFinite() && initialVolumeMl > 0.0)
        require(finalVolumeMl.isFinite() && finalVolumeMl > 0.0)
        val value = initialConcentration * initialVolumeMl / finalVolumeMl
        require(value.isFinite())
        Calculation("Final diluted concentration", value, "mol/L", "C1 × V1 = C2 × V2")
    }

    /** Ideal-gas pressure in Pa; volume must be in cubic metres and temperature in kelvin. */
    fun idealGasPressure(moles: Double, temperatureKelvin: Double, volumeM3: Double): Result<Calculation> = runCatching {
        require(moles.isFinite() && moles >= 0.0)
        require(temperatureKelvin.isFinite() && temperatureKelvin > 0.0)
        require(volumeM3.isFinite() && volumeM3 > 0.0)
        val value = moles * 8.314462618 * temperatureKelvin / volumeM3
        require(value.isFinite())
        Calculation("Ideal gas pressure", value, "Pa", "P × V = n × R × T")
    }

    private class FormulaParser(private val source: String) {
        private var index = 0

        fun parse(): Double {
            require(source.isNotBlank()) { "Chemical formula is empty." }
            val result = parseGroup(false)
            require(index == source.length) { "Unexpected character at position ${index + 1}." }
            return result
        }

        private fun parseGroup(nested: Boolean): Double {
            var total = 0.0
            var found = false
            while (index < source.length) {
                when {
                    source[index] == '(' -> {
                        index++
                        val groupMass = parseGroup(true)
                        val multiplier = readCount()
                        total += groupMass * multiplier
                        found = true
                    }
                    source[index] == ')' -> {
                        require(nested) { "Unexpected closing parenthesis." }
                        index++
                        return total.also { require(found) { "Empty formula group." } }
                    }
                    source[index].isUpperCase() -> {
                        val start = index++
                        if (index < source.length && source[index].isLowerCase()) index++
                        val symbol = source.substring(start, index)
                        val mass = atomicMass[symbol] ?: throw IllegalArgumentException("Atomic mass for $symbol is not in the offline table.")
                        total += mass * readCount()
                        found = true
                    }
                    else -> throw IllegalArgumentException("Invalid formula character at position ${index + 1}.")
                }
            }
            require(!nested) { "Missing closing parenthesis." }
            require(found) { "No elements found in formula." }
            return total
        }

        private fun readCount(): Int {
            val start = index
            while (index < source.length && source[index].isDigit()) index++
            if (start == index) return 1
            val count = source.substring(start, index).toInt()
            require(count > 0 && count <= 10000) { "Atom count must be between 1 and 10000." }
            return count
        }
    }
}

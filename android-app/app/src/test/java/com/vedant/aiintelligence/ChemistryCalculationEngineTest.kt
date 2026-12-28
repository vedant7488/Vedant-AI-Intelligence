package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ChemistryCalculationEngineTest {
    @Test fun calculatesCommonMolarMassesAndGroups() {
        assertEquals(18.015, ChemistryCalculationEngine.molarMass("H2O").getOrThrow().value, 0.002)
        assertEquals(44.009, ChemistryCalculationEngine.molarMass("CO2").getOrThrow().value, 0.002)
        assertEquals(58.440, ChemistryCalculationEngine.molarMass("NaCl").getOrThrow().value, 0.002)
        assertEquals(74.092, ChemistryCalculationEngine.molarMass("Ca(OH)2").getOrThrow().value, 0.003)
    }
    @Test fun calculatesMolesConcentrationDilutionAndGasPressure() {
        assertEquals(1.0, ChemistryCalculationEngine.moles(18.015, 18.015).getOrThrow().value, 1e-9)
        assertEquals(2.0, ChemistryCalculationEngine.molarity(1.0, 0.5).getOrThrow().value, 1e-9)
        assertEquals(0.5, ChemistryCalculationEngine.dilution(2.0, 25.0, 100.0).getOrThrow().value, 1e-9)
        assertEquals(101325.0, ChemistryCalculationEngine.idealGasPressure(1.0, 298.15, 0.024465).getOrThrow().value, 250.0)
    }
    @Test fun rejectsMalformedOrUnsupportedFormulasAndInvalidVolumes() {
        assertFalse(ChemistryCalculationEngine.molarMass("H2O)").isSuccess)
        assertFalse(ChemistryCalculationEngine.molarMass("Xx2").isSuccess)
        assertFalse(ChemistryCalculationEngine.molarity(1.0, 0.0).isSuccess)
    }
}

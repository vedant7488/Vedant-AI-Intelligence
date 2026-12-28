package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PhysicsCalculationEngineTest {
    @Test fun calculatesBasicMechanics() {
        assertEquals(10.0, PhysicsCalculationEngine.speed(100.0, 10.0).getOrThrow().value, 1e-9)
        assertEquals(20.0, PhysicsCalculationEngine.force(10.0, 2.0).getOrThrow().value, 1e-9)
        assertEquals(50.0, PhysicsCalculationEngine.work(10.0, 5.0).getOrThrow().value, 1e-9)
        assertEquals(25.0, PhysicsCalculationEngine.kineticEnergy(2.0, 5.0).getOrThrow().value, 1e-9)
    }
    @Test fun calculatesEnergyPowerDensityAndPressure() {
        assertEquals(196.133, PhysicsCalculationEngine.potentialEnergy(2.0, 10.0).getOrThrow().value, 1e-3)
        assertEquals(20.0, PhysicsCalculationEngine.power(100.0, 5.0).getOrThrow().value, 1e-9)
        assertEquals(5.0, PhysicsCalculationEngine.density(10.0, 2.0).getOrThrow().value, 1e-9)
        assertEquals(50.0, PhysicsCalculationEngine.pressure(100.0, 2.0).getOrThrow().value, 1e-9)
    }
    @Test fun rejectsInvalidInputs() {
        assertFalse(PhysicsCalculationEngine.speed(10.0, 0.0).isSuccess)
        assertFalse(PhysicsCalculationEngine.density(1.0, 0.0).isSuccess)
        assertFalse(PhysicsCalculationEngine.pressure(1.0, -2.0).isSuccess)
    }
}

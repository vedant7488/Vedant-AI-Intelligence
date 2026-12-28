package com.vedant.aiintelligence

/** Offline SI-unit physics calculations. Inputs must be supplied in SI units. */
object PhysicsCalculationEngine {
    data class Calculation(val name: String, val value: Double, val unit: String, val formula: String)

    fun speed(distanceMetres: Double, timeSeconds: Double): Result<Calculation> = runCatching {
        require(distanceMetres.isFinite() && distanceMetres >= 0.0)
        require(timeSeconds.isFinite() && timeSeconds > 0.0)
        result("Average speed", distanceMetres / timeSeconds, "m/s", "distance / time")
    }

    fun acceleration(finalVelocity: Double, initialVelocity: Double, timeSeconds: Double): Result<Calculation> = runCatching {
        require(finalVelocity.isFinite() && initialVelocity.isFinite())
        require(timeSeconds.isFinite() && timeSeconds > 0.0)
        result("Average acceleration", (finalVelocity - initialVelocity) / timeSeconds, "m/s²", "(final velocity - initial velocity) / time")
    }

    fun force(massKg: Double, acceleration: Double): Result<Calculation> = runCatching {
        require(massKg.isFinite() && massKg >= 0.0 && acceleration.isFinite())
        result("Force", massKg * acceleration, "N", "mass × acceleration")
    }

    fun work(forceNewtons: Double, distanceMetres: Double): Result<Calculation> = runCatching {
        require(forceNewtons.isFinite() && distanceMetres.isFinite() && distanceMetres >= 0.0)
        result("Work (force parallel to displacement)", forceNewtons * distanceMetres, "J", "force × distance")
    }

    fun kineticEnergy(massKg: Double, velocityMps: Double): Result<Calculation> = runCatching {
        require(massKg.isFinite() && massKg >= 0.0 && velocityMps.isFinite())
        result("Kinetic energy", 0.5 * massKg * velocityMps * velocityMps, "J", "½ × mass × velocity²")
    }

    fun potentialEnergy(massKg: Double, heightMetres: Double, gravity: Double = 9.80665): Result<Calculation> = runCatching {
        require(massKg.isFinite() && massKg >= 0.0 && heightMetres.isFinite() && gravity.isFinite() && gravity >= 0.0)
        result("Gravitational potential energy", massKg * gravity * heightMetres, "J", "mass × gravity × height")
    }

    fun power(workJoules: Double, timeSeconds: Double): Result<Calculation> = runCatching {
        require(workJoules.isFinite() && timeSeconds.isFinite() && timeSeconds > 0.0)
        result("Average power", workJoules / timeSeconds, "W", "work / time")
    }

    fun density(massKg: Double, volumeM3: Double): Result<Calculation> = runCatching {
        require(massKg.isFinite() && massKg >= 0.0 && volumeM3.isFinite() && volumeM3 > 0.0)
        result("Density", massKg / volumeM3, "kg/m³", "mass / volume")
    }

    fun pressure(forceNewtons: Double, areaM2: Double): Result<Calculation> = runCatching {
        require(forceNewtons.isFinite() && areaM2.isFinite() && areaM2 > 0.0)
        result("Pressure", forceNewtons / areaM2, "Pa", "force / area")
    }

    private fun result(name: String, value: Double, unit: String, formula: String): Calculation {
        require(value.isFinite()) { "Result is outside the supported numeric range." }
        return Calculation(name, value, unit, formula)
    }
}

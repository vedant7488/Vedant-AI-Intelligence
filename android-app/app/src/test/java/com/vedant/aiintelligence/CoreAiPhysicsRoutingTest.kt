package com.vedant.aiintelligence

import org.junit.Assert.assertTrue
import org.junit.Test

class CoreAiPhysicsRoutingTest {
    @Test fun forceCommandRoutesToPhysicsEngine() {
        val answer = CoreAiEngine.respond("force 10 2").getOrThrow().answer
        assertTrue(answer.contains("20.0"))
        assertTrue(answer.contains("N"))
    }
    @Test fun speedCommandRoutesToPhysicsEngine() {
        val answer = CoreAiEngine.respond("speed 100 10").getOrThrow().answer
        assertTrue(answer.contains("10.0"))
        assertTrue(answer.contains("m/s"))
    }
}

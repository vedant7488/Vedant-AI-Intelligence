package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Test

class GamePredictionResultEngineTest {
    private val verified = GamePredictionResultEngine.Verification(
        gameIdentified = true,
        providerAndVariantVerified = true,
        rulesOwnerConfirmed = true,
        liveInputsVerified = true
    )

    @Test fun showsDirectWinnerNameWhenAllChecksPass() {
        val result = GamePredictionResultEngine.display("Andar", verified)
        assertEquals("ANDAR", result.outcome)
        assertEquals("PICK READY", result.status)
    }

    @Test fun locksWinnerWhenAnyVerificationIsMissing() {
        val unverified = verified.copy(liveInputsVerified = false)
        val result = GamePredictionResultEngine.display("Bahar", unverified)
        assertEquals(null, result.outcome)
        assertEquals("WAIT", result.status)
    }

    @Test fun blankPredictionRemainsWaitEvenWhenVerified() {
        assertEquals("WAIT", GamePredictionResultEngine.display(" ", verified).status)
    }

    @Test fun settlesExactOutcomeAsWinOrLoss() {
        assertEquals("MATCH: DRAGON", GamePredictionResultEngine.settle("Dragon", " DRAGON "))
        assertEquals("MISMATCH: BANKER", GamePredictionResultEngine.settle("Player", "Banker"))
        assertEquals("PENDING", GamePredictionResultEngine.settle("Player", null))
    }

    @Test fun rejectsOverlongWinnerLabel() {
        try {
            GamePredictionResultEngine.display("X".repeat(81), verified)
            throw AssertionError("Expected validation failure")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
    @Test fun blockedVerificationCannotProduceWinOrLoss() {
        val blocked = verified.copy(providerAndVariantVerified = false)
        assertEquals("PENDING", GamePredictionResultEngine.verifiedSettlement("ANDAR", "ANDAR", blocked))
        assertEquals("PENDING", GamePredictionResultEngine.verifiedSettlement("ANDAR", "BAHAR", blocked))
    }

    @Test fun verifiedSettlementComparesOnlyAfterAllChecksPass() {
        assertEquals("MATCH: ANDAR", GamePredictionResultEngine.verifiedSettlement("Andar", " ANDAR ", verified))
        assertEquals("MISMATCH: BAHAR", GamePredictionResultEngine.verifiedSettlement("Andar", "Bahar", verified))
    }

    @Test fun missingForecastOrActualRemainsPendingEvenWhenVerified() {
        assertEquals("PENDING", GamePredictionResultEngine.verifiedSettlement(null, "ANDAR", verified))
        assertEquals("PENDING", GamePredictionResultEngine.verifiedSettlement("ANDAR", " ", verified))
    }

}

package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class RuntimeRecoveryEngineTest {
    @Test fun retriesTransientFailureWithinLimit() {
        var calls = 0
        val result = RuntimeRecoveryEngine.execute(
            policy = RuntimeRecoveryEngine.Policy(maxAttempts = 3, initialBackoffMillis = 10, maxBackoffMillis = 20),
            operation = { calls++; if (calls < 3) error("temporary"); "ok" },
            classify = { RuntimeRecoveryEngine.FailureKind.TRANSIENT }
        )
        assertTrue(result.succeeded)
        assertEquals("ok", result.value)
        assertEquals(3, result.attempts)
    }

    @Test fun safeRecoveryRunsOnceThenRetries() {
        var calls = 0
        var repairs = 0
        val result = RuntimeRecoveryEngine.execute(
            operation = { calls++; if (calls == 1) error("stale state"); "recovered" },
            classify = { RuntimeRecoveryEngine.FailureKind.RECOVERABLE },
            recover = { repairs++; true }
        )
        assertTrue(result.succeeded)
        assertTrue(result.recovered)
        assertEquals(1, repairs)
    }

    @Test fun failedRepairSafeStopsWithoutRetryLoop() {
        var calls = 0
        var stopped = 0
        val result = RuntimeRecoveryEngine.execute(
            operation = { calls++; error("broken") },
            classify = { RuntimeRecoveryEngine.FailureKind.RECOVERABLE },
            recover = { false },
            onSafeStop = { stopped++ }
        )
        assertFalse(result.succeeded)
        assertTrue(result.safeStopped)
        assertEquals(1, calls)
        assertEquals(1, stopped)
    }

    @Test fun fatalFailureDoesNotRetry() {
        var calls = 0
        val result = RuntimeRecoveryEngine.execute(
            operation = { calls++; error("fatal") },
            classify = { RuntimeRecoveryEngine.FailureKind.FATAL }
        )
        assertTrue(result.safeStopped)
        assertEquals(1, calls)
    }
}

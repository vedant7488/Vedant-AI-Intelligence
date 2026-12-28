package com.vedant.aiintelligence

/**
 * Bounded recovery wrapper for recoverable runtime jobs.
 * It never retries fatal JVM errors and never retries indefinitely.
 * The caller must provide only a deterministic, safe recovery action.
 */
object RuntimeRecoveryEngine {
    enum class FailureKind { TRANSIENT, RECOVERABLE, FATAL }

    data class Policy(
        val maxAttempts: Int = 2,
        val initialBackoffMillis: Long = 100L,
        val maxBackoffMillis: Long = 1_000L
    ) {
        init {
            require(maxAttempts in 1..5) { "maxAttempts must be between 1 and 5" }
            require(initialBackoffMillis >= 0L)
            require(maxBackoffMillis >= initialBackoffMillis)
        }
    }

    data class RecoveryReport<T>(
        val value: T?,
        val succeeded: Boolean,
        val attempts: Int,
        val recovered: Boolean,
        val safeStopped: Boolean,
        val failureType: String?
    )

    fun <T> execute(
        policy: Policy = Policy(),
        operation: () -> T,
        classify: (Exception) -> FailureKind = { FailureKind.TRANSIENT },
        recover: (Exception) -> Boolean = { false },
        backoff: (Long) -> Unit = {},
        onSafeStop: (Exception) -> Unit = {}
    ): RecoveryReport<T> {
        var attempts = 0
        var recovered = false
        var lastFailure: Exception? = null

        while (attempts < policy.maxAttempts) {
            attempts++
            try {
                return RecoveryReport(operation(), true, attempts, recovered, false, null)
            } catch (failure: Exception) {
                lastFailure = failure
                when (classify(failure)) {
                    FailureKind.FATAL -> {
                        onSafeStop(failure)
                        return RecoveryReport(null, false, attempts, recovered, true, failure.javaClass.simpleName)
                    }
                    FailureKind.RECOVERABLE -> {
                        val repaired = try { recover(failure) } catch (_: Exception) { false }
                        if (!repaired) {
                            onSafeStop(failure)
                            return RecoveryReport(null, false, attempts, recovered, true, failure.javaClass.simpleName)
                        }
                        recovered = true
                    }
                    FailureKind.TRANSIENT -> Unit
                }
                if (attempts < policy.maxAttempts) {
                    val shift = (attempts - 1).coerceAtMost(20)
                    val delay = (policy.initialBackoffMillis * (1L shl shift))
                        .coerceAtMost(policy.maxBackoffMillis)
                    try { backoff(delay) } catch (_: Exception) { /* recovery must remain bounded */ }
                }
            }
        }
        lastFailure?.let(onSafeStop)
        return RecoveryReport(null, false, attempts, recovered, true, lastFailure?.javaClass?.simpleName)
    }
}

package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class ResourceBudgetManagerTest {
    @Test fun blocksCaptureWhenHeapIsBelowSafeLimit() {
        assertNotNull(ResourceBudgetManager.blockReason(
            ResourceBudgetManager.MIN_HEAP_FOR_CAPTURE_BYTES - 1,
            ResourceBudgetManager.MIN_FREE_STORAGE_BYTES
        ))
    }

    @Test fun blocksCaptureWhenStorageIsBelowSafeLimit() {
        assertNotNull(ResourceBudgetManager.blockReason(
            ResourceBudgetManager.MIN_HEAP_FOR_CAPTURE_BYTES,
            ResourceBudgetManager.MIN_FREE_STORAGE_BYTES - 1
        ))
    }

    @Test fun permitsCaptureWhenBothBudgetsAreSafe() {
        assertNull(ResourceBudgetManager.blockReason(
            ResourceBudgetManager.MIN_HEAP_FOR_CAPTURE_BYTES,
            ResourceBudgetManager.MIN_FREE_STORAGE_BYTES
        ))
    }
}

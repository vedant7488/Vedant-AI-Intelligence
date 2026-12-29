package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class AndroidSecurityAuditEngineTest {
    @Test fun cleanHardenedSnapshotHasNoFindings() {
        val report = AndroidSecurityAuditEngine.audit(
            AndroidSecurityAuditEngine.AppSnapshot(
                packageName = "com.example.safe",
                allowBackup = false,
                usesCleartextTraffic = false,
                debuggable = false,
                targetSdk = 35
            )
        )
        assertTrue(report.findings.isEmpty())
        assertEquals(0, report.riskScore)
        assertTrue(report.isClean)
    }

    @Test fun insecureFlagsAndSensitivePermissionsAreReported() {
        val report = AndroidSecurityAuditEngine.audit(
            AndroidSecurityAuditEngine.AppSnapshot(
                packageName = "com.example.unknown",
                requestedPermissions = setOf(
                    "android.permission.SEND_SMS",
                    "android.permission.RECORD_AUDIO"
                ),
                allowBackup = true,
                usesCleartextTraffic = true,
                debuggable = true,
                targetSdk = 28
            )
        )
        val ids = report.findings.map { it.id }.toSet()
        assertTrue("debuggable-build" in ids)
        assertTrue("cleartext-traffic" in ids)
        assertTrue("backup-enabled" in ids)
        assertTrue("old-target-sdk" in ids)
        assertTrue("permission:android.permission.SEND_SMS" in ids)
        assertTrue(report.riskScore > 0)
        assertFalse(report.isClean)
    }

    @Test fun exportedComponentsAreReviewWarningsNotAutomaticMalwareVerdicts() {
        val report = AndroidSecurityAuditEngine.audit(
            AndroidSecurityAuditEngine.AppSnapshot(
                packageName = "com.example.app",
                exportedComponentCount = 2,
                allowBackup = false
            )
        )
        assertEquals(AndroidSecurityAuditEngine.Severity.LOW, report.findings.single().severity)
        assertTrue(report.isClean)
    }
}

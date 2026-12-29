package com.vedant.aiintelligence

/**
 * Local, deterministic security-posture checks for app metadata supplied by Android PackageManager.
 *
 * This is not a malware antivirus engine: it does not inspect another app's private data,
 * execute APKs, or query a cloud reputation database.
 */
object AndroidSecurityAuditEngine {
    enum class Severity { INFO, LOW, MEDIUM, HIGH }

    data class AppSnapshot(
        val packageName: String,
        val requestedPermissions: Set<String> = emptySet(),
        val exportedComponentCount: Int = 0,
        val allowBackup: Boolean = true,
        val usesCleartextTraffic: Boolean = false,
        val debuggable: Boolean = false,
        val targetSdk: Int = 35
    )

    data class Finding(
        val id: String,
        val severity: Severity,
        val title: String,
        val detail: String,
        val recommendation: String
    )

    data class Report(
        val packageName: String,
        val riskScore: Int,
        val findings: List<Finding>
    ) {
        val isClean: Boolean get() = findings.none { it.severity == Severity.HIGH || it.severity == Severity.MEDIUM }
    }

    private val sensitivePermissions = mapOf(
        "android.permission.READ_SMS" to ("SMS read access" to Severity.HIGH),
        "android.permission.RECEIVE_SMS" to ("SMS receive access" to Severity.HIGH),
        "android.permission.SEND_SMS" to ("SMS send access" to Severity.HIGH),
        "android.permission.REQUEST_INSTALL_PACKAGES" to ("App installation access" to Severity.HIGH),
        "android.permission.SYSTEM_ALERT_WINDOW" to ("Display-over-other-apps access" to Severity.MEDIUM),
        "android.permission.RECORD_AUDIO" to ("Microphone access" to Severity.MEDIUM),
        "android.permission.CAMERA" to ("Camera access" to Severity.MEDIUM),
        "android.permission.ACCESS_FINE_LOCATION" to ("Precise location access" to Severity.MEDIUM),
        "android.permission.READ_CONTACTS" to ("Contacts read access" to Severity.MEDIUM),
        "android.permission.READ_CALL_LOG" to ("Call-log read access" to Severity.HIGH),
        "android.permission.BIND_ACCESSIBILITY_SERVICE" to ("Accessibility service capability" to Severity.HIGH)
    )

    fun audit(app: AppSnapshot): Report {
        val findings = mutableListOf<Finding>()
        fun add(id: String, severity: Severity, title: String, detail: String, recommendation: String) {
            findings += Finding(id, severity, title, detail, recommendation)
        }

        if (app.packageName.isBlank()) {
            add("package-name-missing", Severity.HIGH, "Package identity unavailable",
                "The package name is empty; the metadata snapshot cannot be reliably attributed.",
                "Refresh package metadata from Android before trusting this report.")
        }
        if (app.debuggable) {
            add("debuggable-build", Severity.HIGH, "Debuggable application",
                "The application is marked debuggable.",
                "Use a non-debuggable release build for normal use.")
        }
        if (app.allowBackup) {
            add("backup-enabled", Severity.MEDIUM, "Application backup is enabled",
                "Application data may be included in Android backup flows, depending on platform rules.",
                "Disable backup or define explicit backup/data-extraction exclusions for sensitive data.")
        }
        if (app.usesCleartextTraffic) {
            add("cleartext-traffic", Severity.HIGH, "Unencrypted HTTP traffic is permitted",
                "The application metadata permits cleartext network traffic.",
                "Disable cleartext traffic and use authenticated HTTPS endpoints.")
        }
        if (app.targetSdk < 33) {
            add("old-target-sdk", Severity.MEDIUM, "Older Android target level",
                "Target SDK is ${app.targetSdk}; newer platform security behavior may not be opted into.",
                "Update target SDK after compatibility testing.")
        }
        if (app.exportedComponentCount > 0) {
            add("exported-components", Severity.LOW, "Exported components present",
                "${app.exportedComponentCount} component(s) are exported and may be externally addressable.",
                "Review each exported component and enforce permissions/input validation where needed.")
        }

        app.requestedPermissions.sorted().forEach { permission ->
            val risk = sensitivePermissions[permission] ?: return@forEach
            add("permission:$permission", risk.second, risk.first,
                "The app requests $permission. A permission can be legitimate; this finding is not proof of malware.",
                "Confirm the permission is necessary, explain its use, and request it only when needed.")
        }

        val score = findings.sumOf {
            when (it.severity) {
                Severity.INFO -> 0
                Severity.LOW -> 5
                Severity.MEDIUM -> 15
                Severity.HIGH -> 25
            }
        }.coerceAtMost(100)
        return Report(app.packageName, score, findings)
    }
}

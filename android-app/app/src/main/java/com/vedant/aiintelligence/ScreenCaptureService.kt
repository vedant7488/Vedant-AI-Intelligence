package com.vedant.aiintelligence

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.atomic.AtomicBoolean

class ScreenCaptureService : Service() {
    companion object {
        const val ACTION_TEXT_RESULT = "com.vedant.aiintelligence.SCREEN_TEXT_RESULT"
        const val ACTION_FRAME_PREVIEW = "com.vedant.aiintelligence.SCREEN_FRAME_PREVIEW"
        const val EXTRA_PREVIEW_JPEG = "previewJpeg"
        const val ACTION_SCANNER_STATE = "com.vedant.aiintelligence.SCREEN_SCANNER_STATE"
        const val EXTRA_SCANNER_STATE = "scannerState"
        const val STATE_ACTIVE = "ACTIVE"
        const val STATE_STOPPED = "STOPPED"
        const val STATE_ERROR = "ERROR"
        @Volatile var isRunning: Boolean = false
            private set
        const val EXTRA_RECOGNIZED_TEXT = "recognizedText"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_RESULT_DATA = "resultData"
        private const val CHANNEL_ID = "vedant_screen_capture"
        // Privacy safeguard: each capture session ends automatically after five minutes.
        private const val MAX_CAPTURE_SESSION_MS = 5 * 60 * 1000L
    }

    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var workerHandler: Handler? = null
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val processing = AtomicBoolean(false)
    private var screenWidth = 0
    private var screenHeight = 0
    private var screenDensity = 0
    private var lastPreviewAt = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var captureActive = false
    private var sessionStartedAt = 0L
    private var sessionTimeout: Runnable? = null
    @Volatile private var lastRecognizedScreenText: String = ""
    private var overlayRoot: LinearLayout? = null
    private var overlayStatus: TextView? = null
    private var overlayOcr: TextView? = null
    private var overlayPrediction: TextView? = null
    private var overlayConfirm: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var overlayMiniRoot: LinearLayout? = null
    private var overlayMiniText: TextView? = null
    private var overlayMiniParams: WindowManager.LayoutParams? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android 10+ requires the foreground-service type to be supplied at
        // runtime as well as declared in the manifest. This is mandatory on
        // Android 14+ for MediaProjection foreground services.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                10,
                buildNotification(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(10, buildNotification())
        }
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultData == null || projection != null) {
            if (projection == null) {
                broadcastScannerState(STATE_ERROR)
                stopSelf()
            }
            return START_NOT_STICKY
        }
        if (ResourceBudgetManager.captureBlockReason(this) != null) {
            broadcastScannerState(STATE_ERROR)
            stopSelf()
            return START_NOT_STICKY
        }

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels; screenHeight = metrics.heightPixels; screenDensity = metrics.densityDpi
        worker = HandlerThread("VedantOCR").also { it.start() }
        workerHandler = Handler(worker!!.looper)

        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, resultData)
        if (projection == null) {
            broadcastScannerState(STATE_ERROR)
            stopSelf()
            return START_NOT_STICKY
        }
        captureActive = true
        projectionCallback = object : MediaProjection.Callback() {
            override fun onStop() {
                releaseCapture()
                broadcastScannerState(STATE_STOPPED)
                stopSelf()
            }
        }
        projection?.registerCallback(projectionCallback!!, workerHandler)

        imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2)
        imageReader?.setOnImageAvailableListener({ reader -> processLatestFrame(reader) }, workerHandler)
        virtualDisplay = projection?.createVirtualDisplay(
            "VedantAI-Screen", screenWidth, screenHeight, screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader?.surface, null, workerHandler
        )
        if (virtualDisplay == null) {
            broadcastScannerState(STATE_ERROR)
            stopSelf()
            return START_NOT_STICKY
        }
        showFloatingAssistant()
        sessionStartedAt = System.currentTimeMillis()
        sessionTimeout = Runnable {
            // Stop rather than silently restarting capture. A new session always
            // requires the owner to grant Android's screen-capture consent again.
            releaseCapture()
            removeLiveAssistantKeepResultWindow()
            broadcastScannerState(STATE_STOPPED)
            updateMiniResultWindow(lastRecognizedScreenText)
            overlayMiniText?.text = "CAPTURE STOPPED • HISTORY SAVED\n" + (overlayMiniText?.text ?: "GAME: NOT CONFIRMED\nPREDICTION: WAIT")
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            // Keep this lightweight service alive only to preserve the result window.
            // No projection, image reader, OCR worker or foreground capture remains active.
        }.also { mainHandler.postDelayed(it, MAX_CAPTURE_SESSION_MS) }
        broadcastScannerState(STATE_ACTIVE)
        return START_NOT_STICKY
    }

    private fun processLatestFrame(reader: ImageReader) {
        if (!captureActive) return
        var image: Image? = null
        var frame: Bitmap? = null
        var ownsOcrSlot = false
        try {
            image = reader.acquireLatestImage() ?: return
            val plane = image.planes[0]
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val paddedWidth = rowStride / pixelStride
            val bitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(plane.buffer)
            val cropped = if (paddedWidth != image.width) Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height) else bitmap
            image.close(); image = null
            if (cropped !== bitmap) bitmap.recycle()
            val currentFrame = cropped
            frame = currentFrame

            // Send a small JPEG preview independently of OCR so video motion remains visible
            // even when text recognition takes longer than the incoming frame interval.
            val now = System.currentTimeMillis()
            if (now - lastPreviewAt >= 350L) {
                lastPreviewAt = now
                val previewWidth = 480
                val previewHeight = (currentFrame.height * (previewWidth.toFloat() / currentFrame.width)).toInt().coerceAtLeast(1)
                val preview = Bitmap.createScaledBitmap(currentFrame, previewWidth, previewHeight, true)
                val bytes = java.io.ByteArrayOutputStream().use { stream ->
                    preview.compress(Bitmap.CompressFormat.JPEG, 55, stream)
                    stream.toByteArray()
                }
                if (preview !== frame) preview.recycle()
                if (captureActive) {
                    sendBroadcast(Intent(ACTION_FRAME_PREVIEW).setPackage(packageName)
                        .putExtra(EXTRA_PREVIEW_JPEG, bytes))
                }
            }

            if (!processing.compareAndSet(false, true)) {
                currentFrame.recycle()
                frame = null
                return
            }
            val ocrFrame = currentFrame
            frame = null
            ownsOcrSlot = true
            recognizer.process(InputImage.fromBitmap(ocrFrame, 0))
                .addOnSuccessListener { result ->
                    if (!captureActive) return@addOnSuccessListener
                    // Always publish the newest OCR frame, including empty frames.
                    // This prevents an old game's text from remaining available as a result.
                    val text = result.text.trim()
                    lastRecognizedScreenText = text
                    val capturedAt = System.currentTimeMillis()
                    val historyCount = recordLiveOcrSnapshot(text, capturedAt)
                    recordGameHistorySequence(text, capturedAt)
                    updateFloatingAssistant(text, capturedAt, historyCount)
                    SecurePrefs.open(this).edit()
                        .putString("latest_ocr_text", text)
                        .putLong("latest_ocr_timestamp", capturedAt)
                        .apply()
                    sendBroadcast(Intent(ACTION_TEXT_RESULT).setPackage(packageName)
                        .putExtra(EXTRA_RECOGNIZED_TEXT, text))
                }
                .addOnFailureListener { }
                .addOnCompleteListener {
                    ocrFrame.recycle()
                    processing.set(false)
                }
        } catch (_: Exception) {
            image?.close()
            frame?.recycle()
            if (ownsOcrSlot) processing.set(false)
        }
    }

    // Compact, movable overlay keeps live OCR visible while Chrome remains foreground.
    // It intentionally passes touches outside its small panel through to the game.
    private fun showFloatingAssistant() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) return
        mainHandler.post {
            if (overlayRoot != null) return@post
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val density = resources.displayMetrics.density
            fun dp(value: Int) = (value * density).toInt()
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(12, 25, 48))
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), Color.rgb(214, 170, 63))
                }
            }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val title = TextView(this).apply {
                text = "VEDANT AI  •  LIVE"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(245, 197, 66))
                layoutParams = LinearLayout.LayoutParams(0, dp(28), 1f)
            }
            val hide = TextView(this).apply {
                text = "HIDE"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(8), 0, dp(4), 0)
                setOnClickListener { removeFloatingAssistant() }
            }
            header.addView(title)
            header.addView(hide)
            val statusView = TextView(this).apply {
                text = "LIVE SCREENING • waiting for frame"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(112, 220, 160))
                setPadding(0, dp(4), 0, dp(5))
            }
            val predictionView = TextView(this).apply {
                text = "PREDICTION: WAIT\nNo validated edge yet"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(245, 197, 66))
                setPadding(0, dp(4), 0, dp(5))
            }
            val confirmView = TextView(this).apply {
                text = "CONFIRM RESULT"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(12, 25, 48))
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(7), dp(8), dp(7))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(245, 197, 66))
                    cornerRadius = dp(6).toFloat()
                }
                visibility = View.GONE
            }
            val ocrView = TextView(this).apply {
                text = "Latest screen text will appear here."
                textSize = 10f
                setTextColor(Color.WHITE)
                maxLines = 5
                setPadding(0, dp(3), 0, 0)
            }
            root.addView(header)
            root.addView(statusView)
            root.addView(predictionView)
            root.addView(confirmView)
            root.addView(ocrView)
            val type = if (Build.VERSION.SDK_INT >= 26)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val params = WindowManager.LayoutParams(
                dp(248), WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dp(8)
                y = dp(110)
            }
            header.setOnTouchListener(object : View.OnTouchListener {
                private var downX = 0f
                private var downY = 0f
                private var startX = 0
                private var startY = 0
                override fun onTouch(view: View, event: MotionEvent): Boolean {
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = event.rawX; downY = event.rawY
                            startX = params.x; startY = params.y
                            return true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            params.x = startX + (event.rawX - downX).toInt()
                            params.y = startY + (event.rawY - downY).toInt()
                            try { wm.updateViewLayout(root, params) } catch (_: Exception) { }
                            return true
                        }
                    }
                    return event.action == MotionEvent.ACTION_UP
                }
            })
            try {
                wm.addView(root, params)
                overlayRoot = root
                overlayStatus = statusView
                overlayPrediction = predictionView
                overlayConfirm = confirmView
                overlayOcr = ocrView
                overlayParams = params
                showMiniResultWindow()
            } catch (_: Exception) {
                overlayRoot = null
            }
        }
    }

    private fun updateFloatingAssistant(text: String, timestamp: Long, historyCount: Int) {
        mainHandler.post {
            val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
                .format(java.util.Date(timestamp))
            val elapsed = if (sessionStartedAt > 0L) System.currentTimeMillis() - sessionStartedAt else 0L
            val remaining = ((MAX_CAPTURE_SESSION_MS - elapsed).coerceAtLeast(0L) / 1000L)
            overlayStatus?.text = "LIVE • ${remaining / 60}:${(remaining % 60).toString().padStart(2, '0')} LEFT • $time • OCR $historyCount"
            overlayPrediction?.text = buildOverlayPrediction(text, historyCount)
            updateMiniResultWindow(text)
            val gameSnapshot = GameRoundScreenParser.parse(text)
            // Never fall back to a generic winner parser when the game is unknown or ambiguous.
            val resultCandidate = gameSnapshot?.resultCandidate
            if (resultCandidate != null) {
                overlayConfirm?.visibility = View.VISIBLE
                overlayConfirm?.text = "CONFIRM RESULT: $resultCandidate"
                overlayConfirm?.isEnabled = true
                overlayConfirm?.setOnClickListener {
                    if (confirmLatestResultCandidate(resultCandidate, gameSnapshot?.game ?: "ANDAR_BAHAR")) {
                        overlayConfirm?.text = "SAVED • OWNER VERIFIED: $resultCandidate"
                        overlayConfirm?.isEnabled = false
                    }
                }
            } else {
                overlayConfirm?.visibility = View.GONE
                overlayConfirm?.setOnClickListener(null)
            }
            overlayOcr?.text = if (text.isBlank()) {
                "Screen is moving; no readable text in this frame."
            } else {
                text.take(260)
            }
        }
    }

    /**
     * Stores distinct OCR screen states in encrypted local preferences.
     * These are screen snapshots, NOT verified game rounds or actual results.
     * Repeated identical frames are deduplicated to avoid filling storage.
     */
    private fun recordLiveOcrSnapshot(rawText: String, timestamp: Long): Int {
        if (rawText.isBlank()) return liveOcrHistoryCount()
        return runCatching {
            val prefs = SecurePrefs.open(this)
            val key = "live_ocr_history_v1"
            val category = classifyOcrCategory(rawText)
            val encodedText = java.net.URLEncoder.encode(rawText.trim().take(2_000), "UTF-8")
            val rows = prefs.getString(key, "").orEmpty().lineSequence()
                .filter { it.isNotBlank() }.toMutableList()
            val last = rows.lastOrNull()?.split("|", limit = 3)
            val sameAsLast = last?.size == 3 && last[1] == category && last[2] == encodedText
            if (!sameAsLast) {
                rows += "$timestamp|$category|$encodedText"
                while (rows.size > 300) rows.removeAt(0)
                check(prefs.edit().putString(key, rows.joinToString("\n")).commit())
            }
            rows.size
        }.getOrElse { liveOcrHistoryCount() }
    }

    /**
     * Saves only explicitly labelled history rows, separately per identified game.
     * OCR-derived outcomes are always UNVERIFIED and are never used as proven wins.
     * Overlap matching avoids appending the same visible sliding history on every frame.
     */
    private fun recordGameHistorySequence(rawText: String, timestamp: Long) {
        val snapshot = GameRoundScreenParser.parse(rawText) ?: return
        val extracted = GameHistorySequenceExtractor.extract(rawText, snapshot.game) ?: return
        runCatching {
            val prefs = SecurePrefs.open(this)
            val key = "game_history_sequence_v1_${snapshot.game.replace(' ', '_')}"
            val existing = prefs.getString(key, "").orEmpty().lineSequence()
                .filter { it.isNotBlank() }.toMutableList()
            val storedOutcomes = existing.mapNotNull { row ->
                row.split("|", limit = 3).getOrNull(1)
            }
            val incoming = extracted.outcomes
            var overlap = minOf(storedOutcomes.size, incoming.size)
            while (overlap > 0 &&
                storedOutcomes.takeLast(overlap) != incoming.take(overlap)) {
                overlap--
            }
            incoming.drop(overlap).forEach { outcome ->
                existing += "$timestamp|$outcome|OCR_UNVERIFIED"
            }
            while (existing.size > 1_000) existing.removeAt(0)
            if (existing.size != prefs.getString(key, "").orEmpty().lineSequence().count { it.isNotBlank() }) {
                check(prefs.edit().putString(key, existing.joinToString("\n")).commit())
            }
        }
    }

    private fun gameHistorySequencePreview(game: String, limit: Int = 16): String = runCatching {
        val key = "game_history_sequence_v1_${game.replace(' ', '_')}"
        val outcomes = SecurePrefs.open(this).getString(key, "").orEmpty().lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { it.split("|", limit = 3).getOrNull(1) }
            .toList()
            .takeLast(limit)
        if (game == "ANDAR BAHAR") outcomes.joinToString(" ") {
            when (it) { "ANDAR" -> "A"; "BAHAR" -> "B"; else -> it }
        } else outcomes.joinToString(" ")
    }.getOrDefault("")

    private fun gameHistorySequenceCount(game: String): Int = runCatching {
        val key = "game_history_sequence_v1_${game.replace(' ', '_')}"
        SecurePrefs.open(this).getString(key, "").orEmpty().lineSequence().count { it.isNotBlank() }
    }.getOrDefault(0)

    private fun liveOcrHistoryCount(): Int = runCatching {
        SecurePrefs.open(this).getString("live_ocr_history_v1", "").orEmpty()
            .lineSequence().count { it.isNotBlank() }
    }.getOrDefault(0)

    /** Explicit OCR winner wording only; candidates remain unverified until owner confirmation. */
    private fun detectExplicitResult(rawText: String): String? {
        val text = rawText.uppercase()
        val patterns = listOf(
            Regex("\\b(?:WINNER|WON\\s+BY|RESULT)\\s*[:\\-]?\\s*(ANDAR|BAHAR)\\b"),
            Regex("\\b(ANDAR|BAHAR)\\s+(?:WINS|WINNER)\\b")
        )
        return patterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.getOrNull(1) }
    }

    private fun recordResultCandidate(category: String, outcome: String, timestamp: Long) {
        runCatching {
            val prefs = SecurePrefs.open(this)
            val key = "live_result_candidates_v1"
            val rows = prefs.getString(key, "").orEmpty().lineSequence()
                .filter { it.isNotBlank() }.toMutableList()
            val last = rows.lastOrNull()?.split("|", limit = 4)
            val lastTimestamp = last?.getOrNull(0)?.toLongOrNull() ?: 0L
            val sameRecentCandidate = last?.getOrNull(1) == category &&
                last.getOrNull(2) == outcome &&
                timestamp >= lastTimestamp && timestamp - lastTimestamp < 3_000L
            if (!sameRecentCandidate) {
                rows += "$timestamp|$category|$outcome|UNVERIFIED"
                while (rows.size > 100) rows.removeAt(0)
                check(prefs.edit().putString(key, rows.joinToString("\n")).commit())
            }
        }
    }

    private fun confirmLatestResultCandidate(outcome: String, category: String): Boolean {
        return runCatching {
            val prefs = SecurePrefs.open(this)
            val key = "live_result_candidates_v1"
            val rows = prefs.getString(key, "").orEmpty().lineSequence()
                .filter { it.isNotBlank() }.toMutableList()
            val index = rows.indexOfLast { row ->
                val parts = row.split("|", limit = 4)
                parts.getOrNull(1) == category &&
                    parts.getOrNull(2) == outcome &&
                    parts.getOrNull(3) == "UNVERIFIED"
            }
            if (index < 0) return@runCatching false
            val parts = rows[index].split("|", limit = 4)
            rows[index] = "${parts[0]}|${parts[1]}|${parts[2]}|OWNER_VERIFIED"
            check(prefs.edit().putString(key, rows.joinToString("\n")).commit())
            true
        }.getOrDefault(false)
    }

    private fun classifyOcrCategory(text: String): String {
        val gameRound = GameRoundScreenParser.parse(text)
        if (gameRound != null) return "GAME_${gameRound.game.replace(' ', '_')}"
        val andar = AndarBaharScreenParser.parse(text).getOrNull()
        val casino = CasinoScreenParser.parse(text).getOrNull()
        val betting = BettingScreenParser.parse(text).getOrNull()
        val stock = StockScreenParser.parse(text).getOrNull()
        return when {
            andar != null && (andar.sideLabels.isNotEmpty() || andar.cardTokens.isNotEmpty()) -> "ANDAR_BAHAR"
            casino?.gameCandidates?.isNotEmpty() == true -> "CASINO"
            betting != null && (betting.matchCandidates.isNotEmpty() || betting.decimalOddsCandidates.isNotEmpty()) -> "SPORTS_BETTING"
            stock?.candle != null || Regex("\\b(NSE|BSE|NIFTY|SENSEX|LTP|CMP|BUY|SELL)\\b|₹|\\bINR\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "STOCK_MARKET"
            else -> "OTHER"
        }
    }

    // OCR snapshots are a screen-history trail, not completed rounds or verified results.
    private fun buildOverlayPrediction(rawText: String, historyCount: Int): String {
        val text = rawText.trim()
        if (text.isBlank()) return "OCR HISTORY: $historyCount snapshots\nPREDICTION: WAIT — no readable text in latest frame."

        val details = mutableListOf<String>()
        val gameRound = GameRoundScreenParser.parse(text)
        val andar = AndarBaharScreenParser.parse(text).getOrNull()
        val casino = CasinoScreenParser.parse(text).getOrNull()
        val betting = BettingScreenParser.parse(text).getOrNull()
        val stock = StockScreenParser.parse(text).getOrNull()

        val screen = when {
            gameRound != null -> {
                details += "GAME: ${gameRound.game}"
                details += if (gameRound.resultCandidate != null) "Result candidate: ${gameRound.resultCandidate} (unverified)" else "Last result: not clearly detected"
                "GAME: ${gameRound.game}"
            }
            andar != null && (andar.sideLabels.isNotEmpty() || andar.cardTokens.isNotEmpty()) -> {
                details += "Andar-Bahar labels/cards: possible"
                "POSSIBLE CARD GAME"
            }
            casino?.gameCandidates?.isNotEmpty() == true -> {
                details += "Games: ${casino.gameCandidates.take(3).joinToString(", ")}"
                if (casino.decimalOddsCandidates.isNotEmpty()) details += "Odds candidates: ${casino.decimalOddsCandidates.take(3).joinToString(", ")}"
                "POSSIBLE CASINO"
            }
            betting != null && (betting.matchCandidates.isNotEmpty() || betting.decimalOddsCandidates.isNotEmpty()) -> {
                if (betting.matchCandidates.isNotEmpty()) details += "Match: ${betting.matchCandidates.take(2).joinToString("; ")}"
                if (betting.decimalOddsCandidates.isNotEmpty()) details += "Odds: ${betting.decimalOddsCandidates.take(3).joinToString(", ")}"
                "POSSIBLE SPORTS/BETTING"
            }
            stock?.candle != null -> {
                details += "Possible OHLC values detected; verify symbol/timeframe."
                "POSSIBLE STOCK/MARKET"
            }
            Regex("\\b(NSE|BSE|NIFTY|SENSEX|LTP|CMP|BUY|SELL)\\b|₹|\\bINR\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "POSSIBLE STOCK/MARKET"
            else -> "SCREEN TYPE NOT CONFIRMED"
        }
        val evidence = if (details.isEmpty()) "" else "\n" + details.joinToString("\n")
        // Only a uniquely identified game may produce a result candidate.
        // Never infer Andar-Bahar (or any other game) from generic winner wording.
        val explicitResult = gameRound?.resultCandidate
        if (explicitResult != null && gameRound != null) {
            recordResultCandidate(gameRound.game, explicitResult, System.currentTimeMillis())
        }
        val resultLine = if (explicitResult == null) {
            "RESULT: no clear winner text detected"
        } else {
            "RESULT CANDIDATE: $explicitResult (UNVERIFIED — confirm before accuracy)"
        }
        return "$screen$evidence\nPREDICTION: WAIT — no validated edge.\n$resultLine\nOCR HISTORY: $historyCount screen snapshots; not verified rounds."
    }


    /** Second compact movable window: selected game, explicit result and next-round state. */
    private fun showMiniResultWindow() {
        mainHandler.post {
            if (overlayMiniRoot != null) return@post
            if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) return@post
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val density = resources.displayMetrics.density
            fun dp(value: Int) = (value * density).toInt()
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(8), dp(6), dp(8), dp(7))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(12, 25, 48))
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), Color.rgb(214, 170, 63))
                }
            }
            val header = TextView(this).apply {
                text = "GAME RESULT  •  MOVE"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(245, 197, 66))
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(4))
            }
            val body = TextView(this).apply {
                text = "GAME: SCANNING\nLAST RESULT: NOT DETECTED\nNEXT ROUND: WAITING\nPREDICTION: WAIT"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                maxLines = 8
            }
            root.addView(header)
            root.addView(body)
            val type = if (Build.VERSION.SDK_INT >= 26)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val params = WindowManager.LayoutParams(
                dp(190), WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dp(8)
                y = dp(390)
            }
            header.setOnTouchListener(object : View.OnTouchListener {
                private var downX = 0f
                private var downY = 0f
                private var startX = 0
                private var startY = 0
                override fun onTouch(view: View, event: MotionEvent): Boolean {
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = event.rawX; downY = event.rawY
                            startX = params.x; startY = params.y
                            return true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            params.x = startX + (event.rawX - downX).toInt()
                            params.y = startY + (event.rawY - downY).toInt()
                            try { wm.updateViewLayout(root, params) } catch (_: Exception) { }
                            return true
                        }
                    }
                    return event.action == MotionEvent.ACTION_UP
                }
            })
            try {
                wm.addView(root, params)
                overlayMiniRoot = root
                overlayMiniText = body
                overlayMiniParams = params
            } catch (_: Exception) {
                overlayMiniRoot = null
            }
        }
    }

    private fun updateMiniResultWindow(rawText: String) {
        val snapshot = GameRoundScreenParser.parse(rawText)
        val value = if (snapshot == null) {
            "GAME: NOT CONFIRMED\nLAST RESULT: NOT DETECTED\nNEXT ROUND: WAITING\nPREDICTION: WAIT"
        } else {
            val verifiedResult = latestOwnerVerifiedResult(snapshot.game)
            val lastResult = when {
                snapshot.resultCandidate != null -> "${snapshot.resultCandidate} (UNVERIFIED)"
                verifiedResult != null -> "$verifiedResult (OWNER VERIFIED)"
                else -> "NOT CLEAR"
            }
            val nextRound = if (snapshot.nextRoundDetected) {
                "ROUND SIGNAL: ${snapshot.nextRoundEvidence}"
            } else {
                "WAITING FOR NEXT ROUND"
            }
            val savedSequenceCount = gameHistorySequenceCount(snapshot.game)
            val historyPreview = gameHistorySequencePreview(snapshot.game)
            "GAME: ${snapshot.game}\nHISTORY: $historyPreview\nSAVED: $savedSequenceCount OCR outcomes (unverified)\nLAST RESULT: $lastResult\nNEXT ROUND: $nextRound\nPREDICTION: WAIT"
        }
        overlayMiniText?.text = value
    }

    private fun latestOwnerVerifiedResult(category: String): String? = runCatching {
        SecurePrefs.open(this).getString("live_result_candidates_v1", "").orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { it.split("|", limit = 4).takeIf { parts -> parts.size == 4 } }
            .lastOrNull { parts -> parts[1] == category && parts[3] == "OWNER_VERIFIED" }
            ?.get(2)
    }.getOrNull()

    // Remove the live OCR panel after the five-minute limit but keep the
    // compact result/history panel visible. Capture resources are already released.
    private fun removeLiveAssistantKeepResultWindow() {
        mainHandler.post {
            val root = overlayRoot ?: return@post
            try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(root) } catch (_: Exception) { }
            overlayRoot = null
            overlayStatus = null
            overlayPrediction = null
            overlayOcr = null
            overlayConfirm = null
            overlayParams = null
        }
    }

    private fun removeMiniResultWindow() {
        val root = overlayMiniRoot ?: return
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(root) } catch (_: Exception) { }
        overlayMiniRoot = null
        overlayMiniText = null
        overlayMiniParams = null
    }

    private fun removeFloatingAssistant() {
        mainHandler.post {
            val root = overlayRoot
            if (root != null) {
                try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(root) } catch (_: Exception) { }
            }
            overlayRoot = null
            overlayStatus = null
            overlayPrediction = null
            overlayOcr = null
            overlayConfirm = null
            overlayParams = null
            removeMiniResultWindow()
        }
    }

    private fun broadcastScannerState(state: String) {
        if (state == STATE_ACTIVE) isRunning = true
        if (state == STATE_STOPPED || state == STATE_ERROR) isRunning = false
        sendBroadcast(Intent(ACTION_SCANNER_STATE).setPackage(packageName).putExtra(EXTRA_SCANNER_STATE, state))
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Vedant AI Screen Scan", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            return Notification.Builder(this, CHANNEL_ID).setContentTitle("Vedant AI Intelligence")
                .setContentText("Manual screen scan active — stop from the app")
                .setSmallIcon(android.R.drawable.ic_menu_view).build()
        }
        @Suppress("DEPRECATION")
        return Notification.Builder(this).setContentTitle("Vedant AI Intelligence")
            .setContentText("Manual screen scan active").setSmallIcon(android.R.drawable.ic_menu_view).build()
    }

    private fun releaseCapture() {
        captureActive = false
        // Remove the most recent live OCR text so stopped sessions leave no stale live payload.
        runCatching {
            SecurePrefs.open(this).edit()
                .remove("latest_ocr_text")
                .remove("latest_ocr_timestamp")
                .commit()
        }
        sessionTimeout?.let { mainHandler.removeCallbacks(it) }
        sessionTimeout = null
        sessionStartedAt = 0L
        imageReader?.setOnImageAvailableListener(null, null)
        virtualDisplay?.release(); virtualDisplay = null
        imageReader?.close(); imageReader = null
        val oldProjection = projection
        projection = null
        projectionCallback?.let { callback -> try { oldProjection?.unregisterCallback(callback) } catch (_: Exception) { } }
        projectionCallback = null
        try { oldProjection?.stop() } catch (_: Exception) { }
        worker?.quitSafely(); worker = null; workerHandler = null
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        ResourceBudgetManager.onTrimMemory(this, level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL && captureActive) {
            releaseCapture()
            broadcastScannerState(STATE_ERROR)
            stopSelf()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        ResourceBudgetManager.clearTemporaryCache(this)
        if (captureActive) {
            releaseCapture()
            broadcastScannerState(STATE_ERROR)
            stopSelf()
        }
    }

    override fun onDestroy() {
        val wasRunning = isRunning
        isRunning = false
        releaseCapture()
        removeFloatingAssistant()
        if (wasRunning) {
            sendBroadcast(Intent(ACTION_SCANNER_STATE).setPackage(packageName)
                .putExtra(EXTRA_SCANNER_STATE, STATE_STOPPED))
        }
        try { recognizer.close() } catch (_: Exception) { }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
package com.vedant.aiintelligence

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import android.webkit.WebView
import android.webkit.WebViewClient
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class MainActivity : Activity() {
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var status: TextView
    private lateinit var scanResult: TextView
    private lateinit var scanMeta: TextView
    private lateinit var mobilePreview: ImageView
    private var liveAnalysisStatus: TextView? = null
    private var fourWindowScan: TextView? = null
    private var fourWindowPrediction: TextView? = null
    private var fourWindowResult: TextView? = null
    private val captureRequest = 501
    private var receiverRegistered = false
    private var dashboardUnlocked = false
    private val introHandler = Handler(Looper.getMainLooper())
    private var introFinish: Runnable? = null
    private val backgroundLockTimeoutMs = 5 * 60 * 1000L
    private val audioPermissionRequest = 502
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var pendingVoicePrompt: EditText? = null
    private var pendingVoiceLanguage = "hi-IN"
    private val textReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ScreenCaptureService.ACTION_FRAME_PREVIEW) {
                val bytes = intent.getByteArrayExtra(ScreenCaptureService.EXTRA_PREVIEW_JPEG)
                if (bytes != null && ::mobilePreview.isInitialized) {
                    val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bitmap != null) mobilePreview.setImageBitmap(bitmap)
                }
                return
            }
            if (intent?.action == ScreenCaptureService.ACTION_SCANNER_STATE) {
                val state = intent.getStringExtra(ScreenCaptureService.EXTRA_SCANNER_STATE).orEmpty()
                status.text = when (state) {
                    ScreenCaptureService.STATE_ACTIVE -> "●  SCANNER ACTIVE • OCR running"
                    ScreenCaptureService.STATE_STOPPED -> "●  SCANNER OFF"
                    ScreenCaptureService.STATE_ERROR -> "●  SCANNER ERROR • Restart scan"
                    else -> "●  SCANNER STATUS UNKNOWN"
                }
                if (state == ScreenCaptureService.STATE_STOPPED || state == ScreenCaptureService.STATE_ERROR) {
                    if (::mobilePreview.isInitialized) mobilePreview.setImageDrawable(null)
                    fourWindowScan?.text = if (state == ScreenCaptureService.STATE_STOPPED) {
                        "Screen sharing stopped. Start a new capture to refresh this window."
                    } else {
                        "Screen capture error. Restart sharing and approve Android permission."
                    }
                    fourWindowPrediction?.text = "PREDICTION: N/A\nNo active screen capture."
                }
                return
            }
            val text = intent?.getStringExtra(ScreenCaptureService.EXTRA_RECOGNIZED_TEXT).orEmpty()
            fourWindowScan?.text = if (text.isBlank()) "No readable text on latest frame." else text.take(420)
            scanResult.text = text
            val capturedAt = SecurePrefs.open(context ?: this@MainActivity)
                .getLong("latest_ocr_timestamp", System.currentTimeMillis())
            if (text.isBlank()) {
                scanMeta.text = "Current screen OCR: no readable text. Previous text cleared."
                refreshLivePredictionAnalysis("")
                status.text = "●  SCANNER ACTIVE • No readable text on current frame"
            } else {
                scanMeta.text = "Last OCR capture: " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(capturedAt)) +
                    "\n" + classifyCapturedScreen(text)
                refreshLivePredictionAnalysis(text)
                status.text = "●  SCANNER ACTIVE • New screen text detected"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            prefs = SecurePrefs.open(this)
        } catch (error: Exception) {
            showStartupRecovery(error)
            return
        }
        showOpeningIntro()
    }

    // Never bypass encryption or clear legacy data when secure storage fails.
    // Show a recoverable screen instead of silently closing the app.
    private fun showStartupRecovery(error: Exception) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
            setBackgroundColor(Color.rgb(5, 10, 28))
        }
        layout.addView(TextView(this).apply {
            text = "VEDANT AI INTELLIGENCE"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(245, 197, 66))
        })
        layout.addView(TextView(this).apply {
            text = "Secure storage start nahi ho paaya. Aapka purana data delete ya reset nahi kiya gaya hai.\n\nApp ko band karne ke bajay error screen dikhayi gayi hai. Retry karein; agar problem rahe to support ke liye error code note karein.\n\nError: " + error.javaClass.simpleName
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, dp(22), 0, dp(22))
        })
        layout.addView(Button(this).apply {
            text = "Retry secure startup"
            isAllCaps = false
            setOnClickListener { recreate() }
        })
        setContentView(layout)
    }

    // Native animated launch intro with a locally drawn Ganesh symbol and optional devotional sound motif.
private fun showOpeningIntro() {
        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(4, 9, 25), Color.rgb(15, 25, 48), Color.rgb(4, 9, 25))
            )
        }
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        val picture = ImageView(this).apply {
            resources.getIdentifier("vedant_logo", "drawable", packageName).takeIf { it != 0 }?.let { setImageResource(it) }
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Vedant AI approved app logo"
            alpha = 0f
        }
        val divine = TextView(this).apply {
            text = "॥ श्री गणेशाय नमः ॥"
            textSize = 27f
            gravity = Gravity.CENTER
            typeface = Typeface.SERIF
            setTextColor(Color.rgb(255, 220, 130))
            alpha = 0f
        }
        val title = TextView(this).apply {
            text = "VEDANT AI INTELLIGENCE"
            textSize = 21f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(245, 197, 66))
            setPadding(0, dp(12), 0, dp(6))
            alpha = 0f
        }
        val tagline = TextView(this).apply {
            text = "Think • Analyze • Achieve"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(218, 224, 238))
            alpha = 0f
        }
        center.addView(picture, LinearLayout.LayoutParams(dp(250), dp(250)))
        center.addView(divine)
        center.addView(title)
        center.addView(tagline)
        root.addView(center, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val skip = TextView(this).apply {
            text = "Skip  ›"
            textSize = 14f
            setTextColor(Color.rgb(245, 197, 66))
            setPadding(dp(18), dp(14), dp(18), dp(14))
            setOnClickListener { finishOpeningIntro() }
        }
        root.addView(skip, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        ))

        val soundToggle = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(245, 197, 66))
            setPadding(dp(16), dp(14), dp(16), dp(14))
            fun refreshLabel() {
                text = if (prefs.getBoolean("intro_sound_enabled", true)) "♫ Sound: ON" else "♫ Sound: OFF"
            }
            refreshLabel()
            setOnClickListener {
                val enabled = !prefs.getBoolean("intro_sound_enabled", true)
                prefs.edit().putBoolean("intro_sound_enabled", enabled).apply()
                refreshLabel()
                if (enabled) runCatching { OpeningFlute.play(this@MainActivity) } else OpeningFlute.stop()
            }
        }
        root.addView(soundToggle, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START
        ))
        setContentView(root)

        // Opening sequence: the approved Ganesh artwork enters from below and
        // glides upward first. The Vedant name and tagline appear only afterwards.
        val pictureEntrance = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(picture, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(picture, View.SCALE_X, 0.78f, 1.02f, 1f),
                ObjectAnimator.ofFloat(picture, View.SCALE_Y, 0.78f, 1.02f, 1f),
                ObjectAnimator.ofFloat(picture, View.TRANSLATION_Y, dp(76).toFloat(), -dp(52).toFloat())
            )
            duration = 2800L
        }
        val divineReveal = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(divine, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(divine, View.TRANSLATION_Y, dp(18).toFloat(), 0f)
            )
            duration = 650L
        }
        val nameReveal = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(title, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(title, View.TRANSLATION_Y, dp(22).toFloat(), 0f)
            )
            duration = 850L
        }
        val taglineReveal = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(tagline, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(tagline, View.TRANSLATION_Y, dp(14).toFloat(), 0f)
            )
            duration = 650L
        }
        AnimatorSet().apply {
            playSequentially(pictureEntrance, divineReveal, nameReveal, taglineReveal)
            start()
        }
        // No continuous rotation: the approved artwork makes one smooth upward entrance.
        if (prefs.getBoolean("intro_sound_enabled", true)) runCatching { OpeningFlute.play(this) }

        val finish = Runnable { finishOpeningIntro() }
        introFinish = finish
        introHandler.postDelayed(finish, 8000L)
    }

    private fun finishOpeningIntro() {
        OpeningFlute.stop()
        introFinish?.let { introHandler.removeCallbacks(it) }
        introFinish = null
        if (!isFinishing) {
            if (!prefs.getBoolean("owner_enrolled", false)) showOwnerSetup() else showLock()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        ResourceBudgetManager.onTrimMemory(this, level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        ResourceBudgetManager.clearTemporaryCache(this)
    }

    override fun onDestroy() {
        OpeningFlute.stop()
        introFinish?.let { introHandler.removeCallbacks(it) }
        introFinish = null
        speechRecognizer?.destroy()
        speechRecognizer = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == audioPermissionRequest) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                pendingVoicePrompt?.let { startVoiceRecognition(it, pendingVoiceLanguage) }
            } else {
                Toast.makeText(this, "Voice input ke liye microphone permission zaroori hai.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // onStart() is called even when onCreate() returned after showing the
        // secure-startup recovery screen. In that case prefs was never initialized.
        // Guard it so the recovery screen itself cannot crash the Activity.
        if (::prefs.isInitialized) {
            val backgroundAt = prefs.getLong("dashboard_background_at", 0L)
            if (dashboardUnlocked && backgroundAt > 0L) {
                prefs.edit().remove("dashboard_background_at").apply()
                if (System.currentTimeMillis() - backgroundAt >= backgroundLockTimeoutMs) {
                    showLock()
                }
            }
        }
        val filter = IntentFilter(ScreenCaptureService.ACTION_TEXT_RESULT).apply {
            addAction(ScreenCaptureService.ACTION_SCANNER_STATE)
            addAction(ScreenCaptureService.ACTION_FRAME_PREVIEW)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(textReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(textReceiver, filter)
        }
        receiverRegistered = true
    }

    override fun onStop() {
        if (dashboardUnlocked) {
            prefs.edit().putLong("dashboard_background_at", System.currentTimeMillis()).apply()
        }
        if (receiverRegistered) {
            unregisterReceiver(textReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // OCR may finish while another app is in the foreground. Restore its latest
        // result when the owner returns to this activity.
        refreshFourWindowResult()
        if (::scanResult.isInitialized) {
            val savedText = SecurePrefs.open(this)
                .getString("latest_ocr_text", "").orEmpty()
            val capturedAt = SecurePrefs.open(this).getLong("latest_ocr_timestamp", 0L)
            val isFresh = capturedAt > 0L && System.currentTimeMillis() - capturedAt <= 10_000L
            if (savedText.isNotBlank() && isFresh) {
                scanResult.text = savedText
                scanMeta.text = "Last OCR capture: " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(capturedAt)) +
                    "\n" + classifyCapturedScreen(savedText)
                refreshLivePredictionAnalysis(savedText)
            } else {
                scanResult.text = ""
                scanMeta.text = if (savedText.isBlank()) "Current screen OCR: no readable text."
                    else "Previous OCR is stale. Waiting for a fresh screen capture."
                refreshLivePredictionAnalysis("")
            }
            status.text = if (ScreenCaptureService.isRunning) {
                "●  SCANNER ACTIVE • OCR running"
            } else {
                "●  SCANNER OFF"
            }
        }
    }

    private fun baseLayout(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(28, 36, 28, 28)
        setBackgroundColor(Color.rgb(5, 10, 28))
    }

    private fun heading(text: String, size: Float = 25f): TextView = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(Color.rgb(245, 197, 66))
        typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, 10, 0, 18)
    }

    private fun body(text: String): TextView = TextView(this).apply {
        this.text = text; textSize = 15f; setTextColor(Color.WHITE)
        gravity = Gravity.CENTER; setPadding(8, 8, 8, 16)
    }

    private fun field(hint: String): EditText = EditText(this).apply {
        this.hint = hint; setHintTextColor(Color.LTGRAY); setTextColor(Color.WHITE); textSize = 17f
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        setPadding(18, 12, 18, 12); setBackgroundColor(Color.rgb(24, 35, 62))
    }

    private fun actionButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label; isAllCaps = false; setOnClickListener { onClick() }
    }

    private fun showOwnerSetup() {
        dashboardUnlocked = false
        val layout = baseLayout(); layout.addView(heading("VEDANT AI INTELLIGENCE"))
        layout.addView(body("Private Personal AI System\nपहली बार अपना 6-digit Owner PIN बनाएँ।"))
        val pin = field("नया 6-digit Owner PIN"); val confirm = field("PIN दोबारा लिखें")
        layout.addView(pin); layout.addView(confirm)
        layout.addView(actionButton("Secure Owner Setup") {
            val p = pin.text.toString()
            if (p.length != 6 || p != confirm.text.toString()) Toast.makeText(this, "दोनों PIN समान और 6 अंक के होने चाहिए", Toast.LENGTH_LONG).show()
            else {
                val device = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
                val (pinSalt, pinHash) = createPinHash(p)
                prefs.edit().putBoolean("owner_enrolled", true)
                    .putString("pin_salt", pinSalt)
                    .putString("pin_hash", pinHash)
                    .putString("owner_device_hash", sha256(device)).apply()
                showLock()
            }
        })
        layout.addView(body("PIN + device binding शुरुआती सुरक्षा है; पूर्ण anti-hacking guarantee नहीं।"))
        setContentView(layout)
    }

    private fun showLock() {
        dashboardUnlocked = false
        prefs.edit().remove("dashboard_background_at").apply()
        val layout = baseLayout(); layout.addView(heading("VEDANT AI INTELLIGENCE"))
        layout.addView(body("Owner-only access • Local-first design")); val pin = field("Owner PIN")
        layout.addView(pin)
        layout.addView(actionButton("Unlock") {
            val now = System.currentTimeMillis()
            val lockedUntil = prefs.getLong("pin_locked_until", 0L)
            if (now < lockedUntil) {
                val secondsLeft = ((lockedUntil - now + 999L) / 1000L)
                Toast.makeText(this, "Security lock active. $secondsLeft seconds baad try karein.", Toast.LENGTH_LONG).show()
                return@actionButton
            }

            val device = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
            val pinMatches = verifyAndUpgradePin(pin.text.toString())
            val deviceMatches = MessageDigest.isEqual(
                sha256(device).toByteArray(),
                prefs.getString("owner_device_hash", "").orEmpty().toByteArray()
            )
            if (pinMatches && deviceMatches) {
                prefs.edit().putInt("pin_failed_attempts", 0).putLong("pin_locked_until", 0L).apply()
                showDashboard()
            } else {
                val attempts = prefs.getInt("pin_failed_attempts", 0) + 1
                val editor = prefs.edit().putInt("pin_failed_attempts", attempts)
                if (attempts >= 5) {
                    editor.putInt("pin_failed_attempts", 0)
                    editor.putLong("pin_locked_until", now + 60_000L)
                    Toast.makeText(this, "5 wrong attempts. App locked for 60 seconds.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, "गलत PIN या Owner Device नहीं. Remaining attempts: ${5 - attempts}", Toast.LENGTH_LONG).show()
                }
                editor.apply()
            }
        })
        setContentView(layout)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun dashboardCard(title: String, subtitle: String, onClick: () -> Unit): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(17, 29, 54))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.rgb(47, 64, 96))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        card.addView(TextView(this).apply {
            text = title
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(245, 197, 66))
        })
        card.addView(TextView(this).apply {
            text = subtitle
            textSize = 12f
            setTextColor(Color.rgb(202, 212, 230))
            setPadding(0, dp(5), 0, 0)
        })
        card.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) }
        return card
    }

private fun showDashboard() {
        dashboardUnlocked = true
        prefs.edit().remove("dashboard_background_at").apply()

        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(5, 10, 28))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(5, 10, 28))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(22))
            setBackgroundColor(Color.rgb(5, 10, 28))
        }

        fun panelBackground(): android.graphics.drawable.GradientDrawable =
            android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(15, 27, 52))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.rgb(132, 99, 39))
            }

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(14))
        }
        val logo = ImageView(this).apply {
            resources.getIdentifier("vedant_logo", "drawable", packageName).takeIf { it != 0 }?.let { setImageResource(it) }
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Vedant AI approved app logo"
        }
        brandRow.addView(logo, LinearLayout.LayoutParams(dp(62), dp(62)))
        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        brandText.addView(TextView(this).apply {
            text = "VEDANT AI"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(245, 197, 66))
        })
        brandText.addView(TextView(this).apply {
            text = "INTELLIGENCE"
            textSize = 13f
            letterSpacing = 0.18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        brandText.addView(TextView(this).apply {
            text = "Think • Analyze • Achieve"
            textSize = 11f
            setTextColor(Color.rgb(220, 184, 92))
        })
        brandRow.addView(brandText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        brandRow.addView(TextView(this).apply {
            text = "● SECURE"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(111, 220, 150))
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(14, 48, 43))
                cornerRadius = dp(12).toFloat()
            }
        })
        content.addView(brandRow)

        val welcome = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(16))
            background = panelBackground()
        }
        welcome.addView(TextView(this).apply {
            text = "Welcome back, Owner"
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        welcome.addView(TextView(this).apply {
            text = "AI • Stock Research • Game Analysis • Screen Scanner"
            textSize = 12f
            setTextColor(Color.rgb(194, 207, 229))
            setPadding(0, dp(4), 0, dp(10))
        })
        welcome.addView(TextView(this).apply {
            text = "ON-DEVICE TOOLS AVAILABLE  •  LIVE MARKET FEED NOT CONNECTED"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(111, 220, 150))
        })
        content.addView(welcome, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        status = TextView(this).apply {
            text = "●  SCANNER OFF  •  SCREEN CAPTURE NEEDS YOUR PERMISSION"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(245, 197, 66))
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(24, 35, 62))
                cornerRadius = dp(12).toFloat()
            }
        }
        content.addView(status, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(16) })

        fun sectionTitle(label: String): TextView = TextView(this).apply {
            text = label
            textSize = 13f
            letterSpacing = 0.08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(245, 197, 66))
            setPadding(dp(2), dp(10), 0, dp(9))
        }

        fun tile(icon: String, title: String, subtitle: String, action: () -> Unit): LinearLayout {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(14))
                minimumHeight = dp(112)
                background = panelBackground()
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            card.addView(TextView(this).apply {
                text = icon
                textSize = 22f
                setTextColor(Color.rgb(245, 197, 66))
            })
            card.addView(TextView(this).apply {
                text = title
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(0, dp(6), 0, dp(3))
            })
            card.addView(TextView(this).apply {
                text = subtitle
                textSize = 10f
                setTextColor(Color.rgb(181, 196, 219))
            })
            return card
        }

        fun addTileRow(left: LinearLayout, right: LinearLayout) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                rightMargin = dp(7)
            })
            row.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                leftMargin = dp(7)
            })
            content.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
        }

        // Primary workflow: one visible screen-capture control and a unified prediction workspace.
        content.addView(sectionTitle("SCREEN SHARE • LIVE INPUT"))
        content.addView(dashboardCard(
            "▶ START LIVE SCREEN SHARING",
            "Open Chrome or a supported app first. Android asks permission before capture; OCR runs only while sharing is active.",
            ::requestCapture
        ), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) })
        content.addView(dashboardCard(
            "■ STOP LIVE SCREEN SHARING",
            "Stop the active screen capture immediately.",
        ) {
            stopService(Intent(this, ScreenCaptureService::class.java))
            status.text = "●  SCANNER STOPPING…"
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) })

        // Three primary work areas: live screen first, then compact OCR and decision outputs.
        content.addView(sectionTitle("LIVE SCREENING • PREDICTION • RESULT"))

        fun primaryPanel(title: String, child: View, heightDp: Int): LinearLayout =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(11), dp(12), dp(11))
                background = panelBackground()
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.rgb(245, 197, 66))
                    setPadding(0, 0, 0, dp(8))
                })
                addView(child, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)
                ))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }

        fourWindowScan = TextView(this).apply {
            text = "Waiting for fresh OCR from the shared screen…"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.TOP or Gravity.START
        }
        fourWindowPrediction = TextView(this).apply {
            text = "N/A • No verified live prediction yet"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
        }
        fourWindowResult = TextView(this).apply {
            text = "Actual: N/A   •   Match: N/A   •   Accuracy: N/A"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
        }
        mobilePreview = ImageView(this).apply {
            setBackgroundColor(Color.BLACK)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Live preview of the screen shared with Android permission"
            adjustViewBounds = true
        }

        val liveScreenContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(mobilePreview, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(220)
            ))
            addView(TextView(this@MainActivity).apply {
                text = "Start sharing and approve Android permission. Split-screen is needed to keep the shared phone display visible."
                textSize = 10f
                setTextColor(Color.rgb(181, 196, 219))
                setPadding(0, dp(6), 0, dp(6))
            })
            addView(fourWindowScan!!, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(72)
            ))
        }
        content.addView(primaryPanel("1 • LIVE SCREENING (CHROME + OCR)", liveScreenContent, 360))
        content.addView(primaryPanel("2 • NEXT GAME PICK (ALL GAMES)", fourWindowPrediction!!, 116))
        content.addView(primaryPanel("3 • ACTUAL RESULT / ACCURACY", fourWindowResult!!, 132))

        addTileRow(
            tile("📈", "STOCK DISCOVERY", "India market shortlist • public data", ::showAutonomousStockDiscovery),
            tile("📊", "STOCK ANALYSIS", "Manual OHLC • indicators • risk", ::showStockOptionsAnalysis)
        )

        content.addView(sectionTitle("LIVE GAME DIRECTORY & PREDICTION ANALYSER"))
        val liveSummary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = panelBackground()
        }
        liveSummary.addView(TextView(this).apply {
            text = "LIVE GAME FEEDS: NOT CONNECTED"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(245, 197, 66))
        })
        liveSummary.addView(TextView(this).apply {
            text = "Prediction probability: N/A • No verified live results or odds feed is connected. The app will not invent live results or show a fake prediction percentage."
            textSize = 11f
            setTextColor(Color.rgb(202, 214, 232))
            setPadding(0, dp(6), 0, dp(10))
        })
        liveSummary.addView(TextView(this).apply {
            text = "TOTAL ANALYSIS: History • frequency • trends • streaks • odds • sample size • risk • estimated probability • prediction vs actual-result tracking."
            textSize = 11f
            setTextColor(Color.rgb(181, 196, 219))
        })
        content.addView(liveSummary, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) })

        content.addView(dashboardCard(
            "🎯 OPEN COMPLETE GAME ANALYSIS",
            "Scan the displayed game screen and review detected game type, visible outcomes and odds candidates. Analyse entered history, frequencies, trends, streaks, sample size, market-implied odds, uncertainty and risk. Show estimated probabilities only when valid evidence supports them; compare saved forecasts with actual results when available. OCR readings need owner verification. Independent RNG games cannot be reliably predicted from past results.",
            ::showUniversalGameAnalysis
        ), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) })

        addTileRow(
            tile("🏏", "SPORTS", "Cricket • Football • Tennis • Match analysis", { showUniversalGameAnalysis(UniversalGameAnalysisEngine.Category.SPORTS, "Sports & Match Analysis") }),
            tile("🎰", "CASINO", "Roulette • Baccarat • Blackjack • Poker", ::showGameDirectory)
        )
        addTileRow(
            tile("🃏", "CARD GAMES", "Andar Bahar • Teen Patti • Dragon Tiger", { showUniversalGameAnalysis(UniversalGameAnalysisEngine.Category.CARD, "Card Game Analysis") }),
            tile("🎲", "OTHER GAMES", "Crash • Slots • Dice • Keno • Bingo", ::showGameDirectory)
        )
        addTileRow(
            tile("📚", "PREDICTION & RESULT", "Save forecast • settle actual • track accuracy", ::showPredictionResultTracker),
            tile("🎟", "LOTTERY REVIEW", "Historical frequency only • no reliable prediction", ::showLotteryPrediction)
        )

        addTileRow(
            tile("🧠", "AI LEARNING CENTER", "Teach rules • save evidence • confidence • verified results", ::showPredictionLearningCenter),
            tile("📊", "STOCK ANALYSIS", "Manual OHLC • indicators • risk", ::showStockOptionsAnalysis)
        )

        content.addView(dashboardCard(
            "⚙ OWNER GAME RULE VERIFICATION",
            "Save the exact provider, table/game variant and owner-confirmed rules. Games without an implemented rule module will remain locked.",
            ::showGameRuleSetup
        ), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        content.addView(sectionTitle("PREDICTION RESULT & CONFIDENCE"))
        val predictionSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = panelBackground()
        }
        predictionSection.addView(TextView(this).apply {
            text = "LATEST VERIFIED RESULT"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(245, 197, 66))
        })
        predictionSection.addView(TextView(this).apply {
            text = "No verified live result or prediction is available yet. After valid inputs are supplied, the analysis module can show estimated probability, confidence, sample size, source and risk. Until then: probability N/A."
            textSize = 11f
            setTextColor(Color.rgb(202, 214, 232))
            setPadding(0, dp(6), 0, dp(8))
        })
        predictionSection.addView(TextView(this).apply {
            text = "PREDICTION ACCURACY: Not yet measurable • No completed prediction history"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(245, 197, 66))
        })
        val liveAnalysisDetails = TextView(this).apply {
            text = "LIVE ANALYSIS DETAILS: Waiting for the next readable screen capture."
            textSize = 11f
            setTextColor(Color.rgb(202, 214, 232))
            setPadding(0, dp(8), 0, dp(4))
        }
        predictionSection.addView(liveAnalysisDetails)
        // Keep the compact next-prediction panel separate from the detailed analysis.
        // A shared TextView reference caused the detailed report to overwrite the prediction panel.
        liveAnalysisStatus = liveAnalysisDetails
        content.addView(predictionSection, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })

        content.addView(sectionTitle("CORE INTELLIGENCE TOOLS"))
        addTileRow(
            tile("🧠", "Advanced AI", "Ask • Analyze • Solve", ::showCoreAiAssistant),
            tile("⌁", "Offline Analysis", "On-device OCR & tools", ::showOfflineScreenAnalysis)
        )
        addTileRow(
            tile("∑", "Mathematics", "Calculate • Verify", ::showMathAnalysis),
            tile("◉", "Computer Vision & OCR", "Read shared screen text", ::showOfflineScreenAnalysis)
        )
        addTileRow(
            tile("🎙", "Voice Assistant", "Hindi + English", ::showVoiceAssistant),
            tile("🔎", "Stock Search & Research", "Company • Price • Technical research", ::showStockPrediction)
        )
        addTileRow(
            tile("⚙", "Physics AI", "Mechanics • Energy • Force", ::showPhysicsAnalysis),
            tile("🧪", "Chemistry AI", "Formula • Mole • Reactions", ::showChemistryAnalysis)
        )
        addTileRow(
            tile("∴", "Logic AI", "Conditions • Patterns • Decisions", ::showLogicAnalysis),
            tile("🧮", "Game Mathematics", "Odds • Probability • EV", ::showMathAnalysis)
        )
        addTileRow(
            tile("🛡", "Trading Risk Lab", "Position • Risk • Odds", ::showRiskLab),
            tile("📚", "Knowledge & Memory", "Research • Project notes", ::showProjectMemory)
        )

        content.addView(sectionTitle("LATEST SCREEN OCR"))
        content.addView(TextView(this).apply {
            text = "LATEST SCREEN TEXT"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(245, 197, 66))
            setPadding(dp(2), dp(8), 0, dp(6))
        })
        scanResult = TextView(this).apply {
            text = "No screen text captured yet. Open the required page in Chrome, start scanning and approve Android's screen-sharing prompt."
            textSize = 11f
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = panelBackground()
        }
        content.addView(scanResult)
        scanMeta = TextView(this).apply {
            text = "No saved OCR capture yet"
            textSize = 10f
            setTextColor(Color.rgb(158, 172, 196))
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }
        content.addView(scanMeta)
        content.addView(dashboardCard("CLEAR SAVED OCR TEXT", "Remove locally stored screen text") {
            prefs.edit().remove("latest_ocr_text").remove("latest_ocr_timestamp").apply()
            scanResult.text = "Saved OCR text cleared."
            scanMeta.text = "No saved OCR capture"
            status.text = "●  SAVED OCR TEXT CLEARED"
        })

        content.addView(TextView(this).apply {
            text = "DATA & SAFETY: On-device OCR • no paid API enabled • live market feed not connected • verify captured text and inputs • estimates are not guarantees."
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(158, 172, 196))
            setPadding(dp(10), dp(18), dp(10), dp(8))
        })

        scroll.addView(content)
        shell.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(5), dp(7), dp(5), dp(7))
            setBackgroundColor(Color.rgb(8, 17, 36))
        }
        fun navItem(symbol: String, label: String, action: () -> Unit) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(4), dp(4), dp(4))
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            item.addView(TextView(this).apply {
                text = symbol
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(245, 197, 66))
            })
            item.addView(TextView(this).apply {
                text = label
                textSize = 9f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
            })
            nav.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        navItem("⌂", "HOME") { scroll.smoothScrollTo(0, 0) }
        navItem("✧", "AI") { showCoreAiAssistant() }
        navItem("▥", "PREDICT") { scroll.post { scroll.smoothScrollTo(0, predictionSection.top) } }
        navItem("▣", "SCAN") { requestCapture() }
        navItem("⋯", "MORE") {
            AlertDialog.Builder(this)
                .setTitle("More Vedant AI Tools")
                .setItems(arrayOf(
                    "Universal Game History", "Andar Bahar History", "Betting OCR Review",
                    "Stock Screen OCR", "Betting Test Center", "Trading Test Center",
                    "Reminder Center", "Project Memory & Backup"
                )) { _, which ->
                    when (which) {
                        0 -> showUniversalGameAnalysis()
                        1 -> showAndarBaharAnalysis()
                        2 -> showBettingScreenOcrReview()
                        3 -> showStockScreenOcrReport()
                        4 -> showBettingStageTestCenter()
                        5 -> showTradingStageTestCenter()
                        6 -> ReminderCenter.show(this, prefs) { showDashboard() }
                        7 -> showProjectMemory()
                    }
                }
                .setNegativeButton("Close", null)
                .show()
        }
        shell.addView(nav, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        setContentView(shell)
        content.post {
            if (ScreenCaptureService.isRunning) status.text = "●  SCANNER ACTIVE • OCR RUNNING"
        }
    }

    private fun showProjectMemory() {
        val journalKey = "project_memory_journal"
        val savedAtKey = "project_memory_saved_at"
        val starterJournal = """VEDANT AI INTELLIGENCE — PROJECT JOURNAL

Purpose
Personal, owner-only Android AI app. Keep this project separate from Vedant Auto Trader and Wish Hub.

Approved product direction
• Dark Navy + Royal Gold visual theme.
• Ganesh-inspired Vedant AI logo and approved dashboard concept; do not redesign the logo or icons.
• Hindi + English experience.
• Tagline: Think • Analyze • Achieve.
• Advanced AI, Offline AI, Mathematics, Computer Vision and voice assistant.
• Universal Stock Search: company information, news, available price/chart data and clearly labelled analysis.
• Game Prediction & Earning Analysis: historical outcomes, pattern/frequency review, probability estimates, uncertainty and risk analysis; never promise guaranteed wins or income.
• Automatic Update Center: app version checks, Android/OriginOS compatibility checks and safe user-approved installation.
• Project Memory: preserve decisions, completed work, pending work and resume instructions.

Privacy and cost rules
• Owner-only access; preserve existing PIN/device protection.
• Prefer free/public sources. No paid APIs or subscriptions without explicit owner approval.
• Screen capture must require Android permission; explain what is processed on-device.
• Never claim live market data, generative AI or predictions unless actually integrated and tested.

Development safeguards
• Preserve existing app data and signing identity.
• Do not uninstall the existing app as a routine update step.
• Verify every code change with GitHub Actions and record the build number, commit and test result.
• APK build success is not the same as physical-phone testing.
• Record package ID changes and their installation implications.

Resume checklist
1. Check the latest GitHub commit and successful APK build.
2. Review completed features and failing/pending tests.
3. Check current Android/OriginOS compatibility.
4. Confirm package ID and signing key continuity before an update.
5. Test the APK on the owner's phone before calling a release stable.

Latest known checkpoint when this journal was introduced
• Universal Search WebView implementation committed as 587e2ac87402f4584e371a26fc87aa3b5f9e4b9d.
• Build #83 succeeded; APK and source artifacts uploaded.
• Physical-phone installation and testing still pending.
• Approved stable release candidate target: 20 December 2026; launch target: 21 December 2026, conditional on testing.

Owner notes
Add new decisions, test results, dates and next steps below. This journal is stored on this device until exported as a backup.
"""
        val journal = prefs.getString(journalKey, null) ?: starterJournal
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(24))
            setBackgroundColor(Color.rgb(5, 10, 28))
        }
        root.addView(heading("PROJECT MEMORY", 23f))
        root.addView(body("Your project journal is saved locally on this device. Export a backup before changing phones or reinstalling the app."))
        val savedAt = prefs.getLong(savedAtKey, 0L)
        val savedLabel = TextView(this).apply {
            text = if (savedAt > 0L) {
                "Last saved: " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(savedAt))
            } else "Starter journal • Not saved yet"
            textSize = 12f
            setTextColor(Color.rgb(220, 184, 92))
            setPadding(dp(4), dp(6), dp(4), dp(10))
        }
        root.addView(savedLabel)
        val editor = EditText(this).apply {
            setText(journal)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            textSize = 14f
            gravity = Gravity.TOP or Gravity.START
            minLines = 18
            setPadding(dp(12), dp(12), dp(12), dp(12))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setBackgroundColor(Color.rgb(24, 35, 62))
        }
        root.addView(editor, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(420)
        ).apply { bottomMargin = dp(12) })
        root.addView(actionButton("SAVE PROJECT MEMORY") {
            val updated = editor.text.toString().trim()
            if (updated.isBlank()) {
                Toast.makeText(this, "Journal empty nahi ho sakta.", Toast.LENGTH_SHORT).show()
            } else {
                val now = System.currentTimeMillis()
                prefs.edit().putString(journalKey, updated).putLong(savedAtKey, now).apply()
                savedLabel.text = "Last saved: " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(now))
                Toast.makeText(this, "Project memory saved on this device.", Toast.LENGTH_LONG).show()
            }
        })

        root.addView(body("ENCRYPTED BACKUP • This protects the Project Memory journal only. Other app settings and game/stock history are not included yet. Use a separate recovery passphrase (minimum 12 characters), not your Owner PIN."))
        val backupPassphrase = EditText(this).apply {
            hint = "Recovery passphrase (12+ characters)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setBackgroundColor(Color.rgb(24, 35, 62))
        }
        root.addView(backupPassphrase)
        root.addView(actionButton("CREATE ENCRYPTED BACKUP / SHARE") {
            val textToBackup = editor.text.toString().trim()
            val password = backupPassphrase.text.toString().toCharArray()
            if (textToBackup.isBlank()) {
                password.fill(0.toChar())
                Toast.makeText(this, "Journal empty nahi ho sakta.", Toast.LENGTH_SHORT).show()
            } else if (password.size < 12) {
                password.fill(0.toChar())
                Toast.makeText(this, "Recovery passphrase kam se kam 12 characters ka rakhein.", Toast.LENGTH_LONG).show()
            } else {
                try {
                    val encryptedBackup = EncryptedJournalBackup.encrypt(textToBackup, password)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Vedant AI Intelligence Encrypted Project Memory Backup")
                        putExtra(Intent.EXTRA_TEXT, encryptedBackup)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Save encrypted project memory backup"))
                } catch (error: Exception) {
                    Toast.makeText(this, "Backup create nahi hua: ${error.message}", Toast.LENGTH_LONG).show()
                } finally {
                    password.fill(0.toChar())
                }
            }
        })

        root.addView(body("RESTORE: encrypted backup text paste karein aur wahi recovery passphrase enter karein. Decrypted text pehle editor mein preview hoga; SAVE PROJECT MEMORY dabaye bina current journal replace nahi hoga."))
        val restoreInput = EditText(this).apply {
            hint = "Paste encrypted backup (VAIJ1...)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            textSize = 12f
            gravity = Gravity.TOP or Gravity.START
            minLines = 4
            setPadding(dp(12), dp(12), dp(12), dp(12))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setBackgroundColor(Color.rgb(24, 35, 62))
        }
        root.addView(restoreInput)
        root.addView(actionButton("DECRYPT & PREVIEW RESTORE") {
            val password = backupPassphrase.text.toString().toCharArray()
            val encryptedText = restoreInput.text.toString().trim()
            if (password.size < 12 || encryptedText.isBlank()) {
                password.fill(0.toChar())
                Toast.makeText(this, "Backup text aur 12+ character recovery passphrase enter karein.", Toast.LENGTH_LONG).show()
            } else {
                try {
                    val restoredJournal = EncryptedJournalBackup.decrypt(encryptedText, password)
                    editor.setText(restoredJournal)
                    Toast.makeText(this, "Backup decrypt hua. Review karein, phir SAVE PROJECT MEMORY dabayein.", Toast.LENGTH_LONG).show()
                } catch (error: Exception) {
                    Toast.makeText(this, "Restore nahi hua. Passphrase ya backup check karein.", Toast.LENGTH_LONG).show()
                } finally {
                    password.fill(0.toChar())
                }
            }
        })
        root.addView(actionButton("BACK TO DASHBOARD", ::showDashboard))
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(5, 10, 28))
            addView(root)
        }
        setContentView(scroll)
    }

    private fun showVoiceAssistant() {
        val prompt = EditText(this).apply {
            hint = "Yahan apna sawaal type karein ya Speak dabayein"
            minLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            setTextColor(Color.BLACK)
        }
        val language = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Hindi (हिंदी)", "English (India)")
            )
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(TextView(this@MainActivity).apply {
                text = "Voice language"; setTextColor(Color.DKGRAY)
            })
            addView(language)
            addView(prompt)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Vedant Voice Assistant")
            .setMessage("Speak button dabakar sawaal boliye. Speech recognition Android ke installed speech service se hota hai; us service ki internet/privacy settings alag ho sakti hain.")
            .setView(panel)
            .setNegativeButton("Close", null)
            .setNeutralButton("🎙 Speak", null)
            .setPositiveButton("Ask", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val locale = if (language.selectedItemPosition == 0) "hi-IN" else "en-IN"
                startVoiceRecognition(prompt, locale)
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                answerVoiceQuestion(prompt.text.toString())
            }
        }
        dialog.show()
    }

    private fun startVoiceRecognition(target: EditText, language: String) {
        pendingVoicePrompt = target
        pendingVoiceLanguage = language
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), audioPermissionRequest)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Is device par speech recognition service available nahi hai.", Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).also { recognizer ->
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        Toast.makeText(this@MainActivity, "Ab boliye…", Toast.LENGTH_SHORT).show()
                    }
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onError(error: Int) {
                        Toast.makeText(this@MainActivity, "Voice samajh nahi aayi. Dobara Speak dabayein. Code: $error", Toast.LENGTH_LONG).show()
                    }
                    override fun onResults(results: Bundle?) {
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        if (spoken.isNotBlank()) {
                            target.setText(spoken)
                            answerVoiceQuestion(spoken)
                        } else {
                            Toast.makeText(this@MainActivity, "Koi speech text nahi mila.", Toast.LENGTH_LONG).show()
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                }
                recognizer.startListening(intent)
            }
        }.onFailure {
            Toast.makeText(this, it.message ?: "Voice recognition start nahi hua.", Toast.LENGTH_LONG).show()
        }
    }

    private fun answerVoiceQuestion(question: String) {
        val captured = if (::scanResult.isInitialized) scanResult.text?.toString().orEmpty() else ""
        val response = CoreAiEngine.respond(question, captured).fold(
            onSuccess = { r -> "${r.intent}\n\n${r.answer}" },
            onFailure = { it.message ?: "इस सवाल का जवाब नहीं बन पाया।" }
        )
        AlertDialog.Builder(this)
            .setTitle("Vedant AI Voice Response")
            .setMessage(response)
            .setNegativeButton("Close", null)
            .setPositiveButton("🔊 Speak Answer") { _, _ -> speakAnswer(response) }
            .show()
    }

    private fun speakAnswer(text: String) {
        val engine = textToSpeech
        if (engine == null) {
            Toast.makeText(this, "Text-to-speech abhi ready nahi hai.", Toast.LENGTH_LONG).show()
            return
        }
        val language = if (text.any { it in '\u0900'..'\u097F' }) Locale("hi", "IN") else Locale("en", "IN")
        val result = engine.setLanguage(language)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Toast.makeText(this, "Selected voice language phone mein installed nahi hai. TTS settings mein voice download karein.", Toast.LENGTH_LONG).show()
            return
        }
        engine.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "vedant-ai-answer")
    }

    private fun showCoreAiAssistant() {
        val prompt = EditText(this).apply {
            hint = "Ask in Hindi or English. Example: summarize screen / calculate mean 10, 20, 30"
            minLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            setTextColor(Color.BLACK)
        }
        AlertDialog.Builder(this)
            .setTitle("Vedant Core AI • Offline")
            .setMessage("यह local rule-based assistant है। यह captured OCR text और existing offline modules का उपयोग करता है। कोई data internet पर नहीं भेजा जाता।")
            .setView(prompt)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Ask AI") { _, _ ->
                val captured = scanResult.text?.toString().orEmpty()
                val response = CoreAiEngine.respond(prompt.text.toString(), captured).fold(
                    onSuccess = { r -> "${r.intent}\n\n${r.answer}" },
                    onFailure = { it.message ?: "इस सवाल का जवाब नहीं बन पाया।" }
                )
                AlertDialog.Builder(this)
                    .setTitle("Vedant AI Response")
                    .setMessage(response)
                    .setPositiveButton("OK", null)
                    .show()
            }
            .show()
    }

    private fun showOfflineScreenAnalysis() {
        val capturedText = scanResult.text?.toString().orEmpty()
        val report = OfflineScreenAnalysisEngine.analyze(capturedText)
        val message = report.fold(
            onSuccess = { r ->
                "Category: ${r.category}\nWord count: ${r.wordCount}\n\n" +
                    r.findings.joinToString("\n") + "\n\nNote: ${r.caution}"
            },
            onFailure = { it.message ?: "Analysis could not be completed." }
        )
        AlertDialog.Builder(this)
            .setTitle("Offline Screen Analysis")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showUniversalSearch() {
        val input = EditText(this).apply {
            hint = "Search stock, company, news or any topic..."
            setTextColor(Color.BLACK)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            setSingleLine(true)
        }
        val category = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Web", "News", "Stocks & Markets", "Company")
            )
        }
        val provider = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Google", "Bing", "DuckDuckGo")
            )
        }
        val webView = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
        }
        var currentSearchUrl: String? = null
        val searchButton = Button(this).apply {
            text = "Search"
            isAllCaps = false
            setOnClickListener {
                try {
                    val selectedProvider = UniversalSearchEngine.Provider.values()[provider.selectedItemPosition]
                    val selectedCategory = UniversalSearchEngine.Category.values()[category.selectedItemPosition]
                    val url = UniversalSearchEngine.buildUrl(input.text.toString(), selectedProvider, selectedCategory)
                    currentSearchUrl = url
                    webView.loadUrl(url)
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, e.message ?: "Search could not be opened.", Toast.LENGTH_LONG).show()
                }
            }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), 0)
            addView(input)
            addView(TextView(this@MainActivity).apply {
                text = "Search category"
                setTextColor(Color.DKGRAY)
            })
            addView(category)
            addView(TextView(this@MainActivity).apply {
                text = "Search provider"
                setTextColor(Color.DKGRAY)
            })
            addView(provider)
            addView(searchButton)
            addView(webView, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(390)
            ))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Vedant Smart Search")
            .setMessage("Search results load inside the app. Google/Bing/DuckDuckGo provide the web results; verified live market prices and AI-generated stock reports are not yet integrated.")
            .setView(panel)
            .setNegativeButton("Close", null)
            .setNeutralButton("Open in browser", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                currentSearchUrl?.let { url ->
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } ?: Toast.makeText(this, "Pehle search karein.", Toast.LENGTH_SHORT).show()
            }
            dialog.window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.96f).toInt(),
                (resources.displayMetrics.heightPixels * 0.88f).toInt()
            )
        }
        dialog.setOnDismissListener {
            webView.stopLoading()
            webView.destroy()
        }
        dialog.show()
    }

    private fun showMathAnalysis() {
        val input = EditText(this).apply {
            hint = "factorial 5 | 52 choose 5 | probability 1 out of 6 | expected value 0.5 2 100 | or 10, 20, 30"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(Color.BLACK)
            minLines = 2
        }
        AlertDialog.Builder(this)
            .setTitle("Vedant Mathematics AI")
            .setMessage(
                "Offline calculations: factorial, combinations, permutations, probability, decimal odds, expected value, plus number statistics.\n\n" +
                    "Game maths gives theoretical calculations only; it cannot know or guarantee the next random result."
            )
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Calculate") { _, _ ->
                val query = input.text.toString().trim()
                val aiResult = CoreAiEngine.respond(query).getOrNull()
                val message = if (aiResult != null && aiResult.intent != "Question not recognised") {
                    aiResult.answer
                } else {
                    MathAnalysisEngine.analyze(query).fold(
                        onSuccess = { s ->
                            "Count: ${s.count}\nSum: ${s.sum}\nMean: ${s.mean}\nMedian: ${s.median}\nMin: ${s.minimum}\nMax: ${s.maximum}\nRange: ${s.range}\nStd. deviation: ${s.populationStdDev}"
                        },
                        onFailure = { it.message ?: "Input check karein. Example: factorial 5 or 10, 20, 30." }
                    )
                }
                AlertDialog.Builder(this)
                    .setTitle("Mathematics AI Result")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show()
            }
            .show()
    }



    private fun showPhysicsAnalysis() {
        val input = EditText(this).apply {
            hint = "force 10 2 | speed 100 10 | kinetic energy 2 5 | pressure 100 2"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(Color.BLACK)
            minLines = 2
        }
        AlertDialog.Builder(this)
            .setTitle("Vedant Physics AI")
            .setMessage("Offline SI-unit calculations. Examples:\nforce mass_kg acceleration_mps2\nspeed distance_metres time_seconds\nwork force_newtons distance_metres\nkinetic energy mass_kg velocity_mps\npotential energy mass_kg height_metres\npower work_joules time_seconds\ndensity mass_kg volume_m3\npressure force_newtons area_m2")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Calculate") { _, _ ->
                val response = CoreAiEngine.respond(input.text.toString().trim()).getOrNull()
                AlertDialog.Builder(this)
                    .setTitle(response?.intent ?: "Physics AI")
                    .setMessage(response?.answer ?: "Input check karein. Example: force 10 2")
                    .setPositiveButton("OK", null)
                    .show()
            }
            .show()
    }

    private fun showChemistryAnalysis() {
        val input = EditText(this).apply {
            hint = "molar mass H2O | moles 18 18.015 | molarity 1 0.5 | dilution 2 25 100"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(Color.BLACK)
            minLines = 2
        }
        AlertDialog.Builder(this)
            .setTitle("Vedant Chemistry AI")
            .setMessage("Offline chemistry calculations. Examples:\nmolar mass H2O\nmoles mass_grams molar_mass_g_per_mol\nmolarity moles volume_litres\ndilution C1 V1_ml V2_ml\ngas pressure moles temperature_kelvin volume_m3\nFormula table supports common elements and nested brackets. Unsupported atomic masses are reported.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Calculate") { _, _ ->
                val response = CoreAiEngine.respond(input.text.toString().trim()).getOrNull()
                AlertDialog.Builder(this)
                    .setTitle(response?.intent ?: "Chemistry AI")
                    .setMessage(response?.answer ?: "Input check karein. Example: molar mass H2O")
                    .setPositiveButton("OK", null)
                    .show()
            }
            .show()
    }


    private fun showLogicAnalysis() {
        val input = EditText(this).apply {
            hint = "compare 10 > 5 | and true false | trend 1 2 3 2"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(Color.BLACK)
            minLines = 2
        }
        AlertDialog.Builder(this)
            .setTitle("Vedant Logic AI")
            .setMessage("Examples:\ncompare 10 > 5\nand true false\nor true false\nnot true\nxor true false\nimplies true false\ntrend 1 2 3 2\nSequence analysis describes observed values only; it does not predict independent game results.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Analyze") { _, _ ->
                val response = CoreAiEngine.respond(input.text.toString().trim()).getOrNull()
                AlertDialog.Builder(this)
                    .setTitle(response?.intent ?: "Logic AI")
                    .setMessage(response?.answer ?: "Input check karein.")
                    .setPositiveButton("OK", null)
                    .show()
            }
            .show()
    }

    private fun showStockPrediction() {
        val symbolInput = EditText(this).apply {
            hint = "Company name / NSE-BSE symbol (e.g. Reliance, TCS, INFY.NS)"
            setTextColor(Color.BLACK)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setSingleLine(true)
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), 0)
            addView(symbolInput)
        }
        AlertDialog.Builder(this)
            .setTitle("India Stock Research • NSE / BSE")
            .setMessage("Company ya ticker enter karein. Free public source se quote + 6-month daily OHLC history lekar trend, SMA, RSI, ATR, support/resistance calculate honge. Yeh research report hai, BUY/SELL guarantee nahi.")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Manual OHLC", null)
            .setPositiveButton("SEARCH & ANALYZE", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                        dialog.dismiss()
                        showStockOptionsAnalysis()
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val query = symbolInput.text.toString().trim()
                        if (query.isBlank()) {
                            symbolInput.error = "Company name ya symbol enter karein."
                            return@setOnClickListener
                        }
                        val progress = AlertDialog.Builder(this)
                            .setTitle("Stock data loading")
                            .setMessage("NSE/BSE symbol resolve aur historical data fetch ho raha hai…")
                            .setNegativeButton("Close", null)
                            .create()
                        progress.show()
                        Thread {
                            val result = runStockResearchWithRecovery(query)
                            runOnUiThread {
                                if (isFinishing || isDestroyed) return@runOnUiThread
                                progress.dismiss()
                                val report: String
                                val stockReport = result.getOrNull()
                                if (stockReport == null) {
                                    val failure = result.exceptionOrNull()
                                    report = "Stock analysis unavailable: " +
                                        (failure?.message ?: failure?.javaClass?.simpleName ?: "Unknown error") +
                                        "\n\nInternet/source access check karein. Company symbol exchange suffix ke saath try karein, jaise TCS.NS ya TCS.BO. No paid API used."
                                } else {
                                    val marketEpoch = stockReport.marketTimeEpochSeconds
                                    val time = if (marketEpoch != null) {
                                        java.text.DateFormat.getDateTimeInstance().format(java.util.Date(marketEpoch * 1000L))
                                    } else {
                                        "Source timestamp unavailable"
                                    }
                                    val dayChange = stockReport.dayChangePercent
                                    val pct = if (dayChange != null) {
                                        String.format(java.util.Locale.US, "%+.2f%%", dayChange)
                                    } else {
                                        "Unavailable"
                                    }
                                    val t = stockReport.technical
                                    report = stockReport.companyName + " (" + stockReport.symbol + ")" +
                                        "\nExchange: " + stockReport.exchange +
                                        "\nPrice: " + (stockReport.currentPrice?.toString() ?: "N/A") + " " + stockReport.currency +
                                        "\nDay change: " + pct +
                                        "\nMarket timestamp: " + time +
                                        "\n\n6-MONTH TECHNICAL REVIEW" +
                                        "\nCandles: " + t.candlesUsed +
                                        "\nTrend: " + t.trend +
                                        "\nSMA20: " + (t.sma20?.toString() ?: "N/A") +
                                        "\nSMA50: " + (t.sma50?.toString() ?: "N/A") +
                                        "\nRSI14: " + (t.rsi14?.toString() ?: "N/A") +
                                        "\nATR14: " + (t.averageTrueRange14?.toString() ?: "N/A") +
                                        "\nReturn over loaded history: " + (t.returnPercent?.toString() ?: "N/A") + "%" +
                                        "\nSupport estimate: " + t.supportEstimate +
                                        "\nResistance estimate: " + t.resistanceEstimate +
                                        "\n\nTECHNICAL RULE SIGNAL: " + StockTechnicalSignalEngine.evaluate(t).label +
                                        "\nSignal basis: " + StockTechnicalSignalEngine.evaluate(t).reason +
                                        "\nSignal confidence: " + StockTechnicalSignalEngine.evaluate(t).confidence +
                                        "\n\nSource: " + stockReport.source +
                                        "\n" + stockReport.dataNote +
                                        "\n" + t.riskNote
                                }
                                AlertDialog.Builder(this)
                                    .setTitle("Vedant AI • Stock Analysis")
                                    .setMessage(report)
                                    .setPositiveButton("OK", null)
                                    .show()
                            }
                        }.start()
                        dialog.dismiss()
                    }
                }
                dialog.show()
            }
    }

    /**
     * Bounded runtime recovery for public stock research network jobs.
     * Input/validation errors are not retried; transient network/source failures
     * receive at most one retry. No blind data mutation or hidden repair occurs.
     */
    private fun runStockResearchWithRecovery(query: String): Result<StockSymbolResearchEngine.Report> {
        val recovery = RuntimeRecoveryEngine.execute(
            policy = RuntimeRecoveryEngine.Policy(maxAttempts = 2, initialBackoffMillis = 250L, maxBackoffMillis = 250L),
            operation = { StockSymbolResearchEngine.research(query).getOrThrow() },
            classify = { error ->
                if (error is java.io.IOException) RuntimeRecoveryEngine.FailureKind.TRANSIENT
                else RuntimeRecoveryEngine.FailureKind.FATAL
            },
            backoff = { delay -> Thread.sleep(delay) }
        )
        val report = recovery.value
        return if (recovery.succeeded && report != null) Result.success(report)
        else Result.failure(IllegalStateException(
            "Stock research stopped safely after ${recovery.attempts} attempt(s): ${recovery.failureType ?: "unavailable"}"
        ))
    }

    /** Bounded retry for stock discovery; source failures remain visible to the owner. */
    private fun runStockDiscoveryWithRecovery(): Result<AutonomousStockDiscoveryEngine.ScanReport> {
        val recovery = RuntimeRecoveryEngine.execute(
            policy = RuntimeRecoveryEngine.Policy(maxAttempts = 2, initialBackoffMillis = 250L, maxBackoffMillis = 250L),
            operation = { AutonomousStockDiscoveryEngine.discover().getOrThrow() },
            classify = { error ->
                if (error is java.io.IOException) RuntimeRecoveryEngine.FailureKind.TRANSIENT
                else RuntimeRecoveryEngine.FailureKind.FATAL
            },
            backoff = { delay -> Thread.sleep(delay) }
        )
        val report = recovery.value
        return if (recovery.succeeded && report != null) Result.success(report)
        else Result.failure(IllegalStateException(
            "Stock discovery stopped safely after ${recovery.attempts} attempt(s): ${recovery.failureType ?: "unavailable"}"
        ))
    }

    /** Automatic public-market discovery; all candidates remain WAIT until validated. */
    private fun showAutonomousStockDiscovery() {
        val progress = AlertDialog.Builder(this)
            .setTitle("Automatic Stock Discovery")
            .setMessage("Public market lists scan ho rahi hain…")
            .setNegativeButton("Close", null)
            .create()
        progress.show()
        Thread {
            val result = runStockDiscoveryWithRecovery()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                progress.dismiss()
                val message = result.fold(
                    onSuccess = { report ->
                        val rows = report.candidates.take(30).mapIndexed { index, item ->
                            val change = item.changePercent?.let { String.format(java.util.Locale.US, "%+.2f%%", it) } ?: "change n/a"
                            val price = item.price?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "price n/a"
                            "${index + 1}. ${item.symbol} • ${item.name}\n   $price • $change • ${item.group.name.replace('_', ' ')}\n   Decision: WAIT\n   ${item.technicalSummary}"
                        }
                        buildString {
                            append("Candidates found: ").append(report.candidates.size)
                            append("\nScanned: ").append(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(report.scannedAtEpochMillis)))
                            append("\n\n").append(if (rows.isEmpty()) "No candidates returned by the public source." else rows.joinToString("\n\n"))
                            if (report.warnings.isNotEmpty()) append("\n\nSource warnings:\n").append(report.warnings.joinToString("\n"))
                            append("\n\nSource: ").append(report.sourceNote)
                            append("\n\nIMPORTANT: India region (region=IN) is requested, but verify every result's exchange and NSE/BSE symbol. Only the first 8 candidates receive daily OHLC technical review; remaining rows are discovery-only. News validation and a validated BUY/SELL model are not connected. Treat every row as research only; decision remains WAIT.")
                        }
                    },
                    onFailure = { "Stock discovery failed: ${it.message ?: it.javaClass.simpleName}\n\nCheck internet connection or try later. No paid API was used." }
                )
                AlertDialog.Builder(this).setTitle("Auto Stock Discovery • Research List")
                    .setMessage(message).setPositiveButton("OK", null).show()
            }
        }.start()
    }

    private fun showBettingScreenOcrReview() {
        val raw = prefs.getString("latest_ocr_text", scanResult.text?.toString().orEmpty()).orEmpty()
        val parsed = BettingScreenParser.parse(raw)
        if (parsed.isFailure) {
            AlertDialog.Builder(this).setTitle("Betting Screen OCR Review")
                .setMessage(parsed.exceptionOrNull()?.message ?: "OCR text is not available.")
                .setPositiveButton("OK", null).show()
            return
        }
        val result = parsed.getOrThrow()
        val matchInput = EditText(this).apply {
            hint = "Verify match / teams manually"
            setText(result.matchCandidates.joinToString(" | "))
            setTextColor(Color.BLACK)
        }
        val oddsInput = EditText(this).apply {
            hint = "Verified format: TEAM=2.10; OPPONENT=1.85"
            setText(result.decimalOddsCandidates.joinToString("; ") { "ODD=${it}" })
            setTextColor(Color.BLACK)
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(TextView(this@MainActivity).apply {
                text = "Detected match candidates (edit after checking Chrome)"
                setTextColor(Color.DKGRAY)
            })
            addView(matchInput)
            addView(TextView(this@MainActivity).apply {
                text = "Detected decimal odds (assign each odd to the correct team/market yourself)"
                setTextColor(Color.DKGRAY)
            })
            addView(oddsInput)
        }
        AlertDialog.Builder(this)
            .setTitle("Verify Betting Screen Details")
            .setMessage("OCR candidates only — they may be wrong or belong to different markets. Check the original Chrome screen before saving. No automatic bet placement.")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("VERIFY & OPEN ANALYSIS") { _, _ ->
                val verifiedOdds = oddsInput.text.toString().trim()
                prefs.edit()
                    .putString("betting_ocr_verified_match", matchInput.text.toString().trim())
                    .putString("betting_ocr_verified_odds", verifiedOdds)
                    .apply()
                Toast.makeText(this, "Reviewed details saved locally. Confirm odds again in the analysis screen.", Toast.LENGTH_LONG).show()
                showBettingPrediction()
            }
            .show()
    }

    private fun showPredictionLearningCenter() {
        val options = arrayOf("TEACH AI A RULE", "SAVE EVIDENCE-BASED FORECAST", "RECORD VERIFIED ACTUAL RESULT", "VIEW LEARNING & CONFIDENCE")
        AlertDialog.Builder(this)
            .setTitle("Vedant AI • Learning Center")
            .setMessage("Aapke rules aur evidence encrypted local memory mein save honge. Sirf owner-verified actual results accuracy mein count honge. Yeh system abhi rules ko store/evaluate karta hai; automatic rule interpretation aur proven predictive edge alag testing maangte hain.")
            .setItems(options) { _, choice ->
                when (choice) {
                    0 -> showTeachPredictionRule()
                    1 -> showSaveLearningForecast()
                    2 -> showSettleLearningForecast()
                    3 -> showPredictionLearningSummary()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showTeachPredictionRule() {
        val category = EditText(this).apply { hint = "Category / game / stock"; setTextColor(Color.BLACK) }
        val condition = EditText(this).apply { hint = "Rule condition: what should AI observe?"; setTextColor(Color.BLACK) }
        val action = EditText(this).apply { hint = "Expected analysis / next action"; setTextColor(Color.BLACK) }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(category); addView(condition); addView(action)
        }
        AlertDialog.Builder(this).setTitle("Teach Vedant AI a Rule")
            .setMessage("Rule ko clear condition aur expected action mein likhein. Abhi AI ise save karega; bina backtest ke ise proven signal nahi maanega.")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("SAVE RULE") { _, _ ->
                val result = runCatching {
                    val key = "prediction_learning_rules_v1"
                    val current = PredictionLearningEngine.decodeRules(prefs.getString(key, "").orEmpty())
                    val updated = PredictionLearningEngine.addRule(
                        current, category.text.toString(), condition.text.toString(),
                        action.text.toString(), System.currentTimeMillis()
                    )
                    check(prefs.edit().putString(key, PredictionLearningEngine.encodeRules(updated)).commit()) {
                        "Encrypted rule memory save nahi ho paayi."
                    }
                    updated.size
                }
                Toast.makeText(this, result.fold({ "Rule saved in encrypted memory. Total: $it" }, { it.message ?: "Rule save failed." }), Toast.LENGTH_LONG).show()
            }.show()
    }

    private fun showSaveLearningForecast() {
        val category = EditText(this).apply { hint = "Category (e.g. Baccarat / NIFTY)"; setTextColor(Color.BLACK) }
        val evidence = EditText(this).apply { hint = "Live screen / input evidence snapshot"; setTextColor(Color.BLACK); minLines = 2 }
        val forecast = EditText(this).apply { hint = "AI prediction / next move (or WAIT)"; setTextColor(Color.BLACK) }
        val confidence = EditText(this).apply { hint = "Confidence 0–100 (optional)"; inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL; setTextColor(Color.BLACK) }
        val source = EditText(this).apply { hint = "Source (OCR / manual / public data)"; setTextColor(Color.BLACK) }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(category); addView(evidence); addView(forecast); addView(confidence); addView(source)
        }
        AlertDialog.Builder(this).setTitle("Save Prediction + Evidence")
            .setMessage("Confidence estimate hai, guarantee nahi. Evidence aur source bhi save honge.")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("SAVE FORECAST") { _, _ ->
                val result = runCatching {
                    val key = "prediction_learning_forecasts_v1"
                    val current = PredictionLearningEngine.decodeForecasts(prefs.getString(key, "").orEmpty())
                    val rules = PredictionLearningEngine.decodeRules(prefs.getString("prediction_learning_rules_v1", "").orEmpty())
                    val confidenceValue = confidence.text.toString().trim().takeIf { it.isNotEmpty() }?.toDouble()
                    val updated = PredictionLearningEngine.recordForecast(
                        current, category.text.toString(), evidence.text.toString(),
                        forecast.text.toString(), confidenceValue, source.text.toString(),
                        rules.filter { it.enabled && it.category.equals(category.text.toString().trim(), true) }.map { it.id },
                        System.currentTimeMillis()
                    )
                    check(prefs.edit().putString(key, PredictionLearningEngine.encodeForecasts(updated)).commit()) {
                        "Encrypted forecast memory save nahi ho paayi."
                    }
                    updated.size
                }
                Toast.makeText(this, result.fold({ "Evidence-based forecast saved. Total: $it" }, { it.message ?: "Forecast save failed." }), Toast.LENGTH_LONG).show()
                if (result.isSuccess) refreshFourWindowResult()
            }.show()
    }

    private fun showSettleLearningForecast() {
        val key = "prediction_learning_forecasts_v1"
        val entries = PredictionLearningEngine.decodeForecasts(prefs.getString(key, "").orEmpty())
        val pending = entries.filter { !it.isSettled }
        if (pending.isEmpty()) {
            AlertDialog.Builder(this).setTitle("No Pending Learning Forecast")
                .setMessage("Pehle AI Learning Center mein forecast save karein.")
                .setPositiveButton("OK", null).show()
            return
        }
        val labels = pending.map { "${it.category} • ${it.forecast} • ID ${it.id}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Select Forecast")
            .setItems(labels) { _, index ->
                val chosen = pending[index]
                val actual = EditText(this).apply { hint = "Actual result"; setTextColor(Color.BLACK) }
                val reason = EditText(this).apply { hint = "If wrong: why? (optional)"; setTextColor(Color.BLACK) }
                val panel = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(24, 8, 24, 0)
                    addView(actual); addView(reason)
                }
                AlertDialog.Builder(this).setTitle("Verify Actual Result")
                    .setMessage("Forecast: ${chosen.forecast}\nOriginal source/result ko khud verify karke hi confirm karein.")
                    .setView(panel)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("I VERIFIED — SAVE") { _, _ ->
                        val result = runCatching {
                            val latest = PredictionLearningEngine.decodeForecasts(prefs.getString(key, "").orEmpty())
                            val updated = PredictionLearningEngine.settle(
                                latest, chosen.id, actual.text.toString(), true,
                                reason.text.toString(), System.currentTimeMillis()
                            )
                            check(prefs.edit().putString(key, PredictionLearningEngine.encodeForecasts(updated)).commit()) {
                                "Encrypted actual-result memory save nahi ho paayi."
                            }
                            PredictionLearningEngine.summary(updated)
                        }
                        val message = result.fold(
                            { "Verified results: ${it.verifiedSettled}\nCorrect: ${it.correct}\nAccuracy: ${it.accuracyPercent?.let { v -> String.format(java.util.Locale.US, "%.1f%%", v) } ?: "N/A"}" },
                            { it.message ?: "Result save failed." }
                        )
                        AlertDialog.Builder(this).setTitle("Learning Result").setMessage(message)
                            .setPositiveButton("OK", null).show()
                    }.show()
            }.setNegativeButton("Close", null).show()
    }

    private fun showPredictionLearningSummary() {
        val rules = PredictionLearningEngine.decodeRules(prefs.getString("prediction_learning_rules_v1", "").orEmpty())
        val forecasts = PredictionLearningEngine.decodeForecasts(prefs.getString("prediction_learning_forecasts_v1", "").orEmpty())
        val summary = PredictionLearningEngine.summary(forecasts)
        val ruleText = rules.takeLast(12).joinToString("\\n") {
            "${it.category}: ${it.condition} → ${it.action} • Backtest ${it.testedCases} • ${it.testedAccuracyPercent?.let { v -> String.format(java.util.Locale.US, "%.1f%%", v) } ?: "Not tested"}"
        }
        val calibration = summary.calibration.joinToString("\\n") {
            "${it.label}: n=${it.count}, avg confidence ${String.format(java.util.Locale.US, "%.1f%%", it.averageConfidencePercent)}, observed accuracy ${String.format(java.util.Locale.US, "%.1f%%", it.observedAccuracyPercent)}"
        }
        val message = "RULES SAVED: ${rules.size}\nFORECASTS: ${summary.totalForecasts}\nOWNER-VERIFIED RESULTS: ${summary.verifiedSettled}\nCORRECT: ${summary.correct}\nACCURACY: ${summary.accuracyPercent?.let { String.format(java.util.Locale.US, "%.1f%%", it) } ?: "N/A"}\nUNVERIFIED RESULTS (excluded): ${summary.unverifiedSettled}\nPENDING: ${summary.pending}\n\nCONFIDENCE CALIBRATION\n${calibration.ifBlank { "Not enough verified forecasts with confidence yet." }}\n\nUSER RULES\n${ruleText.ifBlank { "No rules taught yet." }}\n\nAccuracy is descriptive, not a guarantee. Random outcomes cannot be learned into certainty."
        AlertDialog.Builder(this).setTitle("AI Learning & Accuracy").setMessage(message)
            .setPositiveButton("OK", null).show()
    }

    private fun showPredictionResultTracker() {
        fun load(): List<PredictionResultTracker.Entry> =
            PredictionResultTracker.decode(prefs.getString("prediction_result_ledger_v1", "").orEmpty())
        fun save(entries: List<PredictionResultTracker.Entry>) {
            prefs.edit().putString("prediction_result_ledger_v1", PredictionResultTracker.encode(entries)).apply()
        }
        fun report(): String {
            val entries = load()
            val summary = PredictionResultTracker.summary(entries)
            val recent = entries.takeLast(8).asReversed().joinToString("\n\n") { entry ->
                val state = PredictionResultTracker.outcomeLabel(entry)
                val forecastTime = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(entry.createdAt))
                val resultTime = if (entry.isSettled && entry.settledAt > 0L) {
                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(entry.settledAt))
                } else "Awaiting result"
                "${entry.category} • $state\nForecast: ${entry.forecast}\nActual: ${entry.actual.ifBlank { "Pending" }}\nSaved: $forecastTime • Settled: $resultTime"
            }
            val byCategory = PredictionResultTracker.categorySummaries(entries).joinToString("\n") { item ->
                val accuracy = item.accuracyPercent?.let { String.format(java.util.Locale.US, "%.1f%%", it) } ?: "N/A"
                "${item.category}: ${item.correct}/${item.settled} correct • $accuracy • ${item.total} saved"
            }
            return "OVERALL\nSaved forecasts: ${summary.total}\nSettled results: ${summary.settled}\nCorrect matches: ${summary.correct}\nAccuracy: ${summary.accuracyPercent?.let { String.format(java.util.Locale.US, "%.1f%%", it) } ?: "N/A — no settled results"}\n\nACCURACY BY GAME / CATEGORY\n${byCategory.ifBlank { "No category data yet." }}\n\nLATEST FORECAST VS ACTUAL\n${recent.ifBlank { "No forecasts saved yet." }}\n\nCORRECT/INCORRECT uses exact case-insensitive label matching. Pending forecasts are excluded from accuracy. Results are owner-entered and not independently verified."
        }
        val categoryInput = EditText(this).apply {
            hint = "Game/category (e.g. Baccarat, Sports, Roulette)"
            setTextColor(Color.BLACK)
        }
        val forecastInput = EditText(this).apply {
            hint = "Your forecast label (e.g. PLAYER / HOME_WIN)"
            setTextColor(Color.BLACK)
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(categoryInput)
            addView(forecastInput)
        }
        AlertDialog.Builder(this)
            .setTitle("Save Forecast • Prediction Ledger")
            .setMessage("Pehle apna estimate save karein. Isse automatic winning prediction generate nahi hoti; yeh forecast ko baad ke actual result se compare karta hai.")
            .setView(panel)
            .setNegativeButton("Close", null)
            .setNeutralButton("VIEW ACCURACY", null)
            .setPositiveButton("SAVE FORECAST", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val result = runCatching {
                            val updated = PredictionResultTracker.add(
                                load(), categoryInput.text.toString(), forecastInput.text.toString(),
                                System.currentTimeMillis()
                            )
                            save(updated)
                        }
                        Toast.makeText(this, result.fold({ "Forecast saved locally." }, { it.message ?: "Could not save." }), Toast.LENGTH_LONG).show()
                        if (result.isSuccess) {
                            refreshFourWindowResult()
                            dialog.dismiss()
                        }
                    }
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                        AlertDialog.Builder(this).setTitle("Prediction Accuracy & Results")
                            .setMessage(report()).setPositiveButton("RECORD ACTUAL RESULT") { _, _ ->
                                showSettlePredictionResult()
                            }.setNegativeButton("Close", null).show()
                    }
                }
                dialog.show()
            }
    }

    private fun showSettlePredictionResult() {
        val entries = PredictionResultTracker.decode(
            prefs.getString("prediction_result_ledger_v1", "").orEmpty()
        )
        val pending = entries.filter { !it.isSettled }
        if (pending.isEmpty()) {
            AlertDialog.Builder(this).setTitle("No Pending Forecast")
                .setMessage("Pehle PREDICTION & RESULT panel mein forecast save karein.")
                .setPositiveButton("OK", null).show()
            return
        }
        val labels = pending.mapIndexed { index, entry ->
            "${index + 1}. ${entry.category} | ${entry.forecast} | ID ${entry.id}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Choose Forecast to Settle")
            .setMessage("Jis forecast ka actual result mil gaya hai, wahi select karein.")
            .setItems(labels) { _, selected ->
                val chosen = pending[selected]
                val actualInput = EditText(this).apply {
                    hint = "Actual outcome label (same format as forecast)"
                    setTextColor(Color.BLACK)
                }
                val dialog = AlertDialog.Builder(this)
                    .setTitle("Record Actual Result")
                    .setMessage("Selected: ${chosen.category} • Forecast: ${chosen.forecast}\nOriginal game screen par result verify karke enter karein. OCR candidate sirf aapki confirmation ke baad use hoga.")
                    .setView(actualInput)
                    .setNeutralButton("READ SCREEN OCR", null)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("SAVE RESULT") { _, _ ->
                        val result = runCatching {
                            val latest = PredictionResultTracker.decode(
                                prefs.getString("prediction_result_ledger_v1", "").orEmpty()
                            )
                            val updated = PredictionResultTracker.settleById(
                                latest, chosen.id, actualInput.text.toString(), System.currentTimeMillis()
                            )
                            prefs.edit().putString(
                                "prediction_result_ledger_v1", PredictionResultTracker.encode(updated)
                            ).apply()
                            PredictionResultTracker.summary(updated)
                        }
                        if (result.isSuccess) refreshFourWindowResult()
                        val message = result.fold(
                            { "Result saved.\nSettled: ${it.settled}\nCorrect: ${it.correct}\nAccuracy: ${it.accuracyPercent?.let { v -> String.format(java.util.Locale.US, "%.1f%%", v) } ?: "N/A"}" },
                            { it.message ?: "Result could not be saved." }
                        )
                        AlertDialog.Builder(this).setTitle("Result & Accuracy")
                            .setMessage(message).setPositiveButton("OK", null).show()
                    }
                    .create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                        val capturedAt = SecurePrefs.open(this).getLong("latest_ocr_timestamp", 0L)
                        val currentOcr = scanResult.text?.toString().orEmpty()
                        val ageMs = System.currentTimeMillis() - capturedAt
                        if (!ScreenCaptureService.isRunning) {
                            Toast.makeText(this, "Screen scanner OFF hai. Fresh screen capture start karein.", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        if (currentOcr.isBlank() || capturedAt <= 0L || ageMs !in 0L..10_000L) {
                            Toast.makeText(this, "Fresh OCR nahi mila. Current game screen par scan complete hone dein.", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        // Andar-Bahar needs its own card/Joker rule parser; never
                        // use a generic WINNER label to settle this game's result.
                        if (GameRoundScreenParser.parse(currentOcr)?.game == "ANDAR BAHAR") {
                            AndarBaharScreenParser.parseExplicitRoundCandidate(currentOcr).fold(
                                onSuccess = { candidate ->
                                    if (candidate == null) {
                                        Toast.makeText(this, "Andar-Bahar: Joker match OCR mein nahi mila. Result manually verify karein.", Toast.LENGTH_LONG).show()
                                    } else {
                                        actualInput.setText(candidate.winnerSide)
                                        Toast.makeText(
                                            this,
                                            "Andar-Bahar candidate: ${candidate.winnerSide} • Joker ${candidate.matchingCard}. Screen verify karke hi SAVE karein.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                },
                                onFailure = { error ->
                                    Toast.makeText(this, error.message ?: "Andar-Bahar OCR fields unclear.", Toast.LENGTH_LONG).show()
                                }
                            )
                            return@setOnClickListener
                        }
                        val parsed = ScreenResultCandidateParser.parse(currentOcr)
                        parsed.fold(
                            onSuccess = { result ->
                                when (result.candidates.size) {
                                    0 -> Toast.makeText(this, "OCR mein explicit Result/Winner label nahi mila. Actual result manually enter karein.", Toast.LENGTH_LONG).show()
                                    1 -> {
                                        actualInput.setText(result.candidates.first())
                                        Toast.makeText(this, "OCR candidate filled. Original screen se verify karke SAVE karein.", Toast.LENGTH_LONG).show()
                                    }
                                    else -> AlertDialog.Builder(this)
                                        .setTitle("Choose OCR Result Candidate")
                                        .setItems(result.candidates.toTypedArray()) { _, index ->
                                            actualInput.setText(result.candidates[index])
                                            Toast.makeText(this, "Candidate filled. Verify before saving.", Toast.LENGTH_LONG).show()
                                        }
                                        .setNegativeButton("Cancel", null).show()
                                }
                            },
                            onFailure = { error ->
                                Toast.makeText(this, error.message ?: "OCR result unavailable.", Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                }
                dialog.show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showBettingPrediction() {
        showUniversalGameAnalysis(
            UniversalGameAnalysisEngine.Category.OTHER,
            "All Betting & Game Analysis",
            "Select any supported game category — sports, Andar Bahar, Teen Patti, Poker, Roulette, Baccarat, Blackjack, Dragon Tiger, Crash, Slots, Dice, Keno, Bingo and more. Enter verified historical outcomes and optional odds. The report shows descriptive frequencies and market-implied estimates only; it does not guarantee a winning result or recommend placing a bet."
        )
    }

    private fun showLotteryPrediction() {
        showUniversalGameAnalysis(
            UniversalGameAnalysisEngine.Category.NUMBER,
            "Lottery History & Probability Review",
            "Enter verified past draw results oldest-to-newest. This screen reports historical frequencies only. Lottery draws are designed to be random; past numbers cannot reliably predict the next draw. No winning-number prediction is generated."
        )
    }

    private fun gameHistoryHint(category: UniversalGameAnalysisEngine.Category): String = when (category) {
        UniversalGameAnalysisEngine.Category.ANDAR_BAHAR -> "Example: ANDAR, BAHAR, ANDAR, BAHAR"
        UniversalGameAnalysisEngine.Category.ROULETTE, UniversalGameAnalysisEngine.Category.WHEEL -> "Example: RED, BLACK, ZERO, RED"
        UniversalGameAnalysisEngine.Category.BACCARAT -> "Example: PLAYER, BANKER, TIE"
        UniversalGameAnalysisEngine.Category.BLACKJACK -> "Example: WIN, LOSS, PUSH, BLACKJACK"
        UniversalGameAnalysisEngine.Category.POKER, UniversalGameAnalysisEngine.Category.VIDEO_POKER -> "Example: WIN, LOSS, FOLD, PUSH (same game format)"
        UniversalGameAnalysisEngine.Category.TEEN_PATTI -> "Example: PLAYER_WIN, DEALER_WIN, TIE"
        UniversalGameAnalysisEngine.Category.DRAGON_TIGER -> "Example: DRAGON, TIGER, TIE"
        UniversalGameAnalysisEngine.Category.SLOTS -> "Enter the exact symbol combination or payout class for each spin"
        UniversalGameAnalysisEngine.Category.DICE -> "Example: SUM_7, SUM_8, TRIPLE (keep one result format)"
        UniversalGameAnalysisEngine.Category.KENO, UniversalGameAnalysisEngine.Category.NUMBER -> "Enter each draw consistently, e.g. 03-11-18-24"
        UniversalGameAnalysisEngine.Category.BINGO -> "Enter each draw/result using the same format"
        UniversalGameAnalysisEngine.Category.PAI_GOW -> "Example: PLAYER_WIN, BANKER_WIN, PUSH"
        UniversalGameAnalysisEngine.Category.CRASH, UniversalGameAnalysisEngine.Category.CRASH_GAME -> "Enter multiplier bands consistently: BELOW_2X, 2_TO_5X, ABOVE_5X"
        UniversalGameAnalysisEngine.Category.SPORTS -> "Example: HOME_WIN, DRAW, AWAY_WIN"
        else -> "Oldest to newest: enter one result per line or comma, e.g. A, B, A"
    }

    private fun gameOddsHint(category: UniversalGameAnalysisEngine.Category): String = when (category) {
        UniversalGameAnalysisEngine.Category.SPORTS -> "Optional odds: HOME_WIN=2.10; DRAW=3.20; AWAY_WIN=3.50"
        else -> "Optional decimal odds: LABEL=2.10; OTHER_LABEL=1.90"
    }

    private fun showGameDirectory() {
        val packs = GameRulesVerificationEngine.catalog()
        val labels = packs.map { pack ->
            val status = if (pack.ruleStatus == GameRulesVerificationEngine.RuleStatus.CORE_RULE_AVAILABLE)
                "RULE BASELINE • LIVE NOT READY" else "RULES REQUIRED • LIVE LOCKED"
            pack.displayName + " • " + status
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Universal Game Directory • " + packs.size + " game families")
            .setMessage("All listed games share the same safety and verification framework, but each game needs its own exact provider/variant rules and outcome parser. Listing a game does not mean its live predictor is complete.")
            .setItems(labels) { _, which ->
                val pack = packs[which]
                val pipelineStatus = if (pack.gameId == "andar_bahar") {
                    "1. LISTED: PASS" +
                    "\n2. RULES MAPPED: CORE BASELINE ONLY — exact provider/table variant still needs owner confirmation" +
                    "\n3. PARSER READY: parser foundation exists; provider-specific live OCR validation is pending" +
                    "\n4. ACTUAL RESULT VERIFIED: NOT YET" +
                    "\n5. PREDICTION TESTED: NOT YET — historical estimates are not a validated forecast" +
                    "\n6. LIVE READY: LOCKED"
                } else {
                    "1. LISTED: PASS" +
                    "\n2. RULES MAPPED: PROVIDER / VARIANT RULES REQUIRED" +
                    "\n3. PARSER READY: NOT IMPLEMENTED / VERIFIED" +
                    "\n4. ACTUAL RESULT VERIFIED: NOT YET" +
                    "\n5. PREDICTION TESTED: NOT YET" +
                    "\n6. LIVE READY: LOCKED"
                }
                val status = if (pack.ruleStatus == GameRulesVerificationEngine.RuleStatus.CORE_RULE_AVAILABLE)
                    "Core mathematical rules are documented, but exact provider/table rules, live card extraction, result verification and prediction validation remain outstanding."
                else
                    "Provider-specific rules, scoring, tie handling, payout, outcome parser, actual-result verification and prediction tests are outstanding."
                AlertDialog.Builder(this)
                    .setTitle(pack.displayName)
                    .setMessage(
                        "Directory rule status: " + pack.ruleStatus +
                        "\n\nPIPELINE READINESS" +
                        "\n" + pipelineStatus +
                        "\n\nWinning condition reference: " + pack.winConditionSummary +
                        "\n\nRequired live inputs: " + pack.requiredInputs.joinToString(", ") +
                        "\n\n" + status +
                        "\n\nA listed game is not a live predictor. Prediction and settlement stay locked until the exact provider variant, parser, actual result and prediction tests are independently verified."
                    )
                    .setPositiveButton("Open history analysis") { _, _ ->
                        showUniversalGameAnalysis(
                            UniversalGameAnalysisEngine.Category.OTHER_CASINO,
                            pack.displayName + " • History Analysis",
                            "Enter only verified " + pack.displayName + " results. This is descriptive history review; it is not a next-round winner prediction."
                        )
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showUniversalGameAnalysis(
        initialCategory: UniversalGameAnalysisEngine.Category = UniversalGameAnalysisEngine.Category.OTHER,
        screenTitle: String = "All Casino & Game Analysis",
        guidance: String = "Choose the casino/game type, then enter verified historical outcomes oldest-to-newest. This is descriptive analysis, not a guaranteed prediction."
    ) {
        val category = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                UniversalGameAnalysisEngine.Category.values().map { it.displayName }
            )
        }
        category.setSelection(initialCategory.ordinal)
        val history = EditText(this).apply {
            hint = gameHistoryHint(UniversalGameAnalysisEngine.Category.values()[category.selectedItemPosition])
            minLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(Color.BLACK)
        }
        history.setText(prefs.getString("game_history_${category.selectedItemPosition}", "").orEmpty())
        category.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                history.setText(prefs.getString("game_history_$position", "").orEmpty())
                history.hint = gameHistoryHint(UniversalGameAnalysisEngine.Category.values()[position])
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        val odds = EditText(this).apply {
            hint = gameOddsHint(UniversalGameAnalysisEngine.Category.values()[category.selectedItemPosition])
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(Color.BLACK)
        }
        if (category.selectedItemPosition == UniversalGameAnalysisEngine.Category.SPORTS.ordinal) {
            odds.setText(prefs.getString("betting_ocr_verified_odds", "").orEmpty())
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(TextView(this@MainActivity).apply {
                text = "Game category"; setTextColor(Color.DKGRAY)
            })
            addView(category)
            addView(history)
            addView(odds)
        }
        AlertDialog.Builder(this)
            .setTitle(screenTitle)
            .setMessage("$guidance\n\nHistory ko comma, semicolon ya new line se alag karein. Odds optional hain; format LABEL=decimalOdds.")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Analyze") { _, _ ->
                // Share the parsed input with the report formatter below.
                var observations = emptyList<UniversalGameAnalysisEngine.Observation>()
                val result = runCatching {
                    val oddsMap = odds.text.toString().split(Regex("[;,\n]+"))
                        .filter { it.isNotBlank() }
                        .associate { token ->
                            val pair = token.trim().split("=")
                            require(pair.size == 2) { "Odds format LABEL=2.10 use karein." }
                            val label = pair[0].trim().uppercase()
                            val value = pair[1].trim().toDouble()
                            require(label.isNotEmpty() && value > 1.0 && value.isFinite()) { "Odds value check karein." }
                            label to value
                        }
                    observations = history.text.toString()
                        .split(Regex("[;,\n]+"))
                        .map { it.trim().uppercase() }
                        .filter { it.isNotBlank() }
                        .map { label -> UniversalGameAnalysisEngine.Observation(label, oddsMap[label]) }
                    UniversalGameAnalysisEngine.analyze(
                        UniversalGameAnalysisEngine.Category.values()[category.selectedItemPosition],
                        observations
                    ).getOrThrow()
                }
                if (result.isSuccess) {
                    prefs.edit()
                        .putString("game_history_${category.selectedItemPosition}", history.text.toString())
                        .apply()
                }
                val message = result.fold(
                    onSuccess = { r ->
                        val andarBaharDetail = if (UniversalGameAnalysisEngine.Category.values()[category.selectedItemPosition] == UniversalGameAnalysisEngine.Category.ANDAR_BAHAR) {
                            AndarBaharHistoryAnalysis.analyze(observations.map { it.outcome }).fold(
                                onSuccess = { report ->
                                    val a = report.sequenceAnalysis
                                    val e = report.walkForwardEvaluation
                                    "A/B ENGINE • HISTORICAL ONLY\nSequence: " + report.sequence +
                                    "\nAndar: " + a.andarCount + " • Bahar: " + a.baharCount +
                                    "\nLatest: " + a.latestSide + " • Streak: " + a.latestStreak +
                                    "\nTransition estimate (NOT prediction): Andar " + String.format(java.util.Locale.US, "%.1f%%", a.estimatedNextAndarPercent) +
                                    " • Bahar " + String.format(java.util.Locale.US, "%.1f%%", a.estimatedNextBaharPercent) +
                                    (e?.let { "\nWalk-forward rounds: " + it.evaluatedRounds + " • Model Brier: " + String.format(java.util.Locale.US, "%.4f", it.modelBrierScore) + " • Baseline: " + String.format(java.util.Locale.US, "%.4f", it.baselineBrierScore) + "\nCalibration gap: " + String.format(java.util.Locale.US, "%.2f pp", it.calibrationGapPercentagePoints) + " • Beats baseline: " + it.modelBeatsBaseline } ?: "\nWalk-forward: needs at least 3 results.") +
                                    "\nForecast validated: " + a.forecastValidated + "\n" + a.status + "\n\n"
                                },
                                onFailure = { error -> "A/B ENGINE ERROR: " + (error.message ?: "invalid history") + "\n\n" }
                            )
                        } else ""
                        andarBaharDetail +
                        "Category: ${r.category}\nOwner-entered records (source not independently verified): ${r.sampleSize}\n\nHistorical results:\n" +
                        r.frequenciesPercent.entries.joinToString("\n") { "${it.key}: ${"%.1f".format(it.value)}% (${r.counts[it.key]})" } +
                        "\n\nLatest result: ${r.latestOutcome}\nCurrent streak: ${r.latestStreak}" +
                        "\n\nLOCAL AI INSIGHT (DESCRIPTIVE ONLY):\n${r.patternInsight}" +
                        "\nRecent sample frequencies (last up to 10):\n" +
                        r.recentFrequenciesPercent.entries.joinToString("\n") { "${it.key}: ${"%.1f".format(java.util.Locale.US, it.value)}%" } +
                        (if (r.oddsImpliedPercent.isNotEmpty()) "\n\nOdds-implied estimates (normalized, not true probabilities):\n" +
                            r.oddsImpliedPercent.entries.joinToString("\n") { "${it.key}: ${"%.1f".format(java.util.Locale.US, it.value)}%" } else "") +
                        (r.oddsOverroundPercent?.let { "\nOdds overround: ${"%.1f".format(java.util.Locale.US, it)}%" } ?: "") +
                        "\n\nPrediction status: ${r.predictionStatus}" +
                        "\nData quality: ${r.dataQuality}\nDecision: ${r.decision}\n\n${r.limitations}"
                    },
                    onFailure = { it.message ?: "Input check karein." }
                )
                AlertDialog.Builder(this)
                    .setTitle("Universal Game Analysis Report")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show()
            }
            .show()
    }

    /**
     * Best-effort local screen-type hint from OCR. This labels visible clues only;
     * it never treats OCR text as verified market/game data or predicts a winner.
     */
    private fun refreshFourWindowResult() {
        val target = fourWindowResult ?: return
        val entries = PredictionResultTracker.decode(
            prefs.getString("prediction_result_ledger_v1", "").orEmpty()
        )
        val summary = PredictionResultTracker.summary(entries)
        val latest = entries.lastOrNull()
        target.text = if (latest == null) {
            "RESULT: No saved forecast yet.\nAccuracy: N/A"
        } else {
            val accuracy = summary.accuracyPercent?.let {
                String.format(java.util.Locale.US, "%.1f%%", it)
            } ?: "N/A"
            "Latest: ${latest.category}\nForecast: ${latest.forecast}\nActual: ${latest.actual.ifBlank { "Pending" }}\nStatus: ${PredictionResultTracker.outcomeLabel(latest)}\nOverall accuracy: $accuracy (${summary.correct}/${summary.settled})"
        }
    }

    private fun refreshLivePredictionAnalysis(rawText: String) {
        val target = liveAnalysisStatus ?: return
        val text = rawText.trim()
        if (text.isBlank()) {
            target.text = "LIVE SCREEN → HISTORY / ANALYSIS / PREDICTION / RESULT\nNo readable OCR text is available yet.\nGAME: NOT CONFIRMED\nPREDICTION: WAIT"
            fourWindowPrediction?.text = "PREDICTION: WAIT\nWaiting for readable game data."
            return
        }

        val screenType = classifyCapturedScreen(text)
        val snapshot = GameRoundScreenParser.parse(text)
        val game = snapshot?.game
        val category = when (game) {
            "ANDAR BAHAR" -> UniversalGameAnalysisEngine.Category.ANDAR_BAHAR
            "ROULETTE" -> UniversalGameAnalysisEngine.Category.ROULETTE
            "BACCARAT" -> UniversalGameAnalysisEngine.Category.BACCARAT
            "BLACKJACK" -> UniversalGameAnalysisEngine.Category.BLACKJACK
            "TEEN PATTI" -> UniversalGameAnalysisEngine.Category.TEEN_PATTI
            "DRAGON TIGER" -> UniversalGameAnalysisEngine.Category.DRAGON_TIGER
            "SLOTS" -> UniversalGameAnalysisEngine.Category.SLOTS
            "CRASH GAME" -> UniversalGameAnalysisEngine.Category.CRASH_GAME
            "KENO" -> UniversalGameAnalysisEngine.Category.KENO
            "BINGO" -> UniversalGameAnalysisEngine.Category.BINGO
            "LOTTERY / DRAW" -> UniversalGameAnalysisEngine.Category.NUMBER
            "CRICKET", "FOOTBALL", "TENNIS", "BASKETBALL", "BADMINTON",
            "VOLLEYBALL", "TABLE TENNIS", "RUGBY", "BASEBALL", "ICE HOCKEY", "ESPORTS" ->
                UniversalGameAnalysisEngine.Category.SPORTS
            else -> null
        }

        // Fail-closed live gate: OCR game labels alone never authorize analysis.
        // Provider/variant/rule confirmation must be explicitly owner-verified.
        val ruleGate = game?.let { detected ->
            val pack = GameRulesVerificationEngine.findPack(detected)
            val gameId = pack?.gameId.orEmpty()
            GameRulesVerificationEngine.verify(
                GameRulesVerificationEngine.VerificationRequest(
                    detectedGame = detected,
                    provider = prefs.getString("owner_verified_game_provider_$gameId", null),
                    exactVariant = prefs.getString("owner_verified_game_variant_$gameId", null),
                    rulesConfirmedByOwner = prefs.getBoolean("owner_verified_game_rules_$gameId", false),
                    roundIsActive = snapshot?.nextRoundDetected == true,
                    requiredInputsPresent = if (detected.equals("ANDAR BAHAR", ignoreCase = true)) {
                        AndarBaharScreenParser.explicitlyDetectedInputKeys(text)
                    } else {
                        emptySet()
                    }
                )
            )
        }

        val verifiedGameId = ruleGate?.gameId.orEmpty()
        val resultDisplay = GamePredictionResultEngine.display(
            predictedOutcome = null,
            verification = GamePredictionResultEngine.Verification(
                gameIdentified = game != null,
                providerAndVariantVerified =
                    !prefs.getString("owner_verified_game_provider_$verifiedGameId", null).isNullOrBlank() &&
                    !prefs.getString("owner_verified_game_variant_$verifiedGameId", null).isNullOrBlank(),
                rulesOwnerConfirmed = prefs.getBoolean("owner_verified_game_rules_$verifiedGameId", false),
                liveInputsVerified = ruleGate?.mayStartAnalysis == true
            )
        )

        val historyKey = game?.let { "game_history_sequence_v1_${it.replace(' ', '_')}" }
        val historyRows = historyKey?.let { prefs.getString(it, "").orEmpty() }.orEmpty()
            .lineSequence().filter { it.isNotBlank() }.toList()
        val historyOutcomes = historyRows.mapNotNull { row ->
            row.split("|", limit = 3).getOrNull(1)?.takeIf { it.isNotBlank() }
        }
        // Do not expose even descriptive game-history analysis until the
        // exact game/provider/variant/rules/round and all required live inputs
        // have passed the verification gate.
        val historyReport = if (ruleGate?.mayStartAnalysis == true &&
            category != null && historyOutcomes.size >= 2
        ) {
            UniversalGameAnalysisEngine.analyze(
                category, historyOutcomes.map { UniversalGameAnalysisEngine.Observation(it) }
            ).getOrNull()
        } else null

        val localAi = CoreAiEngine.respond("summarize screen", text).getOrNull()
        val summary = localAi?.answer ?: "Local screen summary unavailable."
        val casino = CasinoScreenParser.parse(text).getOrNull()
        val betting = BettingScreenParser.parse(text).getOrNull()
        val stock = StockScreenParser.parse(text).getOrNull()
        val andarBaharResultCandidate = if (game == "ANDAR BAHAR") {
            AndarBaharScreenParser.parseExplicitRoundCandidate(text).getOrNull()
        } else null
        val candidateDetails = buildList {
            andarBaharResultCandidate?.let {
                add("Andar-Bahar actual-result candidate: ${it.winnerSide} (OCR UNVERIFIED; owner confirmation required)")
                add("Matching Joker rank: ${it.matchingCard}; cards before match: ${it.cardsDealtBeforeMatch}")
            }
            snapshot?.resultCandidate?.let { add("Visible result candidate: $it (OCR UNVERIFIED)") }
            if (snapshot?.nextRoundDetected == true) add("Round signal: ${snapshot.nextRoundEvidence}")
            if (casino?.decimalOddsCandidates?.isNotEmpty() == true)
                add("Visible decimal-odds candidates: ${casino.decimalOddsCandidates.joinToString(", ")} (unverified)")
            if (betting?.matchCandidates?.isNotEmpty() == true)
                add("Possible match text: ${betting.matchCandidates.joinToString("; ")} (unverified)")
            if (betting?.decimalOddsCandidates?.isNotEmpty() == true)
                add("Sports odds candidates: ${betting.decimalOddsCandidates.joinToString(", ")} (unverified)")
            if (stock?.candle != null) add("Possible stock OHLC values detected; verify every field.")
        }

        val sequencePreview = historyOutcomes.takeLast(24).joinToString(" ") { outcome ->
            if (game == "ANDAR BAHAR") when (outcome) { "ANDAR" -> "A"; "BAHAR" -> "B"; else -> outcome }
            else outcome
        }
        fourWindowPrediction?.text = buildString {
            append("GAME: ").append(game ?: "NOT CONFIRMED").append("\n")
            append("HISTORY: ").append(sequencePreview.ifBlank { "Not extracted" }).append("\n")
            append("SAVED OCR OUTCOMES: ").append(historyOutcomes.size).append(" (UNVERIFIED)\n")
            if (ruleGate != null) {
                append("RULE GATE: ").append(ruleGate.state).append("\n")
                append(ruleGate.message).append("\n")
            }
            append("NEXT GAME PICK")
                .append(": ").append(resultDisplay.status).append("\n")
            if (resultDisplay.outcome != null) {
                append("NEXT GAME: ").append(resultDisplay.outcome).append("\n")
            }
            append(resultDisplay.detail)
        }.take(460)

        target.text = buildString {
            append("LIVE SCREEN → HISTORY / ANALYSIS / PREDICTION / RESULT • LOCAL\n")
            append("PLATFORM: Not reliably identified from this screen\n")
            append("GAME: ").append(game ?: "NOT CONFIRMED — do not mix histories").append("\n")
            if (ruleGate != null) {
                append("RULE VERIFICATION: ").append(ruleGate.state).append("\n")
                append(ruleGate.message).append("\n")
                if (ruleGate.missingItems.isNotEmpty()) {
                    append("REQUIRED: ").append(ruleGate.missingItems.joinToString(", ")).append("\n")
                }
            } else {
                append("RULE VERIFICATION: VERIFY_GAME — exact game not confirmed.\n")
            }
            append(screenType).append("\n\n")
            append("SCREEN SUMMARY: ").append(summary.take(500)).append("\n\n")
            append("HISTORY: ").append(historyOutcomes.size)
                .append(" OCR-extracted outcome(s); all remain UNVERIFIED until owner checks them.\n")
            if (sequencePreview.isNotBlank()) append("RECENT SEQUENCE: ").append(sequencePreview).append("\n")
            if (candidateDetails.isNotEmpty()) {
                append("\nVISIBLE CANDIDATES (NOT VERIFIED)\n")
                append(candidateDetails.joinToString("\n")).append("\n")
            }
            if (historyReport != null) {
                append("\nDESCRIPTIVE HISTORY ANALYSIS • ").append(historyReport.category).append("\n")
                append("Sample: ").append(historyReport.sampleSize).append(" OCR_UNVERIFIED outcomes\n")
                append(historyReport.frequenciesPercent.entries.joinToString(" • ") {
                    "${it.key}: ${"%.1f".format(java.util.Locale.US, it.value)}%"
                }).append("\n")
                append("Latest: ").append(historyReport.latestOutcome)
                    .append(" • Current streak: ").append(historyReport.latestStreak).append("\n")
                append("Quality: ").append(historyReport.dataQuality).append("\n")
            } else {
                if (ruleGate?.mayStartAnalysis != true) {
                    append("\nANALYSIS: LOCKED — game/provider/rules/round/input verification is incomplete.\n")
                } else {
                    append("\nANALYSIS: Waiting for at least 2 clearly labelled history outcomes for this exact game.\n")
                }
            }
            append("\n").append(resultDisplay.headline).append(": ").append(resultDisplay.status).append("\n")
            if (resultDisplay.outcome != null) {
                append("NEXT GAME PICK: ").append(resultDisplay.outcome).append("\n")
            }
            append(resultDisplay.detail).append("\n")
            append("ACTUAL RESULT: Only owner-confirmed results count toward accuracy. Check Result Tracker.")
        }
    }

    private fun classifyCapturedScreen(rawText: String): String {
        val text = rawText.trim()
        if (text.isBlank()) return "SCREEN TYPE: No readable text yet"
        val andar = AndarBaharScreenParser.parse(text).getOrNull()
        if (andar != null && (andar.sideLabels.isNotEmpty() || andar.cardTokens.isNotEmpty())) {
            return "SCREEN TYPE: POSSIBLE ANDAR-BAHAR • labels/cards detected; verify on original screen"
        }
        val casino = CasinoScreenParser.parse(text).getOrNull()
        if (casino != null && casino.gameCandidates.isNotEmpty()) {
            val detected = casino.gameCandidates.joinToString(", ")
            val oddsNote = if (casino.decimalOddsCandidates.isNotEmpty()) {
                " • ${casino.decimalOddsCandidates.size} decimal-odds candidate(s)"
            } else ""
            return "SCREEN TYPE: POSSIBLE CASINO • $detected$oddsNote; verify game, rules and odds on original screen"
        }
        val betting = BettingScreenParser.parse(text).getOrNull()
        if (betting != null && (betting.matchCandidates.isNotEmpty() || betting.decimalOddsCandidates.isNotEmpty())) {
            val clues = buildList {
                if (betting.matchCandidates.isNotEmpty()) add("match text")
                if (betting.decimalOddsCandidates.isNotEmpty()) add("decimal odds")
            }.joinToString(" + ")
            return "SCREEN TYPE: POSSIBLE SPORTS/BETTING • $clues detected; verify manually"
        }
        val stockClues = Regex("\\b(NSE|BSE|NIFTY|SENSEX|LTP|CMP|BUY|SELL|STOP.?LOSS|PORTFOLIO)\\b|₹|\\bINR\\b", RegexOption.IGNORE_CASE)
        if (stockClues.containsMatchIn(text)) {
            return "SCREEN TYPE: POSSIBLE STOCK/MARKET • visible market keywords detected; verify symbol and price"
        }
        return "SCREEN TYPE: NOT IDENTIFIED • generic OCR text only; no game or stock type confirmed"
    }

    /**
     * Owner-only setup for the provider/variant/rules gate used by live analysis.
     * Saving owner confirmation does not unlock games whose rule modules are not implemented.
     */
    private fun showGameRuleSetup() {
        val packs = GameRulesVerificationEngine.catalog()
        if (packs.isEmpty()) {
            Toast.makeText(this, "Game rule catalog unavailable.", Toast.LENGTH_LONG).show()
            return
        }
        val labels = packs.map { "${it.displayName} • ${it.ruleStatus}" }
        val selector = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                labels
            )
        }
        val providerInput = EditText(this).apply {
            hint = "Provider / casino name"
            setSingleLine(true)
            setTextColor(Color.BLACK)
        }
        val variantInput = EditText(this).apply {
            hint = "Exact table / game variant"
            setSingleLine(true)
            setTextColor(Color.BLACK)
        }
        val confirmed = CheckBox(this).apply {
            text = "I checked this provider's exact rules and confirm them as the owner"
            setTextColor(Color.WHITE)
        }
        fun loadSelectedPack(position: Int) {
            val pack = packs[position.coerceIn(packs.indices)]
            providerInput.setText(prefs.getString("owner_verified_game_provider_${pack.gameId}", "").orEmpty())
            variantInput.setText(prefs.getString("owner_verified_game_variant_${pack.gameId}", "").orEmpty())
            confirmed.isChecked = prefs.getBoolean("owner_verified_game_rules_${pack.gameId}", false)
        }
        selector.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(
                parent: android.widget.AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) = loadSelectedPack(position)
        }
        val note = TextView(this).apply {
            text = "Owner confirmation records the table details only. A game marked PROVIDER_RULES_REQUIRED or NOT_IMPLEMENTED remains blocked until its dedicated rule module is implemented and tested."
            textSize = 12f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(6), 0, dp(8))
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), 0)
            addView(selector)
            addView(providerInput)
            addView(variantInput)
            addView(confirmed)
            addView(note)
        }
        loadSelectedPack(0)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Owner • Game Rule Verification")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save verification", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pack = packs[selector.selectedItemPosition.coerceIn(packs.indices)]
                val provider = providerInput.text.toString().trim()
                val variant = variantInput.text.toString().trim()
                if (provider.isBlank() || variant.isBlank() || !confirmed.isChecked) {
                    Toast.makeText(
                        this,
                        "Provider, exact variant aur owner rules confirmation required hain.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }
                prefs.edit()
                    .putString("owner_verified_game_provider_${pack.gameId}", provider)
                    .putString("owner_verified_game_variant_${pack.gameId}", variant)
                    .putBoolean("owner_verified_game_rules_${pack.gameId}", true)
                    .apply()
                val message = if (pack.ruleStatus == GameRulesVerificationEngine.RuleStatus.CORE_RULE_AVAILABLE) {
                    "Owner verification saved for ${pack.displayName}. Live OCR must still provide every required input."
                } else {
                    "${pack.displayName} details saved. Analysis remains locked until its provider-specific rule module is implemented."
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showAndarBaharScreenOcr() {
        val raw = scanResult.text?.toString().orEmpty()
        val message = AndarBaharScreenParser.parse(raw).fold(
            onSuccess = { p ->
                "Visible side labels: " + (p.sideLabels.joinToString(", ").ifBlank { "Not detected" }) +
                "\nCard-like text: " + (p.cardTokens.joinToString(", ").ifBlank { "Not detected" }) +
                "\n\n" + p.notes.joinToString("\n")
            },
            onFailure = { it.message ?: "OCR text could not be parsed." }
        )
        AlertDialog.Builder(this)
            .setTitle("Andar Bahar • Screen OCR Check")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showAndarBaharAnalysis() {
        val historyInput = EditText(this).apply {
            hint = "Oldest to newest: ANDAR, BAHAR, ANDAR, ..."
            minLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(Color.BLACK)
        }
        historyInput.setText(prefs.getString("andar_bahar_history", "").orEmpty())
        AlertDialog.Builder(this)
            .setTitle("Andar Bahar • Offline History")
            .setMessage("Verified previous results comma, semicolon ya new line se alag karein. History is saved locally on this device. This feature analyses entered history only; it does not read BetApp cards live.")
            .setView(historyInput)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Analyze") { _, _ ->
                val records = historyInput.text.toString()
                    .split(Regex("[,;\n]+"))
                    .map { it.trim().uppercase() }
                    .filter { it.isNotBlank() }
                    .map { GameOpportunityEngine.GameRecord(it) }
                val analysis = if (records.any { it.outcome != "ANDAR" && it.outcome != "BAHAR" }) {
                    Result.failure<GameOpportunityEngine.Report>(IllegalArgumentException("Only ANDAR and BAHAR results are accepted. Check the history and try again."))
                } else GameOpportunityEngine.analyze(records)
                if (analysis.isSuccess) {
                    prefs.edit().putString("andar_bahar_history", historyInput.text.toString()).apply()
                }
                val message = analysis.fold(
                    onSuccess = { r ->
                        "Verified sample size: ${r.sampleSize}\n" +
                        "Historical outcomes:\n" +
                        r.historicalFrequenciesPercent.entries.joinToString("\n") { "${it.key}: ${"%.1f".format(it.value)}% (${r.outcomeCounts[it.key]})" } +
                        "\nCurrent streak: ${r.longestCurrentStreak}\n\n" +
                        "NEXT-ROUND REFERENCE (historical baseline only):\n" +
                        r.historicalFrequenciesPercent.entries.joinToString(" | ") { "${it.key}: ${"%.1f".format(it.value)}%" } +
                        "\nDecision: NO RELIABLE NEXT-CARD PREDICTION — independent card outcomes cannot be inferred from streaks or past frequency.\n\n" +
                        r.assessment + "\n" + r.limitations
                    },
                    onFailure = { it.message ?: "History check karein." }
                )
                AlertDialog.Builder(this)
                    .setTitle("Andar Bahar Analysis")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show()
            }
            .show()
    }

    private fun showStockScreenOcrReport() {
        val raw = scanResult.text?.toString().orEmpty()
        val parsed = StockScreenParser.parse(raw)
        val message = parsed.fold(
            onSuccess = { p ->
                val candle = p.candle
                val option = p.option
                "OCR screen extraction\n\n" +
                "Open: " + (candle?.open ?: "Not detected") + "\n" +
                "High: " + (candle?.high ?: "Not detected") + "\n" +
                "Low: " + (candle?.low ?: "Not detected") + "\n" +
                "Close/LTP: " + (candle?.close ?: "Not detected") + "\n" +
                "Call OI: " + (option?.callOpenInterest ?: "Not detected") + "\n" +
                "Put OI: " + (option?.putOpenInterest ?: "Not detected") + "\n\n" +
                p.notes.joinToString("\n") + "\n\nOCR extraction only; not a verified live trading signal."
            },
            onFailure = { it.message ?: "Screen scan result unavailable." }
        )
        AlertDialog.Builder(this).setTitle("Stock Screen OCR Check").setMessage(message).setPositiveButton("OK", null).show()
    }
    private fun showStockOptionsAnalysis() {
        val candlesInput = EditText(this).apply {
            hint = "OHLC rows, oldest first: open,high,low,close\nExample: 100,105,98,103; 103,108,101,107"
            minLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(Color.BLACK)
        }
        val callOiInput = EditText(this).apply {
            hint = "Optional total CALL OI"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.BLACK)
        }
        val putOiInput = EditText(this).apply {
            hint = "Optional total PUT OI"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.BLACK)
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(candlesInput)
            addView(callOiInput)
            addView(putOiInput)
        }
        AlertDialog.Builder(this)
            .setTitle("Stock & Options • Offline Analysis")
            .setMessage("OHLC data oldest-to-newest enter karein. Har candle: open,high,low,close. Semicolon se rows alag karein. Live price feed abhi connected nahi hai.")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Analyze") { _, _ ->
                val result = runCatching {
                    val rawRows = candlesInput.text.toString().trim()
                    require(rawRows.length <= 50_000) { "Input bahut lamba hai. 500 candles tak ka data enter karein." }
                    val rows = rawRows.split(";").filter { it.isNotBlank() }
                    require(rows.size <= 500) { "Maximum 500 candle rows allowed hain." }
                    val candles = rows.map { row ->
                        val values = row.trim().split(",", " ", "\\t").filter { it.isNotBlank() }.map {
                            it.toDoubleOrNull() ?: throw IllegalArgumentException("Har OHLC value valid number honi chahiye.")
                        }
                        require(values.size == 4) { "Har row mein exactly 4 values honi chahiye: open,high,low,close." }
                        StockOptionsAnalysisEngine.Candle(values[0], values[1], values[2], values[3])
                    }
                    val callRaw = callOiInput.text.toString().trim()
                    val putRaw = putOiInput.text.toString().trim()
                    val callOi = callRaw.takeIf { it.isNotEmpty() }?.toDoubleOrNull()
                    val putOi = putRaw.takeIf { it.isNotEmpty() }?.toDoubleOrNull()
                    require(callRaw.isEmpty() || (callOi != null && callOi.isFinite() && callOi >= 0.0)) {
                        "CALL OI valid non-negative number hona chahiye."
                    }
                    require(putRaw.isEmpty() || (putOi != null && putOi.isFinite() && putOi >= 0.0)) {
                        "PUT OI valid non-negative number hona chahiye."
                    }
                    val option = if (callOi != null && putOi != null) StockOptionsAnalysisEngine.OptionSnapshot(
                        callOpenInterest = callOi, putOpenInterest = putOi
                    ) else null
                    StockOptionsAnalysisEngine.analyze(candles, option).getOrThrow()
                }
                val message = result.fold(
                    onSuccess = { r ->
                        "Candles used: " + r.candlesUsed +
                        "\nLast close: " + r.lastClose +
                        "\nTrend: " + r.trend +
                        "\nSMA20: " + (r.sma20 ?: "Not enough data") +
                        "\nSMA50: " + (r.sma50 ?: "Not enough data") +
                        "\nRSI14: " + (r.rsi14 ?: "Not enough data") +
                        "\nATR14: " + (r.averageTrueRange14 ?: "Not enough data") +
                        "\nReturn: " + (r.returnPercent?.toString() ?: "Unavailable") + "%" +
                        "\nSupport estimate: " + r.supportEstimate +
                        "\nResistance estimate: " + r.resistanceEstimate +
                        "\nOI PCR: " + (r.optionChainPcr ?: "Unavailable") +
                        "\n\n" + r.optionOiNote + "\n" + r.riskNote + "\n\n" + r.dataWarning
                    },
                    onFailure = { it.message ?: "Input check karein." }
                )
                AlertDialog.Builder(this)
                    .setTitle("Stock & Options Analysis Report")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show()
            }
            .show()
    }


    private fun showBettingStageTestCenter() {
        val previousHistory = prefs.getString("stage1_betting_test_history", "").orEmpty()
        val previousSummary = if (previousHistory.isBlank()) "No test run saved yet."
            else previousHistory.lines().take(24).joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle("Stage 1 • Betting Test Center")
            .setMessage(
                "This stage checks offline calculations only. It uses fixed sample data; no bet is placed.\n\n" +
                "Last saved run:\n" + previousSummary +
                "\n\nPress RUN TESTS to execute the checks again. Each run is saved on this device."
            )
            .setNegativeButton("Close", null)
            .setNeutralButton("Run tests") { _, _ -> runBettingStageSelfTests() }
            .show()
    }

    private fun runBettingStageSelfTests() {
        data class Check(val name: String, val passed: Boolean, val expected: String, val actual: String)
        val checks = mutableListOf<Check>()
        fun record(name: String, expected: String, actual: String, passed: Boolean) {
            checks.add(Check(name, passed, expected, actual))
        }
        fun near(actual: Double, expected: Double): Boolean =
            actual.isFinite() && kotlin.math.abs(actual - expected) < 0.0001

        val riskResult = RiskManagementEngine.betting(1000.0, 100.0, 2.0, 60.0)
        if (riskResult.isSuccess) {
            val r = riskResult.getOrThrow()
            val ok = near(r.breakEvenProbabilityPercent, 50.0) &&
                near(r.probabilityEdgePercent, 10.0) && near(r.netWin, 100.0) &&
                near(r.lossIfLose, 100.0) && near(r.expectedValue, 20.0) &&
                near(r.bankrollExposurePercent, 10.0)
            record("Betting risk arithmetic",
                "Break-even 50%; edge 10%; net win 100; loss 100; EV 20; exposure 10%",
                "Break-even ${r.breakEvenProbabilityPercent}%; edge ${r.probabilityEdgePercent}%; net win ${r.netWin}; loss ${r.lossIfLose}; EV ${r.expectedValue}; exposure ${r.bankrollExposurePercent}%", ok)
        } else {
            record("Betting risk arithmetic", "Valid result for fixed sample",
                "ERROR: ${riskResult.exceptionOrNull()?.message}", false)
        }

        val invalidStake = RiskManagementEngine.betting(1000.0, 1200.0, 2.0, 60.0)
        record("Reject stake above bankroll", "Input rejected",
            if (invalidStake.isFailure) "Input rejected" else "Invalid input was accepted",
            invalidStake.isFailure)

        val observations = listOf(
            UniversalGameAnalysisEngine.Observation("RED", 2.0),
            UniversalGameAnalysisEngine.Observation("BLACK", 2.0),
            UniversalGameAnalysisEngine.Observation("RED", 2.0),
            UniversalGameAnalysisEngine.Observation("RED", 2.0)
        )
        val gameResult = UniversalGameAnalysisEngine.analyze(UniversalGameAnalysisEngine.Category.WHEEL, observations)
        if (gameResult.isSuccess) {
            val r = gameResult.getOrThrow()
            val valid = r.sampleSize == 4 && r.counts["RED"] == 3 &&
                r.counts["BLACK"] == 1 && r.latestOutcome == "RED" && r.latestStreak == 2
            record("Historical outcome counts and streak",
                "4 records; RED 3; BLACK 1; latest RED; streak 2",
                "records ${r.sampleSize}; RED ${r.counts["RED"]}; BLACK ${r.counts["BLACK"]}; latest ${r.latestOutcome}; streak ${r.latestStreak}", valid)
            val marginOk = r.oddsOverroundPercent != null && near(r.oddsOverroundPercent, 0.0)
            record("Two-outcome odds margin", "0.00% overround for 2.00 / 2.00 odds",
                "Overround ${r.oddsOverroundPercent}%", marginOk)
            record("Responsible analysis warning",
                "Report states no guaranteed prediction / no betting instruction",
                "Decision: ${r.decision}; limitations present: ${r.limitations.isNotBlank()}",
                r.limitations.contains("Past results do not predict") && r.decision.contains("NO BET"))
        } else {
            record("Historical outcome counts and streak", "Valid report",
                "ERROR: ${gameResult.exceptionOrNull()?.message}", false)
            record("Two-outcome odds margin", "0.00% overround", "Report failed", false)
            record("Responsible analysis warning", "No prediction guarantee", "Report failed", false)
        }

        val invalidHistory = UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.WHEEL,
            listOf(UniversalGameAnalysisEngine.Observation("RED", 1.0),
                UniversalGameAnalysisEngine.Observation("BLACK", 2.0)))
        record("Reject invalid decimal odds", "Odds of 1.00 rejected",
            if (invalidHistory.isFailure) "Invalid odds rejected" else "Invalid odds accepted",
            invalidHistory.isFailure)

        val engineResult = GameOpportunityEngine.analyze(listOf(
            GameOpportunityEngine.GameRecord("A"), GameOpportunityEngine.GameRecord("B"),
            GameOpportunityEngine.GameRecord("A"), GameOpportunityEngine.GameRecord("A")))
        if (engineResult.isSuccess) {
            val r = engineResult.getOrThrow()
            val valid = r.sampleSize == 4 && r.outcomeCounts["A"] == 3 &&
                r.outcomeCounts["B"] == 1 && r.longestCurrentStreak == 2
            record("Game history engine consistency", "4 records; A 3; B 1; current streak 2",
                "records ${r.sampleSize}; A ${r.outcomeCounts["A"]}; B ${r.outcomeCounts["B"]}; streak ${r.longestCurrentStreak}", valid)
        } else {
            record("Game history engine consistency", "Valid report",
                "ERROR: ${engineResult.exceptionOrNull()?.message}", false)
        }

        val passed = checks.count { it.passed }
        val failed = checks.size - passed
        val timestamp = java.text.DateFormat.getDateTimeInstance().format(java.util.Date())
        val runText = buildString {
            append(timestamp).append(" • ").append(passed).append("/").append(checks.size)
                .append(" PASS • ").append(failed).append(" FAIL")
            checks.forEach { check ->
                append("\n").append(if (check.passed) "PASS" else "FAIL")
                    .append(" | ").append(check.name)
                    .append("\nExpected: ").append(check.expected)
                    .append("\nActual: ").append(check.actual)
            }
        }
        val oldRuns = prefs.getString("stage1_betting_test_history", "").orEmpty()
        val updatedHistory = (listOf(runText) + oldRuns.split("\n\n---\n\n").filter { it.isNotBlank() })
            .take(10).joinToString("\n\n---\n\n")
        prefs.edit().putString("stage1_betting_test_history", updatedHistory).apply()

        val status = if (failed == 0) "ALL AUTOMATIC CHECKS PASSED" else "TESTS NEED ATTENTION"
        AlertDialog.Builder(this)
            .setTitle("Stage 1 Betting Test Results")
            .setMessage(
                "$status\n$passed PASS • $failed FAIL • ${checks.size} total\n\n" +
                    checks.joinToString("\n\n") { check ->
                        (if (check.passed) "✓ PASS" else "✗ FAIL") + " • " + check.name +
                            "\nExpected: " + check.expected + "\nActual: " + check.actual
                    } +
                    "\n\nSaved locally on this device. These are automatic code-level checks, not a physical-phone/manual acceptance test."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showTradingStageTestCenter() {
        val previousHistory = prefs.getString("stage2_trading_test_history", "").orEmpty()
        val previousSummary = if (previousHistory.isBlank()) "No test run saved yet."
            else previousHistory.lines().take(24).joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle("Stage 2 • Trading Test Center")
            .setMessage(
                "This stage checks offline position-risk calculations only. Fixed sample data is used; no trade or order is placed.\n\n" +
                "Last saved run:\n" + previousSummary +
                "\n\nPress RUN TESTS to execute the checks again. Each run is saved on this device."
            )
            .setNegativeButton("Close", null)
            .setNeutralButton("Run tests") { _, _ -> runTradingStageSelfTests() }
            .show()
    }

    private fun runTradingStageSelfTests() {
        data class Check(val name: String, val passed: Boolean, val expected: String, val actual: String)
        val checks = mutableListOf<Check>()
        fun record(name: String, expected: String, actual: String, passed: Boolean) {
            checks.add(Check(name, passed, expected, actual))
        }
        fun near(actual: Double, expected: Double): Boolean =
            actual.isFinite() && kotlin.math.abs(actual - expected) < 0.0001

        val longResult = RiskManagementEngine.trading(100000.0, 1.0, 100.0, 95.0, 110.0, true)
        if (longResult.isSuccess) {
            val r = longResult.getOrThrow()
            val ok = r.quantity == 200L && near(r.exposure, 20000.0) &&
                near(r.plannedLoss, 1000.0) && near(r.grossReward, 2000.0) &&
                near(r.rewardRiskRatio, 2.0) && near(r.capitalRiskLimit, 1000.0)
            record("LONG position sizing", "Qty 200; exposure 20000; planned loss 1000; reward 2000; R:R 2.00",
                "Qty ${r.quantity}; exposure ${r.exposure}; loss ${r.plannedLoss}; reward ${r.grossReward}; R:R ${r.rewardRiskRatio}", ok)
        } else {
            record("LONG position sizing", "Valid LONG calculation",
                "ERROR: ${longResult.exceptionOrNull()?.message}", false)
        }

        val shortResult = RiskManagementEngine.trading(50000.0, 2.0, 100.0, 105.0, 90.0, false)
        if (shortResult.isSuccess) {
            val r = shortResult.getOrThrow()
            val ok = r.quantity == 200L && near(r.exposure, 20000.0) &&
                near(r.plannedLoss, 1000.0) && near(r.grossReward, 2000.0) &&
                near(r.rewardRiskRatio, 2.0)
            record("SHORT position sizing", "Qty 200; exposure 20000; planned loss 1000; reward 2000; R:R 2.00",
                "Qty ${r.quantity}; exposure ${r.exposure}; loss ${r.plannedLoss}; reward ${r.grossReward}; R:R ${r.rewardRiskRatio}", ok)
        } else {
            record("SHORT position sizing", "Valid SHORT calculation",
                "ERROR: ${shortResult.exceptionOrNull()?.message}", false)
        }

        val floorResult = RiskManagementEngine.trading(10000.0, 1.0, 100.0, 70.0, 160.0, true)
        if (floorResult.isSuccess) {
            val r = floorResult.getOrThrow()
            val ok = r.quantity == 3L && r.plannedLoss <= r.capitalRiskLimit &&
                near(r.plannedLoss, 90.0) && near(r.capitalRiskLimit, 100.0)
            record("Quantity rounds down within risk budget", "Qty 3; planned loss 90; risk limit 100",
                "Qty ${r.quantity}; planned loss ${r.plannedLoss}; risk limit ${r.capitalRiskLimit}", ok)
        } else {
            record("Quantity rounds down within risk budget", "Valid rounded quantity",
                "ERROR: ${floorResult.exceptionOrNull()?.message}", false)
        }

        val invalidLong = RiskManagementEngine.trading(100000.0, 1.0, 100.0, 105.0, 110.0, true)
        record("Reject invalid LONG stop-loss", "Stop above entry rejected",
            if (invalidLong.isFailure) "Invalid LONG stop rejected" else "Invalid LONG stop accepted",
            invalidLong.isFailure)

        val invalidShort = RiskManagementEngine.trading(100000.0, 1.0, 100.0, 95.0, 90.0, false)
        record("Reject invalid SHORT stop-loss", "Stop below entry rejected",
            if (invalidShort.isFailure) "Invalid SHORT stop rejected" else "Invalid SHORT stop accepted",
            invalidShort.isFailure)

        val invalidRisk = RiskManagementEngine.trading(100000.0, 5.1, 100.0, 95.0, 110.0, true)
        record("Reject risk above 5 percent", "Risk of 5.1% rejected",
            if (invalidRisk.isFailure) "Out-of-range risk rejected" else "Out-of-range risk accepted",
            invalidRisk.isFailure)

        val passed = checks.count { it.passed }
        val failed = checks.size - passed
        val timestamp = java.text.DateFormat.getDateTimeInstance().format(java.util.Date())
        val runText = buildString {
            append(timestamp).append(" • ").append(passed).append("/").append(checks.size)
                .append(" PASS • ").append(failed).append(" FAIL")
            checks.forEach { check ->
                append("\n").append(if (check.passed) "PASS" else "FAIL")
                    .append(" | ").append(check.name)
                    .append("\nExpected: ").append(check.expected)
                    .append("\nActual: ").append(check.actual)
            }
        }
        val oldRuns = prefs.getString("stage2_trading_test_history", "").orEmpty()
        val updatedHistory = (listOf(runText) + oldRuns.split("\n\n---\n\n").filter { it.isNotBlank() })
            .take(10).joinToString("\n\n---\n\n")
        prefs.edit().putString("stage2_trading_test_history", updatedHistory).apply()

        val status = if (failed == 0) "ALL AUTOMATIC CHECKS PASSED" else "TESTS NEED ATTENTION"
        AlertDialog.Builder(this)
            .setTitle("Stage 2 Trading Test Results")
            .setMessage(
                "$status\n$passed PASS • $failed FAIL • ${checks.size} total\n\n" +
                    checks.joinToString("\n\n") { check ->
                        (if (check.passed) "✓ PASS" else "✗ FAIL") + " • " + check.name +
                            "\nExpected: " + check.expected + "\nActual: " + check.actual
                    } +
                    "\n\nSaved locally on this device. These are automatic code-level checks, not a physical-phone/manual acceptance test."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showRiskLab() {
        AlertDialog.Builder(this)
            .setTitle("Trading & Betting Risk Lab")
            .setItems(arrayOf("Trading position risk calculator", "Betting odds & expected value calculator")) { _, which ->
                if (which == 0) showTradingRiskCalculator() else showBettingRiskCalculator()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun riskInput(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        setTextColor(Color.BLACK)
        textSize = 16f
    }

    private fun showTradingRiskCalculator() {
        val equity = riskInput("Account capital (example 100000)")
        val riskPct = riskInput("Risk percent per trade (example 1)")
        val entry = riskInput("Entry price")
        val stop = riskInput("Stop-loss price")
        val target = riskInput("Target price")
        val direction = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("LONG", "SHORT"))
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(direction)
            addView(equity); addView(riskPct); addView(entry); addView(stop); addView(target)
        }
        AlertDialog.Builder(this)
            .setTitle("Trading Position Risk")
            .setMessage("Capital, entry, stop-loss aur target enter karein. Shared Risk Engine quantity, exposure aur reward:risk calculate karega. Brokerage, slippage, taxes aur lot-size rules included nahi.")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Calculate") { _, _ ->
                val report = runCatching {
                    fun number(field: EditText, label: String): Double =
                        field.text.toString().trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                            ?: throw IllegalArgumentException("$label valid positive number hona chahiye.")
                    val isLong = direction.selectedItemPosition == 0
                    val risk = RiskManagementEngine.trading(
                        capital = number(equity, "Capital"),
                        riskPercent = number(riskPct, "Risk percent"),
                        entry = number(entry, "Entry"),
                        stop = number(stop, "Stop-loss"),
                        target = number(target, "Target"),
                        isLong = isLong
                    ).getOrThrow()
                    "Direction: " + (if (isLong) "LONG" else "SHORT") +
                    "\nEstimated quantity: " + risk.quantity +
                    "\nPosition value: " + "%.2f".format(risk.exposure) +
                    "\nPlanned loss at stop: " + "%.2f".format(risk.plannedLoss) +
                    "\nPotential gross reward: " + "%.2f".format(risk.grossReward) +
                    "\nReward : Risk = 1 : " + "%.2f".format(risk.rewardRiskRatio) +
                    "\nCapital risk limit: " + "%.2f".format(risk.capitalRiskLimit) +
                    "\n\nPaper calculation only. Actual loss may exceed the planned amount due to gaps, liquidity and slippage. Brokerage, taxes, lot-size and margin rules are not included. Not a trade recommendation."
                }
                AlertDialog.Builder(this).setTitle("Trading Risk Report")
                    .setMessage(report.getOrElse { it.message ?: "Input check karein." })
                    .setPositiveButton("OK", null).show()
            }
            .show()
    }

    private fun showBettingRiskCalculator() {
        val bankroll = riskInput("Bankroll / total budget")
        val stake = riskInput("Proposed stake amount")
        val odds = riskInput("Selected outcome decimal odds (example 2.10)")
        val otherOdds = riskInput("Other side odds (optional, two-way market)")
        val probability = riskInput("Your estimated win probability % (0 to 100)")
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(bankroll); addView(stake); addView(odds); addView(otherOdds); addView(probability)
        }
        AlertDialog.Builder(this)
            .setTitle("Betting Odds & Risk Calculator")
            .setMessage("Sirf mathematical assessment. Apni probability estimate enter karein. Two-way market ke dono odds dene par approximate bookmaker overround aur normalized market probability bhi calculate hogi.")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Calculate") { _, _ ->
                val report = runCatching {
                    fun number(field: EditText, label: String): Double =
                        field.text.toString().trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                            ?: throw IllegalArgumentException("$label valid number hona chahiye.")
                    val funds = number(bankroll, "Bankroll")
                    val amount = number(stake, "Stake")
                    val decimalOdds = number(odds, "Selected odds")
                    val pPercent = number(probability, "Probability")
                    val otherRaw = otherOdds.text.toString().trim()
                    val opposingOdds = otherRaw.takeIf { it.isNotEmpty() }?.toDoubleOrNull()
                    require(otherRaw.isEmpty() || (opposingOdds != null && opposingOdds.isFinite() && opposingOdds > 1.0 && opposingOdds <= 1.0e6)) {
                        "Other side odds 1 se zyada valid decimal odds honi chahiye."
                    }
                    val risk = RiskManagementEngine.betting(
                        bankroll = funds,
                        stake = amount,
                        decimalOdds = decimalOdds,
                        estimatedWinProbabilityPercent = pPercent
                    ).getOrThrow()
                    val marketNote = if (opposingOdds != null) {
                        val selectedImplied = 1.0 / decimalOdds
                        val otherImplied = 1.0 / opposingOdds
                        val totalImplied = selectedImplied + otherImplied
                        val overround = (totalImplied - 1.0) * 100.0
                        val normalizedSelected = selectedImplied / totalImplied * 100.0
                        "\nTwo-way market overround: " + "%.2f".format(overround) + "%" +
                        "\nNormalized market probability (selected side): " + "%.2f".format(normalizedSelected) + "%" +
                        "\nYour estimate vs normalized market: " + "%.2f".format(pPercent - normalizedSelected) + " percentage points" +
                        "\nNote: assumes a two-outcome market; not suitable for three-way markets."
                    } else {
                        "\nOther side odds not supplied; bookmaker overround cannot be calculated."
                    }
                    "Break-even probability: " + "%.2f".format(risk.breakEvenProbabilityPercent) + "%" +
                    "\nYour entered probability: " + "%.2f".format(pPercent) + "%" +
                    "\nDifference vs single-odds break-even: " + "%.2f".format(risk.probabilityEdgePercent) + " percentage points" +
                    marketNote +
                    "\nNet profit if win: " + "%.2f".format(risk.netWin) +
                    "\nLoss if lose: " + "%.2f".format(risk.lossIfLose) +
                    "\nExpected value per this stake: " + "%.2f".format(risk.expectedValue) +
                    "\nStake as bankroll: " + "%.2f".format(risk.bankrollExposurePercent) + "%" +
                    "\n\nExpected value is only as reliable as your probability estimate. Past results do not establish a predictive edge. No bet placement or betting instruction. Fees, taxes and changing odds are excluded."
                }
                AlertDialog.Builder(this).setTitle("Betting Risk Report")
                    .setMessage(report.getOrElse { it.message ?: "Input check karein." })
                    .setPositiveButton("OK", null).show()
            }
            .show()
    }

    private fun requestCapture() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            status.text = "●  OVERLAY PERMISSION REQUIRED"
            Toast.makeText(this, "Chrome ke upar live AI panel dikhane ke liye 'Display over other apps' permission allow karein, phir Start Scanner dabayein.", Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } catch (error: Exception) {
                Toast.makeText(this, "Overlay settings open nahi hui: " + error.javaClass.simpleName, Toast.LENGTH_LONG).show()
            }
            return
        }
        if (ScreenCaptureService.isRunning) {
            status.text = "●  SCANNER ACTIVE • OCR running"
            Toast.makeText(this, "Screen scanner already active hai.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            status.text = "●  WAITING FOR SCREEN-CAPTURE PERMISSION"
            startActivityForResult(manager.createScreenCaptureIntent(), captureRequest)
        } catch (error: Exception) {
            status.text = "●  SCANNER ERROR • Permission screen could not open"
            Toast.makeText(this, "Screen capture start nahi hua: " + error.javaClass.simpleName, Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Android callback retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == captureRequest && resultCode == RESULT_OK && data != null) {
            val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            try {
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
                status.text = "●  STARTING SCREEN SCANNER…"
            } catch (error: Exception) {
                status.text = "●  SCANNER ERROR • Could not start"
                Toast.makeText(this, "Scanner start nahi hua: " + error.javaClass.simpleName, Toast.LENGTH_LONG).show()
            }
        } else if (requestCode == captureRequest) {
            status.text = "●  SCANNER OFF • Permission denied or cancelled"
        }
    }

    private fun createPinHash(pin: String): Pair<String, String> {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return toHex(salt) to toHex(derivePinKey(pin, salt))
    }

    private fun verifyAndUpgradePin(pin: String): Boolean {
        val storedHash = prefs.getString("pin_hash", "") ?: ""
        val storedSalt = prefs.getString("pin_salt", null)
        if (storedSalt.isNullOrBlank()) {
            if (!MessageDigest.isEqual(sha256(pin).toByteArray(), storedHash.toByteArray())) return false
            val (salt, hash) = createPinHash(pin)
            prefs.edit().putString("pin_salt", salt).putString("pin_hash", hash).apply()
            return true
        }
        return runCatching {
            MessageDigest.isEqual(fromHex(storedHash), derivePinKey(pin, fromHex(storedSalt)))
        }.getOrDefault(false)
    }

    private fun derivePinKey(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun fromHex(value: String): ByteArray {
        require(value.length % 2 == 0) { "Invalid hex value" }
        return ByteArray(value.length / 2) { index ->
            value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}
package com.aistudiopro.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.media.MediaExtractor
import android.view.View
import java.nio.ByteBuffer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.squareup.gifencoder.GifEncoder
import com.squareup.gifencoder.ImageOptions
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var base: LinearLayout
    private var currentScreen: String = "AI Studio Pro"
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val splashHandler = Handler(Looper.getMainLooper())
    private val splashRunnable = Runnable {
        if (!isFinishing && currentScreen == "Splash") {
            home()
        }
    }
    private val pickImageRequest = 41
    private val pickVoiceRequest = 42
    private val talkingPhotoImageRequest = 43
    private val talkingPhotoAudioRequest = 44
    private val newsPhotosRequest = 45
    private val newsPhotoUris = mutableListOf<Uri>()
    private var newsPhotoSeconds: Int = 4
    private var newsRatio: String = "9:16"
    private var newsHeadline: String = "India Update"
    private var talkingPhotoImageUri: Uri? = null
    private var talkingPhotoAudioUri: Uri? = null
    private var talkingPhotoImageName: String? = null
    private var talkingPhotoAudioName: String? = null
    private var selectedVoiceUri: Uri? = null
    private var selectedVoiceName: String? = null
    private var voiceFileLabel: TextView? = null
    private var cloneMode: String = "Offline"
    private var gifDurationSeconds: Int = 5
    private var gifSpeed: Float = 1.0f
    private var gifQuality: Int = 240
    private var samplePlayer: MediaPlayer? = null
    private val editorPhotos = mutableListOf<Uri>()
    private var editorAudioUri: Uri? = null
    private var editorAudioName: String? = null
    private var editorProjectName: String = "Untitled video"
    private var editorRatio: String = "9:16"
    private var projectAdvancedExpanded: Boolean = false
    private var projectImportPending: Boolean = false
    private var photoDisplayMode: String = "Auto"
    private var defaultPhotoDurationSec: Float = 4.5f
    private var editorText: String = ""
    private val editorPhotosRequest = 46
    private val editorAudioRequest = 47

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        splashScreen()
    }

    private fun splashScreen() {
        currentScreen = "Splash"
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(255, 66, 61))
        }

        val centerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val logoResId = resources.getIdentifier("app_logo", "drawable", packageName)
        if (logoResId != 0) {
            val logoView = ImageView(this).apply {
                setImageResource(logoResId)
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.WHITE)
                }
                setPadding(24, 24, 24, 24)
            }
            centerBox.addView(logoView, LinearLayout.LayoutParams(260, 260))
        } else {
            val fallbackBadge = TextView(this).apply {
                text = "AI"
                textSize = 42f
                setTextColor(Color.rgb(255, 66, 61))
                gravity = Gravity.CENTER
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.WHITE)
                }
            }
            centerBox.addView(fallbackBadge, LinearLayout.LayoutParams(240, 240))
        }

        root.addView(
            centerBox,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        val spinner = ProgressBar(this).apply {
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
        }
        root.addView(
            spinner,
            FrameLayout.LayoutParams(110, 110, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = 160
            }
        )

        setContentView(root)
        splashHandler.removeCallbacks(splashRunnable)
        splashHandler.postDelayed(splashRunnable, 1500L)
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            val result = tts?.setLanguage(Locale("hi", "IN"))
            if (result == TextToSpeech.LANG_MISSING_DATA ||
                result == TextToSpeech.LANG_NOT_SUPPORTED) {
                runOnUiThread { toast("फोन में हिंदी voice data उपलब्ध नहीं है।") }
            }
        }
    }

    private fun setup(title: String) {
        splashHandler.removeCallbacks(splashRunnable)
        currentScreen = title
        base = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 48, 24, 24)
            setBackgroundColor(Color.rgb(16, 17, 27))
        }

        base.addView(TextView(this).apply {
            text = title
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 20)
        })

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(base)
        })
    }

    private fun label(message: String) {
        base.addView(TextView(this).apply {
            text = message
            textSize = 16f
            setTextColor(Color.rgb(231, 231, 242))
            setPadding(0, 8, 0, 14)
        })
    }

    private fun button(title: String, action: () -> Unit) {
        base.addView(Button(this).apply {
            text = title
            isAllCaps = false
            textSize = 16f
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 12
        })
    }

    private fun home() {
        splashHandler.removeCallbacks(splashRunnable)
        currentScreen = "AI Studio Pro"

        val root = android.widget.RelativeLayout(this).apply {
            setBackgroundColor(Color.rgb(11, 12, 14))
            fitsSystemWindows = true
        }

        // Top bar
        val topBar = LinearLayout(this).apply {
            id = View.generateViewId()
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(10))
        }
        topBar.addView(TextView(this).apply {
            text = "👑"
            textSize = 22f
        })
        topBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val topActions = listOf(
            "▶" to { newsVideoMaker() },
            "?" to { toast("AI Studio Pro v0.6.0 — Create New से वीडियो बनाएं") },
            "📢" to { voiceClone() },
            "⚙" to { textToVoice() }
        )
        topActions.forEach { (sym, action) ->
            topBar.addView(TextView(this).apply {
                text = sym
                textSize = 19f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(6), dp(6), dp(6))
                setOnClickListener { action() }
            })
        }
        root.addView(
            topBar,
            android.widget.RelativeLayout.LayoutParams(
                android.widget.RelativeLayout.LayoutParams.MATCH_PARENT,
                android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(android.widget.RelativeLayout.ALIGN_PARENT_TOP)
            }
        )

        // Bottom 5-tab bar (phone nav bar ke upar safe padding ke saath)
        val bottomNav = LinearLayout(this).apply {
            id = View.generateViewId()
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.rgb(17, 19, 23))
            setPadding(0, dp(8), 0, dp(36))
        }
        data class NavTab(val icon: String, val label: String, val active: Boolean, val action: () -> Unit)
        val tabs = listOf(
            NavTab("⌂", "Home", false) {
                setup("AI Studio Pro")
                val logo = resources.getIdentifier("app_logo", "drawable", packageName)
                if (logo != 0) {
                    base.addView(ImageView(this).apply {
                        setImageResource(logo)
                        adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setPadding(0, 0, 0, dp(12))
                    }, LinearLayout.LayoutParams(-1, dp(120)))
                }
                label("आपका AI Creation Studio • Version 0.6.0")
                button("🎬 Professional Video Editor") { projectCreate() }
                button("📰 News Video Maker") { newsVideoMaker() }
                button("🎙 Voice Library / Voice Clone") { voiceClone() }
                button("🔊 Text to Voice") { textToVoice() }
                button("🖼 Image to GIF") { pickImage() }
                button("🎭 Realistic Talking Photo") { talkingPhoto() }
                button("🎞 Cinematic Image Video") {
                    setup("Cinematic Image Video")
                    label("असली cinematic image-to-video के लिए AI video model या सुरक्षित online service जोड़ना बाकी है।")
                    button("वापस") { home() }
                }
                button("Create Screen पर वापस") { home() }
            },
            NavTab("∞", "Mix", false) { pickImage() },
            NavTab("⊕", "Create", true) { projectCreate() },
            NavTab("🔔", "Inbox", false) { talkingPhoto() },
            NavTab("👤", "Me", false) { voiceClone() }
        )
        tabs.forEach { tab ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(4))
                setOnClickListener { tab.action() }
            }
            val color = if (tab.active) Color.WHITE else Color.rgb(126, 132, 144)
            item.addView(TextView(this).apply {
                text = tab.icon
                textSize = 18f
                setTextColor(color)
                gravity = Gravity.CENTER
            })
            item.addView(TextView(this).apply {
                text = tab.label
                textSize = 11f
                setTextColor(color)
                gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, 0)
            })
            bottomNav.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(
            bottomNav,
            android.widget.RelativeLayout.LayoutParams(
                android.widget.RelativeLayout.LayoutParams.MATCH_PARENT,
                android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM)
            }
        )

        // Create New card (center aligned)
        val createCard = LinearLayout(this).apply {
            id = View.generateViewId()
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(255, 62, 60), Color.rgb(255, 106, 38))
            ).apply {
                cornerRadius = dp(14).toFloat()
            }
            setOnClickListener { projectCreate() }
        }
        val plusCircle = TextView(this).apply {
            text = "+"
            textSize = 22f
            setTextColor(Color.rgb(255, 66, 61))
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
        }
        createCard.addView(plusCircle, LinearLayout.LayoutParams(dp(36), dp(36)).apply {
            bottomMargin = dp(8)
        })
        createCard.addView(TextView(this).apply {
            text = "Create New"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(
            createCard,
            android.widget.RelativeLayout.LayoutParams(
                android.widget.RelativeLayout.LayoutParams.MATCH_PARENT,
                dp(104)
            ).apply {
                addRule(android.widget.RelativeLayout.BELOW, topBar.id)
                leftMargin = dp(16)
                rightMargin = dp(16)
                topMargin = dp(12)
            }
        )

        // Empty-state message
        val emptyHint = TextView(this).apply {
            text = "Tap 'Create New' button to start\ncreating!"
            textSize = 15f
            setTextColor(Color.rgb(209, 213, 219))
            gravity = Gravity.CENTER
            setLineSpacing(dp(4).toFloat(), 1.15f)
        }
        root.addView(
            emptyHint,
            android.widget.RelativeLayout.LayoutParams(
                android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT,
                android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(android.widget.RelativeLayout.ABOVE, bottomNav.id)
                addRule(android.widget.RelativeLayout.BELOW, createCard.id)
                addRule(android.widget.RelativeLayout.CENTER_HORIZONTAL)
            }
        )

        setContentView(root)
    }

    private fun projectCreate() {
        splashHandler.removeCallbacks(splashRunnable)
        currentScreen = "Create Project"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(11, 12, 14))
            setPadding(dp(16), dp(36), dp(16), dp(24))
        }

        // Top bar: X on left, Import pill on right
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val closeButton = TextView(this).apply {
            text = "✕"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(dp(4), dp(6), dp(16), dp(6))
            setOnClickListener { home() }
        }
        header.addView(closeButton, LinearLayout.LayoutParams(0, -2, 1f))

        val importButton = TextView(this).apply {
            text = "⇩  Import"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.rgb(24, 25, 28))
                setStroke(dp(1), Color.rgb(62, 65, 72))
            }
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setOnClickListener {
                projectImportPending = true
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                startActivityForResult(intent, editorPhotosRequest)
            }
        }
        header.addView(importButton)
        root.addView(header)

        // Project name
        root.addView(TextView(this).apply {
            text = "Project name"
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(24), 0, dp(8))
        })
        val nameInput = EditText(this).apply {
            setSingleLine(true)
            setText(editorProjectName.takeUnless { it == "Untitled video" } ?: "")
            hint = "Enter project name"
            textSize = 16f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(120, 124, 132))
            setPadding(0, dp(10), 0, dp(12))
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(60, 62, 68))
        }
        root.addView(nameInput, LinearLayout.LayoutParams(-1, -2))

        // Aspect ratio
        root.addView(TextView(this).apply {
            text = "Aspect ratio"
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(24), 0, dp(14))
        })

        val ratios = listOf("16:9", "9:16", "1:1", "4:3", "3:4", "4:5", "2.35:1")
        val ratioIcons = mapOf(
            "16:9" to "▶",
            "9:16" to "♪",
            "1:1" to "◎",
            "4:3" to "▭",
            "3:4" to "▯",
            "4:5" to "▯",
            "2.35:1" to "▬"
        )
        listOf(ratios.take(4), ratios.drop(4)).forEach { rowRatios ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            rowRatios.forEach { ratio ->
                val selected = editorRatio == ratio
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                    setOnClickListener { editorRatio = ratio; projectCreate() }
                }
                val box = TextView(this).apply {
                    text = ratioIcons[ratio] ?: "□"
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.rgb(255, 68, 74) else Color.WHITE)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(if (selected) Color.rgb(46, 22, 24) else Color.TRANSPARENT)
                    }
                }
                item.addView(box, LinearLayout.LayoutParams(dp(56), dp(56)))
                item.addView(TextView(this).apply {
                    text = ratio
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.rgb(255, 76, 82) else Color.rgb(176, 180, 188))
                    setPadding(0, dp(6), 0, 0)
                })
                row.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
            }
            repeat(4 - rowRatios.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            }
            root.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(8)
            })
        }

        // Advanced toggle
        val advancedToggle = TextView(this).apply {
            text = if (projectAdvancedExpanded) "Advanced  ⌃" else "Advanced  ⌄"
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, dp(16), 0, dp(12))
            setOnClickListener { projectAdvancedExpanded = !projectAdvancedExpanded; projectCreate() }
        }
        root.addView(advancedToggle)

        if (projectAdvancedExpanded) {
            root.addView(TextView(this).apply {
                text = "Photo display mode"
                textSize = 15f
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding(0, dp(10), 0, dp(14))
            })

            val modes = listOf(
                Triple("Fit", "⛶", "Fit"),
                Triple("Fill", "⬚", "Fill"),
                Triple("Auto", "🖼", "Auto")
            )
            val modeRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            modes.forEach { (mode, icon, title) ->
                val selected = photoDisplayMode == mode
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(4), dp(6), dp(4), dp(6))
                    setOnClickListener { photoDisplayMode = mode; projectCreate() }
                }
                val box = TextView(this).apply {
                    text = icon
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.rgb(255, 68, 74) else Color.rgb(185, 189, 196))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(if (selected) Color.rgb(46, 22, 24) else Color.TRANSPARENT)
                    }
                }
                item.addView(box, LinearLayout.LayoutParams(dp(56), dp(56)))
                item.addView(TextView(this).apply {
                    text = title
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.rgb(255, 76, 82) else Color.rgb(176, 180, 188))
                    setPadding(0, dp(6), 0, 0)
                })
                modeRow.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
            }
            modeRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            root.addView(modeRow)

            // Default photo duration row
            val durationRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(22), 0, dp(10))
                setOnClickListener {
                    val steps = listOf(3.0f, 4.5f, 6.0f, 8.0f)
                    val nextIdx = (steps.indexOf(defaultPhotoDurationSec) + 1) % steps.size
                    defaultPhotoDurationSec = steps[nextIdx]
                    newsPhotoSeconds = defaultPhotoDurationSec.toInt().coerceAtLeast(1)
                    projectCreate()
                }
            }
            durationRow.addView(TextView(this).apply {
                text = "Default photo duration"
                textSize = 15f
                setTextColor(Color.WHITE)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            durationRow.addView(TextView(this).apply {
                text = "${defaultPhotoDurationSec}s"
                textSize = 15f
                setTextColor(Color.rgb(255, 76, 82))
            })
            root.addView(durationRow)
        }

        // Bottom pill Create button
        val createButton = TextView(this).apply {
            text = "Create"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.rgb(255, 68, 74))
            }
            setPadding(0, dp(16), 0, dp(16))
            setOnClickListener {
                editorProjectName = nameInput.text.toString().trim().ifEmpty { "Untitled video" }
                newsPhotoSeconds = defaultPhotoDurationSec.toInt().coerceAtLeast(1)
                if (!projectImportPending) editorPhotos.clear()
                editorAudioUri = null
                editorAudioName = null
                editorText = ""
                projectImportPending = false
                videoEditor()
            }
        }
        root.addView(createButton, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(20)
            rightMargin = dp(20)
            topMargin = dp(32)
            bottomMargin = dp(16)
        })

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(11, 12, 14))
            addView(root)
        })
    }

    private fun videoEditor() {
        setup("Video Editor")
        label("PROJECT  •  $editorProjectName  •  $editorRatio")
        val preview = ImageView(this).apply {
            setBackgroundColor(Color.BLACK)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Video preview"
        }
        val previewParams = LinearLayout.LayoutParams(-1, 250)
        previewParams.bottomMargin = 12
        base.addView(preview, previewParams)
        val firstPhoto = editorPhotos.firstOrNull()
        if (firstPhoto != null) {
            try { contentResolver.openInputStream(firstPhoto)?.use { preview.setImageBitmap(BitmapFactory.decodeStream(it)) } } catch (_: Exception) {}
        } else {
            preview.setImageDrawable(null)
            preview.contentDescription = "Media चुनने के लिए Media बटन दबाएँ"
        }
        label(if (editorPhotos.isEmpty()) "▶ वीडियो Preview • Media से फोटो चुनें" else "▶ Preview • ${editorPhotos.size} फोटो क्लिप")
        button("▣ Media – फोटो / वीडियो क्लिप चुनें") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            startActivityForResult(intent, editorPhotosRequest)
        }
        button("♫ Audio – म्यूजिक / Voiceover चुनें") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "audio/*"
            }
            startActivityForResult(intent, editorAudioRequest)
        }
        button("▱ Layer – टेक्स्ट जोड़ें") {
            setup("Text Layer")
            val input = EditText(this).apply {
                minLines = 3
                setText(editorText)
                hint = "वीडियो पर दिखने वाला टेक्स्ट लिखें"
                setTextColor(Color.WHITE)
                setHintTextColor(Color.LTGRAY)
            }
            base.addView(input, LinearLayout.LayoutParams(-1, -2))
            button("टेक्स्ट सेव करें") { editorText = input.text.toString(); videoEditor() }
            button("रद्द करें") { videoEditor() }
        }
        button("● REC – रिकॉर्डिंग") { toast("रिकॉर्डिंग सुविधा अगले चरण में जोड़ी जाएगी। अभी Audio से रिकॉर्ड की हुई फाइल चुन सकते हैं।") }
        button("✦ AI Tools") { toast("AI tools का इंजन अलग से जोड़ना होगा।") }
        label("TIMELINE  •  ${editorPhotos.size} क्लिप")
        if (editorPhotos.isEmpty()) label("अभी कोई क्लिप नहीं • Media दबाकर फोटो जोड़ें")
        editorPhotos.forEachIndexed { index, uri ->
            label("🖼 ${index + 1}. ${queryDisplayName(uri) ?: "Photo clip"}  •  $newsPhotoSeconds sec")
            button("क्लिप ${index + 1} हटाएँ") { editorPhotos.removeAt(index); videoEditor() }
        }
        label("♫ Audio Track: ${editorAudioName ?: "अभी audio नहीं चुना"}")
        label("T Text Track: ${if (editorText.isBlank()) "अभी text नहीं" else editorText.take(70)}")
        label("हर फोटो की अवधि")
        listOf(3, 4, 5, 6, 8).forEach { sec ->
            button(if (newsPhotoSeconds == sec) "✓ $sec सेकंड" else "$sec सेकंड") { newsPhotoSeconds = sec; videoEditor() }
        }
        button("▶ Audio सुनें") { editorAudioUri?.let { playAudio(it) } ?: toast("पहले Audio चुनें") }
        button("Export MP4") { exportEditorVideo() }
        button("Project साफ करें") { editorPhotos.clear(); editorAudioUri = null; editorAudioName = null; editorText = ""; videoEditor() }
        button("वापस") { projectCreate() }
    }

    private fun exportEditorVideo() {
        if (editorPhotos.isEmpty()) { toast("पहले Media से कम से कम एक फोटो चुनें"); return }
        val ratio = editorRatio
        val title = editorProjectName
        val text = editorText
        val audio = editorAudioUri
        newsPhotoUris.clear()
        newsPhotoUris.addAll(editorPhotos)
        newsRatio = ratio
        setup("MP4 Export हो रहा है...")
        label("कृपया ऐप खुला रखें। वीडियो बनने में कुछ समय लग सकता है।")
        Thread {
            try {
                val (width, height) = when (ratio) {
                    "16:9" -> 1280 to 720
                    "1:1" -> 720 to 720
                    "4:3" -> 960 to 720
                    "3:4" -> 720 to 960
                    "4:5" -> 720 to 900
                    "2.35:1" -> 1280 to 544
                    else -> 720 to 1280
                }
                val name = "${title.replace(Regex("[^A-Za-z0-9_-]"), "_")}_${System.currentTimeMillis()}.mp4"
                val silent = File(cacheDir, "silent_$name")
                renderSilentMp4(silent, width, height, text, title)
                val output = if (audio != null) {
                    val mixed = File(cacheDir, name)
                    muxAudioIntoMp4(silent, audio, mixed)
                    mixed
                } else silent
                val saved = saveMp4ToDownloads(output, name)
                runOnUiThread {
                    setup("Export Complete")
                    label("$name")
                    label("Resolution: ${width} × ${height}")
                    label("Saved: $saved")
                    label(if (audio == null) "वीडियो बिना audio के सेव हुआ। Audio चुनने पर अगली export में audio जोड़ें।" else "Selected audio track MP4 में जोड़ा गया।")
                    button("Editor में वापस जाएँ") { videoEditor() }
                    button("Home") { home() }
                }
            } catch (e: Exception) {
                runOnUiThread { setup("Export Error"); label(e.message ?: "वीडियो export नहीं हुआ"); button("Editor में वापस") { videoEditor() } }
            }
        }.start()
    }

    private fun muxAudioIntoMp4(video: File, audioUri: Uri, output: File) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            videoExtractor.setDataSource(video.absolutePath)
            audioExtractor.setDataSource(this, audioUri, null)
            var videoTrack = -1
            var audioTrack = -1
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    videoExtractor.selectTrack(i); videoTrack = muxer.addTrack(fmt); break
                }
            }
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val audioMime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (audioMime.startsWith("audio/")) {
                    if (audioMime != "audio/mp4a-latm" && audioMime != "audio/3gpp" && audioMime != "audio/amr-wb") {
                        throw Exception("इस audio format ($audioMime) को MP4 में सीधे जोड़ना संभव नहीं। AAC/M4A audio चुनें।")
                    }
                    audioExtractor.selectTrack(i); audioTrack = muxer.addTrack(fmt); break
                }
            }
            if (videoTrack < 0 || audioTrack < 0) throw Exception("Audio या Video track पढ़ा नहीं जा सका")
            muxer.start()
            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            fun copyTrack(extractor: MediaExtractor, destination: Int, maxUs: Long) {
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val time = extractor.sampleTime
                    if (time < 0 || time > maxUs) break
                    info.set(0, size, time, extractor.sampleFlags)
                    muxer.writeSampleData(destination, buffer, info)
                    if (!extractor.advance()) break
                }
            }
            val durationUs = editorPhotos.size.toLong() * newsPhotoSeconds * 1_000_000L
            copyTrack(videoExtractor, videoTrack, durationUs)
            copyTrack(audioExtractor, audioTrack, durationUs)
        } finally {
            try { muxer.stop() } catch (_: Exception) {}
            muxer.release(); videoExtractor.release(); audioExtractor.release()
        }
    }

    private fun newsVideoMaker() {
        setup("News Video Maker")
        label("India Update के लिए फोटो और हिंदी स्क्रिप्ट से MP4 न्यूज़ वीडियो बनाएँ।")
        label("चुनी गई फोटो: ${newsPhotoUris.size}")

        button("🖼 एक साथ कई फोटो चुनें") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            startActivityForResult(intent, newsPhotosRequest)
        }

        label("हर फोटो की अवधि:")
        listOf(3, 4, 5, 6, 8).forEach { seconds ->
            button(if (newsPhotoSeconds == seconds) "✓ $seconds सेकंड" else "$seconds सेकंड") {
                newsPhotoSeconds = seconds
                newsVideoMaker()
            }
        }

        label("वीडियो अनुपात:")
        listOf("9:16", "16:9", "4:5", "1:1").forEach { ratio ->
            button(if (newsRatio == ratio) "✓ $ratio" else ratio) {
                newsRatio = ratio
                newsVideoMaker()
            }
        }

        val headlineInput = EditText(this).apply {
            setSingleLine(true)
            hint = "वीडियो की हेडलाइन (वैकल्पिक)"
            setText(newsHeadline)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setPadding(16, 14, 16, 14)
            setBackgroundColor(Color.rgb(41, 43, 56))
        }
        base.addView(headlineInput, LinearLayout.LayoutParams(-1, -2))

        val scriptInput = EditText(this).apply {
            minLines = 5
            hint = "यहाँ हिंदी न्यूज़ स्क्रिप्ट पेस्ट करें..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setPadding(16, 16, 16, 16)
            setBackgroundColor(Color.rgb(41, 43, 56))
        }
        base.addView(scriptInput, LinearLayout.LayoutParams(-1, -2))

        label("चुनी हुई सेटिंग: $newsRatio | हर फोटो $newsPhotoSeconds सेकंड")
        label("यह संस्करण फोटो, हल्का zoom, हेडलाइन और स्क्रिप्ट टेक्स्ट के साथ MP4 बनाएगा। अभी वीडियो में आवाज़ शामिल नहीं है।")

        button("फोटो चयन हटाएँ") {
            newsPhotoUris.clear()
            newsVideoMaker()
        }
        button("MP4 न्यूज़ वीडियो बनाएँ") {
            newsHeadline = headlineInput.text.toString().trim().ifEmpty { "India Update" }
            val script = scriptInput.text.toString().trim()
            if (newsPhotoUris.isEmpty()) {
                toast("पहले कम से कम एक फोटो चुनें")
            } else if (script.isEmpty()) {
                toast("पहले न्यूज़ स्क्रिप्ट लिखें या पेस्ट करें")
            } else {
                renderNewsMp4(script, newsHeadline)
            }
        }
        button("वापस") { home() }
    }

    private fun renderNewsMp4(script: String, headline: String) {
        setup("MP4 वीडियो बनाया जा रहा है...")
        label("कृपया ऐप खुला रखें। फोटो की संख्या और अवधि के अनुसार समय लगेगा।")

        Thread {
            try {
                val (width, height) = when (newsRatio) {
                    "16:9" -> 1920 to 1080
                    "4:5" -> 1080 to 1350
                    "1:1" -> 1080 to 1080
                    else -> 1080 to 1920
                }
                val outputName = "AIStudio_News_${System.currentTimeMillis()}.mp4"
                val outputFile = File(cacheDir, outputName)
                renderSilentMp4(outputFile, width, height, script, headline)

                val saved = saveMp4ToDownloads(outputFile, outputName)
                runOnUiThread {
                    setup("News Video तैयार है!")
                    label("फाइल: $outputName")
                    label("Resolution: ${width} × ${height}")
                    label("Photos: ${newsPhotoUris.size} | हर फोटो: $newsPhotoSeconds सेकंड")
                    label("स्थान: $saved")
                    label("नोट: यह MP4 अभी बिना voiceover के है। हिंदी narration और audio mixing अगला चरण है।")
                    button("दूसरा वीडियो बनाएँ") { newsVideoMaker() }
                    button("Home") { home() }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    setup("वीडियो नहीं बन पाया")
                    label(e.message ?: "MP4 बनाने में त्रुटि हुई")
                    button("दोबारा कोशिश करें") { newsVideoMaker() }
                    button("Home") { home() }
                }
            }
        }.start()
    }

    private fun renderSilentMp4(
        output: File,
        width: Int,
        height: Int,
        script: String,
        headline: String
    ) {
        val mime = "video/avc"
        val fps = 24
        val bitRate = when {
            width >= 1920 || height >= 1920 -> 8_000_000
            else -> 5_000_000
        }
        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

        val encoder = MediaCodec.createEncoderByType(mime)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        val bufferInfo = MediaCodec.BufferInfo()
        val frameDurationUs = 1_000_000L / fps
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (width * 0.045f).coerceAtLeast(28f)
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var frameIndex = 0
            for (photoUri in newsPhotoUris) {
                val bitmap = contentResolver.openInputStream(photoUri)?.use {
                    BitmapFactory.decodeStream(it)
                } ?: throw Exception("एक फोटो पढ़ी नहीं जा सकी")

                try {
                    val photoFrames = newsPhotoSeconds * fps
                    for (localFrame in 0 until photoFrames) {
                        val progress = localFrame.toFloat() / photoFrames.coerceAtLeast(1)
                        val zoom = 1.0f + 0.06f * progress
                        val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(frame)
                        canvas.drawColor(Color.BLACK)

                        val scale = maxOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height) * zoom
                        val drawW = bitmap.width * scale
                        val drawH = bitmap.height * scale
                        val left = (width - drawW) / 2f
                        val top = (height - drawH) / 2f
                        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), paint)

                        val bandHeight = (height * 0.18f).toInt()
                        val bandPaint = Paint().apply { color = Color.argb(205, 120, 0, 0) }
                        canvas.drawRect(0f, height - bandHeight.toFloat(), width.toFloat(), height.toFloat(), bandPaint)

                        val headlineText = headline.take(65)
                        textPaint.textSize = (width * 0.045f).coerceAtLeast(28f)
                        canvas.drawText(headlineText, width * 0.04f, height - bandHeight * 0.62f, textPaint)

                        val scriptLine = script.replace('\n', ' ').take(100)
                        val smallPaint = Paint(textPaint).apply {
                            textSize = (width * 0.026f).coerceAtLeast(20f)
                        }
                        canvas.drawText(scriptLine, width * 0.04f, height - bandHeight * 0.22f, smallPaint)

                        val inputIndex = encoder.dequeueInputBuffer(10_000)
                        if (inputIndex >= 0) {
                            val input = encoder.getInputBuffer(inputIndex)
                                ?: throw Exception("Encoder input buffer उपलब्ध नहीं है")
                            input.clear()
                            argbBitmapToYuv420(frame, input, width, height)
                            encoder.queueInputBuffer(
                                inputIndex, 0, input.position(),
                                frameIndex * frameDurationUs, 0
                            )
                            frameIndex++
                        }
                        frame.recycle()

                        drainEncoder(encoder, bufferInfo, muxer, muxerStarted, trackIndex) { index ->
                            if (!muxerStarted) {
                                trackIndex = muxer!!.addTrack(index)
                                muxer!!.start()
                                muxerStarted = true
                            }
                        }
                    }
                } finally {
                    bitmap.recycle()
                }
            }

            val eosIndex = encoder.dequeueInputBuffer(10_000)
            if (eosIndex >= 0) {
                encoder.queueInputBuffer(
                    eosIndex, 0, 0, frameIndex * frameDurationUs,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }
            while (true) {
                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer!!.addTrack(encoder.outputFormat)
                            muxer!!.start()
                            muxerStarted = true
                        }
                    }
                    outIndex >= 0 -> {
                        val encoded = encoder.getOutputBuffer(outIndex)
                        if (encoded != null && bufferInfo.size > 0 && muxerStarted && trackIndex >= 0) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            muxer!!.writeSampleData(trackIndex, encoded, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
            if (!muxerStarted) throw Exception("MP4 encoder ने कोई video track नहीं बनाया")
        } finally {
            try { encoder.stop() } catch (_: Exception) {}
            encoder.release()
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            muxer?.release()
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        info: MediaCodec.BufferInfo,
        muxer: MediaMuxer?,
        muxerStarted: Boolean,
        trackIndex: Int,
        onFormat: (MediaFormat) -> Unit
    ) {
        while (true) {
            val index = encoder.dequeueOutputBuffer(info, 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> onFormat(encoder.outputFormat)
                index >= 0 -> {
                    val buffer = encoder.getOutputBuffer(index)
                    if (buffer != null && info.size > 0 && muxer != null && muxerStarted && trackIndex >= 0) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        try { muxer.writeSampleData(trackIndex, buffer, info) } catch (_: Exception) {}
                    }
                    encoder.releaseOutputBuffer(index, false)
                }
            }
        }
    }

    private fun argbBitmapToYuv420(bitmap: Bitmap, output

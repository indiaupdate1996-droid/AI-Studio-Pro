package com.aistudiopro.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.content.Intent
import android.database.ContentObserver
import android.content.res.Configuration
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
import android.media.MediaRecorder
import android.media.MediaMetadataRetriever
import android.view.View
import java.nio.ByteBuffer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.VideoView
import android.widget.Toast
import com.squareup.gifencoder.GifEncoder
import com.squareup.gifencoder.ImageOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.android.gms.tasks.Tasks
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject
import org.json.JSONArray
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var base: LinearLayout
    private var currentScreen: String = "AI Studio Pro"
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val usedAiSceneImageHashes = mutableSetOf<String>()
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
    private val editorOverlayLayers = mutableListOf<String>()
    private var editorAudioUri: Uri? = null
    private var editorAudioName: String? = null
    private var editorProjectName: String = "Untitled video"
    private var editorRatio: String = "9:16"
    private var editorLastUpdated: String = "Just now"
    private var timelineCollapsed: Boolean = false
    private var timelineZoomScale: Float = 1.0f
    private var audioRecorder: MediaRecorder? = null
    private var recordedAudioFile: File? = null
    private var isRecordingAudio: Boolean = false
    private var recordMuted: Boolean = false
    private var projectAdvancedExpanded: Boolean = false
    private var projectImportPending: Boolean = false
    private var photoDisplayMode: String = "Auto"
    private var defaultPhotoDurationSec: Float = 4.5f
    private var editorText: String = ""
    private val editorPlaybackHandler = Handler(Looper.getMainLooper())
    private var editorIsPlaying: Boolean = false
    private var editorPlaybackIndex: Int = 0
    private var editorPlaybackRunnable: Runnable? = null
    private var editorPlaybackVideoView: VideoView? = null
    private var editorPlaybackImageView: ImageView? = null
    private var editorPlaybackButton: TextView? = null
    private var editorPlaybackClockView: TextView? = null
    private val editorTimelineClipViews = mutableListOf<View>()
    private val editorClipDurationsMs = mutableListOf<Long>()
    private var editorPlaybackElapsedBeforeMs: Long = 0L
    private var editorTimelineSeekRunnable: Runnable? = null
    private var editorTimelineSeekMs: Long = 0L
    private var editorPlaybackItemStartedAtMs: Long = 0L
    private val editorPhotosRequest = 46
    private val editorAudioRequest = 47
    private val debugScannerRequestCode = 51
    private var pendingDebugScannerAfterPermission = false

    @Volatile
    private var isBackgroundScanning = false

    @Volatile
    private var stopScanRequested = false
    private var backgroundScanThread: Thread? = null
    private val newPhotoQueue = java.util.Collections.synchronizedList(mutableListOf<Uri>())
    private var mediaStoreObserver: ContentObserver? = null
    private var observerRegistered = false
    
@Volatile
    private var lastAiStatus: String = "Not attempted"
    
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestStartupPermissions()
        registerNewImageWatcher()
        tts = TextToSpeech(this, this)
        splashScreen()
    }
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == debugScannerRequestCode && pendingDebugScannerAfterPermission) {
            pendingDebugScannerAfterPermission = false
            runDebugMediaStoreScanner(requestIfMissing = false)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        if (currentScreen == "Video Editor") {
            videoEditor()
        }
    }

    private fun splashScreen() {
        currentScreen = "Splash"

        val root = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.rgb(4, 10, 30),
                    Color.rgb(5, 5, 18),
                    Color.rgb(12, 8, 35)
                )
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(24), dp(22), dp(24))
        }

        val logoFrame = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(0, 190, 255), Color.rgb(190, 35, 255), Color.rgb(255, 90, 145))
            ).apply {
                cornerRadius = dp(34).toFloat()
            }
            elevation = dp(16).toFloat()
        }

        val logoInner = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(30).toFloat()
                setColor(Color.rgb(12, 10, 32))
            }
        }

        val logoResId = resources.getIdentifier("app_logo", "drawable", packageName)
        if (logoResId != 0) {
            val logoView = ImageView(this).apply {
                setImageResource(logoResId)
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(18), dp(18), dp(18), dp(18))
            }
            logoInner.addView(
                logoView,
                FrameLayout.LayoutParams(-1, -1).apply {
                    setMargins(dp(8), dp(8), dp(8), dp(8))
                }
            )
        } else {
            logoInner.addView(TextView(this).apply {
                text = "▶"
                textSize = 72f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }, FrameLayout.LayoutParams(-1, -1))
            logoInner.addView(TextView(this).apply {
                text = "AI"
                textSize = 23f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }, FrameLayout.LayoutParams(-1, -1))
        }

        logoFrame.addView(
            logoInner,
            FrameLayout.LayoutParams(-1, -1).apply {
                setMargins(dp(5), dp(5), dp(5), dp(5))
            }
        )
        content.addView(
            logoFrame,
            LinearLayout.LayoutParams(dp(172), dp(172)).apply {
                bottomMargin = dp(28)
            }
        )

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        titleRow.addView(TextView(this).apply {
            text = "AI Studio"
            textSize = 34f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD_ITALIC)
        })
        titleRow.addView(TextView(this).apply {
            text = " Pro "
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD_ITALIC)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(255, 65, 125), Color.rgb(125, 45, 255))
            ).apply {
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(8), dp(2), dp(8), dp(2))
        })
        content.addView(titleRow)

        content.addView(TextView(this).apply {
            text = "Create  •  Edit  •  Generate  •  Publish"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(235, 232, 250))
            setPadding(0, dp(14), 0, dp(18))
        })

        val accentLine = View(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.TRANSPARENT, Color.rgb(190, 55, 255), Color.rgb(30, 180, 255), Color.TRANSPARENT)
            ).apply { cornerRadius = dp(4).toFloat() }
        }
        content.addView(accentLine, LinearLayout.LayoutParams(dp(250), dp(3)).apply {
            bottomMargin = dp(30)
        })

        val featureRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        listOf("▶", "▧", "♫", "T", "✦", "AI").forEach { symbol ->
            val tile = TextView(this).apply {
                text = symbol
                textSize = if (symbol == "AI") 17f else 23f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.argb(45, 80, 90, 180))
                    setStroke(dp(1), Color.rgb(112, 72, 190))
                }
            }
            featureRow.addView(tile, LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                leftMargin = dp(5)
                rightMargin = dp(5)
            })
        }
        content.addView(featureRow, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(54)
        })

        val spinner = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.rgb(185, 90, 255))
        }
        content.addView(spinner, LinearLayout.LayoutParams(dp(48), dp(48)).apply {
            bottomMargin = dp(10)
        })

        content.addView(TextView(this).apply {
            text = "Loading..."
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        })

        val bottomFilm = TextView(this).apply {
            text = "▰  ▰  ▰  ▰  ▰  ▰  ▰  ▰  ▰"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(100, 65, 180))
            alpha = 0.75f
        }

        root.addView(
            content,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        )
        root.addView(
            bottomFilm,
            FrameLayout.LayoutParams(-1, dp(42), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(8)
            }
        )

        window.statusBarColor = Color.rgb(4, 10, 30)
        window.navigationBarColor = Color.rgb(4, 6, 18)
        setContentView(root)
        splashHandler.removeCallbacks(splashRunnable)
        splashHandler.postDelayed(splashRunnable, 2200L)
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

        val hasProject = editorPhotos.isNotEmpty() || editorAudioUri != null || editorText.isNotBlank() || editorOverlayLayers.isNotEmpty()
        if (hasProject) {
            val projectCard = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(Color.rgb(22, 24, 30))
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setOnClickListener { videoEditor() }
            }
            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.BLACK)
                editorPhotos.firstOrNull()?.let { uri ->
                    try {
                        contentResolver.openInputStream(uri)?.use {
                            setImageBitmap(BitmapFactory.decodeStream(it))
                        }
                    } catch (_: Exception) {
                    }
                }
            }
            projectCard.addView(thumb, LinearLayout.LayoutParams(dp(96), dp(58)))
            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
            }
            val durSec = editorPhotos.size * newsPhotoSeconds
            infoCol.addView(TextView(this).apply {
                text = editorProjectName
                textSize = 15f
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            infoCol.addView(TextView(this).apply {
                text = "$editorRatio • ${editorPhotos.size} clips • ${durSec}s • $editorLastUpdated"
                textSize = 12f
                setTextColor(Color.rgb(165, 172, 184))
                setPadding(0, dp(4), 0, 0)
            })
            projectCard.addView(infoCol, LinearLayout.LayoutParams(0, -2, 1f))
            root.addView(
                projectCard,
                android.widget.RelativeLayout.LayoutParams(
                    android.widget.RelativeLayout.LayoutParams.MATCH_PARENT,
                    android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    addRule(android.widget.RelativeLayout.BELOW, createCard.id)
                    leftMargin = dp(16)
                    rightMargin = dp(16)
                    topMargin = dp(16)
                }
            )
        } else {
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
        }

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
                if (!projectImportPending) {
                    editorPhotos.clear()
                    editorOverlayLayers.clear()
                }
                editorAudioUri = null
                editorAudioName = null
                editorText = ""
                editorLastUpdated = "Just now"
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

    private fun ensureMediaPermissions() {
        val neededPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                android.Manifest.permission.READ_MEDIA_IMAGES,
                android.Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val missing = neededPermissions.filter {
            checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 49)
        }
    }

    private fun videoEditor() {
        splashHandler.removeCallbacks(splashRunnable)
        stopEditorPlayback()
        currentScreen = "Video Editor"
        editorTimelineClipViews.clear()
        editorPlaybackClockView = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(11, 12, 14))
            setPadding(dp(8), dp(14), dp(26), dp(10))
        }

        fun openInAppMediaPicker(filterType: String = "All", folderFilter: String = "All") {
            ensureMediaPermissions()
            data class MediaEntry(val title: String, val uri: Uri, val kind: String, val bucket: String)
            val entries = mutableListOf<MediaEntry>()
            val buckets = linkedSetOf("All")

            fun queryCollection(collection: Uri, kind: String) {
                try {
                    val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.MediaColumns.BUCKET_DISPLAY_NAME
                    } else {
                        MediaStore.MediaColumns.DISPLAY_NAME
                    }
                    contentResolver.query(
                        collection,
                        arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, bucketCol),
                        null,
                        null,
                        "${MediaStore.MediaColumns.DATE_ADDED} DESC"
                    )?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        val bIdx = cursor.getColumnIndex(bucketCol)
                        var count = 0
                        while (cursor.moveToNext() && count < 48) {
                            val id = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                            if (id >= 0) {
                                val uri = Uri.withAppendedPath(collection, id.toString())
                                val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: kind else kind
                                val bucket = if (bIdx >= 0) cursor.getString(bIdx) ?: "Other" else "Other"
                                buckets.add(bucket)
                                entries.add(MediaEntry(name, uri, kind, bucket))
                                count++
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }

            if (filterType == "All" || filterType == "Image") {
                queryCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "Image")
            }
            if (filterType == "All" || filterType == "Video") {
                queryCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Video")
            }
            val filtered = entries.filter { folderFilter == "All" || it.bucket.equals(folderFilter, true) }

            var activeDialog: AlertDialog? = null
            val sheet = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.rgb(16, 18, 22))
                setPadding(dp(10), dp(10), dp(10), dp(10))
            }
            val topBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), 0, dp(4), dp(8))
            }
            topBar.addView(TextView(this).apply {
                text = "✕"
                textSize = 20f
                setTextColor(Color.WHITE)
                setPadding(dp(8), dp(2), dp(14), dp(2))
                setOnClickListener { activeDialog?.dismiss() }
            })
            topBar.addView(TextView(this).apply {
                text = "Media • $filterType • $folderFilter"
                textSize = 15f
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }, LinearLayout.LayoutParams(0, -2, 1f))
            topBar.addView(TextView(this).apply {
                text = "Files"
                textSize = 13f
                setTextColor(Color.rgb(255, 110, 115))
                setPadding(dp(10), dp(6), dp(10), dp(6))
                setOnClickListener {
                    activeDialog?.dismiss()
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                    startActivityForResult(intent, editorPhotosRequest)
                }
            })
            sheet.addView(topBar)

            val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val sideScroll = ScrollView(this).apply {
                setBackgroundColor(Color.rgb(22, 24, 30))
                setPadding(dp(4), dp(6), dp(4), dp(6))
            }
            val sideCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            listOf("All", "Image", "Video").forEach { kind ->
                val active = filterType == kind
                sideCol.addView(TextView(this).apply {
                    text = kind
                    textSize = 12f
                    setTextColor(if (active) Color.WHITE else Color.rgb(165, 170, 180))
                    setBackgroundColor(if (active) Color.rgb(220, 56, 62) else Color.TRANSPARENT)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    setOnClickListener { activeDialog?.dismiss(); openInAppMediaPicker(kind, folderFilter) }
                }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
            }
            buckets.take(8).forEach { bucket ->
                val active = folderFilter.equals(bucket, true)
                sideCol.addView(TextView(this).apply {
                    text = bucket
                    textSize = 11f
                    setSingleLine(true)
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(if (active) Color.rgb(255, 120, 125) else Color.rgb(185, 190, 200))
                    setBackgroundColor(if (active) Color.rgb(44, 28, 32) else Color.TRANSPARENT)
                    setPadding(dp(8), dp(7), dp(8), dp(7))
                    setOnClickListener { activeDialog?.dismiss(); openInAppMediaPicker(filterType, bucket) }
                }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(2) })
            }
            sideScroll.addView(sideCol)
            body.addView(sideScroll, LinearLayout.LayoutParams(dp(116), -1))

            val gridScroll = ScrollView(this).apply { setPadding(dp(10), 0, 0, 0) }
            val gridCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val pendingThumbs = mutableListOf<Pair<ImageView, MediaEntry>>()
            if (filtered.isEmpty()) {
                gridCol.addView(TextView(this).apply {
                    text = "Is filter/folder mein media nahi mila. 'Files' se chunein."
                    textSize = 13f
                    setTextColor(Color.rgb(175, 180, 190))
                    setPadding(dp(8), dp(16), dp(8), dp(16))
                })
            } else {
                val cols = 4
                filtered.chunked(cols).forEach { rowItems ->
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    rowItems.forEach { item ->
                        val cell = FrameLayout(this).apply {
                            setBackgroundColor(Color.rgb(28, 31, 38))
                            setOnClickListener {
                                editorPhotos.add(item.uri)
                                editorLastUpdated = "Just now"
                                toast("Added: ${item.title}")
                                activeDialog?.dismiss()
                                videoEditor()
                            }
                        }
                        val thumb = ImageView(this).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            setBackgroundColor(Color.rgb(34, 37, 44))
                        }
                        pendingThumbs.add(thumb to item)
                        cell.addView(thumb, FrameLayout.LayoutParams(-1, -1))
                        if (item.kind == "Video") {
                            cell.addView(TextView(this).apply {
                                text = "▶ VID"
                                textSize = 10f
                                setTextColor(Color.WHITE)
                                setBackgroundColor(Color.argb(170, 0, 0, 0))
                                setPadding(dp(6), dp(2), dp(6), dp(2))
                            }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START))
                        }
                        row.addView(cell, LinearLayout.LayoutParams(0, dp(88), 1f).apply {
                            rightMargin = dp(6)
                            bottomMargin = dp(6)
                        })
                    }
                    repeat(cols - rowItems.size) { row.addView(View(this), LinearLayout.LayoutParams(0, dp(88), 1f)) }
                    gridCol.addView(row)
                }
            }
            gridScroll.addView(gridCol)
            body.addView(gridScroll, LinearLayout.LayoutParams(0, -1, 1f))
            sheet.addView(body, LinearLayout.LayoutParams(-1, dp(280)))

            activeDialog = AlertDialog.Builder(this).setView(sheet).create()
            activeDialog.show()
            activeDialog.window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.96f).toInt(),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            )

            Thread {
                pendingThumbs.forEach { (target, entry) ->
                    var bitmap: Bitmap? = null
                    try {
                        if (entry.kind == "Image") {
                            val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                            contentResolver.openInputStream(entry.uri)?.use { stream ->
                                bitmap = BitmapFactory.decodeStream(stream, null, options)
                            }
                        } else if (entry.kind == "Video") {
                            val retriever = android.media.MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(this@MainActivity, entry.uri)
                                bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                                    retriever.getScaledFrameAtTime(
                                        1_000_000L,
                                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                        320,
                                        180
                                    ) ?: retriever.getScaledFrameAtTime(
                                        0L,
                                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                        320,
                                        180
                                    )
                                } else {
                                    retriever.getFrameAtTime(
                                        1_000_000L,
                                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                                    ) ?: retriever.getFrameAtTime(
                                        0L,
                                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                                    )
                                }
                                bitmap?.let { frame ->
                                    if (frame.width > 480 || frame.height > 480) {
                                        val scale = minOf(480f / frame.width, 480f / frame.height)
                                        val small = Bitmap.createScaledBitmap(
                                            frame,
                                            (frame.width * scale).toInt().coerceAtLeast(1),
                                            (frame.height * scale).toInt().coerceAtLeast(1),
                                            true
                                        )
                                        if (small !== frame) frame.recycle()
                                        bitmap = small
                                    }
                                }
                            } finally {
                                try { retriever.release() } catch (_: Exception) { }
                            }
                        }
                    } catch (_: Exception) {
                    }
                    val result = bitmap
                    if (result != null) {
                        runOnUiThread {
                            if (!isFinishing && target.isAttachedToWindow && activeDialog?.isShowing == true) {
                                target.setImageBitmap(result)
                            } else if (!result.isRecycled) {
                                result.recycle()
                            }
                        }
                    }
                }
            }.start()
        }

        fun openInAppAudioBrowser(tab: String = "Music") {
            var activeDialog: AlertDialog? = null
            val sheet = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.rgb(18, 20, 25))
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            sheet.addView(TextView(this).apply {
                text = "Audio Browser  •  $tab"
                textSize = 16f
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })

            val tabRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(10), 0, dp(10))
            }
            listOf("Music", "Recorded", "My Assets").forEach { t ->
                val sel = t == tab
                tabRow.addView(TextView(this).apply {
                    text = t
                    textSize = 12f
                    setTextColor(if (sel) Color.WHITE else Color.rgb(175, 180, 190))
                    setBackgroundColor(if (sel) Color.rgb(220, 56, 62) else Color.rgb(32, 36, 44))
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    setOnClickListener { activeDialog?.dismiss(); openInAppAudioBrowser(t) }
                }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
            }
            sheet.addView(tabRow)

            val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            if (tab == "Music" || tab == "My Assets") {
                val bundledRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundColor(Color.rgb(28, 34, 44))
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    setOnClickListener {
                        try {
                            val out = File(cacheDir, "default_news_anchor.mp3")
                            assets.open("default_news_anchor.mp3").use { input ->
                                FileOutputStream(out).use { output -> input.copyTo(output) }
                            }
                            editorAudioUri = Uri.fromFile(out)
                            editorAudioName = "Default News Voice"
                            editorLastUpdated = "Just now"
                            activeDialog?.dismiss()
                            videoEditor()
                        } catch (_: Exception) {
                            toast("Bundled audio nahi mila")
                        }
                    }
                }
                bundledRow.addView(TextView(this).apply {
                    text = "♫ Default News Anchor Voice (Bundled)"
                    textSize = 13f
                    setTextColor(Color.WHITE)
                }, LinearLayout.LayoutParams(0, -2, 1f))
                bundledRow.addView(TextView(this).apply {
                    text = "▶"
                    textSize = 16f
                    setTextColor(Color.rgb(120, 210, 255))
                    setPadding(dp(12), 0, dp(4), 0)
                    setOnClickListener { playBundledNewsVoice() }
                })
                listCol.addView(bundledRow)
            }

            if (tab == "Recorded") {
                val recFile = recordedAudioFile
                if (recFile != null && recFile.exists()) {
                    val recRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setBackgroundColor(Color.rgb(36, 28, 32))
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        setOnClickListener {
                            editorAudioUri = Uri.fromFile(recFile)
                            editorAudioName = recFile.name
                            editorLastUpdated = "Just now"
                            activeDialog?.dismiss()
                            videoEditor()
                        }
                    }
                    recRow.addView(TextView(this).apply {
                        text = "🎙 ${recFile.name}"
                        textSize = 13f
                        setTextColor(Color.WHITE)
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                    recRow.addView(TextView(this).apply {
                        text = "▶"
                        textSize = 16f
                        setTextColor(Color.rgb(255, 130, 130))
                        setOnClickListener { playAudio(Uri.fromFile(recFile)) }
                    })
                    listCol.addView(recRow)
                } else {
                    listCol.addView(TextView(this).apply {
                        text = "Abhi koi recording nahi hai. REC se record karein."
                        textSize = 13f
                        setTextColor(Color.rgb(175, 180, 190))
                    })
                }
            }

            val scroll = ScrollView(this).apply { addView(listCol) }
            sheet.addView(scroll, LinearLayout.LayoutParams(-1, dp(160)))

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dp(10), 0, 0)
            }
            btnRow.addView(Button(this).apply {
                text = "More from Files"
                isAllCaps = false
                setOnClickListener {
                    activeDialog?.dismiss()
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "audio/*"
                    }
                    startActivityForResult(intent, editorAudioRequest)
                }
            })
            btnRow.addView(Button(this).apply {
                text = "Close"
                isAllCaps = false
                setOnClickListener { activeDialog?.dismiss() }
            }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8) })
            sheet.addView(btnRow)

            activeDialog = AlertDialog.Builder(this).setView(sheet).create()
            activeDialog.show()
        }

        fun openLayerWheel() {
            var activeDialog: AlertDialog? = null
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.rgb(20, 22, 27))
                setPadding(dp(20), dp(18), dp(20), dp(18))
            }
            box.addView(TextView(this).apply {
                text = "Layer"
                textSize = 16f
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            val wheel = FrameLayout(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.rgb(30, 33, 40))
                    setStroke(dp(1), Color.rgb(70, 76, 88))
                }
            }
            fun layerBtn(title: String, gravityFlag: Int, mx: Int = 0, my: Int = 0, action: () -> Unit) {
                wheel.addView(TextView(this).apply {
                    text = title
                    textSize = 11f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    setOnClickListener { activeDialog?.dismiss(); action() }
                }, FrameLayout.LayoutParams(dp(64), dp(34), gravityFlag).apply {
                    leftMargin = dp(mx); rightMargin = dp(mx); topMargin = dp(my); bottomMargin = dp(my)
                })
            }
            layerBtn("Media", Gravity.TOP or Gravity.CENTER_HORIZONTAL, my = 14) { openInAppMediaPicker("Image") }
            layerBtn("Effect", Gravity.TOP or Gravity.END, mx = 16, my = 52) {
                editorOverlayLayers.add("Effect: Zoom")
                videoEditor()
            }
            layerBtn("Sticker", Gravity.BOTTOM or Gravity.END, mx = 22, my = 46) {
                editorOverlayLayers.add("Sticker: Badge")
                videoEditor()
            }
            layerBtn("Handwriting", Gravity.BOTTOM or Gravity.START, mx = 10, my = 46) {
                editorOverlayLayers.add("Handwriting")
                videoEditor()
            }
            layerBtn("Text", Gravity.TOP or Gravity.START, mx = 18, my = 52) {
                setup("Text Layer")
                val input = EditText(this@MainActivity).apply {
                    minLines = 3
                    setText(editorText)
                    hint = "वीडियो पर दिखने वाला टेक्स्ट लिखें"
                    setTextColor(Color.WHITE)
                    setHintTextColor(Color.LTGRAY)
                }
                base.addView(input, LinearLayout.LayoutParams(-1, -2))
                button("टेक्स्ट सेव करें") { editorText = input.text.toString(); editorLastUpdated = "Just now"; videoEditor() }
                button("रद्द करें") { videoEditor() }
            }
            wheel.addView(TextView(this).apply {
                text = "✕"
                textSize = 18f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.rgb(215, 58, 64))
                }
                setOnClickListener { activeDialog?.dismiss() }
            }, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))

            box.addView(wheel, LinearLayout.LayoutParams(dp(210), dp(210)).apply { topMargin = dp(12) })
            activeDialog = AlertDialog.Builder(this).setView(box).create()
            activeDialog.show()
        }

        fun openRecordPanel() {
            var activeDialog: AlertDialog? = null
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundColor(Color.rgb(20, 22, 27))
                setPadding(dp(20), dp(18), dp(20), dp(18))
            }
            panel.addView(TextView(this).apply {
                text = if (isRecordingAudio) "Recording..." else "Voice Record"
                textSize = 16f
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, dp(12))
            }
            row.addView(Button(this).apply {
                text = if (isRecordingAudio) "Stop" else "Start"
                isAllCaps = false
                setOnClickListener {
                    if (!isRecordingAudio) {
                        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 50)
                            toast("Microphone permission allow karein")
                            return@setOnClickListener
                        }
                        try {
                            val outFile = File(cacheDir, "rec_${System.currentTimeMillis()}.m4a")
                            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this@MainActivity) else MediaRecorder()
                            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                            recorder.setOutputFile(outFile.absolutePath)
                            recorder.prepare()
                            recorder.start()
                            audioRecorder = recorder
                            recordedAudioFile = outFile
                            isRecordingAudio = true
                            activeDialog?.dismiss()
                            openRecordPanel()
                        } catch (e: Exception) {
                            toast("Record start nahi hua: ${e.message}")
                        }
                    } else {
                        try {
                            audioRecorder?.stop()
                        } catch (_: Exception) {
                        }
                        audioRecorder?.release()
                        audioRecorder = null
                        isRecordingAudio = false
                        recordedAudioFile?.let { file ->
                            if (!recordMuted) {
                                editorAudioUri = Uri.fromFile(file)
                                editorAudioName = file.name
                                editorLastUpdated = "Just now"
                            }
                        }
                        activeDialog?.dismiss()
                        videoEditor()
                    }
                }
            })
            row.addView(Button(this).apply {
                text = if (recordMuted) "Unmute" else "Mute"
                isAllCaps = false
                setOnClickListener {
                    recordMuted = !recordMuted
                    activeDialog?.dismiss()
                    openRecordPanel()
                }
            }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) })
            panel.addView(row)
            panel.addView(Button(this).apply {
                text = "Close"
                isAllCaps = false
                setOnClickListener { activeDialog?.dismiss() }
            })
            activeDialog = AlertDialog.Builder(this).setView(panel).create()
            activeDialog.show()
        }

        val topSection = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val leftRail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(2), 0, dp(6), 0)
        }
        val leftButtons = listOf(
            "<" to { projectCreate() },
            "↩" to {
                if (editorPhotos.isNotEmpty()) {
                    editorPhotos.removeAt(editorPhotos.lastIndex)
                    editorLastUpdated = "Just now"
                    toast("आखिरी क्लिप हटाई गई")
                    videoEditor()
                } else toast("Undo के लिए कोई क्लिप नहीं")
            },
            "↪" to { exportEditorVideo() },
            "⛶" to { projectCreate() },
            "⚙" to {
                val steps = listOf(3, 4, 5, 6, 8)
                val next = steps[(steps.indexOf(newsPhotoSeconds) + 1) % steps.size]
                newsPhotoSeconds = next
                toast("हर फोटो की अवधि: ${next}s")
                videoEditor()
            }
        )
        leftButtons.forEach { (sym, action) ->
            leftRail.addView(TextView(this).apply {
                text = sym
                textSize = 19f
                setTextColor(Color.rgb(210, 214, 222))
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(9), dp(4), dp(9))
                setOnClickListener { action() }
            })
        }
        topSection.addView(leftRail, LinearLayout.LayoutParams(dp(42), -2))

        val previewHeight = if (editorRatio == "16:9" || editorRatio == "2.35:1") dp(176) else dp(204)
        val previewBox = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Video preview"
        }
        editorPhotos.firstOrNull()?.let { uri ->
            try {
                val mime = contentResolver.getType(uri).orEmpty()
                if (mime.startsWith("video/")) {
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(this@MainActivity, uri)
                        val frame = retriever.getFrameAtTime(
                            0L,
                            android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )
                        if (frame != null) preview.setImageBitmap(frame)
                    } finally {
                        try { retriever.release() } catch (_: Exception) {}
                    }
                } else {
                    contentResolver.openInputStream(uri)?.use {
                        preview.setImageBitmap(BitmapFactory.decodeStream(it))
                    }
                }
            } catch (_: Exception) {
            }
        }
        val previewVideo = VideoView(this).apply { visibility = View.GONE }
        previewBox.addView(preview, FrameLayout.LayoutParams(-1, -1))
        previewBox.addView(previewVideo, FrameLayout.LayoutParams(-1, -1))
        editorPlaybackImageView = preview
        editorPlaybackVideoView = previewVideo
        val badgeText = if (editorPhotos.isEmpty()) {
            "$editorProjectName • $editorRatio • Media चुनें"
        } else {
            "$editorProjectName • $editorRatio • ${editorPhotos.size} clips • ${newsPhotoSeconds}s"
        }
        previewBox.addView(TextView(this).apply {
            text = badgeText
            textSize = 11f
            setTextColor(Color.rgb(220, 224, 232))
            setBackgroundColor(Color.argb(145, 0, 0, 0))
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            leftMargin = dp(8); topMargin = dp(8)
        })
        topSection.addView(previewBox, LinearLayout.LayoutParams(0, previewHeight, 1f))

        val rightDock = FrameLayout(this).apply { setPadding(dp(8), dp(4), dp(14), dp(4)) }
        val wheelBg = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.rgb(24, 26, 30))
                setStroke(dp(1), Color.rgb(48, 52, 60))
            }
        }
        wheelBg.addView(TextView(this).apply {
            text = "AI"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.rgb(88, 92, 100))
            }
            setOnClickListener { toast("AI tools: Voice Clone, TTS, Talking Photo Home/Top bar se kholen.") }
        }, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
        wheelBg.addView(TextView(this).apply {
            text = "Media"
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setOnClickListener { openInAppMediaPicker() }
        }, FrameLayout.LayoutParams(dp(56), dp(30), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(8) })
        wheelBg.addView(TextView(this).apply {
            text = "REC"
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setOnClickListener { openRecordPanel() }
        }, FrameLayout.LayoutParams(dp(56), dp(30), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(8) })
        wheelBg.addView(TextView(this).apply {
            text = "Layer"
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setOnClickListener { openLayerWheel() }
        }, FrameLayout.LayoutParams(dp(52), dp(36), Gravity.START or Gravity.CENTER_VERTICAL).apply { leftMargin = dp(4) })
        wheelBg.addView(TextView(this).apply {
            text = "Audio"
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setOnClickListener { openInAppAudioBrowser() }
        }, FrameLayout.LayoutParams(dp(52), dp(36), Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dp(4) })

        rightDock.addView(wheelBg, FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER))
        rightDock.addView(TextView(this).apply {
            text = "↑"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.rgb(58, 60, 66))
            }
            setOnClickListener { exportEditorVideo() }
        }, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.TOP or Gravity.END))
        rightDock.addView(TextView(this).apply {
            text = "⌂"
            textSize = 15f
            setTextColor(Color.rgb(185, 190, 200))
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.rgb(36, 38, 44))
            }
            setOnClickListener { home() }
        }, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.BOTTOM or Gravity.START))
        rightDock.addView(TextView(this).apply {
            text = "▶"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.rgb(58, 60, 66))
            }
            text = if (editorIsPlaying) "Ⅱ" else "▶"
            editorPlaybackButton = this
            setOnClickListener {
                toggleEditorPlayback(preview, previewVideo, this)
            }
        }, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.BOTTOM or Gravity.END))
        topSection.addView(rightDock, LinearLayout.LayoutParams(dp(196), dp(212)))

        root.addView(topSection, LinearLayout.LayoutParams(-1, dp(214)))

        val timelineContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(13, 14, 17))
        }
        val timelineScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setPadding(dp(52), dp(34), dp(18), dp(18))
        }
        val timelineContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(8))
        }

        if (!timelineCollapsed) {
            val ruler = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
                setBackgroundColor(Color.rgb(20, 22, 27))
                setPadding(dp(4), dp(3), dp(4), dp(5))
            }
            val totalSeconds = (editorPhotos.size * newsPhotoSeconds).coerceAtLeast(10)
            val rulerStep = 5
            for (second in 0..totalSeconds step rulerStep) {
                val tick = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                }
                tick.addView(View(this).apply {
                    setBackgroundColor(Color.rgb(115, 121, 132))
                }, LinearLayout.LayoutParams(dp(1), dp(8)))
                tick.addView(TextView(this).apply {
                    text = "${second}s"
                    textSize = 9f
                    setTextColor(Color.rgb(160, 166, 176))
                    gravity = Gravity.CENTER
                }, LinearLayout.LayoutParams(dp(42), -2))
                val rulerTickWidth = (dp(36) * timelineZoomScale * rulerStep).toInt().coerceAtLeast(dp(40))
                ruler.addView(tick, LinearLayout.LayoutParams(rulerTickWidth, dp(28)))
            }
            val rulerScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                addView(ruler)
            }
            var syncingTimelineScroll = false
            timelineContent.addView(rulerScroll, LinearLayout.LayoutParams(-1, dp(30)).apply {
                bottomMargin = dp(7)
            })

            val laneHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, dp(8), 0)
                setBackgroundColor(Color.rgb(28, 31, 38))
            }
            laneHeader.addView(TextView(this).apply {
                text = "MEDIA"
                textSize = 9f
                setTextColor(Color.rgb(190, 196, 207))
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            laneHeader.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            laneHeader.addView(TextView(this).apply {
                text = "+ Add"
                textSize = 10f
                setTextColor(Color.rgb(255, 115, 120))
                setPadding(dp(8), dp(5), dp(4), dp(5))
                setOnClickListener { openInAppMediaPicker() }
            })
            timelineContent.addView(laneHeader, LinearLayout.LayoutParams(-1, dp(26)))

            val clipScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
            }
            val clipRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(2), dp(4), dp(4), dp(4))
                setBackgroundColor(Color.rgb(23, 25, 30))
            }

            if (editorPhotos.isEmpty()) {
                clipRow.addView(TextView(this).apply {
                    text = "Media चुनें"
                    textSize = 11f
                    setTextColor(Color.rgb(140, 145, 155))
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(8), 0, dp(8), 0)
                }, LinearLayout.LayoutParams(dp(110), dp(62)))
            } else {
                editorPhotos.forEachIndexed { index, uri ->
                    val clipDurationMs = editorClipDuration(uri)
                    val clipWidth = ((clipDurationMs / 1000f) * dp(36) * timelineZoomScale).toInt().coerceAtLeast(dp(72))
                    val clipFrame = FrameLayout(this).apply {
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = dp(5).toFloat()
                            setColor(Color.rgb(39, 45, 55))
                            setStroke(dp(1), Color.rgb(85, 96, 112))
                        }
                        clipToOutline = true
                        setOnClickListener {
                            val choices = arrayOf("इस क्लिप का Preview देखें", "एक स्थान आगे करें", "एक स्थान पीछे करें", "क्लिप हटाएँ", "रद्द करें")
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("Clip ${index + 1}")
                                .setItems(choices) { dialog, which ->
                                    when (which) {
                                        0 -> {
                                            editorIsPlaying = false
                                            editorPlaybackRunnable?.let { editorPlaybackHandler.removeCallbacks(it) }
                                            editorPlaybackRunnable = null
                                            editorPlaybackIndex = index
                                            previewEditorItem(index)
                                            editorTimelineClipViews.forEachIndexed { i, itemView ->
                                                (itemView.background as? android.graphics.drawable.GradientDrawable)?.setStroke(dp(if (i == index) 2 else 1), if (i == index) Color.rgb(255, 75, 82) else Color.rgb(85, 96, 112))
                                            }
                                        }
                                        1 -> if (index < editorPhotos.lastIndex) {
                                            val item = editorPhotos.removeAt(index)
                                            editorPhotos.add(index + 1, item)
                                            editorLastUpdated = "Just now"
                                            videoEditor()
                                        } else toast("यह आखिरी क्लिप है")
                                        2 -> if (index > 0) {
                                            val item = editorPhotos.removeAt(index)
                                            editorPhotos.add(index - 1, item)
                                            editorLastUpdated = "Just now"
                                            videoEditor()
                                        } else toast("यह पहली क्लिप है")
                                        3 -> {
                                            editorPhotos.removeAt(index)
                                            editorLastUpdated = "Just now"
                                            videoEditor()
                                        }
                                    }
                                    dialog.dismiss()
                                }.show()
                        }
                    }
                    val thumb = ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        try {
                            val mime = contentResolver.getType(uri).orEmpty()
                            if (mime.startsWith("video/")) {
                                val retriever = android.media.MediaMetadataRetriever()
                                try {
                                    retriever.setDataSource(this@MainActivity, uri)
                                    val frame = retriever.getFrameAtTime(
                                        0L,
                                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                                    )
                                    if (frame != null) setImageBitmap(frame)
                                } finally {
                                    try { retriever.release() } catch (_: Exception) {}
                                }
                            } else {
                                contentResolver.openInputStream(uri)?.use {
                                    setImageBitmap(BitmapFactory.decodeStream(it))
                                }
                            }
                        } catch (_: Exception) {}
                    }
                    editorTimelineClipViews.add(clipFrame)
                    clipFrame.addView(thumb, FrameLayout.LayoutParams(-1, -1))
                    clipFrame.addView(TextView(this).apply {
                        text = if (contentResolver.getType(uri).orEmpty().startsWith("video/")) "▶" else "PHOTO"
                        textSize = 9f
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        setPadding(dp(4), dp(1), dp(4), dp(1))
                        setBackgroundColor(Color.argb(180, 0, 0, 0))
                    }, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))
                    clipFrame.addView(TextView(this).apply {
                        text = "${index + 1}  •  ${formatEditorTime(clipDurationMs)}"
                        textSize = 9f
                        setTextColor(Color.WHITE)
                        setPadding(dp(4), dp(2), dp(4), dp(2))
                        setBackgroundColor(Color.argb(190, 0, 0, 0))
                    }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
                    clipRow.addView(clipFrame, LinearLayout.LayoutParams(clipWidth, dp(62)).apply {
                        rightMargin = dp(4)
                    })
                }
            }
            clipScroll.addView(clipRow)
            timelineContent.addView(clipScroll, LinearLayout.LayoutParams(-1, dp(70)))

            clipScroll.setOnScrollChangeListener { _, scrollX, _, _, _ ->
                if (!syncingTimelineScroll) {
                    syncingTimelineScroll = true
                    rulerScroll.scrollTo(scrollX, 0)
                    syncingTimelineScroll = false
                    val pxPerSecond = (dp(36) * timelineZoomScale).coerceAtLeast(dp(12).toFloat())
                    val positionMs = ((scrollX / pxPerSecond) * 1000f).toLong()
                    scheduleEditorTimelineSeek(positionMs)
                }
            }
            rulerScroll.setOnScrollChangeListener { _, scrollX, _, _, _ ->
                if (!syncingTimelineScroll) {
                    syncingTimelineScroll = true
                    clipScroll.scrollTo(scrollX, 0)
                    syncingTimelineScroll = false
                    val pxPerSecond = (dp(36) * timelineZoomScale).coerceAtLeast(dp(12).toFloat())
                    val positionMs = ((scrollX / pxPerSecond) * 1000f).toLong()
                    scheduleEditorTimelineSeek(positionMs)
                }
            }
            clipScroll.post {
                val lead = (clipScroll.width / 2).coerceAtLeast(dp(40))
                clipRow.setPadding(lead, dp(4), clipScroll.width / 2, dp(4))
                ruler.setPadding(lead, dp(3), clipScroll.width / 2, dp(5))
                clipScroll.scrollTo(0, 0)
                rulerScroll.scrollTo(0, 0)
            }

            val infoRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(7), dp(5), dp(7), dp(5))
                setBackgroundColor(Color.rgb(25, 28, 34))
            }
            infoRow.addView(TextView(this).apply {
                text = "♫ ${editorAudioName ?: "Audio नहीं चुना"}"
                textSize = 10f
                setTextColor(Color.rgb(170, 205, 255))
                setSingleLine(true)
                ellipsize = android.text.TextUtils.TruncateAt.END
                setOnClickListener { openInAppAudioBrowser() }
            }, LinearLayout.LayoutParams(0, -2, 1f))
            infoRow.addView(TextView(this).apply {
                text = "T ${if (editorText.isBlank()) "Text नहीं जोड़ा" else editorText.take(18)}"
                textSize = 10f
                setTextColor(Color.rgb(232, 220, 175))
                setSingleLine(true)
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(dp(8), 0, 0, 0)
                setOnClickListener { openLayerWheel() }
            }, LinearLayout.LayoutParams(0, -2, 1f))
            timelineContent.addView(infoRow, LinearLayout.LayoutParams(-1, dp(30)).apply {
                topMargin = dp(5)
            })
        }

        timelineScroll.addView(timelineContent)
        timelineContainer.addView(timelineScroll, FrameLayout.LayoutParams(-1, -1))

        val leftTrackControls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(14, 15, 18))
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        leftTrackControls.addView(TextView(this).apply {
            text = if (timelineCollapsed) "⌄" else "⌃"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener { timelineCollapsed = !timelineCollapsed; videoEditor() }
        })
        leftTrackControls.addView(TextView(this).apply {
            text = "＋"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener {
                timelineZoomScale = (timelineZoomScale + 0.25f).coerceAtMost(2.0f)
                videoEditor()
            }
        })
        leftTrackControls.addView(TextView(this).apply {
            text = "－"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener {
                timelineZoomScale = (timelineZoomScale - 0.25f).coerceAtLeast(0.75f)
                videoEditor()
            }
        })
        timelineContainer.addView(leftTrackControls, FrameLayout.LayoutParams(dp(44), -1, Gravity.START))

        timelineContainer.addView(
            View(this).apply { setBackgroundColor(Color.rgb(255, 58, 66)) },
            FrameLayout.LayoutParams(dp(2), -1, Gravity.CENTER_HORIZONTAL)
        )

        val totalSec = editorPhotos.size * newsPhotoSeconds
        val playbackClock = TextView(this).apply {
            text = String.format(Locale.US, "00:00.000 / %02d:%02d.000", totalSec / 60, totalSec % 60)
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.rgb(220, 48, 56))
            }
            setPadding(dp(10), dp(2), dp(10), dp(2))
        }
        editorPlaybackClockView = playbackClock
        timelineContainer.addView(playbackClock, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(4) })

        timelineContainer.addView(TextView(this).apply {
            text = String.format(Locale.US, "%02d:%02d.000", totalSec / 60, totalSec % 60)
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(190, 18, 19, 23))
            setPadding(dp(6), dp(2), dp(12), dp(6))
        }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))

        root.addView(timelineContainer, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun decodeEditorPreview(uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val targetW = 1280
            val targetH = 720
            var sample = 1
            while (bounds.outWidth / sample > targetW * 2 || bounds.outHeight / sample > targetH * 2) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (_: Exception) { null }
    }

    private fun scheduleEditorTimelineSeek(positionMs: Long) {
        if (editorIsPlaying || editorPhotos.isEmpty()) return
        editorTimelineSeekMs = positionMs.coerceAtLeast(0L)
        editorTimelineSeekRunnable?.let { editorPlaybackHandler.removeCallbacks(it) }
        val task = Runnable { seekEditorTimelineTo(editorTimelineSeekMs) }
        editorTimelineSeekRunnable = task
        editorPlaybackHandler.postDelayed(task, 90L)
    }

    private fun seekEditorTimelineTo(positionMs: Long) {
        if (editorPhotos.isEmpty()) return
        if (editorClipDurationsMs.size != editorPhotos.size) {
            editorClipDurationsMs.clear()
            editorPhotos.forEach { editorClipDurationsMs.add(editorClipDuration(it)) }
        }
        val total = editorClipDurationsMs.sum()
        val target = positionMs.coerceIn(0L, total.coerceAtLeast(0L))
        var accumulated = 0L
        var index = 0
        while (index < editorClipDurationsMs.lastIndex && target >= accumulated + editorClipDurationsMs[index]) {
            accumulated += editorClipDurationsMs[index]
            index++
        }
        editorPlaybackIndex = index
        val localMs = (target - accumulated).coerceAtLeast(0L)
        val uri = editorPhotos[index]
        val mime = try { contentResolver.getType(uri).orEmpty() } catch (_: Exception) { "" }
        val imageView = editorPlaybackImageView ?: return
        val videoView = editorPlaybackVideoView ?: return
        try { videoView.stopPlayback() } catch (_: Exception) {}
        videoView.visibility = View.GONE
        imageView.visibility = View.VISIBLE
        if (mime.startsWith("video/")) {
            var retriever: android.media.MediaMetadataRetriever? = null
            try {
                retriever = android.media.MediaMetadataRetriever()
                retriever.setDataSource(this, uri)
                val frame = retriever.getFrameAtTime(localMs * 1000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) imageView.setImageBitmap(frame)
            } catch (_: Exception) {
            } finally {
                try { retriever?.release() } catch (_: Exception) {}
            }
        } else {
            decodeEditorPreview(uri)?.let { imageView.setImageBitmap(it) }
        }
        updateEditorPlaybackUi(index, localMs)
    }

    private fun previewEditorItem(index: Int) {
        val imageView = editorPlaybackImageView ?: return
        val videoView = editorPlaybackVideoView ?: return
        val button = editorPlaybackButton
        val uri = editorPhotos.getOrNull(index) ?: return
        val mime = try { contentResolver.getType(uri).orEmpty() } catch (_: Exception) { "" }
        try { videoView.stopPlayback() } catch (_: Exception) {}
        if (mime.startsWith("video/")) {
            imageView.visibility = View.GONE
            videoView.visibility = View.VISIBLE
            videoView.setOnPreparedListener { player ->
                player.isLooping = false
                try { videoView.seekTo(1) } catch (_: Exception) {}
                videoView.pause()
            }
            videoView.setVideoURI(uri)
        } else {
            videoView.visibility = View.GONE
            imageView.visibility = View.VISIBLE
            decodeEditorPreview(uri)?.let { imageView.setImageBitmap(it) }
        }
        button?.text = "▶"
        editorPlaybackClockView?.text = "Clip ${index + 1} Preview"
    }

    private fun formatEditorTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val minutes = safe / 60000L
        val seconds = (safe % 60000L) / 1000L
        val millis = safe % 1000L
        return String.format(Locale.US, "%02d:%02d.%03d", minutes, seconds, millis)
    }

    private fun editorClipDuration(uri: Uri): Long {
        val mime = try { contentResolver.getType(uri).orEmpty() } catch (_: Exception) { "" }
        if (!mime.startsWith("video/")) return newsPhotoSeconds.coerceAtLeast(1) * 1000L
        var retriever: android.media.MediaMetadataRetriever? = null
        return try {
            retriever = android.media.MediaMetadataRetriever()
            retriever.setDataSource(this, uri)
            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(1L) ?: 1000L
        } catch (_: Exception) {
            1000L
        } finally {
            try { retriever?.release() } catch (_: Exception) {}
        }
    }

    private fun updateEditorPlaybackUi(index: Int, itemPositionMs: Long) {
        val before = editorClipDurationsMs.take(index.coerceAtLeast(0)).sum()
        val total = editorClipDurationsMs.sum()
        val current = (before + itemPositionMs).coerceIn(0L, total.coerceAtLeast(0L))
        editorPlaybackClockView?.text = "${formatEditorTime(current)} / ${formatEditorTime(total)}"
        editorTimelineClipViews.forEachIndexed { i, view ->
            val strokeColor = if (i == index) Color.rgb(255, 75, 82) else Color.rgb(85, 96, 112)
            (view.background as? android.graphics.drawable.GradientDrawable)?.setStroke(dp(if (i == index) 2 else 1), strokeColor)
        }
    }

    private fun toggleEditorPlayback(imageView: ImageView, videoView: VideoView, button: TextView) {
        if (editorPhotos.isEmpty()) {
            toast("पहले Media से फोटो या वीडियो जोड़ें")
            return
        }
        if (editorIsPlaying) {
            editorIsPlaying = false
            editorPlaybackRunnable?.let { editorPlaybackHandler.removeCallbacks(it) }
            editorPlaybackRunnable = null
            try { if (videoView.isPlaying) videoView.pause() } catch (_: Exception) {}
            button.text = "▶"
            return
        }
        if (editorPlaybackIndex >= editorPhotos.size) editorPlaybackIndex = 0
        if (editorClipDurationsMs.size != editorPhotos.size) {
            editorClipDurationsMs.clear()
            editorPhotos.forEach { editorClipDurationsMs.add(editorClipDuration(it)) }
        }
        editorIsPlaying = true
        button.text = "Ⅱ"
        val currentUri = editorPhotos.getOrNull(editorPlaybackIndex)
        val currentMime = try { currentUri?.let { contentResolver.getType(it) }.orEmpty() } catch (_: Exception) { "" }
        if (currentMime.startsWith("video/") && videoView.visibility == View.VISIBLE) {
            try { videoView.start(); startEditorPlaybackTicker(imageView, videoView, button) } catch (_: Exception) {
                playEditorItem(editorPlaybackIndex, imageView, videoView, button)
            }
        } else {
            playEditorItem(editorPlaybackIndex, imageView, videoView, button)
        }
    }

    private fun startEditorPlaybackTicker(imageView: ImageView, videoView: VideoView, button: TextView) {
        editorPlaybackRunnable?.let { editorPlaybackHandler.removeCallbacks(it) }
        val itemIndex = editorPlaybackIndex
        val ticker = object : Runnable {
            override fun run() {
                if (!editorIsPlaying || itemIndex != editorPlaybackIndex) return
                val itemPosition = try {
                    if (videoView.visibility == View.VISIBLE) videoView.currentPosition.toLong()
                    else (SystemClock.elapsedRealtime() - editorPlaybackItemStartedAtMs).coerceAtLeast(0L)
                } catch (_: Exception) { 0L }
                updateEditorPlaybackUi(itemIndex, itemPosition)
                if (videoView.visibility != View.VISIBLE && itemPosition >= newsPhotoSeconds.coerceAtLeast(1) * 1000L) {
                    playEditorItem(itemIndex + 1, imageView, videoView, button)
                    return
                }
                editorPlaybackHandler.postDelayed(this, 100L)
            }
        }
        editorPlaybackRunnable = ticker
        editorPlaybackHandler.post(ticker)
    }

    private fun playEditorItem(index: Int, imageView: ImageView, videoView: VideoView, button: TextView) {
        if (!editorIsPlaying) return
        editorPlaybackRunnable?.let { editorPlaybackHandler.removeCallbacks(it) }
        editorPlaybackRunnable = null
        if (index >= editorPhotos.size) {
            editorIsPlaying = false
            editorPlaybackIndex = 0
            button.text = "▶"
            try { videoView.stopPlayback() } catch (_: Exception) {}
            videoView.visibility = View.GONE
            imageView.visibility = View.VISIBLE
            editorPlaybackClockView?.text = "${formatEditorTime(editorClipDurationsMs.sum())} / ${formatEditorTime(editorClipDurationsMs.sum())}"
            editorTimelineClipViews.forEach { view ->
                (view.background as? android.graphics.drawable.GradientDrawable)?.setStroke(dp(1), Color.rgb(85, 96, 112))
            }
            return
        }
        editorPlaybackIndex = index
        val uri = editorPhotos[index]
        val mime = try { contentResolver.getType(uri).orEmpty() } catch (_: Exception) { "" }
        editorPlaybackItemStartedAtMs = SystemClock.elapsedRealtime()
        updateEditorPlaybackUi(index, 0L)
        if (mime.startsWith("video/")) {
            imageView.visibility = View.GONE
            videoView.visibility = View.VISIBLE
            try {
                videoView.setOnPreparedListener { player ->
                    player.isLooping = false
                    if (editorIsPlaying) {
                        videoView.start()
                        startEditorPlaybackTicker(imageView, videoView, button)
                    }
                }
                videoView.setOnCompletionListener {
                    if (editorIsPlaying) playEditorItem(index + 1, imageView, videoView, button)
                }
                videoView.setOnErrorListener { _, what, extra ->
                    toast("यह वीडियो Preview नहीं हो पाया ($what/$extra)")
                    if (editorIsPlaying) playEditorItem(index + 1, imageView, videoView, button)
                    true
                }
                videoView.setVideoURI(uri)
            } catch (e: Exception) {
                toast("वीडियो नहीं चल पाया: ${e.message ?: "Unknown error"}")
                playEditorItem(index + 1, imageView, videoView, button)
            }
        } else {
            try { videoView.stopPlayback() } catch (_: Exception) {}
            videoView.visibility = View.GONE
            imageView.visibility = View.VISIBLE
            val bitmap = decodeEditorPreview(uri)
            if (bitmap != null) imageView.setImageBitmap(bitmap) else toast("फोटो Preview नहीं हो पाई")
            startEditorPlaybackTicker(imageView, videoView, button)
        }
    }

    private fun stopEditorPlayback() {
        editorIsPlaying = false
        editorTimelineSeekRunnable?.let { editorPlaybackHandler.removeCallbacks(it) }
        editorTimelineSeekRunnable = null
        editorPlaybackRunnable?.let { editorPlaybackHandler.removeCallbacks(it) }
        editorPlaybackRunnable = null
        try { editorPlaybackVideoView?.stopPlayback() } catch (_: Exception) {}
        editorPlaybackVideoView = null
        editorPlaybackImageView = null
        editorPlaybackButton = null
        editorPlaybackIndex = 0
        editorPlaybackItemStartedAtMs = 0L
        editorClipDurationsMs.clear()
        editorTimelineClipViews.forEach { view ->
            (view.background as? android.graphics.drawable.GradientDrawable)?.setStroke(dp(1), Color.rgb(85, 96, 112))
        }
    }

    private fun exportEditorVideo() {
        if (editorPhotos.isEmpty()) { toast("पहले Media से कम से कम एक फोटो चुनें"); return }
        val ratio = editorRatio
        val title = editorProjectName
        val text = if (editorOverlayLayers.isEmpty()) editorText else "$editorText ${editorOverlayLayers.joinToString(" | ")}".trim()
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
                val editorDurationMs = (editorPhotos.size.toLong() * newsPhotoSeconds * 1000L)
                    .coerceAtLeast(1000L)
                renderSilentMp4(silent, width, height, text, title, editorDurationMs)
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
        label("चुने/खोजे गए दृश्य: ${newsPhotoUris.size}")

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

        button("स्क्रिप्ट को दृश्यों में बाँटें") {
            val script = scriptInput.text.toString().trim()
            if (script.isEmpty()) {
                toast("पहले न्यूज़ स्क्रिप्ट लिखें या पेस्ट करें")
            } else {
                val scenes = NewsScriptPlanner.createScenes(script)
                if (scenes.isEmpty()) {
                    toast("स्क्रिप्ट में पढ़ने योग्य टेक्स्ट नहीं मिला")
                } else {
                    val preview = scenes.joinToString("\n\n") { scene ->
                        "दृश्य ${scene.index}\n${scene.narration}\n\nविजुअल संकेत: ${scene.suggestedVisualQuery}"
                    }
                    AlertDialog.Builder(this)
                        .setTitle("स्क्रिप्ट के ${scenes.size} दृश्य")
                        .setMessage(preview)
                        .setPositiveButton("ठीक है", null)
                        .show()
                }
            }
        }

        button("☁️ Google Photos / Cloud से मीडिया चुनें") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(intent, 46)
        }

        button("🔎 Smart Media Finder: गैलरी से दृश्य खोजें") {
            val script = scriptInput.text.toString().trim()
            if (script.isEmpty()) {
                toast("पहले न्यूज़ स्क्रिप्ट पेस्ट करें")
            } else {
                val scenes = NewsScriptPlanner.createScenes(script)
                if (scenes.isEmpty()) {
                    toast("स्क्रिप्ट से दृश्य नहीं बन पाए")
                } else {
                    findGalleryMediaForScenes(scenes)
                }
            }
        }
        button("⚡ Room Cache se Fast Match") {
            val script = scriptInput.text.toString().trim()
            if (script.isEmpty()) {
                toast("पहले न्यूज़ स्क्रिप्ट पेस्ट करें")
            } else {
                CoroutineScope(Dispatchers.Main).launch {
                    val results = StudioIntegrationBridge.matchScriptScenes(
                        context = this@MainActivity,
                        script = script
                    )
                    val usedUris = linkedSetOf<String>()
                    val cachePool = try {
                        kotlinx.coroutines.withContext(Dispatchers.IO) {
                            AiStudioDatabase.getInstance(this@MainActivity).mediaIndexDao().getAll()
                        }
                    } catch (_: Exception) {
                        emptyList()
                    }

                    val pickedForScenes = results.map { res ->
                        val uniqueMatch = res.matches
                            .mapNotNull { it.item }
                            .firstOrNull { item ->
                                item.uri.isNotBlank() && item.uri !in usedUris
                            }
                        val fallbackItem = cachePool.firstOrNull { row ->
                            row.uri.isNotBlank() && row.uri !in usedUris
                        }
                        val chosenUri = uniqueMatch?.uri ?: fallbackItem?.uri
                        val chosenName = uniqueMatch?.displayName
                            ?: fallbackItem?.displayName
                            ?: "No cached match"
                        if (!chosenUri.isNullOrBlank()) {
                            usedUris += chosenUri
                        }
                        Triple(res.scene.index, chosenName, chosenUri)
                    }

                    val summary = pickedForScenes.joinToString("\n\n") { (idx, name, _) ->
                        "दृश्य $idx: $name"
                    }
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Room Cache Matches")
                        .setMessage(summary.ifBlank { "Abhi media_index khali hai." })
                        .setPositiveButton("ठीक है") { _, _ ->
                            val uris = pickedForScenes
                                .mapNotNull { it.third }
                                .map { Uri.parse(it) }
                                .distinct()
                            if (uris.isNotEmpty()) {
                                newsPhotoUris.clear()
                                newsPhotoUris.addAll(uris)
                                toast("${uris.size} अलग-अलग दृश्य set हो गए")
                                newsVideoMaker()
                            } else {
                                toast("Cache se कोई URI नहीं मिला")
                            }
                        }
                        .show()
                }
            }
        }
        button("⏹ Stop Background Scan") {
            stopContinuousScanner()
        }
        button("🧪 Debug MediaStore Scanner") {
            runDebugMediaStoreScanner()
        }
        label("चुनी हुई सेटिंग: $newsRatio | हर फोटो $newsPhotoSeconds सेकंड")
        label("यह संस्करण फोटो, हल्का zoom, हेडलाइन और स्क्रिप्ट टेक्स्ट के साथ MP4 बनाएगा। अभी वीडियो में आवाज़ शामिल नहीं है।")

        button("फोटो चयन हटाएँ") {
            newsPhotoUris.clear()
            newsVideoMaker()
        }
        button("MP4 न्यूज़ वीडियो बनाएँ") {
            newsHeadline = headlineInput.text.toString().trim().ifEmpty { "India Update" }
            val script = scriptInput.text.toString().trim()
            if (script.isEmpty()) {
                toast("पहले न्यूज़ स्क्रिप्ट लिखें या पेस्ट करें")
            } else {
                renderNewsMp4(script, newsHeadline)
            }
        }
        button("वापस") { home() }
    }

    /**
     * Scans indexed image/video collections across every available MediaStore volume.
     * Prioritizes whatsapp_save, downsamples images for ML Kit, skips heavy video decoding
     * during bulk scan, and shows live dashboard + matches.
     */
    private fun requestStartupPermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed += android.Manifest.permission.READ_MEDIA_IMAGES
            needed += android.Manifest.permission.READ_MEDIA_VIDEO
        } else {
            needed += android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        needed += android.Manifest.permission.RECORD_AUDIO
        val missing = needed.filter {
            checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 49)
        }
    }
private fun buildSceneMediaPlans(
    scenes: List<String>,
    headline: String,
    candidatesByScene: Map<Int, List<Uri>>
): List<SceneMediaPlan> {
    val usedHashes = mutableSetOf<Long>()
    return scenes.mapIndexed { index, caption ->
        val candidates = candidatesByScene[index].orEmpty()
        SceneMediaGuard.planSceneMedia(
            context = this,
            sceneIndex = index,
            hindiCaption = caption,
            headline = headline,
            candidates = candidates,
            usedHashes = usedHashes,
            duplicateThreshold = 8
        )
    }
}
private fun showSceneFallbackDialog(
    plan: SceneMediaPlan,
    onRetryAi: (SceneMediaPlan) -> Unit,
    onPickGallery: (SceneMediaPlan) -> Unit,
    onUseCleanCard: (SceneMediaPlan) -> Unit
) {
    val options = plan.fallbackOptions.toTypedArray()
    android.app.AlertDialog.Builder(this)
        .setTitle("दृश्य ${plan.sceneIndex + 1} के लिए विकल्प चुनें")
        .setMessage(plan.rejectionReason ?: "संबंधित फ़ोटो नहीं मिली।")
        .setItems(options) { _, which ->
            when (which) {
                0 -> onRetryAi(plan)
                1 -> onPickGallery(plan)
                2 -> onUseCleanCard(plan)
            }
        }
        .setCancelable(false)
        .show()
}
private fun finalizeNewsMp4WithAudio(
    rawMp4: java.io.File,
    voiceFile: java.io.File?,
    bgMusicFile: java.io.File?,
    finalMp4: java.io.File
): java.io.File {
    val ok = NewsAudioMuxer.muxVideoWithMixedAudio(
        videoMp4 = rawMp4,
        voiceFile = voiceFile,
        bgMusicFile = bgMusicFile,
        outputMp4 = finalMp4,
        bgVolume = 0.15f
    )
    return if (ok && finalMp4.exists()) finalMp4 else rawMp4
}
    private fun registerNewImageWatcher() {
        if (observerRegistered) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                if (stopScanRequested) return
                val targetUri = uri ?: MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                synchronized(newPhotoQueue) {
                    if (targetUri.toString() !in newPhotoQueue.map { it.toString() }) {
                        newPhotoQueue.add(targetUri)
                    }
                }
                if (!isBackgroundScanning) {
                    startContinuousScanner(emptyList())
                }
            }
        }
        try {
            contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            mediaStoreObserver = observer
            observerRegistered = true
        } catch (_: Exception) {
        }
    }

    private fun stopContinuousScanner() {
        stopScanRequested = true
        isBackgroundScanning = false
        toast("Background scan band kar diya gaya")
    }

    private fun startContinuousScanner(scenes: List<NewsScene>) {
        if (isBackgroundScanning) return
        stopScanRequested = false
        isBackgroundScanning = true
        backgroundScanThread = Thread {
            try {
                val dao = AiStudioDatabase.getInstance(applicationContext).mediaIndexDao()
                val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
                try {
                    while (!stopScanRequested) {
                        val cachedRows = try {
                            kotlinx.coroutines.runBlocking(Dispatchers.IO) { dao.getAll() }
                        } catch (_: Exception) {
                            emptyList()
                        }
                        val cachedByUri = cachedRows.associateBy { it.uri }
                        val cachedByName = cachedRows.associateBy { it.displayName.lowercase(Locale.ROOT) }

                        val pending = mutableListOf<Uri>()
                        synchronized(newPhotoQueue) {
                            pending.addAll(newPhotoQueue)
                            newPhotoQueue.clear()
                        }

                        val candidates = if (pending.isNotEmpty()) {
                            pending.filter { it != MediaStore.Images.Media.EXTERNAL_CONTENT_URI }
                        } else {
                            queryRecentImageUris(limit = 250)
                        }

                        val batchRows = mutableListOf<MediaIndexEntity>()
                        for (uri in candidates) {
                            if (stopScanRequested) break
                            val name = queryDisplayName(uri) ?: uri.lastPathSegment ?: "img"
                            val existing = cachedByUri[uri.toString()] ?: cachedByName[name.lowercase(Locale.ROOT)]
                            if (existing != null && existing.labelsText.isNotBlank()) continue

                            val labels = try {
                                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                val bmp = contentResolver.openInputStream(uri)?.use {
                                    BitmapFactory.decodeStream(it, null, opts)
                                }
                                if (bmp != null) {
                                    try {
                                        val image = InputImage.fromBitmap(bmp, 0)
                                        Tasks.await(labeler.process(image))
                                            .filter { it.confidence >= 0.35f }
                                            .map { it.text.lowercase(Locale.ROOT) }
                                            .distinct()
                                    } finally {
                                        bmp.recycle()
                                    }
                                } else {
                                    emptyList()
                                }
                            } catch (_: Exception) {
                                emptyList()
                            }

                            if (labels.isNotEmpty()) {
                                val nowMs = System.currentTimeMillis()
                                batchRows += MediaIndexEntity(
                                    uri = uri.toString(),
                                    displayName = name,
                                    mediaType = "image",
                                    bucketName = "",
                                    labelsText = labels.joinToString(", "),
                                    dateAddedSec = nowMs / 1000L,
                                    lastScannedMs = nowMs
                                )
                            }
                        }

                        if (batchRows.isNotEmpty()) {
                            kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                                dao.upsertAll(batchRows)
                            }
                        }

                        var waited = 0
                        while (!stopScanRequested && waited < 15_000) {
                            if (newPhotoQueue.isNotEmpty()) break
                            Thread.sleep(500)
                            waited += 500
                        }
                    }
                } finally {
                    labeler.close()
                }
            } finally {
                isBackgroundScanning = false
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    private fun queryRecentImageUris(limit: Int): List<Uri> {
        val result = mutableListOf<Uri>()
        val volumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.getExternalVolumeNames(this).toList()
        } else {
            listOf("external")
        }
        for (vol in volumes) {
            val col = MediaStore.Images.Media.getContentUri(vol)
            contentResolver.query(
                col,
                arrayOf(MediaStore.Images.Media._ID),
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                while (cursor.moveToNext() && result.size < limit) {
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                    if (id >= 0) result += android.content.ContentUris.withAppendedId(col, id)
                }
            }
        }
        return result
    }

    private fun findGalleryMediaForScenes(scenes: List<NewsScene>) {
        startContinuousScanner(scenes)
        setup("Smart Media Finder")
        label("Cache-first scan: pehle purane AI labels se fast match, sirf nayi photos par ML Kit.")
        val progress = ProgressBar(this)
        base.addView(progress, LinearLayout.LayoutParams(-1, -2))

        val scanStartMs = System.currentTimeMillis()
        val dashboardView = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.rgb(28, 32, 44))
            text = "Cache load ho raha hai..."
        }
        base.addView(dashboardView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val matchedListView = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.rgb(180, 240, 190))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            text = "Live Matches: 0 / ${scenes.size}"
        }
        base.addView(matchedListView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        Thread {
            val found = mutableListOf<Uri>()
            val details = mutableListOf<String>()
            try {
                val candidates = mutableListOf<GalleryCandidate>()
                val volumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.getExternalVolumeNames(this).toList()
                } else listOf("external")

                for (volumeName in volumes) {
                    val imgProj = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        arrayOf(
                            MediaStore.Images.Media._ID,
                            MediaStore.Images.Media.DISPLAY_NAME,
                            MediaStore.Images.Media.MIME_TYPE,
                            MediaStore.Images.Media.RELATIVE_PATH
                        )
                    } else {
                        arrayOf(
                            MediaStore.Images.Media._ID,
                            MediaStore.Images.Media.DISPLAY_NAME,
                            MediaStore.Images.Media.MIME_TYPE
                        )
                    }
                    val imageCollection = MediaStore.Images.Media.getContentUri(volumeName)
                    contentResolver.query(
                        imageCollection, imgProj, null, null,
                        "${MediaStore.Images.Media.DATE_ADDED} DESC"
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                        val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                        val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                            cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH) else -1
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idCol)
                            val name = cursor.getString(nameCol) ?: "Photo $id"
                            val mime = cursor.getString(mimeCol) ?: "image/*"
                            val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                            candidates.add(
                                GalleryCandidate(
                                    android.content.ContentUris.withAppendedId(imageCollection, id),
                                    if (rel.contains("whatsapp_save", true)) "[WA] $name" else name,
                                    mime,
                                    false
                                )
                            )
                        }
                    }

                    val vidProj = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        arrayOf(
                            MediaStore.Video.Media._ID,
                            MediaStore.Video.Media.DISPLAY_NAME,
                            MediaStore.Video.Media.MIME_TYPE,
                            MediaStore.Video.Media.RELATIVE_PATH
                        )
                    } else {
                        arrayOf(
                            MediaStore.Video.Media._ID,
                            MediaStore.Video.Media.DISPLAY_NAME,
                            MediaStore.Video.Media.MIME_TYPE
                        )
                    }
                    val videoCollection = MediaStore.Video.Media.getContentUri(volumeName)
                    contentResolver.query(
                        videoCollection, vidProj, null, null,
                        "${MediaStore.Video.Media.DATE_ADDED} DESC"
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                        val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                        val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                            cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH) else -1
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idCol)
                            val name = cursor.getString(nameCol) ?: "Video $id"
                            val mime = cursor.getString(mimeCol) ?: "video/*"
                            val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                            candidates.add(
                                GalleryCandidate(
                                    android.content.ContentUris.withAppendedId(videoCollection, id),
                                    if (rel.contains("whatsapp_save", true)) "[WA] $name" else name,
                                    mime,
                                    true
                                )
                            )
                        }
                    }
                }

                if (candidates.isEmpty()) {
                    throw IllegalStateException("MediaStore में फोटो/वीडियो नहीं मिले।")
                }

                // 1) Load existing Room cache once
                val dao = AiStudioDatabase.getInstance(this@MainActivity).mediaIndexDao()
                val cachedMap = try {
    kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
        dao.getAll()
    }.associateBy { it.uri }
} catch (_: Exception) {
    emptyMap()
}

                val orderedCandidates = candidates.sortedWith(
                    compareByDescending<GalleryCandidate> { it.name.startsWith("[WA]") }
                        .thenBy { it.isVideo }
                )

                val sceneMeta = scenes.map { scene ->
                    val tokens = mediaKeywords(scene.narration + " " + scene.suggestedVisualQuery)
                    val expanded = expandHindiVisualTerms(tokens)
                    Triple(scene, tokens, expanded)
                }
                val bestByScene = mutableMapOf<Int, Pair<GalleryCandidate, Int>>()
                val fallbackPool = mutableListOf<GalleryCandidate>()
                val analyzed = mutableListOf<GalleryCandidate>()
                val uncachedPhotos = mutableListOf<GalleryCandidate>()

                var cacheHits = 0
                for (candidate in orderedCandidates) {
                    val cached = cachedMap[candidate.contentUri.toString()]
                    val cachedLabels = cached?.labelsText
                        ?.split(",")
                        ?.map { it.trim().lowercase(Locale.ROOT) }
                        ?.filter { it.isNotEmpty() }
                        ?.toSet()
                        .orEmpty()

                    if (!candidate.isVideo && cachedLabels.isNotEmpty()) {
                        cacheHits++
                        val item = candidate.copy(aiLabels = cachedLabels)
                        analyzed += item
                        if (fallbackPool.size < scenes.size * 2) fallbackPool += item
                        scoreCandidateForScenes(item, sceneMeta, bestByScene)
                    } else if (!candidate.isVideo) {
                        uncachedPhotos += candidate
                    } else {
                        analyzed += candidate
                    }
                }

                // Instant live matches from cache before running ML Kit
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        dashboardView.text = "Cache Hits: $cacheHits | Naye Photos (ML Kit): ${uncachedPhotos.size}"
                        matchedListView.text = formatLiveMatches(bestByScene, scenes.size, "Cache se match")
                    }
                }

                // 2) Run ML Kit ONLY on uncached photos
                var processed = 0
                var mlOkCount = 0
                var mlErrCount = 0
                var sampleLabel = "-"
                val totalUncached = uncachedPhotos.size
                val pendingUpserts = mutableListOf<MediaIndexEntity>()

                if (uncachedPhotos.isNotEmpty()) {
                    val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
                    try {
                        for (batch in uncachedPhotos.chunked(100)) {
                            for (candidate in batch) {
                                val labels = try {
                                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                    val bmp = contentResolver.openInputStream(candidate.contentUri)?.use {
                                        BitmapFactory.decodeStream(it, null, opts)
                                    }
                                    val detected = if (bmp != null) {
                                        try {
                                            val image = InputImage.fromBitmap(bmp, 0)
                                            Tasks.await(labeler.process(image))
                                                .filter { it.confidence >= 0.35f }
                                                .map { it.text.lowercase(Locale.ROOT) }
                                                .toSet()
                                        } finally {
                                            bmp.recycle()
                                        }
                                    } else {
                                        val fileImg = InputImage.fromFilePath(this, candidate.contentUri)
                                        Tasks.await(labeler.process(fileImg))
                                            .filter { it.confidence >= 0.35f }
                                            .map { it.text.lowercase(Locale.ROOT) }
                                            .toSet()
                                    }
                                    mlOkCount++
                                    if (sampleLabel == "-" && detected.isNotEmpty()) sampleLabel = detected.first()
                                    detected
                                } catch (_: Exception) {
                                    mlErrCount++
                                    emptySet()
                                }

                                val item = candidate.copy(aiLabels = labels)
                                analyzed += item
                                if (fallbackPool.size < scenes.size * 2) fallbackPool += item
                                scoreCandidateForScenes(item, sceneMeta, bestByScene)

                                if (labels.isNotEmpty()) {
                                    val nowMs = System.currentTimeMillis()
                                    pendingUpserts += MediaIndexEntity(
                                        uri = candidate.contentUri.toString(),
                                        displayName = candidate.name,
                                        mediaType = "image",
                                        bucketName = "",
                                        labelsText = labels.joinToString(", "),
                                        dateAddedSec = nowMs / 1000L,
                                        lastScannedMs = nowMs
                                    )
                                }
                            }

                            if (pendingUpserts.isNotEmpty()) {
                                val batchRows = pendingUpserts.toList()
                                pendingUpserts.clear()
                                CoroutineScope(Dispatchers.IO).launch {
                                    dao.upsertAll(batchRows)
                                }
                            }

                            processed += batch.size
                            val nowMs = System.currentTimeMillis()
                            val elapsedSec = ((nowMs - scanStartMs) / 1000L).coerceAtLeast(1L)
                            val remaining = (totalUncached - processed).coerceAtLeast(0)
                            val avgMs = (nowMs - scanStartMs).toDouble() / processed.coerceAtLeast(1)
                            val etaSec = ((remaining * avgMs) / 1000.0).toLong()

                            val dashText = """
                                Cache Skipped: $cacheHits  |  ML Kit Done: $processed/$totalUncached (Baaki: $remaining)
                                Time: ${elapsedSec / 60}m ${elapsedSec % 60}s  |  ETA: ${etaSec / 60}m ${etaSec % 60}s
                                AI OK: $mlOkCount  |  AI Err: $mlErrCount  |  Sample: $sampleLabel
                            """.trimIndent()

                            runOnUiThread {
                                if (!isFinishing && !isDestroyed) {
                                    dashboardView.text = dashText
                                    matchedListView.text = formatLiveMatches(bestByScene, scenes.size, "Live update")
                                }
                            }
                            Thread.sleep(10)
                        }
                    } finally {
                        labeler.close()
                    }
                }

                // 3) Final scene selection + fallback
                val usedUris = mutableSetOf<String>()
                var fallbackIdx = 0
                for (scene in scenes) {
                    var best = bestByScene[scene.index]?.first
                    if (best == null || best.contentUri.toString() in usedUris) {
                        while (fallbackIdx < fallbackPool.size && fallbackPool[fallbackIdx].contentUri.toString() in usedUris) {
                            fallbackIdx++
                        }
                        best = fallbackPool.getOrNull(fallbackIdx)?.also { fallbackIdx++ }
                        if (best == null) {
                            details += "दृश्य ${scene.index}: उपयुक्त मीडिया नहीं मिला"
                            continue
                        }
                        usedUris += best.contentUri.toString()
                        found += best.contentUri
                        details += "दृश्य ${scene.index}: ${best.name} (फ़ॉलबैक गैलरी)"
                        continue
                    }
                    usedUris += best.contentUri.toString()
                    found += best.contentUri
                    val tags = best.aiLabels.take(4).joinToString(", ")
                    details += "दृश्य ${scene.index}: ${best.name}" + if (tags.isNotBlank()) " (AI: $tags)" else " (नाम से मिलान)"
                }

                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        newsPhotoUris.clear()
                        newsPhotoUris.addAll(found)
                        val report = if (details.isEmpty()) "कोई मैच नहीं मिला।" else details.joinToString("\n")
                        AlertDialog.Builder(this)
                            .setTitle("स्कैन पूरा: ${found.size}/${scenes.size} दृश्य")
                            .setMessage("$report\n\nCache Hits: $cacheHits | Naye ML Kit: $processed")
                            .setPositiveButton("ठीक है") { _, _ -> newsVideoMaker() }
                            .show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        AlertDialog.Builder(this)
                            .setTitle("Smart Media Finder")
                            .setMessage(e.message ?: "गैलरी स्कैन नहीं हो सका।")
                            .setPositiveButton("ठीक है", null)
                            .show()
                        newsVideoMaker()
                    }
                }
            }
        }.start()
    }

    private fun scoreCandidateForScenes(
        item: GalleryCandidate,
        sceneMeta: List<Triple<NewsScene, Set<String>, Set<String>>>,
        bestByScene: MutableMap<Int, Pair<GalleryCandidate, Int>>
    ) {
        val lowerName = item.name.lowercase(Locale.ROOT)
        val blockedWords = listOf(
            "screenshot", "screen_shot", "status", "bhajan", "hanuman",
            "shiva", "krishna", "god", "temple", "quote", "shayari",
            "goodmorning", "good_morning", "festival", "meme", "sticker", "wallpaper"
        )
        val hasBlockedName = blockedWords.any { lowerName.contains(it) }
        val hasBlockedLabel = item.aiLabels.any { lbl ->
            blockedWords.any { lbl.contains(it) } || lbl.contains("deity") || lbl.contains("poster") || lbl.contains("text")
        }
        if (hasBlockedName || hasBlockedLabel) return

        val nameTokens = mediaKeywords(item.name)
        for ((scene, sceneTokens, expected) in sceneMeta) {
            val aiScore = item.aiLabels.sumOf { label ->
                val labelWords = mediaKeywords(label)
                (labelWords intersect expected).size * 5 + if (label in expected) 4 else 0
            }
            val nameScore = mediaMatchScore(sceneTokens, nameTokens)
            val waBonus = if (item.name.startsWith("[WA]") && (aiScore > 0 || nameScore > 0)) 2 else 0
            val score = aiScore + nameScore + waBonus
            val prev = bestByScene[scene.index]
            if (score >= 4 && (prev == null || score > prev.second)) {
                bestByScene[scene.index] = item to score
            }
        }
    }

    private fun formatLiveMatches(
        bestByScene: Map<Int, Pair<GalleryCandidate, Int>>,
        totalScenes: Int,
        prefix: String
    ): String {
        val lines = bestByScene.entries
            .sortedBy { it.key }
            .take(10)
            .joinToString("\n") { (idx, pair) ->
                val tag = if (pair.first.aiLabels.isNotEmpty())
                    " (AI: ${pair.first.aiLabels.take(2).joinToString(",")})"
                else " (नाम)"
                "• दृश्य $idx: ${pair.first.name}$tag"
            }
        return if (lines.isEmpty()) "Live Matches: 0 / $totalScenes ($prefix)"
        else "Live Matches (${bestByScene.size}/$totalScenes) • $prefix:\n$lines"
    }

    private fun runDebugMediaStoreScanner(requestIfMissing: Boolean = true) {
        val needed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                android.Manifest.permission.READ_MEDIA_IMAGES,
                android.Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val missing = needed.filter {
            checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty() && requestIfMissing) {
            pendingDebugScannerAfterPermission = true
            requestPermissions(missing.toTypedArray(), debugScannerRequestCode)
            return
        }
        setup("Debug MediaStore Scanner")
        label("Permissions, volumes, Images/Videos/Downloads queries aur vastavik URI/naam ki jaanch ho rahi hai...")
        val progress = ProgressBar(this)
        base.addView(progress, LinearLayout.LayoutParams(-1, -2))

        Thread {
            val sb = StringBuilder()

            val imgPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } else {
                checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            val vidPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                checkSelfPermission(android.Manifest.permission.READ_MEDIA_VIDEO) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } else {
                imgPerm
            }
            sb.appendLine("Permissions:")
            sb.appendLine("- Images: ${if (imgPerm) "GRANTED" else "DENIED"}")
            sb.appendLine("- Videos: ${if (vidPerm) "GRANTED" else "DENIED"}")

            val volumes = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.getExternalVolumeNames(this).toList()
                } else {
                    listOf("external")
                }
            } catch (e: Exception) {
                sb.appendLine("Volumes error: ${e.javaClass.simpleName}: ${e.message}")
                listOf("external")
            }
            sb.appendLine("Volumes: ${volumes.joinToString(", ")}")

            val sampleRows = mutableListOf<String>()
            var totalImages = 0
            var totalVideos = 0
            var totalDownloads = 0

            val projectionBase = mutableListOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                projectionBase.add(MediaStore.MediaColumns.RELATIVE_PATH)
            }
            val projection = projectionBase.toTypedArray()

            for (vol in volumes) {
                try {
                    val col = MediaStore.Images.Media.getContentUri(vol)
                    contentResolver.query(col, projection, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                        val idIdx = c.getColumnIndex(MediaStore.MediaColumns._ID)
                        val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        val mimeIdx = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                        val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH) else -1
                        var count = 0
                        while (c.moveToNext()) {
                            count++
                            val id = if (idIdx >= 0) c.getLong(idIdx) else -1L
                            val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else ""
                            val mime = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty() else ""
                            val rel = if (relIdx >= 0) c.getString(relIdx).orEmpty() else ""
                            val uri = if (id >= 0) android.content.ContentUris.withAppendedId(col, id).toString() else ""
                            if (rel.contains("whatsapp_save", ignoreCase = true) || sampleRows.size < 10) {
                                sampleRows += "[IMG][$vol] $name | $mime | $rel | $uri"
                            }
                        }
                        totalImages += count
                        sb.appendLine("Images[$vol]: $count rows (no error)")
                    } ?: sb.appendLine("Images[$vol]: cursor == null")
                } catch (e: Exception) {
                    sb.appendLine("Images[$vol] ERROR: ${e.javaClass.simpleName}: ${e.message}")
                }

                try {
                    val col = MediaStore.Video.Media.getContentUri(vol)
                    contentResolver.query(col, projection, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                        val idIdx = c.getColumnIndex(MediaStore.MediaColumns._ID)
                        val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        val mimeIdx = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                        val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH) else -1
                        var count = 0
                        while (c.moveToNext()) {
                            count++
                            val id = if (idIdx >= 0) c.getLong(idIdx) else -1L
                            val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else ""
                            val mime = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty() else ""
                            val rel = if (relIdx >= 0) c.getString(relIdx).orEmpty() else ""
                            val uri = if (id >= 0) android.content.ContentUris.withAppendedId(col, id).toString() else ""
                            if (rel.contains("whatsapp_save", ignoreCase = true) || sampleRows.size < 15) {
                                sampleRows += "[VID][$vol] $name | $mime | $rel | $uri"
                            }
                        }
                        totalVideos += count
                        sb.appendLine("Videos[$vol]: $count rows (no error)")
                    } ?: sb.appendLine("Videos[$vol]: cursor == null")
                } catch (e: Exception) {
                    sb.appendLine("Videos[$vol] ERROR: ${e.javaClass.simpleName}: ${e.message}")
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        val col = MediaStore.Downloads.getContentUri(vol)
                        contentResolver.query(col, projection, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                            val idIdx = c.getColumnIndex(MediaStore.MediaColumns._ID)
                            val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                            val mimeIdx = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                            val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH) else -1
                            var count = 0
                            while (c.moveToNext()) {
                                count++
                                val id = if (idIdx >= 0) c.getLong(idIdx) else -1L
                                val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else ""
                                val mime = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty() else ""
                                val rel = if (relIdx >= 0) c.getString(relIdx).orEmpty() else ""
                                val uri = if (id >= 0) android.content.ContentUris.withAppendedId(col, id).toString() else ""
                                if (rel.contains("whatsapp_save", ignoreCase = true) || sampleRows.size < 20) {
                                    sampleRows += "[DL][$vol] $name | $mime | $rel | $uri"
                                }
                            }
                            totalDownloads += count
                            sb.appendLine("Downloads[$vol]: $count rows (no error)")
                        } ?: sb.appendLine("Downloads[$vol]: cursor == null")
                    } catch (e: Exception) {
                        sb.appendLine("Downloads[$vol] ERROR: ${e.javaClass.simpleName}: ${e.message}")
                    }
                }
            }

            sb.appendLine("Totals: Images=$totalImages, Videos=$totalVideos, Downloads=$totalDownloads")
            sb.appendLine("\nSample / whatsapp_save rows:")
            if (sampleRows.isEmpty()) {
                sb.appendLine("(koi row nahi mili)")
            } else {
                sampleRows.take(20).forEach { sb.appendLine(it) }
            }

            val report = sb.toString()
            runOnUiThread {
                setup("Debug Scanner Result")
                label(report)
                button("News Video Maker mein wapas") { newsVideoMaker() }
            }
        }.start()
    }

    private data class GalleryCandidate(
        val contentUri: Uri,
        val name: String,
        val mime: String,
        val isVideo: Boolean,
        val aiLabels: Set<String> = emptySet()
    )

    private fun expandHindiVisualTerms(tokens: Set<String>): Set<String> {
        val dictionary = mapOf(
            "किसान" to "farmer", "खेती" to "farm", "फसल" to "crop", "खेत" to "field",
            "ट्रेन" to "train", "रेलवे" to "train", "रेल" to "train", "बस" to "bus",
            "कार" to "car", "सड़क" to "road", "हवाई" to "airplane", "विमान" to "airplane",
            "पुलिस" to "police", "अस्पताल" to "hospital", "डॉक्टर" to "doctor", "मरीज" to "patient",
            "स्कूल" to "school", "छात्र" to "student", "बच्चे" to "child", "बच्चा" to "child",
            "महिला" to "woman", "पुरुष" to "man", "परिवार" to "family", "घर" to "house",
            "संसद" to "parliament", "मंत्री" to "person", "प्रधानमंत्री" to "person", "नेता" to "person",
            "मोदी" to "person", "बारिश" to "rain", "बाढ़" to "flood", "आग" to "fire",
            "पानी" to "water", "नदी" to "river", "पहाड़" to "mountain", "जंगल" to "forest",
            "मोबाइल" to "mobile phone", "फोन" to "mobile phone", "कंप्यूटर" to "computer",
            "पैसा" to "money", "बैंक" to "bank", "खेल" to "sports", "क्रिकेट" to "cricket",
            "गाय" to "cow", "कुत्ता" to "dog", "बकरी" to "goat", "पक्षी" to "bird"
        )
        val expanded = tokens.toMutableSet()
        tokens.forEach { token -> dictionary[token]?.let { expanded.addAll(mediaKeywords(it)) } }
        return expanded
    }

    private fun mediaKeywords(text: String): Set<String> {
        val stopWords = setOf(
            "और", "है", "हैं", "का", "की", "के", "में", "से", "को", "पर", "लिए",
            "यह", "वह", "एक", "भी", "कर", "रहा", "रही", "रहे", "अनुसार", "तथा",
            "नमस्कार", "देख", "रहे", "आप", "अपडेट", "india", "update"
        )
        return Regex("[\\p{L}\\p{N}]{3,}")
            .findAll(text.lowercase(Locale.ROOT))
            .map { it.value }
            .filter { it !in stopWords }
            .toSet()
    }

    private fun mediaMatchScore(sceneTokens: Set<String>, mediaTokens: Set<String>): Int {
        if (sceneTokens.isEmpty() || mediaTokens.isEmpty()) return 0
        return sceneTokens.intersect(mediaTokens).fold(0) { total, token ->
            total + if (token.length >= 7) 3 else 1
        }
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
                val narrationFile = File(cacheDir, "news_narration_${System.currentTimeMillis()}.wav")
                val narratedOutput = File(cacheDir, "with_audio_$outputName")

                var audioAttached = false
                var audioNote = "ऑडियो mux नहीं हो सका, वीडियो बिना voiceover के सेव हुआ है।"
                var durationMs = (newsPhotoUris.size.toLong() * newsPhotoSeconds * 1000L)
                    .coerceAtLeast(1000L)

                try {
                    val scenes = NewsScriptPlanner.createScenes(script).map { it.narration }
val candidatesByScene: MutableMap<Int, List<Uri>> = mutableMapOf()
val finalSceneUris: MutableList<Uri> = mutableListOf()

scenes.forEachIndexed { idx, caption ->
    val existing = newsPhotoUris.getOrNull(idx)
    val englishPrompt = ScenePromptBuilder.buildBaseEnglishPrompt(
        hindiCaption = caption,
        headline = headline
    )
    val aiUri = FreeAiImageClient.generateToCache(
        context = this@MainActivity,
        sceneIndex = idx,
        prompt = englishPrompt,
        width = width,
        height = height
    )
    val chosenUri = aiUri ?: existing
    if (chosenUri != null) {
        finalSceneUris.add(chosenUri)
        candidatesByScene[idx] = listOfNotNull(aiUri, existing).distinct()
    } else {
        candidatesByScene[idx] = emptyList()
    }
}

if (finalSceneUris.isNotEmpty()) {
    newsPhotoUris.clear()
    newsPhotoUris.addAll(finalSceneUris)
}

val plans = scenes.mapIndexed { idx, caption ->
    val uri = candidatesByScene[idx]?.firstOrNull()
    SceneMediaPlan(
        sceneIndex = idx,
        hindiCaption = caption,
        englishPrompt = ScenePromptBuilder.buildBaseEnglishPrompt(caption, headline),
        candidateUris = candidatesByScene[idx].orEmpty(),
        selectedUri = uri,
        status = SceneMediaStatus.READY
    )
}
                    synthesizeHindiNarration(script, narrationFile)
                    durationMs = getMediaDurationMs(narrationFile)
                    renderSilentMp4(outputFile, width, height, script, headline, durationMs)
                    val mixedOk = finalizeNewsMp4WithAudio(outputFile, narrationFile, null, narratedOutput).exists()
if (mixedOk) {
    audioAttached = true
    audioNote = "Hindi voiceover aur audio mix poora hua."
}
                } catch (_: Exception) {
                    if (!outputFile.exists() || outputFile.length() == 0L) {
                        renderSilentMp4(outputFile, width, height, script, headline, durationMs)
                    }
                }

                val finalSource = if (audioAttached && narratedOutput.exists() && narratedOutput.length() > 0L) {
                    narratedOutput
                } else {
                    outputFile
                }

                val saved = saveMp4ToDownloads(finalSource, outputName)
                outputFile.delete()
                narrationFile.delete()
                narratedOutput.delete()

                runOnUiThread {
                    setup("News Video तैयार है!")
                    label("फाइल: $outputName")
                    label("Resolution: ${width} × ${height}")
                    label("Photos: ${newsPhotoUris.size} | हर फोटो: $newsPhotoSeconds सेकंड")
                    label("स्थान: $saved")
                    label(audioNote)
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

    private fun synthesizeHindiNarration(text: String, target: File) {
        if (!ttsReady || tts == null) throw Exception("फोन का TTS इंजन तैयार नहीं है")
        val latch = CountDownLatch(1)
        var synthesisError: String? = null
        val utteranceId = "news_${System.currentTimeMillis()}"
        runOnUiThread {
            val engine = tts
            if (engine == null) {
                synthesisError = "TTS इंजन उपलब्ध नहीं है"
                latch.countDown()
            } else {
                engine.setLanguage(Locale("hi", "IN"))
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        if (id == utteranceId) latch.countDown()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) {
                            synthesisError = "हिंदी आवाज़ तैयार नहीं हो सकी"
                            latch.countDown()
                        }
                    }
                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId) {
                            synthesisError = "TTS त्रुटि: $errorCode"
                            latch.countDown()
                        }
                    }
                })
                val params = Bundle()
                val result = engine.synthesizeToFile(text, params, target, utteranceId)
                if (result != TextToSpeech.SUCCESS) {
                    synthesisError = "फोन का TTS इस टेक्स्ट को ऑडियो में नहीं बदल पाया"
                    latch.countDown()
                }
            }
        }
        if (!latch.await(10, TimeUnit.MINUTES)) throw Exception("Voiceover बनाने में समय समाप्त हो गया")
        if (synthesisError != null || !target.exists() || target.length() == 0L) {
            throw Exception(synthesisError ?: "Voiceover ऑडियो फाइल नहीं बनी")
        }
    }

    private fun getMediaDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val value = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (value <= 0L) throw Exception("Voiceover की अवधि नहीं पढ़ी जा सकी")
            return value
        } finally {
            retriever.release()
        }
    }

    private fun muxNarrationIntoVideo(videoFile: File, audioFile: File, outputFile: File) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)
            var videoSourceTrack = -1
            var audioSourceTrack = -1
            var videoFormat: MediaFormat? = null
            var audioFormat: MediaFormat? = null

            for (i in 0 until videoExtractor.trackCount) {
                val f = videoExtractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    videoSourceTrack = i
                    videoFormat = f
                    break
                }
            }
            for (i in 0 until audioExtractor.trackCount) {
                val f = audioExtractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    audioSourceTrack = i
                    audioFormat = f
                    break
                }
            }
            if (videoSourceTrack < 0) throw Exception("तैयार वीडियो ट्रैक नहीं मिला")
            if (audioSourceTrack < 0) throw Exception("फोन के TTS से audio track नहीं मिला")

            videoExtractor.selectTrack(videoSourceTrack)
            audioExtractor.selectTrack(audioSourceTrack)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outVideoTrack = muxer.addTrack(videoFormat!!)
            val outAudioTrack = muxer.addTrack(audioFormat!!)
            muxer.start()

            val maxBuffer = 4 * 1024 * 1024
            val buffer = ByteBuffer.allocate(maxBuffer)
            val info = MediaCodec.BufferInfo()

            fun copyTrack(extractor: MediaExtractor, outputTrack: Int) {
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    if (size > maxBuffer) throw Exception("ऑडियो/वीडियो sample buffer बहुत बड़ा है")
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                    info.flags = extractor.sampleFlags
                    muxer!!.writeSampleData(outputTrack, buffer, info)
                    extractor.advance()
                }
            }
            copyTrack(videoExtractor, outVideoTrack)
            copyTrack(audioExtractor, outAudioTrack)
        } finally {
            try { muxer?.stop() } catch (_: Exception) {}
            muxer?.release()
            videoExtractor.release()
            audioExtractor.release()
        }
    }

    private fun renderSilentMp4(
        output: File,
        width: Int,
        height: Int,
        script: String,
        headline: String,
        targetDurationMs: Long
    ) {
        val mime = "video/avc"
        val fps = 24
        val bitRate = when {
            width >= 1920 || height >= 1920 -> 8_000_000
            else -> 5_000_000
        }
        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

        val encoder = MediaCodec.createEncoderByType(mime)
        var inputSurface: android.view.Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        val bufferInfo = MediaCodec.BufferInfo()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val isLandscape = width > height
        val logoSize = (minOf(width, height) * 0.13f).toInt().coerceAtLeast(88)
        val pad = (width * 0.03f).coerceAtLeast(24f)

        val logoResId = resources.getIdentifier("india_update_logo", "drawable", packageName)
            .takeIf { it != 0 }
            ?: resources.getIdentifier("app_logo", "drawable", packageName)

        val logoBitmap: Bitmap? = if (logoResId != 0) {
            val raw = BitmapFactory.decodeResource(resources, logoResId)
            if (raw != null) {
                val side = minOf(raw.width, raw.height)
                val xOff = (raw.width - side) / 2
                val yOff = (raw.height - side) / 2
                val square = Bitmap.createBitmap(raw, xOff, yOff, side, side)
                if (square !== raw) raw.recycle()

                val circleBmp = Bitmap.createBitmap(logoSize, logoSize, Bitmap.Config.ARGB_8888)
                val cCanvas = Canvas(circleBmp)
                val cPath = android.graphics.Path().apply {
                    addCircle(logoSize / 2f, logoSize / 2f, logoSize / 2f, android.graphics.Path.Direction.CW)
                }
                cCanvas.clipPath(cPath)
                cCanvas.drawBitmap(
                    square,
                    null,
                    RectF(0f, 0f, logoSize.toFloat(), logoSize.toFloat()),
                    paint
                )
                square.recycle()
                circleBmp
            } else null
        } else null

        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (minOf(width, height) * 0.038f).coerceAtLeast(26f)
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }
        val headlineBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(195, 15, 20, 35)
        }
        val tickerHeight = (height * 0.048f).toInt().coerceAtLeast(42)
        val tickerTop = height - tickerHeight
        val tickerBg = Paint().apply { color = Color.rgb(245, 190, 0) }
        val tickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = (width * 0.027f).coerceAtLeast(22f)
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }

        val captionTextPaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (minOf(width, height) * 0.032f).coerceAtLeast(22f)
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
            setShadowLayer(3f, 1.5f, 1.5f, Color.BLACK)
        }
        val sceneLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.YELLOW
            textSize = (minOf(width, height) * 0.026f).coerceAtLeast(20f)
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        val captionBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 0, 0, 0)
        }

        fun buildStaticLayout(text: String, maxWidth: Int): android.text.StaticLayout {
            val safeWidth = maxWidth.coerceAtLeast(120)
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                android.text.StaticLayout.Builder.obtain(text, 0, text.length, captionTextPaint, safeWidth)
                    .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(6f, 1.15f)
                    .setMaxLines(4)
                    .setEllipsize(android.text.TextUtils.TruncateAt.END)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                android.text.StaticLayout(
                    text,
                    captionTextPaint,
                    safeWidth,
                    android.text.Layout.Alignment.ALIGN_NORMAL,
                    1.15f,
                    6f,
                    false
                )
            }
        }

        fun drainSurfaceEncoder(endOfStream: Boolean) {
            if (endOfStream) encoder.signalEndOfInputStream()
            while (true) {
                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) return
                    }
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
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                muxer!!.writeSampleData(trackIndex, encoded, bufferInfo)
                            }
                        }
                        encoder.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                    }
                }
            }
        }

        fun decodeBitmapFromUri(uri: Uri): Bitmap? {
            return try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > width * 2 || bounds.outHeight / sample > height * 2) sample *= 2
                contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(
                        it,
                        null,
                        BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
                    )
                }
            } catch (_: Exception) {
                null
            }
        }

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()
            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val totalFrames = ((targetDurationMs * fps) / 1000L).toInt().coerceAtLeast(1)
            val plannedScenes = NewsScriptPlanner.createScenes(script)
            usedAiSceneImageHashes.clear()
            val photoCount = maxOf(newsPhotoUris.size, plannedScenes.size, 1)
            val tickerText = "  BREAKING NEWS  •  $headline  •  INDIA UPDATE  •  "
            val headlineText = headline.take(65)

            // Scene-ratio timing
            val sceneLengths = (0 until photoCount).map { idx ->
                val scene = plannedScenes.getOrNull(
                    (idx * plannedScenes.size / photoCount).coerceIn(0, (plannedScenes.size - 1).coerceAtLeast(0))
                )
                (scene?.narration?.trim()?.length ?: 40).coerceAtLeast(12)
            }
            val totalWeight = sceneLengths.sum().coerceAtLeast(1)
            val photoFrameCounts = IntArray(photoCount) { 1 }
            var assigned = 0
            for (i in 0 until photoCount) {
                val f = if (i == photoCount - 1) {
                    (totalFrames - assigned).coerceAtLeast(1)
                } else {
                    ((totalFrames.toLong() * sceneLengths[i]) / totalWeight).toInt().coerceAtLeast(1)
                }
                photoFrameCounts[i] = f
                assigned += f
            }

            var frameIndex = 0
            for (photoPosition in 0 until photoCount) {
                val scene = plannedScenes.getOrNull(
                    (photoPosition * plannedScenes.size / photoCount).coerceIn(0, (plannedScenes.size - 1).coerceAtLeast(0))
                )
                val sceneCaption = scene?.narration?.replace(Regex("\\s+"), " ")?.trim()
                    ?: script.replace('\n', ' ').trim()

                val rawGalleryUri = newsPhotoUris.getOrNull(photoPosition)
                val galleryName = rawGalleryUri?.let { queryDisplayName(it).orEmpty().lowercase(Locale.ROOT) }.orEmpty()
                val isSuspiciousGallery = galleryName.contains("screenshot") ||
                    galleryName.contains("status") ||
                    galleryName.contains("hanuman") ||
                    galleryName.contains("bhajan") ||
                    galleryName.contains("quote") ||
                    galleryName.contains("sticker")

                val safeGalleryUri = if (isSuspiciousGallery) null else rawGalleryUri
                val computedScore = if (safeGalleryUri != null) {
                    val sceneTokens = mediaKeywords(sceneCaption)
                    val nameTokens = mediaKeywords(galleryName)
                    val overlap = sceneTokens.intersect(nameTokens).size
                    if (overlap > 0) 2 else 1 // 1 = AI fallback try karega, AI fail hone par local card
                } else 0

                val resolvedUri = getSceneImageUri(
                    sceneIndex = photoPosition,
                    sceneNarration = sceneCaption,
                    headline = headlineText,
                    width = width,
                    height = height,
                    galleryUri = safeGalleryUri,
                    galleryMatchScore = computedScore,
                    minMatchScore = 2
                )
                var bitmap = decodeBitmapFromUri(resolvedUri)
                if (bitmap == null) {
                    val fallbackCard = createLocalNewsCardFile(photoPosition, sceneCaption, headlineText, width, height)
                    bitmap = decodeBitmapFromUri(Uri.fromFile(fallbackCard)) ?: continue
                }

                val photoFrames = photoFrameCounts[photoPosition]
                val captionBoxLeft = width * 0.035f
                val captionBoxRight = width * 0.965f
                val captionInnerWidth = (captionBoxRight - captionBoxLeft - pad * 1.4f).toInt()
                val captionLayout = buildStaticLayout(sceneCaption, captionInnerWidth)
                val captionBoxHeight = (pad * 2.2f + captionLayout.height).coerceAtLeast(130f)

                try {
                    for (localFrame in 0 until photoFrames) {
                        val progress = localFrame.toFloat() / photoFrames.coerceAtLeast(1)
                        val zoom = 1.0f + 0.06f * progress
                        val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            inputSurface.lockHardwareCanvas()
                        } else {
                            inputSurface.lockCanvas(null)
                        }
                        try {
                            canvas.drawColor(Color.BLACK)

                            val scale = maxOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height) * zoom
                            val drawW = bitmap.width * scale
                            val drawH = bitmap.height * scale
                            val left = (width - drawW) / 2f
                            val top = (height - drawH) / 2f
                            canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), paint)

                            val tickerGap = (pad * 0.45f).coerceAtLeast(10f)
                            val activeTickerTop = if (!isLandscape) pad else tickerTop.toFloat()
                            val activeTickerBottom = activeTickerTop + tickerHeight.toFloat()

                            val logoY = if (!isLandscape) {
                                activeTickerBottom + tickerGap
                            } else {
                                pad
                            }
                            if (logoBitmap != null) {
                                canvas.drawBitmap(logoBitmap, pad, logoY, paint)
                            }

                            val bottomHeadlineH = (height * 0.072f).toInt().coerceAtLeast(54)
                            val bottomHeadlineTop = activeTickerTop - bottomHeadlineH
                            if (isLandscape) {
                                canvas.drawRect(
                                    0f, bottomHeadlineTop, width.toFloat(), activeTickerTop, headlineBg
                                )
                                canvas.drawText(
                                    headlineText,
                                    pad + 16f,
                                    bottomHeadlineTop + bottomHeadlineH * 0.66f,
                                    headlinePaint
                                )
                            }

                            val minCaptionTop = if (!isLandscape) {
                                logoY + logoSize + pad * 0.6f
                            } else {
                                logoY + logoSize + pad * 0.5f
                            }
                            val maxCaptionBottom = if (!isLandscape) {
                                height - pad * 1.2f
                            } else {
                                bottomHeadlineTop - pad * 0.6f
                            }
                            val captionBottom = maxCaptionBottom.coerceAtLeast(minCaptionTop + captionBoxHeight)
                            val captionTop = (captionBottom - captionBoxHeight).coerceAtLeast(minCaptionTop)

                            canvas.drawRoundRect(
                                RectF(captionBoxLeft, captionTop, captionBoxRight, captionBottom),
                                14f, 14f, captionBg
                            )
                            canvas.drawText(
                                "दृश्य ${scene?.index ?: (photoPosition + 1)}",
                                captionBoxLeft + pad * 0.6f,
                                captionTop + pad * 0.9f,
                                sceneLabelPaint
                            )
                            canvas.save()
                            canvas.translate(captionBoxLeft + pad * 0.6f, captionTop + pad * 1.15f)
                            captionLayout.draw(canvas)
                            canvas.restore()

                            val badgeW = (tickerPaint.measureText("BREAKING NEWS") + 36f).coerceAtLeast(180f)
                            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(210, 20, 28) }
                            val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.WHITE
                                textSize = tickerPaint.textSize
                                typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                            }
                            val scrollText = "  ${headline.trim().ifBlank { "India Update" }}  •  ${script.replace('\n', ' ').trim().take(160)}  •  "
                            val tickerTextY = activeTickerBottom - tickerHeight * 0.28f

                            canvas.drawRect(0f, activeTickerTop, width.toFloat(), activeTickerBottom, tickerBg)

                            val scrollAreaLeft = badgeW
                            val scrollWidth = tickerPaint.measureText(scrollText)
                            val elapsedSeconds = frameIndex.toFloat() / fps
                            val scrollX = width - ((elapsedSeconds * width * 0.22f) % (scrollWidth + (width - scrollAreaLeft)))
                            canvas.save()
                            canvas.clipRect(scrollAreaLeft, activeTickerTop, width.toFloat(), activeTickerBottom)
                            canvas.drawText(scrollText, scrollX, tickerTextY, tickerPaint)
                            canvas.drawText(
                                scrollText,
                                scrollX + scrollWidth + width * 0.35f,
                                tickerTextY,
                                tickerPaint
                            )
                            canvas.restore()

                            canvas.drawRect(0f, activeTickerTop, badgeW, activeTickerBottom, badgePaint)
                            canvas.drawText("BREAKING NEWS", 18f, tickerTextY, badgeTextPaint)
                        } finally {
                            inputSurface.unlockCanvasAndPost(canvas)
                        }
                        frameIndex++
                        drainSurfaceEncoder(endOfStream = false)
                    }
                } finally {
                    bitmap.recycle()
                }
            } // <-- for (photoPosition in 0 until photoCount) band hona zaroori hai

            drainSurfaceEncoder(endOfStream = true)
            if (!muxerStarted) throw Exception("MP4 encoder ने कोई video track नहीं बनाया")
        } finally {
            try { encoder.stop() } catch (_: Exception) {}
            encoder.release()
            try { inputSurface?.release() } catch (_: Exception) {}
            try { logoBitmap?.recycle() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            muxer?.release()
        }
    }

    private fun getSceneImageUri(
        sceneIndex: Int,
        sceneNarration: String,
        headline: String,
        width: Int,
        height: Int,
        galleryUri: Uri?,
        galleryMatchScore: Int,
        minMatchScore: Int = 2
    ): Uri {
        // Step 1: Gallery match
        if (galleryUri != null && galleryMatchScore >= minMatchScore) {
            return galleryUri
        }

        // Step 2: Free AI Image fallback (Pollinations)
        val aiFile = tryGenerateFreeAiImage(
            sceneIndex = sceneIndex,
            sceneNarration = sceneNarration,
            headline = headline,
            width = width,
            height = height
        )
        if (aiFile != null && aiFile.exists() && aiFile.length() > 5_000L) {
            return Uri.fromFile(aiFile)
        }

        // Step 3: Guaranteed offline fallback — Local News Card Bitmap
        val cardFile = createLocalNewsCardFile(
            sceneIndex = sceneIndex,
            sceneNarration = sceneNarration,
            headline = headline,
            width = width,
            height = height
        )
        return Uri.fromFile(cardFile)
    }

    /**
     * Converts Hindi news narration into a detailed English image-generation prompt.
     * Uses a public text-generation endpoint when available; no API key is embedded.
     * If the free endpoint is unavailable/rate-limited, falls back to conservative
     * local keyword mapping so image generation can still continue.
     */
    private fun buildEnglishScenePrompt(sceneNarration: String, headline: String): String {
        val sourceText = (headline + "\n" + sceneNarration).trim().take(1800)
        val translated = tryTranslateNewsToEnglishPrompt(sourceText)
        if (!translated.isNullOrBlank()) {
            return translated
        }
        return buildFallbackEnglishScenePrompt(sceneNarration, headline)
    }

    private fun tryTranslateNewsToEnglishPrompt(hindiNews: String): String? {
        if (hindiNews.isBlank()) return null
        val promptCache = File(cacheDir, "english_image_prompt_${hindiNews.hashCode()}.txt")
        if (promptCache.exists()) {
            val cached = runCatching { promptCache.readText(Charsets.UTF_8).trim() }.getOrNull()
            if (!cached.isNullOrBlank() && cached.length >= 70) return cached
        }
        var connection: java.net.HttpURLConnection? = null
        try {
            val instruction = """
                Convert the following Hindi news scene description into ONE detailed English
                text-to-image prompt. Understand the actual event and depict only what the
                source says. Preserve people, place, action, objects and time context.
                For Indian news, use authentic Indian people, clothing, architecture, vehicles
                and surroundings when relevant. Describe a realistic documentary news photograph,
                camera framing, natural lighting and composition. Do not invent casualties,
                violence, identities, official logos, readable signs or facts not in the source.
                Do not include captions, headlines, text, watermark or logos in the image.
                Return only the English image prompt, no explanation and no quotation marks.

                Hindi news:
                $hindiNews
            """.trimIndent()
            val encoded = java.net.URLEncoder.encode(instruction, "UTF-8")
            val url = java.net.URL("https://text.pollinations.ai/$encoded")
            connection = (url.openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 18_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "text/plain")
                setRequestProperty("User-Agent", "AIStudioPro/1.0")
            }
            if (connection.responseCode !in 200..299) return null
            val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                .trim().trim('"').take(2200)
            val latinLetters = response.count { it in 'A'..'Z' || it in 'a'..'z' }
            val devanagariLetters = response.count { it in '\u0900'..'\u097F' }
            if (response.length < 70 || latinLetters < 45 || devanagariLetters > latinLetters / 2) return null
            val cleanPrompt = response
                .replace(Regex("(?i)^English prompt:\\s*"), "")
                .replace(Regex("^```(?:text)?\\s*|\\s*```$"), "")
                .trim()
                .takeIf { it.length >= 70 } ?: return null
            runCatching { promptCache.writeText(cleanPrompt, Charsets.UTF_8) }
            return cleanPrompt
        } catch (_: Exception) {
            return null
        } finally {
            connection?.disconnect()
        }
    }

    private fun buildFallbackEnglishScenePrompt(sceneNarration: String, headline: String): String {
        val combined = "$headline $sceneNarration".lowercase(Locale.ROOT)
        val mapped = mutableListOf<String>()

        if (combined.contains("रेलवे") || combined.contains("ट्रेन") || combined.contains("रेल") || combined.contains("train") || combined.contains("railway")) {
            mapped += "authentic Indian railway coach, station platform and railway staff"
        }
        if (combined.contains("पत्थर") || combined.contains("चोरी") || combined.contains("जुर्माना") || combined.contains("सुरक्षा")) {
            mapped += "railway security investigation, relevant evidence and realistic public setting"
        }
        if (combined.contains("संसद") || combined.contains("विधेयक") || combined.contains("कानून") || combined.contains("सरकार") || combined.contains("parliament")) {
            mapped += "Indian Parliament in New Delhi or an official government press briefing, as relevant"
        }
        if (combined.contains("अस्पताल") || combined.contains("डॉक्टर") || combined.contains("hospital")) {
            mapped += "Indian hospital environment and medical staff"
        }
        if (combined.contains("किसान") || combined.contains("खेती") || combined.contains("फसल")) {
            mapped += "Indian farmland, crops and rural environment"
        }
        if (combined.contains("बारिश") || combined.contains("बाढ़") || combined.contains("flood")) {
            mapped += "Indian monsoon weather and realistic waterlogged surroundings"
        }
        val baseTopic = if (mapped.isNotEmpty()) {
            mapped.distinct().joinToString(", ")
        } else {
            "authentic Indian news documentary scene based on the supplied story"
        }
        return "$baseTopic, photorealistic editorial photojournalism, realistic people and objects, natural lighting, sharp focus, accurate proportions, no text, no watermark, no logos"
    }

    /**
     * Free community image provider. Anonymous access is supported by AI Horde,
     * but anonymous requests have the lowest queue priority and may time out.
     * No API secret is embedded in the app. Users can later add their own key
     * through a secure settings flow if desired.
     */
    /**
     * Lightweight on-device relevance check. ML Kit labels the generated candidate;
     * the labels are compared with the English scene prompt's core subject terms.
     * If the on-device model cannot run, keep the candidate rather than blocking export.
     */
    private fun scoreSceneImageRelevance(imageFile: File, prompt: String): Int {
        return try {
            val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath) ?: return 0
            val labels = try {
                val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
                try {
                    Tasks.await(labeler.process(InputImage.fromBitmap(bitmap, 0)))
                        .filter { it.confidence >= 0.30f }
                        .map { it.text.lowercase(Locale.ROOT) }
                } finally {
                    labeler.close()
                }
            } finally {
                bitmap.recycle()
            }
            if (labels.isEmpty()) return 0
            val p = prompt.lowercase(Locale.ROOT)
            val topicGroups = listOf(
                listOf("train", "railway", "railroad", "locomotive", "station", "platform"),
                listOf("hospital", "doctor", "medical", "ambulance", "patient"),
                listOf("farmer", "agriculture", "farm", "crop", "tractor"),
                listOf("flood", "rain", "storm", "water", "monsoon"),
                listOf("police", "officer", "security", "investigation"),
                listOf("parliament", "government", "politician", "politics", "assembly"),
                listOf("fire", "smoke", "flame", "firefighter"),
                listOf("road", "vehicle", "car", "bus", "traffic", "accident"),
                listOf("school", "student", "classroom", "teacher"),
                listOf("market", "shop", "business", "customer")
            )
            val expectedGroups = topicGroups.filter { group -> group.any { p.contains(it) } }
            if (expectedGroups.isEmpty()) return 1
            expectedGroups.fold(0) { total, group ->
                total + if (labels.any { label -> group.any { term -> label.contains(term) || term.contains(label) } }) 1 else 0
            }
        } catch (_: Exception) {
            1
        }
    }

    private fun aiImageSha256(file: File): String? {
        return try {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count <= 0) break
                    digest.update(buffer, 0, count)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun isUniqueSceneImage(file: File): Boolean {
        val hash = aiImageSha256(file) ?: return true
        return synchronized(usedAiSceneImageHashes) {
            if (usedAiSceneImageHashes.contains(hash)) false
            else {
                usedAiSceneImageHashes.add(hash)
                true
            }
        }
    }

    private fun tryGenerateAiHordeImage(
        prompt: String,
        sceneIndex: Int,
        width: Int,
        height: Int,
        outputFile: File
    ): File? {
        var requestId: String? = null
        try {
            val submitUrl = java.net.URL("https://aihorde.net/api/v2/generate/async")
            val submit = (submitUrl.openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("apikey", "0000000000")
                setRequestProperty("Client-Agent", "AI-Studio-Pro:0.6.0:Android")
            }
            val safeW = ((width.coerceIn(512, 1024) / 64) * 64).coerceAtLeast(512)
            val safeH = ((height.coerceIn(512, 1024) / 64) * 64).coerceAtLeast(512)
            val payload = JSONObject().apply {
                put("prompt", "$prompt, authentic photojournalism, no captions, no text, no watermark")
                put("params", JSONObject().apply {
                    put("width", safeW)
                    put("height", safeH)
                    put("steps", 20)
                    put("cfg_scale", 7.0)
                    put("sampler_name", "k_euler")
                    put("n", 3)
                })
                put("nsfw", false)
                put("censor_nsfw", true)
                put("trusted_workers", false)
            }
            submit.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val submitCode = submit.responseCode
            val submitText = (if (submitCode in 200..299) submit.inputStream else submit.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            submit.disconnect()
            if (submitCode !in 200..299) {
                lastAiStatus = "Scene ${sceneIndex + 1}: AI Horde HTTP $submitCode"
                return null
            }
            requestId = JSONObject(submitText).optString("id").takeIf { it.isNotBlank() }
                ?: run {
                    lastAiStatus = "Scene ${sceneIndex + 1}: AI Horde returned no job ID"
                    return null
                }

            // Poll no more than once every two seconds; anonymous queue can be slow.
            val deadline = SystemClock.elapsedRealtime() + 150_000L
            while (SystemClock.elapsedRealtime() < deadline) {
                Thread.sleep(2_000L)
                val check = (java.net.URL("https://aihorde.net/api/v2/generate/check/$requestId")
                    .openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("apikey", "0000000000")
                    setRequestProperty("Client-Agent", "AI-Studio-Pro:0.6.0:Android")
                }
                val checkCode = check.responseCode
                val checkText = (if (checkCode in 200..299) check.inputStream else check.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                check.disconnect()
                if (checkCode !in 200..299) continue
                val checkJson = JSONObject(checkText)
                if (checkJson.optBoolean("faulted", false)) {
                    lastAiStatus = "Scene ${sceneIndex + 1}: AI Horde job failed"
                    return null
                }
                if (!checkJson.optBoolean("done", false)) continue

                val statusConn = (java.net.URL("https://aihorde.net/api/v2/generate/status/$requestId")
                    .openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("apikey", "0000000000")
                    setRequestProperty("Client-Agent", "AI-Studio-Pro:0.6.0:Android")
                }
                val statusCode = statusConn.responseCode
                val statusText = (if (statusCode in 200..299) statusConn.inputStream else statusConn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                statusConn.disconnect()
                if (statusCode !in 200..299) return null
                val generations = JSONObject(statusText).optJSONArray("generations") ?: JSONArray()
                if (generations.length() == 0) {
                    lastAiStatus = "Scene ${sceneIndex + 1}: AI Horde returned no image"
                    return null
                }

                // Request up to three candidates for this scene and keep the strongest
                // technically valid result (usable dimensions first, then file detail).
                val candidates = mutableListOf<Pair<File, Long>>()
                for (candidateIndex in 0 until minOf(3, generations.length())) {
                    val imageUrl = generations.optJSONObject(candidateIndex)
                        ?.optString("img")?.takeIf { it.startsWith("https://") } ?: continue
                    val candidateFile = File(
                        outputFile.parentFile,
                        "${outputFile.nameWithoutExtension}_candidate_${candidateIndex}.jpg"
                    )
                    try {
                        val imageConn = (java.net.URL(imageUrl).openConnection() as java.net.HttpURLConnection).apply {
                            connectTimeout = 15_000
                            readTimeout = 30_000
                            instanceFollowRedirects = true
                        }
                        if (imageConn.responseCode in 200..299) {
                            imageConn.inputStream.use { input ->
                                candidateFile.outputStream().use { output -> input.copyTo(output) }
                            }
                        }
                        imageConn.disconnect()

                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(candidateFile.absolutePath, bounds)
                        if (candidateFile.length() > 5_000L && bounds.outWidth >= 512 && bounds.outHeight >= 512) {
                            val relevanceScore = scoreSceneImageRelevance(candidateFile, prompt)
                            if (relevanceScore > 0) {
                                val pixelScore = bounds.outWidth.toLong() * bounds.outHeight.toLong()
                                val detailScore = candidateFile.length().coerceAtMost(20_000_000L)
                                candidates += candidateFile to (relevanceScore * 1_000_000_000L + pixelScore + detailScore)
                            } else {
                                candidateFile.delete()
                            }
                        } else {
                            candidateFile.delete()
                        }
                    } catch (_: Exception) {
                        candidateFile.delete()
                    }
                }

                val bestCandidate = candidates.maxByOrNull { it.second }?.first
                if (bestCandidate != null) {
                    outputFile.delete()
                    if (!bestCandidate.renameTo(outputFile)) {
                        bestCandidate.copyTo(outputFile, overwrite = true)
                        bestCandidate.delete()
                    }
                    candidates.filter { it.first.exists() }.forEach { it.first.delete() }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(outputFile.absolutePath, bounds)
                    if (!isUniqueSceneImage(outputFile)) {
                        outputFile.delete()
                        lastAiStatus = "Scene ${sceneIndex + 1}: duplicate AI Horde image rejected"
                        return null
                    }
                    lastAiStatus = "Scene ${sceneIndex + 1}: selected relevant candidate from ${candidates.size} AI Horde images (${bounds.outWidth}x${bounds.outHeight})"
                    return outputFile
                }
                candidates.forEach { it.first.delete() }
                outputFile.delete()
                return null
            }
            lastAiStatus = "Scene ${sceneIndex + 1}: AI Horde queue timeout; trying backup"
            return null
        } catch (e: Exception) {
            outputFile.delete()
            lastAiStatus = "Scene ${sceneIndex + 1}: AI Horde ${e.javaClass.simpleName}; trying backup"
            return null
        }
    }

    private fun tryGenerateFreeAiImage(
        sceneIndex: Int,
        sceneNarration: String,
        headline: String,
        width: Int,
        height: Int
    ): File? {
        val prompt = buildEnglishScenePrompt(sceneNarration, headline)
        val encodedPrompt = java.net.URLEncoder.encode(prompt, "UTF-8")
        val reqW = width.coerceIn(512, 1024)
        val reqH = height.coerceIn(512, 1024)
        val promptHash = prompt.hashCode()
        val outFile = File(cacheDir, "ai_scene_${sceneIndex}_$promptHash.jpg")

        if (outFile.exists() && outFile.length() > 5_000L) {
            if (isUniqueSceneImage(outFile)) {
                lastAiStatus = "Scene ${sceneIndex + 1}: AI cache hit"
                return outFile
            }
            outFile.delete()
        }

        // Provider 1: AI Horde — volunteer-powered and free, but queue time varies.
        val hordeFile = tryGenerateAiHordeImage(
            prompt = prompt,
            sceneIndex = sceneIndex,
            width = reqW,
            height = reqH,
            outputFile = outFile
        )
        if (hordeFile != null) return hordeFile

        // Provider 2: Pollinations legacy public route — availability/rate limits may change.
        // Keep this as a fallback only; never assume it is unlimited or guaranteed.
        val endpoints = listOf(
            "https://image.pollinations.ai/prompt/$encodedPrompt?width=$reqW&height=$reqH&nologo=true&seed=${sceneIndex + 101}",
            "https://image.pollinations.ai/prompt/$encodedPrompt?width=$reqW&height=$reqH&nologo=true&seed=${sceneIndex + 202}",
            "https://pollinations.ai/p/$encodedPrompt?width=$reqW&height=$reqH&nologo=true&seed=${sceneIndex + 303}"
        )
        val candidates = mutableListOf<Pair<File, Long>>()

        for ((candidateIndex, urlStr) in endpoints.withIndex()) {
            val candidateFile = File(
                cacheDir,
                "ai_scene_${sceneIndex}_${promptHash}_candidate_${candidateIndex}.jpg"
            )
            try {
                val conn = (java.net.URL(urlStr).openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 25_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    candidateFile.delete()
                    lastAiStatus = "Scene ${sceneIndex + 1}: Pollinations HTTP $code"
                    continue
                }
                conn.inputStream.use { input ->
                    candidateFile.outputStream().use { output -> input.copyTo(output) }
                }
                conn.disconnect()

                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(candidateFile.absolutePath, opts)
                if (candidateFile.length() > 5_000L && opts.outWidth >= 512 && opts.outHeight >= 512) {
                    val relevanceScore = scoreSceneImageRelevance(candidateFile, prompt)
                    if (relevanceScore > 0) {
                        val pixelScore = opts.outWidth.toLong() * opts.outHeight.toLong()
                        val detailScore = candidateFile.length().coerceAtMost(20_000_000L)
                        candidates += candidateFile to (relevanceScore * 1_000_000_000L + pixelScore + detailScore)
                    } else {
                        candidateFile.delete()
                    }
                } else {
                    candidateFile.delete()
                }
            } catch (e: Exception) {
                candidateFile.delete()
                lastAiStatus = "Scene ${sceneIndex + 1}: ${e.javaClass.simpleName}"
            }
        }

        val bestCandidate = candidates.maxByOrNull { it.second }?.first
        if (bestCandidate != null) {
            outFile.delete()
            if (!bestCandidate.renameTo(outFile)) {
                bestCandidate.copyTo(outFile, overwrite = true)
                bestCandidate.delete()
            }
            candidates.filter { it.first.exists() }.forEach { it.first.delete() }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(outFile.absolutePath, opts)
            if (!isUniqueSceneImage(outFile)) {
                outFile.delete()
                lastAiStatus = "Scene ${sceneIndex + 1}: duplicate Pollinations image rejected"
                return null
            }
            lastAiStatus = "Scene ${sceneIndex + 1}: selected relevant candidate from ${candidates.size} Pollinations images (${opts.outWidth}x${opts.outHeight})"
            return outFile
        }
        candidates.forEach { it.first.delete() }

        return null
    }

    private fun createLocalNewsCardFile(
        sceneIndex: Int,
        sceneNarration: String,
        headline: String,
        width: Int,
        height: Int
    ): File {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                Color.rgb(12, 24, 52),
                Color.rgb(28, 12, 24),
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val pad = (width * 0.08f).coerceAtLeast(36f)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(200, 20, 20) }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (minOf(width, height) * 0.036f).coerceAtLeast(24f)
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
        }

        val badgeRect = RectF(pad, height * 0.24f, pad + width * 0.38f, height * 0.24f + 64f)
        canvas.drawRoundRect(badgeRect, 10f, 10f, badgePaint)
        canvas.drawText("INDIA UPDATE • दृश्य ${sceneIndex + 1}", pad + 18f, badgeRect.bottom - 18f, badgeTextPaint)

        val textPaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (minOf(width, height) * 0.052f).coerceAtLeast(32f)
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }
        val cardText = sceneNarration.ifBlank { headline }.take(180)
        val maxTextW = (width - pad * 2).toInt().coerceAtLeast(200)
        val layout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.text.StaticLayout.Builder.obtain(cardText, 0, cardText.length, textPaint, maxTextW)
                .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(8f, 1.15f)
                .setMaxLines(6)
                .build()
        } else {
            @Suppress("DEPRECATION")
            android.text.StaticLayout(cardText, textPaint, maxTextW, android.text.Layout.Alignment.ALIGN_NORMAL, 1.15f, 8f, false)
        }

        canvas.save()
        canvas.translate(pad, height * 0.36f)
        layout.draw(canvas)
        canvas.restore()

        val outFile = File(cacheDir, "news_card_${sceneIndex}.jpg")
        outFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()
        return outFile
    }

    private fun saveMp4ToDownloads(source: File, fileName: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = android.content.ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AI Studio Pro")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw Exception("Downloads में वीडियो नहीं बनाया जा सका")
            try {
                contentResolver.openOutputStream(uri)?.use { output ->
                    source.inputStream().use { it.copyTo(output) }
                } ?: throw Exception("वीडियो सेव नहीं हो पाया")
                val done = android.content.ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                contentResolver.update(uri, done, null, null)
                return "Downloads/AI Studio Pro"
            } catch (e: Exception) {
                contentResolver.delete(uri, null, null)
                throw e
            }
        } else {
            val dir = File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "AI Studio Pro")
            if (!dir.exists() && !dir.mkdirs()) throw Exception("वीडियो फोल्डर नहीं बन पाया")
            val target = File(dir, fileName)
            source.copyTo(target, overwrite = true)
            return target.absolutePath
        }
    }

    private fun voiceClone() {
        setup("Voice Clone")
        label("अपनी या अनुमति प्राप्त आवाज़ का sample चुनें।")
        label("Mode चुनें:")
        button(if (cloneMode == "Offline") "✓ Offline Mode (फोन पर)" else "Offline Mode (फोन पर)") {
            cloneMode = "Offline"
            voiceClone()
        }
        button(if (cloneMode == "Online") "✓ Online Mode (इंटरनेट)" else "Online Mode (इंटरनेट)") {
            cloneMode = "Online"
            voiceClone()
        }
        label("चुना गया मोड: $cloneMode")
        label("⭐ Default News Anchor Voice: आपकी भेजी हुई रिकॉर्डिंग")
        button("⭐ मेरी Default News Anchor Voice चुनें") { useBundledNewsVoice() }
        button("▶ Default Voice Sample सुनें") { playBundledNewsVoice() }

        voiceFileLabel = TextView(this).apply {
            text = selectedVoiceName?.let { "चुनी गई फाइल: $it" } ?: "अभी कोई audio नहीं चुना गया"
            textSize = 14f
            setTextColor(Color.rgb(190, 220, 255))
            setPadding(0, 8, 0, 18)
        }
        base.addView(voiceFileLabel)
        button("🎵 Gallery / Files से Audio चुनें") { pickVoiceAudio() }
        button("चुना हुआ Audio हटाएँ") {
            selectedVoiceUri = null
            selectedVoiceName = null
            voiceFileLabel?.text = "अभी कोई audio नहीं चुना गया"
        }
        label("Supported formats: MP3, WAV, M4A और अन्य audio files।")
        label("Default sample ऐप में शामिल है और preview किया जा सकता है। यह रिकॉर्डिंग अभी voice-cloning model नहीं है; इससे नया speech generate करने के लिए अलग cloning engine/server जरूरी होगा।")
        label(if (cloneMode == "Offline") "Offline मॉडल फोन में डाउनलोड होकर चलेगा; मॉडल का आकार और फोन की क्षमता इसकी गति तय करेंगे।" else "Online मॉडल के लिए सुरक्षित server/API connection चाहिए; API key ऐप में सीधे नहीं रखेंगे।")
        button("चुनी हुई Voice सुनें") {
            val uri = selectedVoiceUri
            if (uri == null) toast("पहले voice sample चुनें") else playAudio(uri)
        }
        button("Voice Clone तैयार करें") {
            if (selectedVoiceUri == null) toast("पहले अपनी audio recording चुनें")
            else toast("Voice sample तैयार है। असली voice cloning के लिए compatible AI engine और सुरक्षित server connection अगला चरण है।")
        }
        button("वापस") { home() }
    }

    private fun useBundledNewsVoice() {
        try {
            val out = File(cacheDir, "default_news_anchor.mp3")
            assets.open("default_news_anchor.mp3").use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output) }
            }
            selectedVoiceUri = Uri.fromFile(out)
            selectedVoiceName = "My Default News Voice (included sample)"
            voiceFileLabel?.text = "चुनी गई फाइल: $selectedVoiceName"
            toast("आपकी Default News Anchor Voice चुन ली गई")
        } catch (e: Exception) {
            toast("Default voice sample नहीं खुला: ${e.message}")
        }
    }

    private fun playBundledNewsVoice() {
        try {
            val afd = assets.openFd("default_news_anchor.mp3")
            samplePlayer?.release()
            samplePlayer = MediaPlayer().apply {
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                setOnCompletionListener { it.release(); if (samplePlayer === it) samplePlayer = null }
                prepare()
                start()
            }
            afd.close()
        } catch (e: Exception) {
            toast("Audio preview नहीं चल पाया: ${e.message}")
        }
    }

    private fun playAudio(uri: Uri) {
        try {
            samplePlayer?.release()
            samplePlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)
                setOnCompletionListener { it.release(); if (samplePlayer === it) samplePlayer = null }
                prepare()
                start()
            }
        } catch (e: Exception) {
            toast("Audio नहीं चल पाया: ${e.message}")
        }
    }

    private fun pickVoiceAudio() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        startActivityForResult(intent, pickVoiceRequest)
    }

    private fun talkingPhoto() {
        setup("Realistic Talking Photo")
        label("फोटो और आवाज़ चुनें। असली lip-sync बनाने के लिए AI engine अभी जोड़ना बाकी है।")

        label(talkingPhotoImageName?.let { "फोटो: $it" } ?: "अभी फोटो नहीं चुनी गई")
        button("🖼 Gallery से Photo चुनें") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            startActivityForResult(intent, talkingPhotoImageRequest)
        }

        label(talkingPhotoAudioName?.let { "Audio: $it" } ?: "अभी audio नहीं चुना गया")
        button("🎵 Gallery / Files से Audio चुनें") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "audio/*"
            }
            startActivityForResult(intent, talkingPhotoAudioRequest)
        }

        button("चुनी हुई Photo और Audio हटाएँ") {
            talkingPhotoImageUri = null
            talkingPhotoAudioUri = null
            talkingPhotoImageName = null
            talkingPhotoAudioName = null
            talkingPhoto()
        }

        button("Talking Photo बनाएँ") {
            if (talkingPhotoImageUri == null) {
                toast("पहले फोटो चुनें")
            } else if (talkingPhotoAudioUri == null) {
                toast("पहले audio चुनें")
            } else {
                toast("Photo और audio चुन लिए गए हैं। असली lip-sync AI engine अभी integrate करना बाकी है।")
            }
        }

        label("Supported audio: MP3, WAV, M4A और फोन द्वारा समर्थित अन्य formats।")
        label("नोट: अभी यह स्क्रीन फोटो और audio चुनती है। यह अभी बोलते चेहरे का MP4 नहीं बनाती।")
        button("वापस") { home() }
    }

    private fun textToVoice() {
        setup("Text to Voice")
        label("अपना टेक्स्ट लिखें:")

        val input = EditText(this).apply {
            minLines = 5
            hint = "यहाँ टेक्स्ट लिखें..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setPadding(16, 16, 16, 16)
            setBackgroundColor(Color.rgb(41, 43, 56))
        }
        base.addView(input, LinearLayout.LayoutParams(-1, -2))

        button("हिंदी आवाज़ में सुनें") {
            val text = input.text.toString().trim()
            if (text.isEmpty()) {
                toast("पहले टेक्स्ट लिखें")
            } else if (!ttsReady) {
                toast("फोन का TTS इंजन तैयार नहीं है")
            } else {
                val result = tts?.setLanguage(Locale("hi", "IN"))
                if (result == TextToSpeech.LANG_MISSING_DATA ||
                    result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    toast("फोन में हिंदी voice data इंस्टॉल करें")
                } else {
                    tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "aistudio-hi")
                }
            }
        }

        button("English Voice में सुनें") {
            val text = input.text.toString().trim()
            if (text.isEmpty()) {
                toast("पहले टेक्स्ट लिखें")
            } else if (!ttsReady) {
                toast("TTS तैयार नहीं है")
            } else {
                val result = tts?.setLanguage(Locale.US)
                if (result == TextToSpeech.LANG_MISSING_DATA ||
                    result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    toast("English voice data उपलब्ध नहीं है")
                } else {
                    tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "aistudio-en")
                }
            }
        }

        button("आवाज़ रोकें") { tts?.stop() }
        button("वापस") { tts?.stop(); home() }
    }

    private fun pickImage() {
        gifSettings()
    }

    private fun gifSettings() {
        setup("Image to GIF")
        label("फोटो चुनकर animated GIF बनाएँ।")
        label("GIF की अवधि चुनें:")
        listOf(5, 10, 15).forEach { seconds ->
            button(if (gifDurationSeconds == seconds) "✓ $seconds सेकंड" else "$seconds सेकंड") {
                gifDurationSeconds = seconds
                gifSettings()
            }
        }
        label("GIF Speed:")
        listOf(0.5f, 1.0f, 1.5f).forEach { speed ->
            val title = when (speed) {
                0.5f -> "धीमी (0.5x)"
                1.0f -> "सामान्य (1x)"
                else -> "तेज़ (1.5x)"
            }
            button(if (gifSpeed == speed) "✓ $title" else title) {
                gifSpeed = speed
                gifSettings()
            }
        }
        label("GIF Quality / Size:")
        listOf(240, 360, 480).forEach { size ->
            button(if (gifQuality == size) "✓ $size × $size" else "$size × $size") {
                gifQuality = size
                gifSettings()
            }
        }
        label("नोट: बड़ी quality और लंबी अवधि में GIF बनने में अधिक समय और स्टोरेज लगेगा।")
        button("Gallery से फोटो चुनें") {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
            startActivityForResult(intent, pickImageRequest)
        }
        button("वापस") { home() }
    }

    @Deprecated("Legacy callback retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == editorPhotosRequest && resultCode == RESULT_OK) {
            editorPhotos.clear()
            data?.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i)?.uri?.let { editorPhotos.add(it) } }
            if (editorPhotos.isEmpty()) data?.data?.let { editorPhotos.add(it) }
            editorLastUpdated = "Just now"
            toast("${editorPhotos.size} फोटो क्लिप जोड़ी गईं")
            if (projectImportPending) projectCreate() else videoEditor()
        } else if (requestCode == editorPhotosRequest && projectImportPending) {
            projectImportPending = false
            projectCreate()
        } else if (requestCode == editorAudioRequest && resultCode == RESULT_OK) {
            data?.data?.let { editorAudioUri = it; editorAudioName = queryDisplayName(it) ?: "Audio selected"; editorLastUpdated = "Just now" }
            videoEditor()
        } else if (requestCode == pickImageRequest && resultCode == RESULT_OK) {
            data?.data?.let { createGif(it) }
        } else if ((requestCode == newsPhotosRequest || requestCode == 46) && resultCode == RESULT_OK) {
            if (requestCode == newsPhotosRequest) newsPhotoUris.clear()
            val selectedUris = mutableListOf<Uri>()
            data?.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) clip.getItemAt(i)?.uri?.let { selectedUris.add(it) }
            }
            if (selectedUris.isEmpty()) data?.data?.let { selectedUris.add(it) }
            selectedUris.forEach { uri ->
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) { }
                if (uri !in newsPhotoUris) newsPhotoUris.add(uri)
            }
            toast("${selectedUris.size} चुनी हुई मीडिया फाइलें जोड़ी गईं")
            newsVideoMaker()
        } else if (requestCode == pickVoiceRequest && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                selectedVoiceUri = uri
                val name = queryDisplayName(uri) ?: "Audio file selected"
                selectedVoiceName = name
                voiceFileLabel?.text = "चुनी गई फाइल: $name"
                toast("Audio चुन लिया गया")
            }
        } else if (requestCode == talkingPhotoImageRequest && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                talkingPhotoImageUri = uri
                talkingPhotoImageName = queryDisplayName(uri) ?: "Photo selected"
                talkingPhoto()
            }
        } else if (requestCode == talkingPhotoAudioRequest && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                talkingPhotoAudioUri = uri
                talkingPhotoAudioName = queryDisplayName(uri) ?: "Audio selected"
                talkingPhoto()
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun createGif(uri: Uri) {
        setup("GIF बनाई जा रही है...")
        label("कृपया ऐप खुला रखें। छोटी फोटो और कम frames से GIF जल्दी बनेगी।")

        Thread {
            var source: Bitmap? = null
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                } ?: throw Exception("फोटो पढ़ी नहीं जा सकी")

                var sample = 1
                while (bounds.outWidth / sample > 1200 ||
                    bounds.outHeight / sample > 1200) {
                    sample *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }

                source = contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOptions)
                } ?: throw Exception("फोटो decode नहीं हुई")

                val width = gifQuality
                val height = gifQuality
                val frameCount = gifDurationSeconds * 6
                val frameDelayMs = (1000f / 6f / gifSpeed).toLong().coerceAtLeast(40L)
                val outputName = "AIStudio_${System.currentTimeMillis()}.gif"
                val savedLocation = saveGif(outputName) { outputStream ->
                    val encoder = GifEncoder(outputStream, width, height, 0)
                    val options = ImageOptions().setDelay(frameDelayMs, TimeUnit.MILLISECONDS)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

                    for (i in 0 until frameCount) {
                        val frame = Bitmap.createBitmap(
                            width, height, Bitmap.Config.ARGB_8888
                        )
                        try {
                            val canvas = Canvas(frame)
                            canvas.drawColor(Color.BLACK)

                            val progress = i.toFloat() / (frameCount - 1)
                            val zoom = 1.0f + 0.07f *
                                (0.5f - 0.5f * kotlin.math.cos(progress * 2.0 * Math.PI).toFloat())

                            val scale = maxOf(
                                width.toFloat() / source!!.width,
                                height.toFloat() / source!!.height
                            ) * zoom

                            val drawWidth = source!!.width * scale
                            val drawHeight = source!!.height * scale
                            val left = (width - drawWidth) / 2f
                            val top = (height - drawHeight) / 2f

                            canvas.drawBitmap(
                                source!!,
                                null,
                                RectF(left, top, left + drawWidth, top + drawHeight),
                                paint
                            )

                            val pixels = IntArray(width * height)
                            frame.getPixels(pixels, 0, width, 0, 0, width, height)
                            val rgb = Array(height) { y ->
                                IntArray(width) { x ->
                                    pixels[y * width + x] and 0x00FFFFFF
                                }
                            }

                            encoder.addImage(rgb, options)
                        } finally {
                            frame.recycle()
                        }
                    }
                    encoder.finishEncoding()
                }

                runOnUiThread {
                    setup("GIF तैयार है!")
                    label("फाइल: $outputName")
                    label("Resolution: $width × $height")
                    label("Frames: $frameCount | चुनी अवधि: $gifDurationSeconds सेकंड | Speed: ${gifSpeed}x")
                    label("स्थान: $savedLocation")
                    button("दूसरी GIF बनाएँ") { gifSettings() }
                    button("Home") { home() }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    setup("GIF नहीं बन पाई")
                    label(e.message ?: "अज्ञात त्रुटि")
                    button("दोबारा कोशिश करें") { pickImage() }
                    button("Home") { home() }
                }
            } finally {
                source?.recycle()
            }
        }.start()
    }

    private fun saveGif(
        fileName: String,
        writeContent: (java.io.OutputStream) -> Unit
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = android.content.ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/gif")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/AI Studio Pro"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val itemUri = contentResolver.insert(collection, values)
                ?: throw Exception("Downloads में फाइल नहीं बन सकी")

            try {
                val output = contentResolver.openOutputStream(itemUri)
                    ?: throw Exception("फाइल में डेटा नहीं लिखा जा सका")
                output.use { writeContent(it) }

                val completed = android.content.ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                contentResolver.update(itemUri, completed, null, null)
                return "Downloads/AI Studio Pro"
            } catch (e: Exception) {
                contentResolver.delete(itemUri, null, null)
                throw e
            }
        } else {
            val directory = File(
                getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                "AI Studio Pro"
            )
            if (!directory.exists() && !directory.mkdirs()) {
                throw Exception("फोल्डर नहीं बन सका")
            }
            val file = File(directory, fileName)
            FileOutputStream(file).use { writeContent(it) }
            return file.absolutePath
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onBackPressed() {
        when (currentScreen) {
            "AI Studio Pro" -> {
                AlertDialog.Builder(this)
                    .setTitle("Exit AI Studio Pro?")
                    .setMessage("क्या आप ऐप बंद करना चाहते हैं?")
                    .setNegativeButton("नहीं", null)
                    .setPositiveButton("हाँ") { _, _ -> finish() }
                    .show()
            }
            "Video Editor" -> projectCreate()
            "Create Project" -> home()
            "Text Layer" -> videoEditor()
            "MP4 Export हो रहा है..." -> videoEditor()
            "Export Complete", "Export Error" -> videoEditor()
            "MP4 वीडियो बनाया जा रहा है..." -> newsVideoMaker()
            "GIF बनाई जा रही है..." -> gifSettings()
            "News Video तैयार है!", "वीडियो नहीं बन पाया",
            "GIF तैयार है!", "GIF नहीं बन पाई" -> home()
            else -> home()
        }
    }

    override fun onDestroy() {
        stopEditorPlayback()
        editorPlaybackHandler.removeCallbacksAndMessages(null)
        splashHandler.removeCallbacks(splashRunnable)
        try { audioRecorder?.stop() } catch (_: Exception) {}
        audioRecorder?.release()
        audioRecorder = null
        samplePlayer?.release()
        samplePlayer = null
        tts?.stop()
        tts?.shutdown()
        try {
            mediaStoreObserver?.let { contentResolver.unregisterContentObserver(it) }
        } catch (_: Exception) {
        }
        mediaStoreObserver = null
        observerRegistered = false
        stopScanRequested = true
        super.onDestroy()
    }
}

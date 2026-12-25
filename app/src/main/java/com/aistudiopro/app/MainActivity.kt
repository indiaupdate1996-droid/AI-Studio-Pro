package com.aistudiopro.app

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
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
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val pickImageRequest = 41

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        home()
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
        base = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 30, 24, 24)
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
        setup("AI Studio Pro")
        label("आपका Offline Creation Studio")

        button("🎙 Voice Clone") { voiceClone() }
        button("🔊 Text to Voice") { textToVoice() }
        button("🖼 Image to GIF") { pickImage() }

        button("🎭 Realistic Talking Photo") {
            setup("Realistic Talking Photo")
            label("यह फीचर अभी तैयार नहीं है। असली talking photo के लिए चेहरे की lip-sync animation वाला AI मॉडल या ऑनलाइन सेवा जोड़नी होगी।")
            label("अभी इस बटन से कोई नकली वीडियो नहीं बनाया जाएगा।")
            button("वापस") { home() }
        }

        button("🎬 Cinematic Image Video") {
            setup("Cinematic Image Video")
            label("यह फीचर अभी तैयार नहीं है। असली MP4 cinematic video के लिए image-to-video AI मॉडल या ऑनलाइन सेवा जोड़नी होगी।")
            label("मौजूदा GIF फीचर केवल फोटो पर हल्का zoom animation बनाता है; यह असली AI video नहीं है।")
            button("वापस") { home() }
        }

        label("AI Studio Pro • Version 0.3.0")
    }

    private fun voiceClone() {
        setup("Voice Clone")
        label("Voice Clone का AI मॉडल अभी ऐप में शामिल नहीं है।")
        label("अपनी आवाज़ या अनुमति प्राप्त voice sample के लिए अलग voice-cloning मॉडल जोड़ना होगा।")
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
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
        }
        startActivityForResult(intent, pickImageRequest)
    }

    @Deprecated("Legacy callback retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickImageRequest && resultCode == RESULT_OK) {
            data?.data?.let { createGif(it) }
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

                val width = 240
                val height = 240
                val frameCount = 10
                val outputName = "AIStudio_${System.currentTimeMillis()}.gif"
                val savedLocation = saveGif(outputName) { outputStream ->
                    val encoder = GifEncoder(outputStream, width, height, 0)
                    val options = ImageOptions().setDelay(80, TimeUnit.MILLISECONDS)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

                    for (i in 0 until frameCount) {
                        val frame = Bitmap.createBitmap(
                            width, height, Bitmap.Config.ARGB_8888
                        )
                        try {
                            val canvas = Canvas(frame)
                            canvas.drawColor(Color.BLACK)

                            // Smooth, gentle zoom-in and zoom-out movement.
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
                    label("Resolution: 240 × 240")
                    label("Frames: $frameCount")
                    label("स्थान: $savedLocation")
                    button("GIF फिर से बनाएं") { pickImage() }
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

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

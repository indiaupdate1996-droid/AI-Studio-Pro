
package com.aistudiopro.app

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.*
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import com.squareup.gifencoder.GifEncoder
import com.squareup.gifencoder.ImageOptions

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var base: LinearLayout
    private var tts: TextToSpeech? = null
    private var ready = false
    private val PICK_IMAGE = 41

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        home()
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) tts?.language = Locale("hi", "IN")
    }

    private fun setup(title: String) {
        base = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(0xFF10111B.toInt())
        }

        base.addView(TextView(this).apply {
            text = title
            textSize = 25f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 0, 0, 22)
        })

        setContentView(ScrollView(this).apply {
            addView(base)
        })
    }

    private fun label(s: String) {
        base.addView(TextView(this).apply {
            text = s
            textSize = 16f
            setTextColor(0xFFE7E7F2.toInt())
            setPadding(0, 8, 0, 14)
        })
    }

    private fun button(s: String, action: () -> Unit) {
        base.addView(Button(this).apply {
            text = s
            isAllCaps = false
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(-1, -2).apply {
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
            setup("Talking Photo")
            label("फोटो को आवाज के साथ बोलता हुआ बनाने का AI मॉड्यूल अगले चरण में जुड़ेगा।")
            button("वापस") { home() }
        }
        button("🎬 Cinematic Image Video") {
            setup("Cinematic Video")
            label("फोटो से वास्तविक सिनेमैटिक वीडियो बनाने का मॉड्यूल अगले चरण में जुड़ेगा।")
            button("वापस") { home() }
        }

        label("AI Studio Pro • Version 0.2.0")
    }

    private fun voiceClone() {
        setup("Voice Clone")
        label("अपनी आवाज की सुरक्षित क्लोनिंग के लिए On-device AI मॉडल अगले चरण में जोड़ा जाएगा।")
        button("वापस") { home() }
    }

    private fun textToVoice() {
        setup("Text to Voice")
        label("अपना टेक्स्ट लिखें:")

        val input = EditText(this).apply {
            minLines = 5
            hint = "यहाँ टेक्स्ट लिखें..."
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFFAAAAAA.toInt())
            setPadding(16, 16, 16, 16)
            setBackgroundColor(0xFF292B38.toInt())
        }

        base.addView(input, LinearLayout.LayoutParams(-1, -2))

        button("हिंदी आवाज में सुनें") {
            val text = input.text.toString().trim()
            if (text.isEmpty()) {
                toast("पहले टेक्स्ट लिखें")
            } else if (ready) {
                tts?.language = Locale("hi", "IN")
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hi")
            } else toast("TTS तैयार नहीं है")
        }

        button("English Voice") {
            val text = input.text.toString().trim()
            if (text.isNotEmpty() && ready) {
                tts?.language = Locale.US
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "en")
            }
        }

        button("आवाज रोकें") { tts?.stop() }
        button("वापस") { tts?.stop(); home() }
    }

    private fun pickImage() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
        }
        startActivityForResult(intent, PICK_IMAGE)
    }

    @Deprecated("Legacy callback")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == PICK_IMAGE && resultCode == RESULT_OK) {
            data?.data?.let { createGif(it) }
        }
    }

    private fun createGif(uri: Uri) {
        label("GIF बनाई जा रही है...")

        Thread {
            try {
                val source = contentResolver.openInputStream(uri).use {
                    BitmapFactory.decodeStream(it)
                } ?: throw Exception("फोटो नहीं खुली")

                val w = 320
                val h = 320

                val output = File(
                    File(getExternalFilesDir(null), "GIF"),
                    "AIStudio_${System.currentTimeMillis()}.gif"
                )

                output.parentFile?.mkdirs()

                FileOutputStream(output).use { stream ->
                    val encoder = GifEncoder(stream, w, h, 0)
                    val options = ImageOptions().setDelay(12, TimeUnit.MILLISECONDS)

                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

                    for (i in 0 until 12) {
                        val frame = Bitmap.createBitmap(
                            w, h, Bitmap.Config.ARGB_8888
                        )

                        val canvas = Canvas(frame)
                        canvas.drawColor(Color.BLACK)

                        val zoom = 1.0f + (i % 6) * 0.025f
                        val scale = maxOf(
                            w.toFloat() / source.width,
                            h.toFloat() / source.height
                        ) * zoom

                        val dw = source.width * scale
                        val dh = source.height * scale
                        val left = (w - dw) / 2f
                        val top = (h - dh) / 2f

                        canvas.drawBitmap(
                            source,
                            null,
                            RectF(left, top, left + dw, top + dh),
                            paint
                        )

                        val pixels = IntArray(w * h)
                        frame.getPixels(pixels, 0, w, 0, 0, w, h)

                        val rgb = Array(h) { y ->
                            IntArray(w) { x ->
                                pixels[y * w + x] and 0x00FFFFFF
                            }
                        }

                        encoder.addImage(rgb, options)
                        frame.recycle()
                    }

                    encoder.finishEncoding()
                }

                source.recycle()

                runOnUiThread {
                    Toast.makeText(
                        this,
                        "GIF बन गई: ${output.name}",
                        Toast.LENGTH_LONG
                    ).show()

                    setup("GIF तैयार है!")
                    label("फाइल: ${output.name}")
                    label("स्थान: Android/data/com.aistudiopro.app/files/GIF")
                    button("फिर से GIF बनाएं") { pickImage() }
                    button("Home") { home() }
                }

            } catch (e: Exception) {
                runOnUiThread {
                    toast("GIF नहीं बनी: ${e.message}")
                }
            }
        }.start()
    }

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

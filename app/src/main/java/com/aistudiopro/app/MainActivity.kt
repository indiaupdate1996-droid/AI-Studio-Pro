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
    private val pickVoiceRequest = 42
    private val talkingPhotoImageRequest = 43
    private val talkingPhotoAudioRequest = 44
    private val newsPhotosRequest = 45
    private val newsPhotoUris = mutableListOf<Uri>()
    private var newsPhotoSeconds: Int = 4
    private var newsRatio: String = "9:16"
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

        button("🎭 Realistic Talking Photo") { talkingPhoto() }

        button("📰 News Video Maker") { newsVideoMaker() }

        button("🎬 Cinematic Image Video") {
            setup("Cinematic Image Video")
            label("यह फीचर अभी तैयार नहीं है। असली MP4 cinematic video के लिए image-to-video AI मॉडल या ऑनलाइन सेवा जोड़नी होगी।")
            label("मौजूदा GIF फीचर केवल फोटो पर हल्का zoom animation बनाता है; यह असली AI video नहीं है।")
            button("वापस") { home() }
        }

        label("AI Studio Pro • Version 0.4.0")
    }

    private fun newsVideoMaker() {
        setup("News Video Maker")
        label("India Update के लिए फोटो और हिंदी स्क्रिप्ट से न्यूज़ वीडियो तैयार करें।")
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
        label("अगले चरण में इन्हीं सेटिंग्स से MP4 वीडियो रेंडरिंग, हिंदी वॉइसओवर, हेडलाइन और सबटाइटल जोड़े जाएँगे।")

        button("फोटो चयन हटाएँ") {
            newsPhotoUris.clear()
            newsVideoMaker()
        }
        button("आगे बढ़ें") {
            if (newsPhotoUris.isEmpty()) {
                toast("पहले कम से कम एक फोटो चुनें")
            } else if (scriptInput.text.toString().trim().isEmpty()) {
                toast("पहले न्यूज़ स्क्रिप्ट लिखें या पेस्ट करें")
            } else {
                toast("फोटो और स्क्रिप्ट तैयार हैं। MP4 रेंडरिंग इंजन अगला चरण है।")
            }
        }
        button("वापस") { home() }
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
        label("अगला चरण: चुने हुए sample से आवाज़ बनाने के लिए असली voice-cloning model जोड़ना होगा।")
        label(if (cloneMode == "Offline") "Offline मॉडल फोन में डाउनलोड होकर चलेगा; मॉडल का आकार और फोन की क्षमता इसकी गति तय करेंगे।" else "Online मॉडल के लिए सुरक्षित server/API connection चाहिए; API key ऐप में सीधे नहीं रखेंगे।")
        button("Voice Clone तैयार करें") {
            if (selectedVoiceUri == null) toast("पहले अपनी audio recording चुनें")
            else toast("Audio sample चुना हुआ है। Voice-cloning engine अभी integrate किया जा रहा है।")
        }
        button("वापस") { home() }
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
        if (requestCode == pickImageRequest && resultCode == RESULT_OK) {
            data?.data?.let { createGif(it) }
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
        else if (requestCode == newsPhotosRequest && resultCode == RESULT_OK) {
            newsPhotoUris.clear()
            data?.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) {
                    newsPhotoUris.add(clip.getItemAt(i).uri)
                }
            } ?: data?.data?.let { newsPhotoUris.add(it) }
            toast("${newsPhotoUris.size} फोटो चुनी गईं")
            newsVideoMaker()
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
                // Six frames per second keeps the GIF reasonably light on phones.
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

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

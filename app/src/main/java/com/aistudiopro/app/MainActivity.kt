package com.aistudiopro.app

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.*
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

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
            text = title; textSize = 25f; setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_VERTICAL; setPadding(0,0,0,22)
        })
        setContentView(ScrollView(this).apply { addView(base) })
    }
    private fun label(s: String) {
        base.addView(TextView(this).apply {
            text=s; textSize=16f; setTextColor(0xFFE7E7F2.toInt()); setPadding(0,8,0,14)
        })
    }
    private fun button(s: String, action: () -> Unit) {
        base.addView(Button(this).apply { text=s; isAllCaps=false; setOnClickListener { action() } },
            LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=12 })
    }
    private fun home() {
        setup("AI Studio Pro")
        label("आपके AI क्रिएशन टूल्स")
        button("🎙 Voice Clone") { voiceClone() }
        button("🔊 Text to Voice") { textToVoice() }
        button("🖼 Image to JPG") {
            startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).apply { type="image/*" }, PICK_IMAGE)
        }
        label("Version 0.1.0 • शुरुआती परीक्षण संस्करण")
    }
    private fun voiceClone() {
        setup("Voice Clone")
        label("Voice cloning का असली on-device AI मॉडल अभी जोड़ा जाना बाकी है।")
        label("अगले चरण में आपकी अपनी आवाज़ या स्पष्ट अनुमति वाले voice sample के लिए मॉडल जोड़ा जाएगा।")
        button("वापस") { home() }
    }
    private fun textToVoice() {
        setup("Text to Voice")
        label("हिंदी या अंग्रेज़ी में टेक्स्ट लिखें:")
        val input=EditText(this).apply {
            minLines=5; hint="यहाँ अपना टेक्स्ट लिखें..."
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFFAAAAAA.toInt())
            setPadding(16,16,16,16); setBackgroundColor(0xFF292B38.toInt())
        }
        base.addView(input, LinearLayout.LayoutParams(-1,-2))
        button("हिंदी आवाज़ में सुनें") {
            val text=input.text.toString().trim()
            if(text.isEmpty()) toast("पहले टेक्स्ट लिखें")
            else if(!ready) toast("फोन का TTS इंजन तैयार नहीं है")
            else {
                val result=tts?.setLanguage(Locale("hi","IN")) ?: TextToSpeech.LANG_MISSING_DATA
                if(result < TextToSpeech.LANG_AVAILABLE) toast("हिंदी voice data फोन में उपलब्ध नहीं हो सकता")
                tts?.speak(text,TextToSpeech.QUEUE_FLUSH,null,"aistudio-hi")
            }
        }
        button("English voice में सुनें") {
            val text=input.text.toString().trim()
            if(text.isNotEmpty() && ready) { tts?.language=Locale.US; tts?.speak(text,TextToSpeech.QUEUE_FLUSH,null,"aistudio-en") }
            else toast("टेक्स्ट लिखें या TTS तैयार होने दें")
        }
        button("आवाज़ रोकें") { tts?.stop() }
        button("वापस") { tts?.stop(); home() }
    }
    @Deprecated("Legacy callback for compatibility")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==PICK_IMAGE && resultCode==RESULT_OK) data?.data?.let { convertJpg(it) }
    }
    private fun convertJpg(uri:Uri) {
        try {
            val bitmap=contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }
                ?: throw IllegalArgumentException("फोटो पढ़ी नहीं जा सकी")
            val dir=File(getExternalFilesDir(null),"ConvertedJPG"); dir.mkdirs()
            val file=File(dir,"AIStudio_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,92,it) }
            bitmap.recycle()
            toast("JPG बन गई: ${file.name} (ऐप के ConvertedJPG फ़ोल्डर में)")
        } catch(e:Exception) { toast("कन्वर्ज़न नहीं हुआ: ${e.message}") }
    }
    private fun toast(s:String) = Toast.makeText(this,s,Toast.LENGTH_LONG).show()
    override fun onDestroy() { tts?.stop(); tts?.shutdown(); super.onDestroy() }
}

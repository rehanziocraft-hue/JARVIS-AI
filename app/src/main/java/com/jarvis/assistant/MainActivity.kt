package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private lateinit var status: TextView
    private lateinit var heard: TextView
    private lateinit var listenButton: Button
    private val requestAudio = 41

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.statusText)
        heard = findViewById(R.id.heardText)
        listenButton = findViewById(R.id.listenButton)
        tts = TextToSpeech(this, this)
        listenButton.setOnClickListener { startListening() }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Speech recognition is unavailable on this device."
            listenButton.isEnabled = false
        } else {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : android.speech.RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = "Listening / Sedang mendengar..." }
                override fun onBeginningOfSpeech() { status.text = "I'm listening / Saya mendengar." }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "Processing / Memproses..." }
                override fun onError(error: Int) {
                    status.text = "Try again / Cuba sekali lagi."
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    heard.text = if (text.isBlank()) "Nothing recognized" else text
                    handleCommand(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), requestAudio)
        }
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), requestAudio)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak in Malay or English / Cakap dalam Bahasa Melayu atau English")
            if (Build.VERSION.SDK_INT >= 34) {
                putExtra("android.speech.extra.LANGUAGE_DETECTION_ALLOWED", true)
                putExtra("android.speech.extra.LANGUAGE_SWITCHING_ALLOWED", true)
            }
        }
        try { speechRecognizer?.startListening(intent) }
        catch (_: Exception) { status.text = "Microphone unavailable / Mikrofon tidak tersedia." }
    }

    private fun isMalay(text: String): Boolean {
        val words = text.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z\\s]"), " ")
            .split(Regex("\\s+"))
        val malayWords = setOf(
            "apa", "siapa", "mana", "macam", "bagaimana", "kenapa", "tolong", "buka",
            "cari", "masa", "sekarang", "jam", "saya", "aku", "awak", "anda", "boleh",
            "terima", "kasih", "selamat", "hai", "helo", "berhenti", "tutup", "carikan"
        )
        return words.any { it in malayWords }
    }

    private fun handleCommand(raw: String) {
        val command = raw.lowercase(Locale.ROOT)
        val malay = isMalay(raw)
        when {
            command.contains("youtube") -> openUrl("https://www.youtube.com", if (malay) "Baik. Membuka YouTube." else "Certainly. Opening YouTube.", malay)
            command.contains("google") || command.contains("search") || command.contains("cari") -> openUrl("https://www.google.com", if (malay) "Baik. Membuka Google." else "Opening Google.", malay)
            command.contains("chrome") || command.contains("browser") || command.contains("pelayar") -> openUrl("https://www.google.com", if (malay) "Membuka pelayar anda." else "Opening your browser.", malay)
            command.contains("spotify") -> openUrl("https://open.spotify.com", if (malay) "Membuka Spotify." else "Opening Spotify.", malay)
            command.contains("time") || command.contains("jam") || command.contains("masa") -> {
                val now = SimpleDateFormat(if (malay) "h:mm a" else "h:mm a", Locale.getDefault()).format(Date())
                reply(if (malay) "Sekarang pukul $now." else "The time is $now.", malay)
            }
            command.contains("hello") || command.contains("hi") || command.contains("hai") || command.contains("halo") || command.contains("helo") -> reply(if (malay) "Helo. JARVIS sedia membantu." else "Hello. JARVIS is ready to assist.", malay)
            command.contains("stop") || command.contains("berhenti") -> reply(if (malay) "Baik. Saya tunggu arahan seterusnya." else "Understood. Standing by.", malay)
            command.contains("who are you") || command.contains("siapa awak") || command.contains("siapa kamu") -> reply(if (malay) "Saya JARVIS, pembantu AI peribadi anda." else "I am JARVIS, your personal AI assistant.", malay)
            else -> reply(if (malay) "Saya dengar: $raw. Arahan ini belum disokong." else "I heard: $raw. That command is not supported yet.", malay)
        }
    }

    private fun openUrl(url: String, message: String, malay: Boolean) {
        reply(message, malay)
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: Exception) { status.text = if (malay) "Tiada aplikasi untuk membuka pautan ini." else "No app available to open this link." }
    }

    private fun reply(message: String, malay: Boolean = false) {
        status.text = message
        val locale = if (malay) Locale("ms", "MY") else Locale.US
        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.language = Locale.getDefault()
        }
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == requestAudio && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            status.text = "Microphone ready / Mikrofon sedia. Tap to talk."
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}

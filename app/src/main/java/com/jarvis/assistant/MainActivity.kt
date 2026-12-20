package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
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
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val conversation = JSONArray()
    private val backendUrl = "https://jarvis-ai-gateway.onrender.com/chat"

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
            command.contains("wifi") || command.contains("wi-fi") -> openSystemSettings(Settings.ACTION_WIFI_SETTINGS, if (malay) "Membuka tetapan Wi-Fi." else "Opening Wi-Fi settings.", malay)
            command.contains("bluetooth") -> openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS, if (malay) "Membuka tetapan Bluetooth." else "Opening Bluetooth settings.", malay)
            command.contains("battery") || command.contains("bateri") -> openSystemSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS, if (malay) "Membuka tetapan bateri." else "Opening battery settings.", malay)
            command.contains("settings") || command.contains("setting") || command.contains("tetapan") || command.contains("pengaturan") -> openSystemSettings(Settings.ACTION_SETTINGS, if (malay) "Membuka tetapan telefon." else "Opening phone settings.", malay)
            command.contains("camera") || command.contains("kamera") -> openCamera(malay)
            command.contains("maps") || command.contains("map") || command.contains("peta") -> openUrl("https://maps.google.com", if (malay) "Membuka Google Maps." else "Opening Google Maps.", malay)
            command.contains("time") || command.contains("jam") || command.contains("masa") -> {
                val now = SimpleDateFormat(if (malay) "h:mm a" else "h:mm a", Locale.getDefault()).format(Date())
                reply(if (malay) "Sekarang pukul $now." else "The time is $now.", malay)
            }
            command.contains("hello") || command.contains("hi") || command.contains("hai") || command.contains("halo") || command.contains("helo") -> reply(if (malay) "Helo. JARVIS sedia membantu." else "Hello. JARVIS is ready to assist.", malay)
            command.contains("stop") || command.contains("berhenti") -> reply(if (malay) "Baik. Saya tunggu arahan seterusnya." else "Understood. Standing by.", malay)
            command.contains("who are you") || command.contains("siapa awak") || command.contains("siapa kamu") -> reply(if (malay) "Saya JARVIS, pembantu AI peribadi anda." else "I am JARVIS, your personal AI assistant.", malay)
            else -> askJarvisAI(raw, malay)
        }
    }


    private fun askJarvisAI(message: String, malay: Boolean) {
        status.text = if (malay) "JARVIS sedang berfikir..." else "JARVIS is thinking..."
        networkExecutor.execute {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(backendUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 35000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val history = JSONArray()
                val start = (conversation.length() - 8).coerceAtLeast(0)
                for (i in start until conversation.length()) history.put(conversation.getJSONObject(i))
                val payload = JSONObject().put("message", message).put("history", history)
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = JSONObject(responseText.ifBlank { "{}" })
                if (code !in 200..299) {
                    val detail = json.optString("error", "Server error ($code)")
                    runOnUiThread { reply(if (malay) "Maaf, $detail" else "Sorry, $detail", malay) }
                } else {
                    val answer = json.optString("reply").trim()
                    if (answer.isBlank()) throw IllegalStateException("Empty AI response")
                    synchronized(conversation) {
                        conversation.put(JSONObject().put("role", "user").put("content", message))
                        conversation.put(JSONObject().put("role", "assistant").put("content", answer))
                        while (conversation.length() > 8) conversation.remove(0)
                    }
                    runOnUiThread { reply(answer, malay) }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    reply(
                        if (malay) "Maaf, saya tidak dapat menghubungi server sekarang. Cuba lagi nanti."
                        else "Sorry, I can't reach the AI server right now. Please try again.",
                        malay
                    )
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun openUrl(url: String, message: String, malay: Boolean) {
        reply(message, malay)
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: Exception) { status.text = if (malay) "Tiada aplikasi untuk membuka pautan ini." else "No app available to open this link." }
    }

    private fun openSystemSettings(action: String, message: String, malay: Boolean) {
        reply(message, malay)
        try { startActivity(Intent(action)) }
        catch (_: Exception) {
            status.text = if (malay) "Tetapan itu tidak tersedia pada telefon ini." else "That setting is unavailable on this phone."
        }
    }

    private fun openCamera(malay: Boolean) {
        reply(if (malay) "Membuka kamera." else "Opening camera.", malay)
        try { startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE)) }
        catch (_: Exception) {
            status.text = if (malay) "Aplikasi kamera tidak tersedia." else "Camera app is unavailable."
        }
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
        networkExecutor.shutdownNow()
        tts?.shutdown()
        super.onDestroy()
    }
}

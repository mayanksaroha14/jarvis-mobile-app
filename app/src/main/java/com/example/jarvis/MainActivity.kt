package com.example.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    // PASTE YOUR FREE API KEYS HERE (App works offline even before you add keys!)
    private val groqKeys = listOf(
        "YOUR_GROQ_KEY_1",
        "YOUR_GROQ_KEY_2"
    )
    private val geminiKeys = listOf(
        "YOUR_GEMINI_KEY_1"
    )
    private val groqModels = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant")

    private val systemPrompt = """You are JARVIS, Mr. Mayank's AI assistant.
Reply ONLY with valid JSON using ONE of these formats:

1. Open an app on phone:
{"type": "action", "tool": "open_app", "args": {"app_name": "youtube"}}

2. Play YouTube:
{"type": "action", "tool": "play_youtube", "args": {"topic": "Kesariya song"}}

3. Send WhatsApp message:
{"type": "action", "tool": "send_whatsapp", "args": {"contact_name": "Mom", "message": "Hello"}}

4. Call someone:
{"type": "action", "tool": "make_call", "args": {"contact_name": "Mom"}}

5. Normal chat reply (ONLY when no action is asked):
{"type": "speech", "reply": "Your short reply here."}"""

    private val chatHistory = mutableListOf(
        JSONObject().put("role", "system").put("content", systemPrompt)
    )

    private lateinit var tts: TextToSpeech
    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var statusView: TextView
    private lateinit var replyView: TextView
    private lateinit var micButton: Button

    private var wakeWordMode = true
    private var isListening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0A0E17"))
            setPadding(60, 80, 60, 80)
        }

        val titleView = TextView(this).apply {
            text = "J . A . R . V . I . S"
            textSize = 28f
            setTextColor(Color.CYAN)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        micButton = Button(this).apply {
            text = "🎙️ TAP OR SAY 'JARVIS'"
            textSize = 16f
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.CYAN)
            setPadding(50, 40, 50, 40)
        }

        statusView = TextView(this).apply {
            text = "Initializing systems..."
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        replyView = TextView(this).apply {
            text = "Systems online, Mr. Mayank."
            textSize = 19f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
        }

        val space1 = TextView(this).apply { height = 100 }
        val space2 = TextView(this).apply { height = 80 }
        val space3 = TextView(this).apply { height = 40 }

        layout.addView(titleView)
        layout.addView(space1)
        layout.addView(micButton)
        layout.addView(space2)
        layout.addView(statusView)
        layout.addView(space3)
        layout.addView(replyView)
        setContentView(layout)

        requestPermissionsIfNeeded()

        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()

        micButton.setOnClickListener {
            wakeWordMode = false
            startListening()
        }
    }

    private fun requestPermissionsIfNeeded() {
        val perms = arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE)
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("en", "IN")
            speak("Systems online, Mr. Mayank.")
            Handler(Looper.getMainLooper()).postDelayed({ startListening() }, 1800)
        }
    }

    private fun speak(text: String) {
        runOnUiThread {
            replyView.text = text
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "JARVIS_ID")
        }
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                statusView.text = if (wakeWordMode) "Listening for 'Jarvis'..." else "Speak your command..."
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull() ?: ""
                statusView.text = spoken

                val lower = spoken.lowercase()
                if (spoken.isNotBlank() && (!wakeWordMode || lower.contains("jarvis"))) {
                    val cleanCommand = lower.replace("jarvis", "").trim()
                    wakeWordMode = true
                    if (cleanCommand.isEmpty()) {
                        speak("Yes, Mr. Mayank?")
                        Handler(Looper.getMainLooper()).postDelayed({
                            wakeWordMode = false
                            startListening()
                        }, 1200)
                    } else {
                        think(cleanCommand)
                    }
                } else if (wakeWordMode) {
                    Handler(Looper.getMainLooper()).postDelayed({ startListening() }, 300)
                }
            }

            override fun onError(error: Int) {
                isListening = false
                if (wakeWordMode) {
                    Handler(Looper.getMainLooper()).postDelayed({ startListening() }, 500)
                }
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListening = false }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        if (isListening) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        }
        speechRecognizer.startListening(intent)
    }

    private fun think(userText: String) {
        statusView.text = "Thinking..."
        chatHistory.add(JSONObject().put("role", "user").put("content", userText))
        if (chatHistory.size > 7) {
            chatHistory.subList(1, chatHistory.size - 6).clear()
        }

        thread {
            var rawJson: String? = null

            for (model in groqModels) {
                for (key in groqKeys) {
                    if (key.startsWith("YOUR_")) continue
                    rawJson = callGroq(key, model)
                    if (rawJson != null) break
                }
                if (rawJson != null) break
            }

            if (rawJson == null) {
                for (key in geminiKeys) {
                    if (key.startsWith("YOUR_")) continue
                    rawJson = callGemini(key)
                    if (rawJson != null) break
                }
            }

            if (rawJson == null) {
                runOnUiThread { handleOfflineFallback(userText) }
                Handler(Looper.getMainLooper()).postDelayed({ startListening() }, 2000)
                return@thread
            }

            try {
                val clean = rawJson.replace("```json", "").replace("```", "").trim()
                val decision = JSONObject(clean)
                val type = decision.optString("type")

                if (type == "action") {
                    val tool = decision.optString("tool")
                    val args = decision.optJSONObject("args") ?: JSONObject()
                    runOnUiThread { executeMobileAction(tool, args) }
                } else {
                    val reply = decision.optString("reply", "Done, Mr. Mayank.")
                    chatHistory.add(JSONObject().put("role", "assistant").put("content", reply))
                    speak(reply)
                }
            } catch (e: Exception) {
                runOnUiThread { handleOfflineFallback(userText) }
            }

            Handler(Looper.getMainLooper()).postDelayed({ startListening() }, 2000)
        }
    }

    private fun handleOfflineFallback(userText: String) {
        val t = userText.lowercase().trim()
        when {
            t.contains("time") -> {
                val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                speak("The current time is $time, Mr. Mayank.")
            }
            t.contains("date") || t.contains("today") -> {
                val date = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
                speak("Today is $date.")
            }
            t.startsWith("open ") -> {
                val app = t.removePrefix("open ").trim()
                executeMobileAction("open_app", JSONObject().put("app_name", app))
            }
            t.contains("youtube") || t.startsWith("play ") -> {
                val topic = t.replace("play", "").replace("on youtube", "").replace("youtube", "").trim()
                executeMobileAction("play_youtube", JSONObject().put("topic", topic.ifEmpty { "music" }))
            }
            t.startsWith("call ") -> {
                val contact = t.removePrefix("call ").trim()
                executeMobileAction("make_call", JSONObject().put("contact_name", contact))
            }
            t.contains("whatsapp") -> {
                executeMobileAction("send_whatsapp", JSONObject().put("contact_name", "").put("message", ""))
            }
            else -> {
                speak("My cloud brain is offline right now, Mr. Mayank, but I can still open apps, play YouTube, make calls, or tell the time.")
            }
        }
    }

    private fun callGroq(apiKey: String, model: String): String? {
        return try {
            val conn = URL("https://groq.com").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.doOutput = true

            val body = JSONObject()
                .put("model", model)
                .put("messages", JSONArray(chatHistory))
                .put("response_format", JSONObject().put("type", "json_object"))
                .put("temperature", 0.1)

            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode == 200) {
                val res = JSONObject(conn.inputStream.bufferedReader().readText())
                res.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            } else null
        } catch (e: Exception) { null }
    }

    private fun callGemini(apiKey: String): String? {
        return try {
            val url = "https://googleapis.com"
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.doOutput = true

            val prompt = chatHistory.joinToString("\n") { "${it.getString("role")}: ${it.getString("content")}" }
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.1))

            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode == 200) {
                val res = JSONObject(conn.inputStream.bufferedReader().readText())
                res.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            } else null
        } catch (e: Exception) { null }
    }

    private fun executeMobileAction(tool: String, args: JSONObject) {
        when (tool) {
            "play_youtube" -> {
                val topic = URLEncoder.encode(args.optString("topic"), "UTF-8")
                speak("Playing ${args.optString("topic")} on YouTube.")
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://youtube.com")))
            }
            "send_whatsapp" -> {
                val msg = URLEncoder.encode(args.optString("message"), "UTF-8")
                speak("Opening WhatsApp.")
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me")))
            }
            "make_call" -> {
                val contact = args.optString("contact_name")
                speak("Opening dialer for $contact.")
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$contact")))
            }
            "open_app" -> {
                val appName = args.optString("app_name").lowercase()
                val pm = packageManager
                val installed = pm.getInstalledApplications(0).firstOrNull {
                    pm.getApplicationLabel(it).toString().lowercase().contains(appName)
                }
                if (installed != null) {
                    speak("Opening $appName.")
                    startActivity(pm.getLaunchIntentForPackage(installed.packageName))
                } else {
                    speak("I couldn't find $appName installed on your phone.")
                }
            }
        }
    }

    override fun onDestroy() {
        tts.shutdown()
        speechRecognizer.destroy()
        super.onDestroy()
    }
}


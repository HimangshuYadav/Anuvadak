package com.example.anuvadak

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.cardview.widget.CardView
import androidx.core.app.ActivityCompat
import com.google.mlkit.nl.translate.*
import java.util.*

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    lateinit var sourceDropdown: AutoCompleteTextView
    lateinit var destiDropdown: AutoCompleteTextView
    lateinit var exchangeCard: CardView
    lateinit var mic: CardView
    lateinit var inputText: EditText
    lateinit var outputText: TextView
    lateinit var speakButton: ImageView

    // Internal state for selected languages
    var sourceCode = TranslateLanguage.ENGLISH
    var targetCode = TranslateLanguage.HINDI

    lateinit var codes: List<String>
    lateinit var languages: List<String>

    var translator: Translator? = null
    var isModelReady = false
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Request audio permission
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)

        // Bind views
        sourceDropdown = findViewById(R.id.sourceDropdown)
        destiDropdown = findViewById(R.id.destiDropdown)
        exchangeCard = findViewById(R.id.Exchange)
        mic = findViewById(R.id.Mic)
        inputText = findViewById(R.id.editTextText)
        outputText = findViewById(R.id.textView9)
        speakButton = findViewById(R.id.speakButton)

        // Initialize TTS
        tts = TextToSpeech(this, this)

        // 🌍 Initialize Language Lists
        val languageCodes = TranslateLanguage.getAllLanguages()
        val languagePairs = languageCodes.map { code ->
            val name = Locale(code).displayLanguage.replaceFirstChar { it.uppercase() }
            Pair(code, name)
        }
            .filter { it.second.isNotEmpty() && it.second != it.first }
            .distinctBy { it.second }
            .sortedBy { it.second }

        codes = languagePairs.map { it.first }
        languages = languagePairs.map { it.second }

        // Set adapters
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, languages)
        sourceDropdown.setAdapter(adapter)
        destiDropdown.setAdapter(adapter)

        // ✅ Initialize default selection
        setLanguageByCode(TranslateLanguage.ENGLISH, true)
        setLanguageByCode(TranslateLanguage.HINDI, false)

        // Dropdown Click Handlers
        sourceDropdown.setOnItemClickListener { parent, _, position, _ ->
            val selectedName = parent.getItemAtPosition(position) as String
            val index = languages.indexOf(selectedName)
            if (index != -1) {
                sourceCode = codes[index]
                setupTranslator()
            }
        }
        destiDropdown.setOnItemClickListener { parent, _, position, _ ->
            val selectedName = parent.getItemAtPosition(position) as String
            val index = languages.indexOf(selectedName)
            if (index != -1) {
                targetCode = codes[index]
                setupTranslator()
            }
        }

        // IME Action Handlers
        sourceDropdown.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                updateLanguageFromInput(sourceDropdown.text.toString(), true)
                true
            } else false
        }
        destiDropdown.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                updateLanguageFromInput(destiDropdown.text.toString(), false)
                true
            } else false
        }

        // 🔄 Exchange Languages and Text
        exchangeCard.setOnClickListener {
            val oldSource = sourceCode
            val oldTarget = targetCode

            // Swap Internal Codes and UI Labels
            setLanguageByCode(oldTarget, true)
            setLanguageByCode(oldSource, false)

            // Swap Text Contents for a better UX
            val input = inputText.text.toString()
            val output = outputText.text.toString()
            
            // Avoid swapping if it's just the default placeholder
            if (output.isNotEmpty() && output != "TextView" && output != "Translating...") {
                inputText.setText(output)
                outputText.text = input
            }

            setupTranslator()
        }

        // 🎤 Mic click: Sync typed text first, then record
        mic.setOnClickListener {
            updateLanguageFromInput(sourceDropdown.text.toString(), true, quiet = true)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, sourceCode)
            startActivityForResult(intent, 100)
        }

        // Speaker click: Speak the translated text
        speakButton.setOnClickListener {
            val text = outputText.text.toString()
            if (text.isNotEmpty() && text != "TextView" && text != "Translating...") {
                speakText(text)
            } else {
                Toast.makeText(this, "Nothing to speak", Toast.LENGTH_SHORT).show()
            }
        }

        // Translate on Enter
        inputText.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                val text = inputText.text.toString()
                if (text.isNotEmpty()) {
                    if (isModelReady) translateText(text)
                    else Toast.makeText(this, "Model not ready", Toast.LENGTH_SHORT).show()
                }
                true
            } else false
        }

        setupTranslator()
    }

    private fun speakText(text: String) {
        val locale = Locale(targetCode)
        val result = tts?.setLanguage(locale)
        
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Toast.makeText(this, "Language not supported for speech", Toast.LENGTH_SHORT).show()
        } else {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            // Initialized successfully
        } else {
            Toast.makeText(this, "TTS Initialization failed", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Updates internal code AND the dropdown text.
     * Passing filter=false ensures the full name is displayed without filtering the list.
     */
    private fun setLanguageByCode(code: String, isSource: Boolean) {
        val index = codes.indexOf(code)
        if (index != -1) {
            if (isSource) {
                sourceCode = code
                sourceDropdown.setText(languages[index], false)
            } else {
                targetCode = code
                destiDropdown.setText(languages[index], false)
            }
        }
    }

    /** Helper to find language by typing */
    private fun updateLanguageFromInput(input: String, isSource: Boolean, quiet: Boolean = false) {
        if (input.isEmpty()) return
        val idx = languages.indexOfFirst { it.equals(input, ignoreCase = true) }
            .takeIf { it != -1 } ?: languages.indexOfFirst { it.lowercase().startsWith(input.lowercase()) }

        if (idx != -1) {
            setLanguageByCode(codes[idx], isSource)
            if (!quiet) setupTranslator()
        } else if (!quiet) {
            Toast.makeText(this, "Language not found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupTranslator() {
        isModelReady = false
        if (inputText.text.isNotEmpty()) outputText.text = "Translating..."
        
        translator?.close()
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceCode)
            .setTargetLanguage(targetCode)
            .build()
        
        translator = Translation.getClient(options)
        translator?.downloadModelIfNeeded()
            ?.addOnSuccessListener {
                isModelReady = true
                
                // Auto-translate if there's text waiting
                val text = inputText.text.toString()
                if (text.isNotEmpty() && text != "Tap the mic to start speaking...") {
                    translateText(text)
                }
                
                Toast.makeText(this, 
                    "Ready: ${Locale(sourceCode).displayLanguage} → ${Locale(targetCode).displayLanguage}", 
                    Toast.LENGTH_SHORT).show()
            }
            ?.addOnFailureListener {
                outputText.text = "Error: Model failed"
            }
    }

    private fun translateText(text: String) {
        if (!isModelReady) return
        translator?.translate(text)
            ?.addOnSuccessListener { outputText.text = it }
            ?.addOnFailureListener { outputText.text = "Error: ${it.message}" }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) {
            val spokenText = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.get(0)
            if (!spokenText.isNullOrEmpty()) {
                inputText.setText(spokenText)
                if (isModelReady) translateText(spokenText)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        translator?.close()
        if (tts != null) {
            tts?.stop()
            tts?.shutdown()
        }
    }
}

package com.example.anuvadak

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.app.ActivityCompat
import com.google.mlkit.nl.translate.*
import java.util.*

class MainActivity : AppCompatActivity() {

    lateinit var sourceDropdown: AutoCompleteTextView
    lateinit var destiDropdown: AutoCompleteTextView
    lateinit var exchangeCard: CardView
    lateinit var mic: CardView
    lateinit var inputText: EditText
    lateinit var outputText: TextView

    var sourceCode = TranslateLanguage.ENGLISH
    var targetCode = TranslateLanguage.HINDI

    lateinit var languages: List<String>
    lateinit var codes: List<String>

    var translator: Translator? = null
    var isModelReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // 🎤 Permission
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }

        // Bind views
        sourceDropdown = findViewById(R.id.sourceDropdown)
        destiDropdown = findViewById(R.id.destiDropdown)
        exchangeCard = findViewById(R.id.Exchange)
        mic = findViewById(R.id.Mic)
        inputText = findViewById(R.id.editTextText)
        outputText = findViewById(R.id.textView9)

        // 🌍 Language list preparation
        val languageCodes = TranslateLanguage.getAllLanguages()
        
        // Use a list of Pairs and filter to ensure unique display names
        val languagePairs = languageCodes.map { code ->
            val name = Locale(code).displayLanguage.replaceFirstChar { it.uppercase() }
            Pair(code, name)
        }
        .filter { it.second.isNotEmpty() && it.second != it.first }
        .distinctBy { it.second } // Ensure unique names to avoid index collisions
        .sortedBy { it.second }

        codes = languagePairs.map { it.first }
        languages = languagePairs.map { it.second }

        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, languages)
        sourceDropdown.setAdapter(adapter)
        destiDropdown.setAdapter(adapter)

        // ✅ Default selection
        setLanguageByCode(TranslateLanguage.ENGLISH, true)
        setLanguageByCode(TranslateLanguage.HINDI, false)

        // Dropdown click selection - Fix: Get item from adapter because list is filtered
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

        // ⌨️ Keyboard DONE for source
        sourceDropdown.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                updateLanguageFromInput(sourceDropdown.text.toString(), true)
                true
            } else false
        }

        // ⌨️ Keyboard DONE for destination
        destiDropdown.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                updateLanguageFromInput(destiDropdown.text.toString(), false)
                true
            } else false
        }

        // 🔄 Exchange
        exchangeCard.setOnClickListener {
            // Force sync from text first in case they typed something
            updateLanguageFromInput(sourceDropdown.text.toString(), true, quiet = true)
            updateLanguageFromInput(destiDropdown.text.toString(), false, quiet = true)

            val tempCode = sourceCode
            sourceCode = targetCode
            targetCode = tempCode

            setLanguageByCode(sourceCode, true)
            setLanguageByCode(targetCode, false)

            setupTranslator()

            if (inputText.text.isNotEmpty() && isModelReady) {
                translateText(inputText.text.toString())
            }
        }

        // 🎤 Voice input
        mic.setOnClickListener {
            // Ensure sourceCode is in sync with current text
            updateLanguageFromInput(sourceDropdown.text.toString(), true, quiet = true)
            
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, sourceCode)
            startActivityForResult(intent, 100)
        }

        // ⌨️ Translate on DONE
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

    private fun setLanguageByCode(code: String, isSource: Boolean) {
        val index = codes.indexOf(code)
        if (index != -1) {
            if (isSource) {
                sourceCode = codes[index]
                sourceDropdown.setText(languages[index], false)
            } else {
                targetCode = codes[index]
                destiDropdown.setText(languages[index], false)
            }
        }
    }

    private fun updateLanguageFromInput(input: String, isSource: Boolean, quiet: Boolean = false) {
        if (input.isEmpty()) return

        val index = languages.indexOfFirst { it.equals(input, ignoreCase = true) }
            .takeIf { it != -1 } ?: languages.indexOfFirst { it.lowercase().startsWith(input.lowercase()) }

        if (index != -1) {
            if (isSource) {
                sourceCode = codes[index]
                sourceDropdown.setText(languages[index], false)
            } else {
                targetCode = codes[index]
                destiDropdown.setText(languages[index], false)
            }
            if (!quiet) setupTranslator()
        } else if (!quiet) {
            Toast.makeText(this, "Language not found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupTranslator() {
        isModelReady = false
        translator?.close()

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceCode)
            .setTargetLanguage(targetCode)
            .build()

        translator = Translation.getClient(options)
        translator?.downloadModelIfNeeded()
            ?.addOnSuccessListener {
                isModelReady = true
                Toast.makeText(this, "Ready: ${Locale(sourceCode).displayLanguage} ➔ ${Locale(targetCode).displayLanguage}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun translateText(text: String) {
        if (!isModelReady) return
        translator?.translate(text)
            ?.addOnSuccessListener { translated -> outputText.text = translated }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) {
            val spokenText = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.get(0)
            inputText.setText(spokenText)
            if (spokenText != null && isModelReady) translateText(spokenText)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        translator?.close()
    }
}
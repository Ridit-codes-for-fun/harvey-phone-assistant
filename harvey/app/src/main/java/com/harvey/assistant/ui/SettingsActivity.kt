package com.harvey.assistant.ui

import android.content.SharedPreferences
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.harvey.assistant.BuildConfig
import com.harvey.assistant.databinding.ActivitySettingsBinding

/**
 * Exposes the settings that actually change runtime behaviour:
 * - wake word text (used only to label the keyword; the real matching token sequence must be
 *   regenerated in assets/kws/keywords.txt per docs/WAKE_WORD_SETUP.md -- changing this text
 *   field alone does NOT retrain or reconfigure the model, and the UI says so plainly)
 * - KWS sensitivity threshold
 * - TTS speech rate
 * - whether a Gemini key is configured (read-only status; the key itself lives in
 *   local.properties / BuildConfig, not something typed into the running app, to avoid
 *   storing a secret in SharedPreferences in plaintext)
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = getSharedPreferences("harvey_prefs", MODE_PRIVATE)

        binding.wakeWordLabelInput.setText(prefs.getString("wake_word_label", "Harvey"))
        binding.sensitivitySeekBar.progress = (prefs.getFloat("kws_threshold", 0.25f) * 100).toInt()
        binding.speechRateSeekBar.progress = (prefs.getFloat("tts_rate", 1.0f) * 50).toInt()

        binding.apiKeyStatusText.text = if (BuildConfig.GEMINI_API_KEY.isNotBlank()) {
            "Gemini API key: configured"
        } else {
            "Gemini API key: NOT configured — add GEMINI_API_KEY to local.properties and rebuild"
        }

        binding.wakeWordNote.text =
            "Changing this label does not retrain the wake-word model by itself. To actually " +
            "change what Harvey listens for, regenerate assets/kws/keywords.txt for the new " +
            "phrase (see docs/WAKE_WORD_SETUP.md), then rebuild."

        binding.saveButton.setOnClickListener {
            prefs.edit()
                .putString("wake_word_label", binding.wakeWordLabelInput.text.toString())
                .putFloat("kws_threshold", binding.sensitivitySeekBar.progress / 100f)
                .putFloat("tts_rate", binding.speechRateSeekBar.progress / 50f)
                .apply()
            finish()
        }
    }
}

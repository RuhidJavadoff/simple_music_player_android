package com.ruhidjavadoff.sadmusiqialar.ui.activity // Paket yolunun düzgün olduğundan əmin olun

import android.content.Context // attachBaseContext üçün
import android.os.Bundle
import android.view.MenuItem // Geri düyməsi üçün import
import androidx.appcompat.app.AppCompatActivity
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.databinding.ActivitySettingsBinding // View Binding üçün import
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.SettingsFragmentCustom // SettingsFragment üçün import
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper // PrefsHelper importu

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun attachBaseContext(newBase: Context) {
        // Dili tətbiq etmək üçün yeni kontekst yaradırıq
        // Bu, super.attachBaseContext-dən ƏVVƏL çağırılmalıdır.
        super.attachBaseContext(PrefsHelper.updateAppLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Tema, super.onCreate() və setContentView()-dən ƏVVƏL tətbiq olunmalıdır.
        PrefsHelper.applyInitialTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.settingsToolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        supportActionBar?.setTitle(R.string.title_activity_settings) // Başlığı string resursundan təyin etmək daha yaxşıdır

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settings_container, SettingsFragmentCustom())
                .commit()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            // Standart geri qayıtma davranışını istifadə edirik
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}

package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import com.ruhidjavadoff.sadmusiqialar.MainActivity // MainActivity importu
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.databinding.FragmentSettingsCustomBinding
import com.ruhidjavadoff.sadmusiqialar.service.MusicService
import com.ruhidjavadoff.sadmusiqialar.utils.PlaybackManager
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.LanguageSelectorBottomSheetDialogFragment
import java.util.*

class SettingsFragmentCustom : Fragment() {

    private var _binding: FragmentSettingsCustomBinding? = null
    private val binding get() = _binding!!

    private val TAG = "SettingsFragmentCustom"
    private var currentTimerValueMinutes: Int = 0

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsCustomBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated çağırıldı")
        currentTimerValueMinutes = PrefsHelper.getSleepTimerMinutes(requireContext())
        updateStatusTexts()
        setupClickListeners()
    }

    private fun setupClickListeners() {
        Log.d(TAG, "Klik dinləyiciləri qurulur...")

        binding.settingTheme.setOnClickListener {
            Log.d(TAG, "Tema seçimi klikləndi")
            showThemeSelectionBottomSheet()
        }

        binding.settingLanguage.setOnClickListener {
            Log.d(TAG, "Dil seçimi klikləndi")
            showLanguageSelectionBottomSheet()
        }

        binding.settingTimer.setOnClickListener {
            Log.d(TAG, "Yuxu zamanlayıcısı klikləndi")
            showSleepTimerBottomSheet()
        }

        binding.settingPlaybackOptions?.setOnClickListener {
            Log.d(TAG, "Oxuma seçimi klikləndi")
            showPlaybackOptionsBottomSheet()
        }

        binding.settingShareApp?.setOnClickListener { shareApp() }
        binding.settingSendFeedback?.setOnClickListener { sendFeedbackEmail() }
        binding.settingOtherAppsLink?.setOnClickListener { openUrl("https://ruhidjavadoff.site/app") }
        binding.settingPrivacyLink?.setOnClickListener { openUrl("https://ruhidjavadoff.site/satinalma/proqramlar/smcgizliliksertleri.html") }
        binding.settingAboutLink?.setOnClickListener { openUrl("https://ruhidjavadoff.site/app/smc/") }
        binding.settingFollowLink?.setOnClickListener { openUrl("https://ruhidjavadoff.site/followme/") }
    }

    private fun updateStatusTexts() {
        try {
            val versionPrefTextView = binding.settingVersionText
            val packageInfo = requireActivity().packageManager.getPackageInfo(requireActivity().packageName, 0)
            val versionName = packageInfo.versionName
            versionPrefTextView.text = getString(R.string.setting_version_info_dynamic, versionName)
        } catch (e: PackageManager.NameNotFoundException) {
            Log.e(TAG, "Versiya adı alına bilmədi", e)
            binding.settingVersionText?.text = getString(R.string.setting_version_info_static)
        } catch (e: Exception){
            Log.e(TAG, "Versiya mətni set edilərkən xəta", e)
        }
    }

    // SettingsFragmentCustom.kt faylında

// ... (digər importlarınız)
// import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper // Əmin olun ki, bu import var

// ...

    // SettingsFragmentCustom.kt faylında

// ... (digər importlarınız)
// import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper // Əmin olun ki, bu import var

// ...

    private fun showThemeSelectionBottomSheet() {
        val currentTheme = PrefsHelper.getThemeMode(requireContext())
        // YENİ: Mövcud seçilmiş arxa fon yolunu PrefsHelper-dən oxuyuruq
        val currentBackgroundPath = PrefsHelper.getString(requireContext(), PrefsHelper.KEY_SELECTED_BACKGROUND_PATH) // Bu metod və sabit PrefsHelper-də olmalıdır

        Log.d(TAG, "showThemeSelectionBottomSheet: Current theme: $currentTheme, Current background path: $currentBackgroundPath")

        // newInstance metoduna həm tema, həm də arxa fon məlumatını ötürürük
        val themeSelectorSheet = ThemeSelectorBottomSheetDialogFragment.newInstance(currentTheme, currentBackgroundPath)

        themeSelectorSheet.onThemeSelectedListener = { selectedValue ->
            Log.d(TAG, "SettingsFragmentCustom: Yeni tema seçildi (listener): $selectedValue")
            val currentThemeValue = PrefsHelper.getThemeMode(requireContext())
            if (currentThemeValue != selectedValue) {
                // Tema dəyişikliyi artıq ThemeSelectorBottomSheetDialogFragment içində PrefsHelper-ə yazılır.
                // Burada təkrar yazmağa ehtiyac yoxdur, birbaşa restart edə bilərik.
                // PrefsHelper.saveThemeMode(requireContext(), selectedValue) // Bu sətrə ehtiyac yoxdur, dialoq özü edir
                Log.d(TAG, "Restarting MainActivity for theme change.")
                restartMainActivity()
            }
        }

        // YENİ: Arxa fon seçimi üçün listener təyin edirik
        themeSelectorSheet.onBackgroundSelectedListener = { selectedBackgroundPath ->
            Log.d(TAG, "SettingsFragmentCustom: Yeni arxa fon seçildi (listener): $selectedBackgroundPath")
            // Seçilmiş arxa fonun yolu artıq ThemeSelectorBottomSheetDialogFragment tərəfindən
            // "Təsdiq et" düyməsi basıldıqda PrefsHelper-ə yazılıb.
            // Bizim burada sadəcə MainActivity-ni yenidən başlatmağımız kifayətdir ki,
            // MainActivity öz onCreate-də yeni yolu oxuyub tətbiq etsin.
            Log.d(TAG, "Restarting MainActivity for background change.")
            restartMainActivity()
        }
        themeSelectorSheet.show(childFragmentManager, ThemeSelectorBottomSheetDialogFragment.FRAGMENT_TAG)
    }

// SettingsFragmentCustom.kt faylının içində

// ... (showThemeSelectionBottomSheet metodundan sonra)

    private fun showLanguageSelectionBottomSheet() {
        val currentLanguageCode = PrefsHelper.getSelectedLanguage(requireContext()) ?: "system"
        Log.d(TAG, "showLanguageSelectionBottomSheet: Current language code: $currentLanguageCode")

        // LanguageSelectorBottomSheetDialogFragment-ın newInstance metodu olduğunu fərz edirik
        // Əgər bu metod və ya fragment hələ yoxdursa, onu da yaratmaq lazım gələcək.
        val languageSheet = LanguageSelectorBottomSheetDialogFragment.newInstance(currentLanguageCode)

        languageSheet.onLanguageSelectedListener = { selectedLanguageCode ->
            Log.d(TAG, "SettingsFragmentCustom: New language selected: $selectedLanguageCode")
            val previousLanguageCode = PrefsHelper.getSelectedLanguage(requireContext()) ?: "system"

            if (selectedLanguageCode != previousLanguageCode) {
                PrefsHelper.saveSelectedLanguage(requireContext(), selectedLanguageCode)
                Log.d(TAG, "Restarting MainActivity for language change.")
                restartMainActivity() // MainActivity-ni yenidən başlatmaq üçün mövcud metodunuz
            }
        }
        // LanguageSelectorBottomSheetDialogFragment-ın öz TAG sabiti olduğunu fərz edirik
        languageSheet.show(childFragmentManager, LanguageSelectorBottomSheetDialogFragment.TAG)
    }

// ... (klassınızın qalan hissəsi)

    /**
     * MainActivity-ni təmiz şəkildə yenidən başladır və mövcud activity yığınını bağlayır.
     */
    private fun restartMainActivity() {
        val intent = Intent(requireActivity(), MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        requireActivity().startActivity(intent)
        requireActivity().finishAffinity() // Bu, SettingsActivity daxil olmaqla bütün əlaqəli activity-ləri bağlayacaq
    }

    private fun showSleepTimerBottomSheet() {
        currentTimerValueMinutes = PrefsHelper.getSleepTimerMinutes(requireContext())
        val sleepTimerSheet = SleepTimerBottomSheetDialogFragment.newInstance(currentTimerValueMinutes)

        sleepTimerSheet.onTimerSetListener = { totalMinutes ->
            Log.d(TAG, "Sleep Timer Bottom Sheet-dən dəyər qayıtdı: $totalMinutes dəqiqə")
            PrefsHelper.saveSleepTimerMinutes(requireContext(), totalMinutes)
            currentTimerValueMinutes = totalMinutes

            val intent = Intent(requireContext(), MusicService::class.java).apply {
                action = MusicService.ACTION_SET_SLEEP_TIMER
                putExtra(PlaybackManager.EXTRA_SLEEP_TIMER_MINUTES, totalMinutes)
            }
            try {
                requireContext().startService(intent)
                Log.d(TAG, "ACTION_SET_SLEEP_TIMER ilə servisə intent göndərildi.")
                val message = if (totalMinutes > 0) getString(R.string.sleep_timer_set_for_minutes_toast, totalMinutes) else getString(R.string.sleep_timer_reset_toast)
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e(TAG, "Servisə intent göndərilərkən xəta", e)
                Toast.makeText(requireContext(), getString(R.string.error_setting_sleep_timer), Toast.LENGTH_SHORT).show()
            }
        }
        sleepTimerSheet.show(childFragmentManager, SleepTimerBottomSheetDialogFragment.TAG)
    }

    private fun showPlaybackOptionsBottomSheet() {
        val playWithOthers = PrefsHelper.getPlayWithOthers(requireContext())
        val gapless = PrefsHelper.getGaplessPlayback(requireContext())
        val crossfade = PrefsHelper.getCrossfadeSeconds(requireContext())
        Log.d(TAG, "Playback Options Bottom Sheet açılır. Hazırkı dəyərlər: PWO=$playWithOthers, Gapless=$gapless, Crossfade=$crossfade")

        val playbackOptionsSheet = PlaybackOptionsBottomSheetDialogFragment.newInstance(
            initialPlayWithOthers = playWithOthers,
            initialGapless = gapless,
            initialCrossfade = crossfade
        )
        playbackOptionsSheet.show(childFragmentManager, PlaybackOptionsBottomSheetDialogFragment.TAG)
    }

    private fun shareApp() {
        try {
            val appPackageName = requireActivity().packageName
            val appName = getString(R.string.app_name)
            val shareBody = "$appName tətbiqini yoxla: https://play.google.com/store/apps/details?id=$appPackageName"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, getString(R.string.share_app_subject, appName))
                putExtra(Intent.EXTRA_TEXT, shareBody)
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.share_chooser_title)))
        } catch (e: Exception) {
            Log.e(TAG, "Paylaşma zamanı xəta", e)
            Toast.makeText(requireContext(), getString(R.string.share_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private fun sendFeedbackEmail() {
        val recipient = "ruhidjavadoff@gmail.com"
        val subject = getString(R.string.feedback_subject, getString(R.string.app_name))

        val mailtoUri = Uri.fromParts("mailto", recipient, null)
        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = mailtoUri
            putExtra(Intent.EXTRA_SUBJECT, subject)
        }
        try {
            startActivity(Intent.createChooser(emailIntent, getString(R.string.feedback_chooser_title)))
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "Email göndərmə xətası: Email proqramı tapılmadı.", e)
            Toast.makeText(requireContext(), getString(R.string.feedback_failed_no_app), Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Log.e(TAG, "Email göndərmə xətası", e)
            Toast.makeText(requireContext(), getString(R.string.feedback_failed_generic), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "URL açılarkən xəta: Uyğun proqram tapılmadı.", e)
            Toast.makeText(requireContext(), getString(R.string.url_open_failed_no_app), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(TAG, "URL açılarkən gözlənilməz xəta: $url", e)
            Toast.makeText(requireContext(), getString(R.string.url_open_failed_generic), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        Log.d(TAG, "onDestroyView çağırıldı, binding təmizləndi.")
    }
}

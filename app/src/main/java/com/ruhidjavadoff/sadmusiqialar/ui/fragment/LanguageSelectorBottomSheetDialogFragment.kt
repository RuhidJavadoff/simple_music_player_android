package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.app.Dialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.databinding.BottomSheetLanguageSelectorBinding
import com.ruhidjavadoff.sadmusiqialar.adapter.LanguageSelectorAdapter
import com.ruhidjavadoff.sadmusiqialar.ui.model.LanguageOption
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper
import java.util.*
import kotlin.collections.ArrayList

class LanguageSelectorBottomSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetLanguageSelectorBinding? = null
    private val binding get() = _binding!!
    private val TAG = "LangSelectorBSD" // Log üçün TAG

    private lateinit var languageAdapter: LanguageSelectorAdapter
    private var allLanguages: List<LanguageOption> = listOf()
    private var currentlySelectedLanguageCode: String? = null

    // Dil seçildikdə çağırılacaq listener
    var onLanguageSelectedListener: ((selectedLanguageCode: String) -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetLanguageSelectorBinding.inflate(inflater, container, false)
        currentlySelectedLanguageCode = arguments?.getString(ARG_CURRENT_LANGUAGE_CODE) ?: PrefsHelper.getThemeMode(requireContext()) // Başlanğıcda PrefsHelper-dən alırıq, amma bu dil üçün olmalıdır.
        Log.d(TAG, "onCreateView - Current selected language code: $currentlySelectedLanguageCode")
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated called")

        setupLanguages()
        setupRecyclerView()
        setupSearch()
        setupClickListeners()

        // İlkin seçilmiş dili göstər
        updateCurrentlySelectedLanguageText(currentlySelectedLanguageCode)
        // Adapterdə ilkin seçimi təyin et
        languageAdapter.setSelectedLanguage(currentlySelectedLanguageCode)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener { dialogInterface ->
            val bottomSheetDialog = dialogInterface as BottomSheetDialog
            val bottomSheet = bottomSheetDialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let {
                val behavior = BottomSheetBehavior.from(it)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true // Tam açılsın, yarımçıq qalmasın
            }
        }
        return dialog
    }

    private fun setupLanguages() {
        // Dilləri və bayraqlarını burada təyin edirik
        // "system" kodu sistem dilini təmsil edəcək
        allLanguages = listOf(
            LanguageOption("system", getString(R.string.system_language), R.drawable.ic_phone_system, isSelected = ("system" == currentlySelectedLanguageCode)),
            LanguageOption("az", "Azərbaycan dili", R.drawable.flag_az, isSelected = ("az" == currentlySelectedLanguageCode)),
            LanguageOption("en", "English", R.drawable.flag_us, isSelected = ("en" == currentlySelectedLanguageCode)),
            LanguageOption("ru", "Русский", R.drawable.flag_ru, isSelected = ("ru" == currentlySelectedLanguageCode)),
            LanguageOption("tr", "Türkçe", R.drawable.flag_tr, isSelected = ("tr" == currentlySelectedLanguageCode)),
            LanguageOption("ar", "العربية", R.drawable.flag_sa, isSelected = ("ar" == currentlySelectedLanguageCode)), // Səudiyyə Ərəbistanı bayrağı nümunə kimi
            LanguageOption("bn", "বাংলা", R.drawable.flag_bd, isSelected = ("bn" == currentlySelectedLanguageCode)), // Banqladeş bayrağı
            LanguageOption("ce", "Нохчийн", R.drawable.cecen, isSelected = ("ce" == currentlySelectedLanguageCode)), // Çeçen bayrağı üçün placeholder
            LanguageOption("fr", "Français", R.drawable.flag_fr, isSelected = ("fr" == currentlySelectedLanguageCode)),
            LanguageOption("ka", "ქართული", R.drawable.ge, isSelected = ("ka" == currentlySelectedLanguageCode)),
            LanguageOption("lez", "Лезги чIал", R.drawable.dagestan, isSelected = ("lez" == currentlySelectedLanguageCode)), // Lezgi bayrağı üçün placeholder
            LanguageOption("ny", "Chichewa", R.drawable.mws, isSelected = ("ny" == currentlySelectedLanguageCode)), // Malavi bayrağı
            LanguageOption("pt", "Português", R.drawable.pt, isSelected = ("pt" == currentlySelectedLanguageCode)), // Portuqaliya və ya Braziliya
            LanguageOption("sn", "chiShona", R.drawable.zw, isSelected = ("sn" == currentlySelectedLanguageCode)), // Zimbabve bayrağı
            LanguageOption("sw", "Kiswahili", R.drawable.tz, isSelected = ("sw" == currentlySelectedLanguageCode)), // Tanzaniya və ya Keniya
            LanguageOption("tpi", "Tok Pisin", R.drawable.pg, isSelected = ("tpi" == currentlySelectedLanguageCode)), // Papua Yeni Qvineya bayrağı
            LanguageOption("tn", "Setswana", R.drawable.bw, isSelected = ("tn" == currentlySelectedLanguageCode)), // Botsvana bayrağı
            LanguageOption("tw", "Twi", R.drawable.gh, isSelected = ("tw" == currentlySelectedLanguageCode)), // Qana bayrağı
            LanguageOption("ur", "اردو", R.drawable.pk, isSelected = ("ur" == currentlySelectedLanguageCode))  // Pakistan bayrağı
            // Digər dilləri də bura əlavə edin
        ).sortedWith(compareBy { it.code != "system" }) // "system" həmişə birinci olsun
    }

    private fun setupRecyclerView() {

        languageAdapter = LanguageSelectorAdapter { selectedLanguage ->
            // Bir dilə kliklədikdə
            Log.d(TAG, "Dil seçildi (kliklə): ${selectedLanguage.displayName}")
            currentlySelectedLanguageCode = selectedLanguage.code
            languageAdapter.setSelectedLanguage(selectedLanguage.code) // Adapterdə seçimi yenilə
            updateCurrentlySelectedLanguageText(selectedLanguage.code) // Aşağıdakı mətni yenilə
        }

        binding.languageOptionsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = languageAdapter
        }
        languageAdapter.languages = allLanguages // Bütün dilləri adapterə ver
    }

    private fun setupSearch() {
        binding.languageSearchEditText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterLanguages(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun filterLanguages(query: String) {
        val filteredList = if (query.isEmpty()) {
            allLanguages
        } else {
            val lowerCaseQuery = query.lowercase(Locale.getDefault())
            allLanguages.filter {
                it.displayName.lowercase(Locale.getDefault()).contains(lowerCaseQuery) ||
                        it.code.lowercase(Locale.getDefault()).contains(lowerCaseQuery)
            }
        }
        languageAdapter.languages = filteredList
    }


    private fun updateCurrentlySelectedLanguageText(selectedCode: String?) {
        val selectedOption = allLanguages.find { it.code == selectedCode }
        if (selectedOption != null) {
            binding.currentlySelectedLanguageText.text = getString(R.string.selected_language_prefix, selectedOption.displayName)
            binding.currentlySelectedLanguageText.visibility = View.VISIBLE
        } else {
            binding.currentlySelectedLanguageText.visibility = View.GONE
        }
    }

    private fun setupClickListeners() {
        // Close button artıq BottomSheetDialogFragment-in standart davranışı ilə idarə oluna bilər
        // binding.closeButton.setOnClickListener { dismiss() }

        binding.languageConfirmButton.setOnClickListener {
            currentlySelectedLanguageCode?.let { code ->
                Log.d(TAG, "Təsdiq düyməsi basıldı. Seçilmiş dil kodu: $code")
                onLanguageSelectedListener?.invoke(code) // Seçilmiş dil kodunu listener vasitəsilə qaytar
            }
            dismiss() // Bottom sheet-i bağla
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null // ViewBinding üçün yaddaş sızmasının qarşısını alır
        Log.d(TAG, "onDestroyView çağırıldı.")
    }

    companion object {
        const val TAG = "LanguageSelectorBSD" // Sinif üçün TAG
        private const val ARG_CURRENT_LANGUAGE_CODE = "current_language_code"

        fun newInstance(currentLanguageCode: String): LanguageSelectorBottomSheetDialogFragment {
            val fragment = LanguageSelectorBottomSheetDialogFragment()
            val args = Bundle()
            args.putString(ARG_CURRENT_LANGUAGE_CODE, currentLanguageCode)
            fragment.arguments = args
            return fragment
        }
    }
}

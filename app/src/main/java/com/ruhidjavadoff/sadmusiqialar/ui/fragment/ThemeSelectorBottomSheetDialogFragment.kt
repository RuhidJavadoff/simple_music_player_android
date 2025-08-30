package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import com.google.android.material.slider.Slider
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
// import androidx.core.view.isVisible // Əgər istifadə olunmursa, silinə bilər
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.tabs.TabLayout
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.databinding.BottomSheetThemeSelectorBinding
import com.ruhidjavadoff.sadmusiqialar.databinding.ItemThemeOptionBinding
import com.ruhidjavadoff.sadmusiqialar.databinding.ItemBackgroundPreviewBinding
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import android.util.TypedValue // TypedValue üçün import

sealed class BackgroundListItem {
    data class ImageItem(
        val path: String,
        val isFromGallery: Boolean,
        var isSelected: Boolean = false
    ) : BackgroundListItem()
}

class ThemeSelectorBottomSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetThemeSelectorBinding? = null
    private val binding get() = _binding!!
    private val TAG = "ThemeSelectorBSD"

    var onThemeSelectedListener: ((String) -> Unit)? = null
    var onBackgroundSelectedListener: ((String) -> Unit)? = null

    private lateinit var themeOptionsAdapter: ThemeOptionsAdapter
    private var currentSelectedThemeValue: String = PrefsHelper.THEME_SYSTEM

    private lateinit var backgroundAdapter: BackgroundAdapter
    private var currentSelectedBackgroundPath: String? = null
    private var currentBlurRadiusForDialog: Int = 0

    private val THEME_TAB_INDEX = 0
    private val BACKGROUND_TAB_INDEX = 1

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            Log.d(TAG, "Qalereyadan şəkil seçildi: $uri")
            val newFilePath = copyImageToInternalStorage(uri)
            if (newFilePath != null) {
                Log.i(TAG, "Şəkil daxili yaddaşa kopyalandı: $newFilePath")
                PrefsHelper.addUserBackgroundPath(requireContext(), newFilePath)
                currentSelectedBackgroundPath = newFilePath
                forceRefreshBackgroundList()
            } else {
                Log.e(TAG, "Şəkil daxili yaddaşa kopyalana bilmədi.")
                Toast.makeText(requireContext(), getString(R.string.error_copying_image), Toast.LENGTH_SHORT).show()
            }
        } else {
            Log.d(TAG, "Qalereyadan şəkil seçilmədi.")
        }
    }

    private fun setupBlurSlider() {
        if (_binding == null) return
        val slider = binding.sliderDialogBackgroundBlur
        val valueText = binding.textDialogCurrentBlurValue
        slider.value = currentBlurRadiusForDialog.toFloat()
        valueText.text = getString(R.string.label_blur_value_dynamic, currentBlurRadiusForDialog)
        slider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                valueText.text = getString(R.string.label_blur_value_dynamic, value.toInt())
            }
        }
        slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {}
            override fun onStopTrackingTouch(slider: Slider) {
                currentBlurRadiusForDialog = slider.value.toInt()
                Log.d(TAG, "Blur radius changed in dialog (not saved yet): $currentBlurRadiusForDialog")
            }
        })
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetThemeSelectorBinding.inflate(inflater, container, false)
        currentSelectedThemeValue = arguments?.getString(ARG_CURRENT_THEME)
            ?: PrefsHelper.getThemeMode(requireContext())
        var initialBackgroundToUse = arguments?.getString(ARG_CURRENT_BACKGROUND)
            ?: PrefsHelper.getString(requireContext(), PrefsHelper.KEY_SELECTED_BACKGROUND_PATH)
        if (initialBackgroundToUse.isNullOrBlank()) {
            initialBackgroundToUse = "backgrounds/theme00.webp"
            Log.d(TAG, "onCreateView: No saved background, using NEW default: $initialBackgroundToUse")
        }
        currentSelectedBackgroundPath = initialBackgroundToUse
        Log.d(TAG, "onCreateView: Initial theme: $currentSelectedThemeValue, Effective background: $currentSelectedBackgroundPath")
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated. Theme: $currentSelectedThemeValue, Background: $currentSelectedBackgroundPath")
        currentBlurRadiusForDialog = PrefsHelper.getBackgroundBlurRadius(requireContext())
        Log.d(TAG, "onViewCreated: Initial blur radius: $currentBlurRadiusForDialog")

        setupTabs()
        setupClickListeners()
        setupAddFromGalleryButton()
        setupBlurSlider()

        if (savedInstanceState == null) {
            val initialTabPosition = THEME_TAB_INDEX
            if (binding.tabLayoutSelector.selectedTabPosition != initialTabPosition) {
                binding.tabLayoutSelector.getTabAt(initialTabPosition)?.select()
            } else {
                updateViewForSelectedTab(initialTabPosition)
            }
        } else {
            updateViewForSelectedTab(binding.tabLayoutSelector.selectedTabPosition)
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener { dialogInterface ->
            val bottomSheetDialog = dialogInterface as BottomSheetDialog
            val bottomSheetInternal = bottomSheetDialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheetInternal?.let {
                it.layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT
                val behavior = BottomSheetBehavior.from(it)
                behavior.isFitToContents = false
                behavior.expandedOffset = 0
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        }
        return dialog
    }

    private fun setupTabs() {
        if (_binding == null) return
        binding.tabLayoutSelector.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                tab?.let { updateViewForSelectedTab(it.position) }
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
    }

    // ThemeSelectorBottomSheetDialogFragment.kt içində

    private fun updateViewForSelectedTab(position: Int) {
        if (_binding == null) {
            Log.e(TAG, "updateViewForSelectedTab: Binding is null.")
            return
        }
        Log.d(TAG, "updateViewForSelectedTab called: position = $position")
        when (position) {
            THEME_TAB_INDEX -> {
                binding.buttonAddFromGallery.visibility = View.GONE
                binding.containerBlurSlider.visibility = View.GONE
                binding.themesContentWrapper.visibility = View.VISIBLE
                binding.backgroundOptionsRecyclerView.visibility = View.GONE
                binding.switchShowAlbumArt.isChecked = PrefsHelper.getShowAlbumArtInList(requireContext())

                setupThemeRecyclerViewIfNeeded() // Bu metod adapteri yaradır və RecyclerView-ə təyin edir

                // DƏYİŞİKLİK: Adapterin yenilənməsini RecyclerView-in mesaj növbəsinə post edirik
                binding.themeOptionsRecyclerView.post {
                    if (::themeOptionsAdapter.isInitialized && binding.themeOptionsRecyclerView.adapter == themeOptionsAdapter) {
                        Log.d(TAG, "Posting notifyDataSetChanged to themeOptionsRecyclerView")
                        themeOptionsAdapter.notifyDataSetChanged()
                    }
                }
                Log.d(TAG, "Themes tab selected, themesContentWrapper shown.")
            }
            BACKGROUND_TAB_INDEX -> {
                binding.buttonAddFromGallery.visibility = View.VISIBLE
                binding.containerBlurSlider.visibility = View.VISIBLE
                binding.themesContentWrapper.visibility = View.GONE
                binding.backgroundOptionsRecyclerView.visibility = View.VISIBLE
                binding.sliderDialogBackgroundBlur.value = currentBlurRadiusForDialog.toFloat()
                binding.textDialogCurrentBlurValue.text = getString(R.string.label_blur_value_dynamic, currentBlurRadiusForDialog)
                setupBackgroundRecyclerViewIfNeeded()
                // Ehtiyac olarsa, background adapteri üçün də oxşar post edilə bilər,
                // amma problem yalnız temalarla bağlıdırsa, bura toxunmayaq.
                Log.d(TAG, "Backgrounds tab selected.")
            }
        }
    }

    private fun setupAddFromGalleryButton() {
        if (_binding == null) return
        binding.buttonAddFromGallery.setOnClickListener {
            Log.d(TAG, "Add from gallery button clicked")
            openGalleryToPickImage()
        }
    }

    private fun openGalleryToPickImage() {
        try {
            pickImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: Exception) {
            Log.e(TAG, "Error launching image picker", e)
            Toast.makeText(requireContext(), R.string.error_opening_image_picker, Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyImageToInternalStorage(uri: Uri): String? {
        val context = requireContext()
        try {
            val resolver = context.contentResolver
            var fileNameInput = "user_bg_${UUID.randomUUID()}"
            resolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DISPLAY_NAME)
                        if (nameIndex != -1) {
                            val displayName = cursor.getString(nameIndex)
                            if (!displayName.isNullOrBlank()) fileNameInput = displayName
                        }
                    }
                }
            val extension = fileNameInput.substringAfterLast('.', "jpg")
            val uniqueFileName = "user_bg_${UUID.randomUUID()}.$extension"
            val outputDir = File(context.filesDir, "user_backgrounds")
            if (!outputDir.exists()) outputDir.mkdirs()
            val outputFile = File(outputDir, uniqueFileName)
            resolver.openInputStream(uri)?.use { input -> FileOutputStream(outputFile).use { output -> input.copyTo(output) } }
                ?: run { Log.e(TAG, "InputStream null for URI: $uri"); return null }
            Log.i(TAG, "Image copied: ${outputFile.absolutePath}")
            return outputFile.absolutePath
        } catch (e: Exception) { Log.e(TAG, "Error copying image", e); return null }
    }

    private fun forceRefreshBackgroundList() {
        Log.d(TAG, "forceRefreshBackgroundList called")
        setupBackgroundRecyclerViewIfNeeded()
    }

    // getDefaultThemeValues METODU DÜZƏLİŞ EDİLDİ (SIRALAMA)
    private fun getDefaultThemeValues(): Array<String> {
        return arrayOf(
            // Standart temalar birinci
            PrefsHelper.THEME_SYSTEM,
            PrefsHelper.THEME_LIGHT,
            PrefsHelper.THEME_DARK,
            // Yeni temalar
            PrefsHelper.THEME_COSMIC_NIGHT_DARK,
            PrefsHelper.THEME_MORNING_FOG_LIGHT,
            PrefsHelper.THEME_GREEN_HARMONY_LIGHT,
            PrefsHelper.THEME_GREEN_HARMONY_DARK,
            PrefsHelper.THEME_GOLDEN_DAWN_LIGHT,
            PrefsHelper.THEME_DEEP_WATERS_DARK,
            // Köhnə xüsusi temalar (əgər bunlar yenilərlə əvəz olunmayıbsa)
            PrefsHelper.THEME_BLUE,
            PrefsHelper.THEME_GREEN, // Bu, Green Harmony-dən fərqli "köhnə yaşıl" idisə
            PrefsHelper.THEME_PINK,
            PrefsHelper.THEME_PURPLE,
            PrefsHelper.THEME_ORANGE,
            PrefsHelper.THEME_RED
        )
    }

    // setupThemeRecyclerViewIfNeeded METODU DÜZƏLİŞ EDİLDİ
    private fun setupThemeRecyclerViewIfNeeded() {
        if (_binding == null) {
            Log.e(TAG, "setupThemeRecyclerViewIfNeeded: Binding is null, cannot proceed.")
            return
        }
        Log.d(TAG, "setupThemeRecyclerViewIfNeeded: Always re-initializing theme adapter for new theme list.")

        val themeValues = getDefaultThemeValues()

        val themeColors = mapOf(
            // Köhnə temalar
            PrefsHelper.THEME_BLUE to ContextCompat.getColor(requireContext(), R.color.theme_blue_primary_light),
            PrefsHelper.THEME_GREEN to ContextCompat.getColor(requireContext(), R.color.theme_green_primary_light),
            PrefsHelper.THEME_PINK to ContextCompat.getColor(requireContext(), R.color.theme_pink_primary_light),
            PrefsHelper.THEME_PURPLE to ContextCompat.getColor(requireContext(), R.color.theme_purple_primary_light),
            PrefsHelper.THEME_ORANGE to ContextCompat.getColor(requireContext(), R.color.theme_orange_primary_light),
            PrefsHelper.THEME_RED to ContextCompat.getColor(requireContext(), R.color.theme_red_primary_light),
            // Yeni temalar
            PrefsHelper.THEME_COSMIC_NIGHT_DARK to ContextCompat.getColor(requireContext(), R.color.theme_cosmic_night_dark_primary),
            PrefsHelper.THEME_MORNING_FOG_LIGHT to ContextCompat.getColor(requireContext(), R.color.theme_morning_fog_light_primary),
            PrefsHelper.THEME_GREEN_HARMONY_LIGHT to ContextCompat.getColor(requireContext(), R.color.theme_green_harmony_light_primary),
            PrefsHelper.THEME_GREEN_HARMONY_DARK to ContextCompat.getColor(requireContext(), R.color.theme_green_harmony_dark_primary),
            PrefsHelper.THEME_GOLDEN_DAWN_LIGHT to ContextCompat.getColor(requireContext(), R.color.theme_golden_dawn_light_primary),
            PrefsHelper.THEME_DEEP_WATERS_DARK to ContextCompat.getColor(requireContext(), R.color.theme_deep_waters_dark_primary)
        )

        val options = themeValues.map { value ->
            ThemeOption(
                value = value,
                color = themeColors[value],
                isSystemDefault = (value == PrefsHelper.THEME_SYSTEM),
                isLight = (value == PrefsHelper.THEME_LIGHT),
                isDark = (value == PrefsHelper.THEME_DARK)
            )
        }

        if (options.isEmpty()) {
            Log.w(TAG, "setupThemeRecyclerViewIfNeeded: Options list for themes is EMPTY!")
        }

        currentSelectedThemeValue = PrefsHelper.getThemeMode(requireContext()) // Mövcud seçimi yenidən alaq
        themeOptionsAdapter = ThemeOptionsAdapter(options, currentSelectedThemeValue) { selectedValue ->
            currentSelectedThemeValue = selectedValue
            themeOptionsAdapter.updateSelection(selectedValue)
        }

        binding.themeOptionsRecyclerView.apply {
            if (layoutManager == null) {
                layoutManager = GridLayoutManager(requireContext(), 3)
            }
            adapter = themeOptionsAdapter
        }
        Log.d(TAG, "Theme RecyclerView setup completed with ${options.size} items. Selected: $currentSelectedThemeValue")
    }

    private fun setupBackgroundRecyclerViewIfNeeded() {
        if (_binding == null) {
            Log.e(TAG, "setupBackgroundRecyclerViewIfNeeded: Binding is null, cannot proceed.")
            return
        }
        // ... (setupBackgroundRecyclerViewIfNeeded metodunun qalan kodu olduğu kimi qalır) ...
        Log.d(TAG, "setupBackgroundRecyclerViewIfNeeded: Called. Adapter initialized: ${if(::backgroundAdapter.isInitialized) "YES" else "NO"}, RV.adapter null: ${binding.backgroundOptionsRecyclerView.adapter == null}")
        val userAddedPaths = PrefsHelper.getUserAddedBackgroundPaths(requireContext())
        val allAssetFiles: List<String> = try {
            requireContext().assets.list("backgrounds")
                ?.filter { it.endsWith(".webp") || it.endsWith(".png") || it.endsWith(".jpg") }
                ?: emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Error listing background assets", e)
            emptyList()
        }
        val themeXXAssetPaths = mutableListOf<String>()
        val backgroundXXAssetPaths = mutableListOf<String>()
        val otherAssetPaths = mutableListOf<String>()
        for (fileName in allAssetFiles) {
            val assetPath = "backgrounds/$fileName"
            if (fileName.startsWith("theme") && fileName.matches(Regex("theme\\d{2}\\.(webp|png|jpg)"))) {
                themeXXAssetPaths.add(assetPath)
            } else if (fileName.startsWith("background")) {
                backgroundXXAssetPaths.add(assetPath)
            } else {
                otherAssetPaths.add(assetPath)
            }
        }
        themeXXAssetPaths.sort()
        backgroundXXAssetPaths.sort()
        otherAssetPaths.sort()
        val backgroundListItems = mutableListOf<BackgroundListItem>()
        userAddedPaths.toList().reversed().forEach { path ->
            backgroundListItems.add(BackgroundListItem.ImageItem(path, isFromGallery = true))
        }
        themeXXAssetPaths.forEach { backgroundListItems.add(BackgroundListItem.ImageItem(it, false)) }
        backgroundXXAssetPaths.forEach { backgroundListItems.add(BackgroundListItem.ImageItem(it, false)) }
        otherAssetPaths.forEach { backgroundListItems.add(BackgroundListItem.ImageItem(it, false)) }

        if (backgroundListItems.isEmpty()){ Log.w(TAG, "No background images found.") }
        else { Log.d(TAG, "Total background items: ${backgroundListItems.size}") }

        if (!::backgroundAdapter.isInitialized || binding.backgroundOptionsRecyclerView.adapter == null) {
            backgroundAdapter = BackgroundAdapter(backgroundListItems, currentSelectedBackgroundPath) { item ->
                currentSelectedBackgroundPath = item.path
                backgroundAdapter.updateSelectionUI(item.path)
            }
            binding.backgroundOptionsRecyclerView.apply {
                if (layoutManager == null) layoutManager = GridLayoutManager(requireContext(), 3)
                adapter = backgroundAdapter
            }
        } else {
            if (binding.backgroundOptionsRecyclerView.layoutManager == null) {
                binding.backgroundOptionsRecyclerView.layoutManager = GridLayoutManager(requireContext(), 3)
            }
            if (binding.backgroundOptionsRecyclerView.adapter != backgroundAdapter) {
                binding.backgroundOptionsRecyclerView.adapter = backgroundAdapter
            }
            backgroundAdapter.updateBackgroundsAndSelection(backgroundListItems, currentSelectedBackgroundPath)
        }
        Log.d(TAG, "Background RecyclerView setup completed.")
    }

// ThemeSelectorBottomSheetDialogFragment.kt faylının DAVAMI
// (Birinci hissə setupBackgroundRecyclerViewIfNeeded() metodu ilə bitmişdi)

    // DÜZƏLİŞ EDİLMİŞ YENİ KOD BLOKU
    private fun setupClickListeners() {
        if (_binding == null) {
            Log.e(TAG, "setupClickListeners: Binding is null, cannot set listeners.")
            return
        }

        binding.closeButton.setOnClickListener {
            Log.d(TAG, "Close button clicked.")
            dismiss()
        }

        // "Təsdiq et" düyməsi üçün yenilənmiş məntiq
        binding.confirmButton.setOnClickListener {
            Log.d(TAG, "Confirm button clicked. Saving settings from ALL tabs.")

            // --- 1. Tema və digər ayarları yadda saxla ---
            // Hansı tabda olmağımızdan asılı olmayaraq, ən son seçilmiş tema dəyərini yadda saxlayırıq.
            onThemeSelectedListener?.invoke(currentSelectedThemeValue)
            PrefsHelper.saveThemeMode(requireContext(), currentSelectedThemeValue)
            Log.d(TAG, "Confirmed theme: $currentSelectedThemeValue")

            // Album art switch-inin vəziyyətini yadda saxlayırıq.
            val showAlbumArt = binding.switchShowAlbumArt.isChecked
            PrefsHelper.saveShowAlbumArtInList(requireContext(), showAlbumArt)
            Log.d(TAG, "Confirmed show album art in list: $showAlbumArt")


            // --- 2. Arxa fon və bulurluq ayarlarını yadda saxla ---
            // Hansı tabda olmağımızdan asılı olmayaraq, ən son seçilmiş arxa fon və bulurluq dəyərlərini yadda saxlayırıq.
            currentSelectedBackgroundPath?.let { path ->
                onBackgroundSelectedListener?.invoke(path)
                PrefsHelper.putString(requireContext(), PrefsHelper.KEY_SELECTED_BACKGROUND_PATH, path)
                Log.d(TAG, "Confirmed background path: $path")
            } ?: Log.d(TAG, "No background path selected to confirm.")

            PrefsHelper.saveBackgroundBlurRadius(requireContext(), currentBlurRadiusForDialog)
            Log.d(TAG, "Confirmed background blur radius: $currentBlurRadiusForDialog")


            // --- 3. Bütün ayarlar yadda saxlandıqdan sonra pəncərəni bağla ---
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        Log.d(TAG, "onDestroyView called.")
        _binding = null // Binding-i təmizləmək vacibdir
    }

    // Tema seçimi üçün data class
    data class ThemeOption(
        val value: String,
        val color: Int?,
        val isSystemDefault: Boolean = false,
        val isLight: Boolean = false,
        val isDark: Boolean = false
    )

    // Tema seçimləri üçün Adapter
    inner class ThemeOptionsAdapter(
        private val options: List<ThemeOption>, // Artıq "var" deyil, "val" ola bilər, çünki adapter həmişə yenidən yaranır
        private var selectedValue: String,
        private val onItemClicked: (String) -> Unit
    ) : RecyclerView.Adapter<ThemeOptionsAdapter.ViewHolder>() {

        private val TAG_ADAPTER = "ThemeOptionsAdapter"

        // Bu metod indi setupThemeRecyclerViewIfNeeded-də adapter yenidən yaradıldığı üçün
        // birbaşa istifadə olunmaya bilər, amma zərəri yoxdur.
        @SuppressLint("NotifyDataSetChanged")
        fun updateOptions(newOptions: List<ThemeOption>) {
            // this.options = newOptions // options "val" olduğu üçün bu mümkün deyil.
            // Əgər options-u dəyişkən etmək istəyirsinizsə, onu "var" edin və bu sətri aktivləşdirin.
            // Ancaq hazırkı məntiqdə adapter həmişə yeni "options" ilə yenidən yaradılır.
            Log.w(TAG_ADAPTER, "updateOptions called, but adapter is usually recreated with new options.")
            notifyDataSetChanged()
        }

        fun updateSelection(newValue: String) {
            val oldIndex = options.indexOfFirst { it.value == selectedValue }
            selectedValue = newValue
            val newIndex = options.indexOfFirst { it.value == selectedValue }
            Log.d(TAG_ADAPTER, "updateSelection: oldIndex=$oldIndex, newIndex=$newIndex, newValue='$newValue'")

            if (oldIndex != -1 && oldIndex != newIndex) {
                notifyItemChanged(oldIndex)
            }
            // Həmişə yeni seçiləni yeniləyək ki, UI dərhal cavab versin
            if (newIndex != -1) {
                notifyItemChanged(newIndex)
            }
        }

        inner class ViewHolder(val itemBinding: ItemThemeOptionBinding) : RecyclerView.ViewHolder(itemBinding.root) {
            fun bind(option: ThemeOption) {
                val isSelected = option.value == selectedValue
                val context = itemView.context

                // MaterialCardView-nin stroke xüsusiyyətlərini idarə et (sürüşmə probleminin həlli)
                if (isSelected) {
                    itemBinding.themeOptionCard.strokeWidth = TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 2f, context.resources.displayMetrics
                    ).toInt() // Məsələn, 2dp qalınlığında stroke
                    // itemBinding.themeOptionCard.strokeColor = ContextCompat.getColor(context, R.color.your_selection_stroke_color)
                    // XML-də app:strokeColor="?attr/colorPrimary" təyin edilibsə, bu sətirə ehtiyac yoxdur.
                } else {
                    itemBinding.themeOptionCard.strokeWidth = 0 // Stroke yoxdur
                }
                // selection_border View-i XML-dən silindiyi (və ya istifadə olunmadığı) üçün bu sətirə ehtiyac yoxdur:
                // itemBinding.selectionBorder.isVisible = isSelected


                val defaultIconColor = try { ContextCompat.getColor(context, R.color.default_theme_icon_color) } catch (e: Exception) { Log.w(TAG_ADAPTER, "default_theme_icon_color not found", e); Color.DKGRAY }
                val defaultCardColor = try { ContextCompat.getColor(context, R.color.default_theme_card_color) } catch (e: Exception) { Log.w(TAG_ADAPTER, "default_theme_card_color not found", e); Color.LTGRAY }

                when {
                    option.isSystemDefault -> {
                        itemBinding.themeOptionIcon.visibility = View.VISIBLE
                        itemBinding.themeOptionIcon.setImageResource(R.drawable.ic_phone_system)
                        itemBinding.themeOptionIcon.imageTintList = ColorStateList.valueOf(defaultIconColor)
                        itemBinding.themeOptionCard.setCardBackgroundColor(defaultCardColor)
                    }
                    option.isLight -> { // Yalnız PrefsHelper.THEME_LIGHT üçün
                        itemBinding.themeOptionIcon.visibility = View.VISIBLE
                        itemBinding.themeOptionIcon.setImageResource(R.drawable.ic_light_mode)
                        itemBinding.themeOptionIcon.imageTintList = ColorStateList.valueOf(Color.BLACK)
                        itemBinding.themeOptionCard.setCardBackgroundColor(Color.WHITE)
                    }
                    option.isDark -> { // Yalnız PrefsHelper.THEME_DARK üçün
                        itemBinding.themeOptionIcon.visibility = View.VISIBLE
                        itemBinding.themeOptionIcon.setImageResource(R.drawable.ic_dark_mode)
                        itemBinding.themeOptionIcon.imageTintList = ColorStateList.valueOf(Color.WHITE)
                        itemBinding.themeOptionCard.setCardBackgroundColor(Color.BLACK)
                    }
                    option.color != null -> { // Bütün digər xüsusi rəngli temalar (köhnə və yeni)
                        itemBinding.themeOptionIcon.visibility = View.GONE // İkonu gizlədirik
                        itemBinding.themeOptionIcon.setImageDrawable(null)
                        itemBinding.themeOptionCard.setCardBackgroundColor(option.color)
                    }
                    else -> { // Gözlənilməz hal
                        itemBinding.themeOptionIcon.visibility = View.VISIBLE
                        itemBinding.themeOptionIcon.setImageResource(R.drawable.ic_color_palette_placeholder) // Placeholder ikonu
                        itemBinding.themeOptionIcon.imageTintList = ColorStateList.valueOf(defaultIconColor)
                        itemBinding.themeOptionCard.setCardBackgroundColor(defaultCardColor)
                    }
                }
                itemBinding.themeOptionCard.setOnClickListener {
                    if (option.value != selectedValue) {
                        onItemClicked(option.value)
                    }
                }
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = ItemThemeOptionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(options[position])
        }

        override fun getItemCount(): Int = options.size
    }

    // Arxa fon seçimləri üçün Adapter (BackgroundAdapter olduğu kimi qalır)
    inner class BackgroundAdapter(
        initialBackgroundItems: List<BackgroundListItem>,
        initialSelectedPath: String?,
        private val onItemClickedCallback: (selectedImageItem: BackgroundListItem.ImageItem) -> Unit
    ) : RecyclerView.Adapter<BackgroundAdapter.ViewHolder>() {

        private val TAG_ADAPTER = "BackgroundAdapter"
        private var backgroundItems: MutableList<BackgroundListItem> = ArrayList(initialBackgroundItems)
        private var currentSelectedPathInternal: String? = initialSelectedPath

        init {
            initialSelectedPath?.let { path ->
                backgroundItems.forEach { item ->
                    if (item is BackgroundListItem.ImageItem) {
                        item.isSelected = item.path == path
                    }
                }
            }
        }

        @SuppressLint("NotifyDataSetChanged")
        fun updateBackgroundsAndSelection(newItems: List<BackgroundListItem>, newSelectedPath: String?) {
            backgroundItems.clear()
            backgroundItems.addAll(newItems)
            currentSelectedPathInternal = newSelectedPath
            newSelectedPath?.let { path ->
                backgroundItems.forEach { item ->
                    if (item is BackgroundListItem.ImageItem) {
                        item.isSelected = item.path == path
                    }
                }
            }
            Log.d(TAG_ADAPTER, "updateBackgroundsAndSelection: List updated. New size: ${backgroundItems.size}, Selected path: $newSelectedPath")
            notifyDataSetChanged()
        }

        fun updateSelectionUI(newlySelectedPath: String?) {
            val oldSelectedPath = currentSelectedPathInternal
            currentSelectedPathInternal = newlySelectedPath
            Log.d(TAG_ADAPTER, "updateSelectionUI called. Old: $oldSelectedPath, New: $newlySelectedPath")

            var oldIndex = -1
            var newIndex = -1

            backgroundItems.forEachIndexed { index, item ->
                if (item is BackgroundListItem.ImageItem) {
                    if (item.path == oldSelectedPath && oldSelectedPath != newlySelectedPath) {
                        item.isSelected = false
                        oldIndex = index
                    }
                    if (item.path == newlySelectedPath) {
                        item.isSelected = true
                        newIndex = index
                    }
                }
            }

            if (oldIndex != -1) notifyItemChanged(oldIndex)
            if (newIndex != -1) notifyItemChanged(newIndex)
        }

        @SuppressLint("NotifyDataSetChanged")
        fun forceInitialSelection(pathToSelect: String) {
            Log.d(TAG_ADAPTER, "forceInitialSelection called for path: $pathToSelect")
            var newSelectionActuallyHappened = false
            backgroundItems.forEach { item ->
                if (item is BackgroundListItem.ImageItem) {
                    if (item.isSelected && item.path != pathToSelect) {
                        item.isSelected = false
                        newSelectionActuallyHappened = true
                    } else if (item.path == pathToSelect && !item.isSelected) {
                        item.isSelected = true
                        newSelectionActuallyHappened = true
                    }
                }
            }
            currentSelectedPathInternal = pathToSelect
            if (newSelectionActuallyHappened) {
                notifyDataSetChanged()
            } else {
                val idx = backgroundItems.indexOfFirst { it is BackgroundListItem.ImageItem && it.path == pathToSelect && it.isSelected }
                if (idx != -1) {
                    notifyItemChanged(idx)
                } else {
                    Log.w(TAG_ADAPTER, "forceInitialSelection: Path '$pathToSelect' not found or no UI change for selection.")
                    notifyDataSetChanged()
                }
            }
        }

        inner class ViewHolder(val itemBinding: ItemBackgroundPreviewBinding) : RecyclerView.ViewHolder(itemBinding.root) {
            fun bind(imageItem: BackgroundListItem.ImageItem) {
                val isSelectedToDisplay = imageItem.path == currentSelectedPathInternal
                val context = itemView.context
                val loadPath: Any = if (imageItem.isFromGallery) File(imageItem.path) else "file:///android_asset/${imageItem.path}"
                Glide.with(context).load(loadPath).placeholder(R.drawable.ic_image_placeholder).error(R.drawable.ic_broken_image).centerCrop().into(itemBinding.imageViewBackgroundThumbnail)
                itemBinding.galleryIndicatorIcon.visibility = if (imageItem.isFromGallery) View.VISIBLE else View.GONE
                val strokeWidthInPx = ( (if (isSelectedToDisplay) 2 else 0) * context.resources.displayMetrics.density).toInt()
                itemBinding.cardBackgroundPreview.strokeWidth = strokeWidthInPx
                itemView.setOnClickListener {
                    if (imageItem.path != currentSelectedPathInternal) {
                        onItemClickedCallback(imageItem)
                    }
                }
            }
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder = ViewHolder(ItemBackgroundPreviewBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun onBindViewHolder(holder: ViewHolder, position: Int) { if (backgroundItems[position] is BackgroundListItem.ImageItem) holder.bind(backgroundItems[position] as BackgroundListItem.ImageItem) }
        override fun getItemCount(): Int = backgroundItems.size
    }

    companion object {
        const val FRAGMENT_TAG = "ThemeAppearanceSelectorBottomSheet"
        private const val ARG_CURRENT_THEME = "current_theme"
        private const val ARG_CURRENT_BACKGROUND = "current_background_path"

        fun newInstance(currentTheme: String, currentBackgroundPath: String? = null): ThemeSelectorBottomSheetDialogFragment {
            val fragment = ThemeSelectorBottomSheetDialogFragment()
            val args = Bundle()
            args.putString(ARG_CURRENT_THEME, currentTheme)
            currentBackgroundPath?.let { args.putString(ARG_CURRENT_BACKGROUND, it) }
            fragment.arguments = args
            return fragment
        }
    }
} // ThemeSelectorBottomSheetDialogFragment sinfinin sonu
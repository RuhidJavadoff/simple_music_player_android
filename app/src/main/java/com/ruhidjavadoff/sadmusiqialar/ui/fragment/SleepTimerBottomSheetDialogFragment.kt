package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.app.Dialog
import android.content.Context // Context importu
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.NumberPicker
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.ruhidjavadoff.sadmusiqialar.R // R importu
import com.ruhidjavadoff.sadmusiqialar.databinding.BottomSheetSleepTimerBinding // Layout üçün Binding
// ItemThemeOptionBinding importu bu faylda lazım deyil
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper // PrefsHelper importu

// Yuxu zamanlayıcısı üçün Bottom Sheet Dialog Fragment
class SleepTimerBottomSheetDialogFragment : BottomSheetDialogFragment() {

    // View Binding üçün dəyişən
    private var _binding: BottomSheetSleepTimerBinding? = null
    // Bu xassə yalnız onCreateView və onDestroyView arasında etibarlıdır.
    private val binding get() = _binding!!

    private val TAG = "SleepTimerBSD"

    // Seçilmiş müddəti (dəqiqə cinsindən) və ya sıfırlama əmrini geri qaytarmaq üçün listener
    // 0 dəyəri sıfırlamaq üçün istifadə ediləcək
    var onTimerSetListener: ((totalMinutes: Int) -> Unit)? = null

    // Hazırkı taymer dəyərləri (argumentlərdən alınacaq)
    private var initialHours: Int = 0
    private var initialMinutes: Int = 0

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetSleepTimerBinding.inflate(inflater, container, false)
        // Əgər əvvəlki taymer dəyəri göndərilibsə, onu alaq
        arguments?.let {
            val totalInitialMinutes = it.getInt(ARG_INITIAL_MINUTES, 0)
            initialHours = totalInitialMinutes / 60
            initialMinutes = totalInitialMinutes % 60
            Log.d(TAG, "Arguments alındı: $totalInitialMinutes dəqiqə -> $initialHours saat, $initialMinutes dəq")
        }
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated çağırıldı")
        setupNumberPickers()
        setupClickListeners()
    }

    // BottomSheet-in tam açılmasını təmin etmək üçün
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener { dialogInterface ->
            val bottomSheetDialog = dialogInterface as BottomSheetDialog
            // design_bottom_sheet ID-si Material Components kitabxanasından gəlir
            val bottomSheet = bottomSheetDialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let {
                try {
                    val behavior = BottomSheetBehavior.from(it)
                    behavior.state = BottomSheetBehavior.STATE_EXPANDED // Tam açılsın
                    behavior.skipCollapsed = true // Yarı-açıq vəziyyəti ötürsün
                    Log.d(TAG, "Bottom Sheet behavior tənzimləndi: STATE_EXPANDED")
                } catch (e: IllegalArgumentException) {
                    Log.e(TAG, "Bottom Sheet view tapılmadı və ya düzgün deyil.", e)
                }
            }
        }
        return dialog
    }

    // NumberPicker-ləri tənzimləyən funksiya
    private fun setupNumberPickers() {
        binding.hourPicker.apply {
            minValue = 0
            maxValue = 23 // 0-dan 23-ə qədər saat
            value = initialHours // Başlanğıc dəyəri set et
            wrapSelectorWheel = false // Saatlar dövr etməsin
            // Klaviaturanın açılmaması üçün
            descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
            // Formatlayıcı əlavə etmək (məs: "01", "02" kimi göstərmək üçün)
            setFormatter { value -> String.format("%02d", value) }
        }

        binding.minutePicker.apply {
            minValue = 0
            maxValue = 59 // 0-dan 59-a qədər dəqiqə
            value = initialMinutes // Başlanğıc dəyəri set et
            wrapSelectorWheel = true // Dəqiqələr dövr edə bilər
            // Klaviaturanın açılmaması üçün
            descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
            // Formatlayıcı əlavə etmək
            setFormatter { value -> String.format("%02d", value) }
        }
        Log.d(TAG, "NumberPicker-lər tənzimləndi. İlkin: $initialHours saat, $initialMinutes dəq.")
    }

    // Düymələr üçün klik dinləyicilərini quran funksiya
    private fun setupClickListeners() {
        binding.timerCloseButton.setOnClickListener {
            Log.d(TAG, "Bağlama düyməsi basıldı.")
            dismiss() // Pəncərəni bağla
        }

        binding.setTimerButton.setOnClickListener {
            val hours = binding.hourPicker.value
            val minutes = binding.minutePicker.value
            val totalMinutes = (hours * 60) + minutes
            Log.d(TAG, "Vaxtı Ayarla basıldı: $hours saat, $minutes dəq ($totalMinutes cəmi dəqiqə)")
            // Listener vasitəsilə seçilmiş ümumi dəqiqəni geri qaytar
            onTimerSetListener?.invoke(totalMinutes)
            dismiss() // Pəncərəni bağla
        }

        binding.resetTimerButton.setOnClickListener {
            Log.d(TAG, "Sıfırla basıldı")
            // Listener vasitəsilə sıfırlama əmrini göndər (0 dəqiqə)
            onTimerSetListener?.invoke(0)
            dismiss() // Pəncərəni bağla
        }
    }

    // Fragment məhv edildikdə binding obyektini təmizləmək
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        Log.d(TAG, "onDestroyView çağırıldı, binding təmizləndi.")
    }

    companion object {
        const val TAG = "SleepTimerBottomSheet" // Fragment üçün TAG
        private const val ARG_INITIAL_MINUTES = "initial_minutes" // Argument açarı

        /**
         * Fragmentin yeni instansiyasını yaradır və başlanğıc dəyəri ötürür.
         * @param initialTotalMinutes Əvvəlki taymer dəyəri (dəqiqə ilə), default 0.
         */
        fun newInstance(initialTotalMinutes: Int = 0): SleepTimerBottomSheetDialogFragment {
            val fragment = SleepTimerBottomSheetDialogFragment()
            val args = Bundle()
            args.putInt(ARG_INITIAL_MINUTES, initialTotalMinutes)
            fragment.arguments = args
            return fragment
        }
    }
}

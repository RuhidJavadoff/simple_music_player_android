package com.ruhidjavadoff.sadmusiqialar.ui.fragment // Paket adınızı yoxlayın

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.RadioGroup
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.ruhidjavadoff.sadmusiqialar.R // Layihənizin R faylını import edin

// Sıralama seçimlərini təmsil edən enum
enum class SortOrder {
    BY_NEWEST,
    BY_MOST_PLAYED,
    BY_A_TO_Z, // Standart (default)
    BY_DURATION
}

class SortOptionsBottomSheetFragment : BottomSheetDialogFragment() {

    // Bu interfeys vasitəsilə seçilmiş sıralama növünü Activity/Fragment-ə ötürəcəyik
    interface SortOptionListener {
        fun onSortOptionSelected(sortOrder: SortOrder)
    }

    private var listener: SortOptionListener? = null
    private var currentSortOrder: SortOrder = SortOrder.BY_A_TO_Z // Standart olaraq bu seçilir

    override fun onAttach(context: Context) {
        super.onAttach(context)
        // Listener-i təyin etməyə çalışırıq.
        // Əvvəlcə host edən Fragment-i yoxlayırıq (əgər bu Fragment başqa bir Fragment içindən çağrılırsa).
        if (parentFragment is SortOptionListener) {
            listener = parentFragment as SortOptionListener
        }
        // Əgər host edən Fragment listener deyilsə, Activity-ni yoxlayırıq.
        else if (context is SortOptionListener) {
            listener = context
        } else {
            // Əgər heç biri listener-i implement etməyibsə, bu, proqramçı səhvidir.
            // Xəta mesajı göstərmək daha doğru olar, amma test üçün sadəcə loga yazırıq.
            Log.w(TAG, "$context or parent fragment must implement SortOptionListener")
            // throw RuntimeException("$context or parent fragment must implement SortOptionListener")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Argumentlərdən mövcud sıralama növünü alırıq
        arguments?.let {
            // Enum-u String olaraq saxlamaq daha təhlükəsizdir, amma ordinal da işləyər
            // currentSortOrder = SortOrder.values()[it.getInt(ARG_CURRENT_SORT_ORDER, SortOrder.BY_A_TO_Z.ordinal)]
            // Daha yaxşı yanaşma: enum adını string olaraq saxlamaq
            val sortOrderName = it.getString(ARG_CURRENT_SORT_ORDER_NAME)
            if (sortOrderName != null) {
                try {
                    currentSortOrder = SortOrder.valueOf(sortOrderName)
                } catch (e: IllegalArgumentException) {
                    Log.e(TAG, "Yanlış sort order adı argumentlərdə: $sortOrderName", e)
                    currentSortOrder = SortOrder.BY_A_TO_Z // Səhv halda standarta qayıt
                }
            } else {
                currentSortOrder = SortOrder.BY_A_TO_Z // Argument yoxdursa standarta qayıt
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Layout faylımızı inflate edirik
        return inflater.inflate(R.layout.bottom_sheet_sort_options, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val rgSortOptions = view.findViewById<RadioGroup>(R.id.rg_sort_options)

        // Mövcud sıralama növünə uyğun RadioButton-u işarələyirik
        when (currentSortOrder) {
            SortOrder.BY_NEWEST -> view.findViewById<RadioButton>(R.id.rb_sort_by_newest)?.isChecked = true
            SortOrder.BY_MOST_PLAYED -> view.findViewById<RadioButton>(R.id.rb_sort_by_most_played)?.isChecked = true
            SortOrder.BY_A_TO_Z -> view.findViewById<RadioButton>(R.id.rb_sort_by_a_to_z)?.isChecked = true
            SortOrder.BY_DURATION -> view.findViewById<RadioButton>(R.id.rb_sort_by_duration)?.isChecked = true
        }

        // RadioGroup-da seçim dəyişdikdə nə baş verəcəyini təyin edirik
        rgSortOptions.setOnCheckedChangeListener { group, checkedId ->
            val selectedSortOrder = when (checkedId) {
                R.id.rb_sort_by_newest -> SortOrder.BY_NEWEST
                R.id.rb_sort_by_most_played -> SortOrder.BY_MOST_PLAYED
                R.id.rb_sort_by_a_to_z -> SortOrder.BY_A_TO_Z
                R.id.rb_sort_by_duration -> SortOrder.BY_DURATION
                else -> {
                    Log.w(TAG, "Naməlum RadioButton ID: $checkedId")
                    null // Naməlum ID halında heç nə etmə
                }
            }

            selectedSortOrder?.let {
                listener?.onSortOptionSelected(it) // Seçimi listener vasitəsilə bildiririk
                dismiss() // Seçim edildikdən sonra BottomSheet-i bağlayırıq
            }
        }
    }

    override fun onDetach() {
        super.onDetach()
        listener = null // Yaddaş sızmasının qarşısını almaq üçün
    }

    companion object {
        const val TAG = "SortOptionsBottomSheetFragment" // Fragment-i çağırmaq üçün TAG
        private const val ARG_CURRENT_SORT_ORDER_NAME = "current_sort_order_name"

        // Bu Fragment-in yeni bir instansiyasını yaratmaq üçün factory metodu
        fun newInstance(currentSortOrder: SortOrder): SortOptionsBottomSheetFragment {
            val args = Bundle().apply {
                putString(ARG_CURRENT_SORT_ORDER_NAME, currentSortOrder.name)
            }
            val fragment = SortOptionsBottomSheetFragment()
            fragment.arguments = args
            return fragment
        }
    }
}
package com.ruhidjavadoff.sadmusiqialar.ui.fragment // 1. Təsdiqlənmiş paket adı

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import androidx.fragment.app.Fragment
import com.ruhidjavadoff.sadmusiqialar.R // Layihənizin R faylını import edin

class SearchFilterFragment : Fragment() {

    // MainActivity ilə əlaqə üçün interfeys
    interface SearchFilterActionsListener {
        fun onSearchQueryChanged(query: String)
        fun onSortFilterClicked() // Sıralama düyməsinə klikləndikdə çağrılacaq
    }

    private var listener: SearchFilterActionsListener? = null

    // View elementləri üçün dəyişənlər
    private lateinit var btnSearchIcon: ImageButton
    private lateinit var editTextSearch: EditText
    private lateinit var btnSortFilter: ImageButton

    // Fragment Activity-yə qoşulduqda çağrılır
    override fun onAttach(context: Context) {
        super.onAttach(context)
        // Activity-nin listener interfeysini implement etdiyini yoxlayın
        if (context is SearchFilterActionsListener) {
            listener = context
        } else {
            // Əgər Activity bu interfeysi implement etməyibsə, xəta mesajı göstər
            throw RuntimeException("$context must implement SearchFilterActionsListener")
        }
    }

    // Fragment-in UI-ını yaratmaq üçün çağrılır
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Layout faylını inflate et (yüklə)
        val view = inflater.inflate(
            R.layout.fragment_search_filter,
            container,
            false
        ) // 2. Layout faylımız

        // Layout-dakı UI elementlərini tap
        btnSearchIcon = view.findViewById(R.id.btn_search_icon)
        editTextSearch = view.findViewById(R.id.edit_text_search)
        btnSortFilter = view.findViewById(R.id.btn_sort_filter)

        // UI elementləri üçün interaksiyaları (klikləmələr, mətn dəyişiklikləri) qur
        setupSearchInteraction()
        setupSortInteraction()

        return view // Yüklənmiş view-u qaytar
    }

    private fun setupSearchInteraction() {
        // Axtarış ikonuna klikləmə hadisəsi
        btnSearchIcon.setOnClickListener {
            if (editTextSearch.visibility == View.VISIBLE) {
                // Əgər axtarış qutusu görünürsə, gizlət və mətnini təmizlə
                editTextSearch.visibility = View.GONE
                editTextSearch.text.clear()
                hideKeyboard(editTextSearch) // Klaviaturanı gizlət
            } else {
                // Əgər axtarış qutusu gizlidirsə, göstər və fokusla
                editTextSearch.visibility = View.VISIBLE
                editTextSearch.requestFocus()
                showKeyboard(editTextSearch) // Klaviaturanı göstər
            }
        }

        // Axtarış mətn qutusundakı mətn dəyişikliyini izlə
        editTextSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                // Mətn dəyişməzdən əvvəl heç bir şey etmə
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                // Mətn dəyişdikdə listener vasitəsilə Activity-yə bildir
                listener?.onSearchQueryChanged(s.toString())
            }

            override fun afterTextChanged(s: Editable?) {
                // Mətn dəyişdikdən sonra heç bir şey etmə
            }
        })
    }

    private fun setupSortInteraction() {
        // Sıralama/Filtr düyməsinə klikləmə hadisəsi
        btnSortFilter.setOnClickListener {
            // Listener vasitəsilə Activity-yə bildir
            listener?.onSortFilterClicked()
        }
    }

    // Klaviaturanı göstərmək üçün köməkçi funksiya
    private fun showKeyboard(view: View) {
        if (view.requestFocus()) {
            val imm =
                activity?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    // Klaviaturanı gizlətmək üçün köməkçi funksiya
    private fun hideKeyboard(view: View) {
        val imm = activity?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    // Fragment Activity-dən ayrıldıqda çağrılır
    override fun onDetach() {
        super.onDetach()
        listener = null // "Memory leak" (yaddaş sızması) qarşısını almaq üçün listener-i null et
    }

    // Axtarış mətnini xaricdən təmizləmək üçün public metod (lazım olarsa)
    fun clearSearchInput() {
        editTextSearch.text.clear()
        if (editTextSearch.visibility == View.VISIBLE) {
            editTextSearch.visibility = View.GONE
            hideKeyboard(editTextSearch)
        }
    }
}
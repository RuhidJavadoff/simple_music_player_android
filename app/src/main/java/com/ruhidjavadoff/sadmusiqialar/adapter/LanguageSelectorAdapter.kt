package com.ruhidjavadoff.sadmusiqialar.adapter // Yaxud sizin uyğun paketiniz

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.databinding.ItemLanguageOptionBinding
import com.ruhidjavadoff.sadmusiqialar.ui.model.LanguageOption

class LanguageSelectorAdapter(
    private val onLanguageClicked: (LanguageOption) -> Unit
) : RecyclerView.Adapter<LanguageSelectorAdapter.LanguageViewHolder>() {

    private val diffCallback = object : DiffUtil.ItemCallback<LanguageOption>() {
        override fun areItemsTheSame(oldItem: LanguageOption, newItem: LanguageOption): Boolean {
            return oldItem.code == newItem.code
        }

        override fun areContentsTheSame(oldItem: LanguageOption, newItem: LanguageOption): Boolean {
            return oldItem == newItem // Data class olduğu üçün bu işləyir
        }
    }

    private val differ = AsyncListDiffer(this, diffCallback)

    var languages: List<LanguageOption>
        get() = differ.currentList
        set(value) {
            differ.submitList(value)
        }

    // Seçilmiş dilin kodunu saxlamaq üçün
    private var selectedLanguageCode: String? = null

    fun setSelectedLanguage(languageCode: String?) {
        val oldSelectedCode = selectedLanguageCode
        selectedLanguageCode = languageCode

        // Köhnə seçilmiş elementi yenilə (əgər varsa)
        oldSelectedCode?.let { code ->
            val oldIndex = languages.indexOfFirst { it.code == code }
            if (oldIndex != -1) {
                languages[oldIndex].isSelected = false
                notifyItemChanged(oldIndex)
            }
        }
        // Yeni seçilmiş elementi yenilə
        languageCode?.let { code ->
            val newIndex = languages.indexOfFirst { it.code == code }
            if (newIndex != -1) {
                languages[newIndex].isSelected = true
                notifyItemChanged(newIndex)
            }
        }
    }


    inner class LanguageViewHolder(private val binding: ItemLanguageOptionBinding) :
        RecyclerView.ViewHolder(binding.root) {

        init {
            binding.root.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    val language = languages[position]
                    onLanguageClicked(language)
                }
            }
        }

        fun bind(languageOption: LanguageOption) {
            binding.languageNameText.text = languageOption.displayName
            if (languageOption.flagResId != null) {
                binding.languageFlagIcon.setImageResource(languageOption.flagResId)
                binding.languageFlagIcon.visibility = View.VISIBLE
            } else {
                // Bayraq yoxdursa, placeholder və ya gizlət
                binding.languageFlagIcon.setImageResource(R.drawable.ic_flag_placeholder) // Placeholder
                // binding.languageFlagIcon.visibility = View.GONE
            }

            // Seçilmiş elementi göstərmək üçün tick işarəsi
            binding.languageSelectedTick.visibility = if (languageOption.isSelected) View.VISIBLE else View.INVISIBLE
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LanguageViewHolder {
        val binding = ItemLanguageOptionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return LanguageViewHolder(binding)
    }

    override fun onBindViewHolder(holder: LanguageViewHolder, position: Int) {
        holder.bind(languages[position])
    }

    override fun getItemCount(): Int = languages.size
}

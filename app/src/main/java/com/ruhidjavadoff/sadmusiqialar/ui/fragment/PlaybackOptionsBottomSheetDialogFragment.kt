package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.app.Dialog
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.slider.Slider
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.databinding.BottomSheetPlaybackOptionsBinding
import com.ruhidjavadoff.sadmusiqialar.service.MusicService
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper

class PlaybackOptionsBottomSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetPlaybackOptionsBinding? = null
    private val binding get() = _binding!!
    private val TAG = "PlaybackOptionsBSD"

    private var initialPlayWithOthers: Boolean = false
    private var initialGaplessPlayback: Boolean = false
    private var initialCrossfadeSeconds: Int = 0

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetPlaybackOptionsBinding.inflate(inflater, container, false)

        arguments?.let {
            initialPlayWithOthers = it.getBoolean(ARG_PLAY_WITH_OTHERS, PrefsHelper.getPlayWithOthers(requireContext()))
            initialGaplessPlayback = it.getBoolean(ARG_GAPLESS, PrefsHelper.getGaplessPlayback(requireContext()))
            initialCrossfadeSeconds = it.getInt(ARG_CROSSFADE, PrefsHelper.getCrossfadeSeconds(requireContext()))
            Log.d(TAG, "Arguments alındı: PWO=$initialPlayWithOthers, Gapless=$initialGaplessPlayback, Crossfade=$initialCrossfadeSeconds")
        } ?: run {
            initialPlayWithOthers = PrefsHelper.getPlayWithOthers(requireContext())
            initialGaplessPlayback = PrefsHelper.getGaplessPlayback(requireContext())
            initialCrossfadeSeconds = PrefsHelper.getCrossfadeSeconds(requireContext())
            Log.d(TAG, "Arguments yoxdur, Prefs-dən oxundu: PWO=$initialPlayWithOthers, Gapless=$initialGaplessPlayback, Crossfade=$initialCrossfadeSeconds")
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated çağırıldı")
        initializeUI()
        setupListeners()
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener { dialogInterface ->
            val bottomSheetDialog = dialogInterface as BottomSheetDialog
            val bottomSheet = bottomSheetDialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let {
                try {
                    val behavior = BottomSheetBehavior.from(it)
                    behavior.state = BottomSheetBehavior.STATE_EXPANDED
                    behavior.skipCollapsed = true
                } catch (e: IllegalArgumentException) {
                    Log.e(TAG, "Bottom Sheet view tapılmadı.", e)
                }
            }
        }
        return dialog
    }

    private fun initializeUI() {
        Log.d(TAG, "UI ilkinləşdirilir...")
        binding.switchPlayWithOthers.isChecked = initialPlayWithOthers
        binding.switchGaplessPlayback.isChecked = initialGaplessPlayback
        binding.sliderCrossfade.value = initialCrossfadeSeconds.toFloat()
        updateCrossfadeValueText(initialCrossfadeSeconds)
    }

    private fun setupListeners() {
        Log.d(TAG, "Listenerlər qurulur...")

        binding.playbackOptionsCloseButton.setOnClickListener { dismiss() }

        binding.switchPlayWithOthers.setOnCheckedChangeListener { _, isChecked ->
            Log.d(TAG, "Play with others dəyişdi: $isChecked")
            PrefsHelper.savePlayWithOthers(requireContext(), isChecked)
            notifyServiceAboutOptionChange()
        }

        binding.switchGaplessPlayback.setOnCheckedChangeListener { _, isChecked ->
            Log.d(TAG, "Gapless playback dəyişdi: $isChecked")
            PrefsHelper.saveGaplessPlayback(requireContext(), isChecked)
            notifyServiceAboutOptionChange()
        }

        binding.sliderCrossfade.addOnChangeListener { slider: Slider, value: Float, fromUser: Boolean ->
            if (fromUser) {
                updateCrossfadeValueText(value.toInt())
            }
        }

        binding.sliderCrossfade.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {
                // Optional: Handle start of touch event
            }

            override fun onStopTrackingTouch(slider: Slider) {
                val finalSeconds = slider.value.toInt()
                Log.d(TAG, "Crossfade slider son dəyər: $finalSeconds san")
                PrefsHelper.saveCrossfadeSeconds(requireContext(), finalSeconds)
                notifyServiceAboutOptionChange()
            }
        })
    }

    private fun notifyServiceAboutOptionChange() {
        val intent = Intent(requireContext(), MusicService::class.java)
        intent.action = MusicService.ACTION_UPDATE_PLAYBACK_OPTIONS
        try {
            requireContext().startService(intent)
            Log.d(TAG, "ACTION_UPDATE_PLAYBACK_OPTIONS ilə servisə intent göndərildi.")
        } catch (e: Exception) {
            Log.e(TAG, "Oxuma seçimi intent-i göndərilərkən xəta", e)
        }
    }

    private fun updateCrossfadeValueText(seconds: Int) {
        binding.crossfadeValueText.text = getString(R.string.crossfade_value_seconds, seconds)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "PlaybackOptionsBSD"
        private const val ARG_PLAY_WITH_OTHERS = "play_with_others"
        private const val ARG_GAPLESS = "gapless"
        private const val ARG_CROSSFADE = "crossfade"

        fun newInstance(
            initialPlayWithOthers: Boolean,
            initialGapless: Boolean,
            initialCrossfade: Int
        ): PlaybackOptionsBottomSheetDialogFragment {
            val fragment = PlaybackOptionsBottomSheetDialogFragment()
            val args = Bundle()
            args.putBoolean(ARG_PLAY_WITH_OTHERS, initialPlayWithOthers)
            args.putBoolean(ARG_GAPLESS, initialGapless)
            args.putInt(ARG_CROSSFADE, initialCrossfade)
            fragment.arguments = args
            Log.d(TAG, "newInstance yaradıldı: PWO=$initialPlayWithOthers, Gapless=$initialGapless, Crossfade=$initialCrossfade")
            return fragment
        }
    }
}
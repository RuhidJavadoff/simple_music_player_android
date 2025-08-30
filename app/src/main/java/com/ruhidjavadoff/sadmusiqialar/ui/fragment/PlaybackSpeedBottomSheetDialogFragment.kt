package com.ruhidjavadoff.sadmusiqialar.ui.fragment // Və ya uyğun paket

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.databinding.BottomSheetPlaybackSpeedBinding
import java.util.Locale

// Host fragmentin implement edəcəyi interfeys
interface PlaybackSpeedListener {
    fun onPlaybackSpeedSelected(speed: Float)
}

class PlaybackSpeedBottomSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetPlaybackSpeedBinding? = null
    private val binding get() = _binding!!

    private var listener: PlaybackSpeedListener? = null
    private var initialSpeed: Float = 1.0f

    companion object {
        const val TAG = "PlaybackSpeedSheet"
        private const val ARG_INITIAL_SPEED = "initial_speed"

        fun newInstance(initialSpeed: Float): PlaybackSpeedBottomSheetDialogFragment {
            val fragment = PlaybackSpeedBottomSheetDialogFragment()
            val args = Bundle()
            args.putFloat(ARG_INITIAL_SPEED, initialSpeed)
            fragment.arguments = args
            return fragment
        }
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        if (parentFragment is PlaybackSpeedListener) {
            listener = parentFragment as PlaybackSpeedListener
        } else if (context is PlaybackSpeedListener) {
            listener = context
        } else {
            Log.w(TAG, "Host fragment or context must implement PlaybackSpeedListener")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            initialSpeed = it.getFloat(ARG_INITIAL_SPEED, 1.0f)
        }
        Log.d(TAG, "onCreate: Initial speed = $initialSpeed")
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetPlaybackSpeedBinding.inflate(inflater, container, false)
        Log.d(TAG, "onCreateView")
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated")

        setupViews()
        setupListeners()
    }

    private fun setupViews() {
        val initialProgress = speedToProgress(initialSpeed)
        binding.speedSeekbar.progress = initialProgress
        updateSpeedText(initialSpeed)
        Log.d(TAG, "setupViews: Initial progress set to $initialProgress for speed $initialSpeed")
    }

    private fun setupListeners() {
        binding.speedCloseButton.setOnClickListener {
            dismiss()
        }

        binding.speedSeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val currentSpeed = progressToSpeed(progress)
                    updateSpeedText(currentSpeed) // Mətn sürüşdürmə zamanı yenilənir
                    // listener?.onPlaybackSpeedSelected(currentSpeed) // <-- BU SƏTİR BURADAN SİLİNİR/ŞƏRHƏ ALINIR
                    Log.d(TAG, "SeekBar onProgressChanged (fromUser): Progress=$progress, Displayed Speed=$currentSpeed")
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                // Hərəkət başlayanda heç nə etmirik
                Log.d(TAG, "SeekBar onStartTrackingTouch")
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val finalProgress = seekBar?.progress ?: speedToProgress(1.0f)
                val finalSpeed = progressToSpeed(finalProgress)
                // Sürət yalnız sürüşdürmə bitdikdə göndərilir
                listener?.onPlaybackSpeedSelected(finalSpeed) // <-- LİSTENER BURADA ÇAĞIRILIR
                Log.d(TAG, "SeekBar onStopTrackingTouch: Final Speed = $finalSpeed. Sent to listener.")
            }
        })
    }

    private fun progressToSpeed(progress: Int): Float {
        // Progress 0 (0.5x) -> 25 (3.0x)
        // Hər addım 0.1f sürət artımıdır. ( (3.0-0.5) / 25 = 0.1 )
        return 0.5f + (progress * 0.1f)
    }

    private fun speedToProgress(speed: Float): Int {
        // Dəqiqlik üçün yuvarlaqlaşdırma və məhdudiyyət daxilində saxlama
        return ((speed - 0.5f) / 0.1f).coerceIn(0f, 25f).toInt()
    }

    private fun updateSpeedText(speed: Float) {
        // Locale.US istifadə edirik ki, onluq nöqtə həmişə '.' olsun
        binding.txtCurrentSpeed.text = String.format(Locale.US, "%.1fx", speed)
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
        Log.d(TAG, "onDetach")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        Log.d(TAG, "onDestroyView")
    }
}
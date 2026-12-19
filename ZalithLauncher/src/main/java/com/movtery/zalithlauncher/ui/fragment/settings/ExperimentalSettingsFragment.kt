package com.movtery.zalithlauncher.ui.fragment.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.Switch
import android.widget.TextView
import android.graphics.Color
import com.movtery.anim.AnimPlayer
import com.movtery.anim.animations.Animations
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.databinding.SettingsFragmentExperimentalBinding
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.fragment.settings.wrapper.SeekBarSettingsWrapper
import com.movtery.zalithlauncher.ui.fragment.settings.wrapper.SwitchSettingsWrapper

class ExperimentalSettingsFragment :
    AbstractSettingsFragment(R.layout.settings_fragment_experimental, SettingCategory.EXPERIMENTAL) {
    private lateinit var binding: SettingsFragmentExperimentalBinding

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = SettingsFragmentExperimentalBinding.inflate(layoutInflater)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val context = requireContext()

        SwitchSettingsWrapper(
            context,
            AllSettings.dumpShaders,
            binding.dumpShadersLayout,
            binding.dumpShaders
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.bigCoreAffinity,
            binding.bigCoreAffinityLayout,
            binding.bigCoreAffinity
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.dynamicResolution,
            binding.veryonDynamicResLayout,
            binding.veryonDynamicRes
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.framePacing,
            binding.veryonFramePacingLayout,
            binding.veryonFramePacing
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.memoryPrewarm,
            binding.veryonMemoryPrewarmLayout,
            binding.veryonMemoryPrewarm
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.glBatchOptimizer,
            binding.veryonGlBatchLayout,
            binding.veryonGlBatch
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.thermalGuard,
            binding.veryonThermalLayout,
            binding.veryonThermal
        )

        val lowEndPreset = Switch(context).apply {
            text = "Low-end device preset"
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = AllSettings.dynamicResolution.getValue() &&
                AllSettings.framePacing.getValue() && AllSettings.glBatchOptimizer.getValue()
            setOnCheckedChangeListener { _, enabled ->
                val prefs = context.getSharedPreferences("veryon_performance", 0)
                if (enabled) {
                    prefs.edit()
                        .putInt("previous_resolution_ratio", AllSettings.resolutionRatio.getValue())
                        .putBoolean("previous_sustained_performance", AllSettings.sustainedPerformance.getValue())
                        .apply()
                    AllSettings.resolutionRatio.put(minOf(AllSettings.resolutionRatio.getValue(), 70)).save()
                    AllSettings.sustainedPerformance.put(true).save()
                } else {
                    AllSettings.resolutionRatio.put(prefs.getInt("previous_resolution_ratio", 100)).save()
                    AllSettings.sustainedPerformance.put(prefs.getBoolean("previous_sustained_performance", false)).save()
                }
                AllSettings.dynamicResolution.put(enabled).save()
                AllSettings.framePacing.put(enabled).save()
                AllSettings.memoryPrewarm.put(enabled).save()
                AllSettings.glBatchOptimizer.put(enabled).save()
                AllSettings.thermalGuard.put(enabled).save()
            }
        }
        (binding.root as? ViewGroup)?.let { scroll ->
            (scroll.getChildAt(0) as? ViewGroup)?.addView(lowEndPreset, 0,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            // Mali and FreeDreno (Adreno) FPS menus
            (scroll.getChildAt(0) as? ViewGroup)?.let {
                com.movtery.zalithlauncher.feature.performance.GpuBoostUi.addSections(context, it)
            }
        }

        SeekBarSettingsWrapper(
            context,
            AllSettings.tcVibrateDuration,
            binding.tcVibrateDurationLayout,
            binding.tcVibrateDurationTitle,
            binding.tcVibrateDurationSummary,
            binding.tcVibrateDurationValue,
            binding.tcVibrateDuration,
            "ms"
        )
    }

    override fun slideIn(animPlayer: AnimPlayer) {
        animPlayer.apply(AnimPlayer.Entry(binding.root, Animations.BounceInDown))
    }
}
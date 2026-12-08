package com.goziwords.nativeapp

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Collections

/**
 * 全局精细触控震动引擎：
 * 1. 支持 Android 11/12+ 硬件组合原语 (LOW_TICK / TICK / CLICK / THUD)
 * 2. 在 ColorOS / Realme UI 等未暴露原语但支持系统 O-Haptics 线性马达的设备上，
 *    优先走 View.performHapticFeedback 触发系统级微震，配合短促瞬态波形实现翻卡/确认/轻警示分层手感。
 */
class GoziHaptics(context: Context) {
    private val appCtx = context.applicationContext
    private val vibrator: Vibrator? = run {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
    private val hasVibrator = vibrator?.hasVibrator() == true
    private val hasAmplitude = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator?.hasAmplitudeControl() == true

    private var hostView: View? = null
    var enabled: Boolean = true
    var soundEnabled: Boolean = true

    private val loadedSfx = Collections.synchronizedSet(mutableSetOf<Int>())
    private val soundPool: SoundPool? = try {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(attrs)
            .build()
            .apply {
                setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) loadedSfx.add(sampleId)
                }
            }
    } catch (_: Throwable) {
        null
    }

    private val sfxTick: Int = loadRawSfx(R.raw.sfx_tick)
    private val sfxTap: Int = loadRawSfx(R.raw.sfx_tap)
    private val sfxFlip: Int = loadRawSfx(R.raw.sfx_flip)
    private val sfxSuccess: Int = loadRawSfx(R.raw.sfx_success)
    private val sfxSoftWarn: Int = loadRawSfx(R.raw.sfx_soft_warn)
    private val sfxAccent: Int = loadRawSfx(R.raw.sfx_accent)

    private fun loadRawSfx(resId: Int): Int {
        return try {
            soundPool?.load(appCtx, resId, 1) ?: 0
        } catch (_: Throwable) {
            0
        }
    }

    private fun playSfx(soundId: Int, volume: Float, rate: Float = 1.0f) {
        if (!soundEnabled || soundId == 0 || !loadedSfx.contains(soundId)) return
        try {
            soundPool?.play(soundId, volume, volume, 1, 0, rate)
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try {
            soundPool?.release()
        } catch (_: Throwable) {
        }
    }

    fun attachView(view: View) {
        hostView = view
    }

    /** 极轻刻度：滑块切换、查词点击、切组步进 */
    fun tick() {
        playSfx(sfxTick, 0.26f, 1.0f)
        if (!enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && playPrimitives(
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK to 0.42f
            )
        ) return
        val flag = HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            performView(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK, flag)
        } else {
            performView(HapticFeedbackConstants.CLOCK_TICK, flag)
        }
        if (!ok) vibrateOneShot(8L, 85)
    }

    /** 清脆轻击：主导航、顶部按钮、打开试卷/词条 */
    fun tap() {
        playSfx(sfxTap, 0.34f, 1.0f)
        if (!enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && playPrimitives(
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.58f
            )
        ) return
        val ok = performView(
            HapticFeedbackConstants.CONTEXT_CLICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
        if (!ok) vibrateOneShot(12L, 130)
    }

    /** 双拍翻卡：先轻起手、后清脆落定，模拟实体卡片翻面手感 */
    fun flip() {
        playSfx(sfxFlip, 0.32f, 1.08f)
        if (!enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasVibrator) {
            try {
                if (vibrator?.areAllPrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                        VibrationEffect.Composition.PRIMITIVE_TICK
                    ) == true
                ) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.38f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.72f, 28)
                        .compose()
                    vibrateEffect(comp)
                    return
                }
            } catch (_: Throwable) {
            }
        }
        vibrateWaveform(longArrayOf(0L, 9L, 28L, 13L), intArrayOf(0, 95, 0, 175), 14L)
    }

    /** 轻快双连振：答对、认识/太简单、核对完成 */
    fun success() {
        playSfx(sfxSuccess, 0.30f, 1.0f)
        if (!enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasVibrator) {
            try {
                if (vibrator?.areAllPrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_CLICK
                    ) == true
                ) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f, 45)
                        .compose()
                    vibrateEffect(comp)
                    return
                }
            } catch (_: Throwable) {
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            performView(HapticFeedbackConstants.CONFIRM, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
        ) return
        vibrateWaveform(longArrayOf(0L, 12L, 46L, 18L), intArrayOf(0, 140, 0, 220), 20L)
    }

    /** 柔和低沉提示：答错、不认识/有点难（不刺手） */
    fun softWarn() {
        playSfx(sfxSoftWarn, 0.28f, 1.0f)
        if (!enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && playPrimitives(
                VibrationEffect.Composition.PRIMITIVE_THUD to 0.65f
            )
        ) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            performView(HapticFeedbackConstants.REJECT, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
        ) return
        vibrateWaveform(longArrayOf(0L, 18L, 34L, 14L), intArrayOf(0, 165, 0, 110), 22L)
    }

    /** 开关/强调色拨动反馈 */
    fun accent() {
        playSfx(sfxAccent, 0.34f, 1.0f)
        if (!enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && playPrimitives(
                VibrationEffect.Composition.PRIMITIVE_TICK to 0.65f
            )
        ) return
        val flag = HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            performView(HapticFeedbackConstants.TOGGLE_ON, flag)
        } else {
            performView(HapticFeedbackConstants.KEYBOARD_TAP, flag)
        }
        if (!ok) vibrateOneShot(10L, 150)
    }

    private fun performView(constant: Int, flags: Int): Boolean {
        val v = hostView ?: return false
        return try {
            v.performHapticFeedback(constant, flags)
        } catch (_: Throwable) {
            false
        }
    }

    private fun playPrimitives(vararg items: Pair<Int, Float>): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !hasVibrator) return false
        val vib = vibrator ?: return false
        return try {
            val ids = items.map { it.first }.toIntArray()
            if (!vib.areAllPrimitivesSupported(*ids)) return false
            val builder = VibrationEffect.startComposition()
            for ((id, scale) in items) {
                builder.addPrimitive(id, scale)
            }
            vibrateEffect(builder.compose())
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun vibrateOneShot(ms: Long, amp: Int) {
        if (!hasVibrator) return
        val vib = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val eff = VibrationEffect.createOneShot(
                    ms,
                    if (hasAmplitude) amp.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                )
                vibrateEffect(eff)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        } catch (_: Throwable) {
        }
    }

    private fun vibrateWaveform(timings: LongArray, amplitudes: IntArray, legacyMs: Long) {
        if (!hasVibrator) return
        val vib = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val eff = if (hasAmplitude) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                vibrateEffect(eff)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(legacyMs)
            }
        } catch (_: Throwable) {
        }
    }

    private fun vibrateEffect(effect: VibrationEffect) {
        val vib = vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_TOUCH)
                .build()
            vib.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(effect)
        }
    }
}

val LocalGoziHaptics = staticCompositionLocalOf<GoziHaptics?> { null }

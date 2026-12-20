package com.ouac.app.voice

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import java.util.Locale

/**
 * v3.0 语音输入：用系统内置 SpeechRecognizer（RecognizerIntent）做中文语音转文字。
 * 无需额外依赖或联网 SDK，识别能力来自设备系统（离线/在线由系统决定）。
 */
class VoiceInput(private val activity: Activity) {

    /** 构造语音识别 Intent，中文优先 */
    fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
        putExtra(RecognizerIntent.EXTRA_PROMPT, "说出你的指令…")
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }

    /** 判断是否支持语音识别 */
    fun isAvailable(): Boolean = try {
        activity.packageManager.queryIntentActivities(intent(), 0).isNotEmpty()
    } catch (_: Exception) {
        false
    }

    /** 从识别结果里取第一段文字；无结果返回 null */
    fun extractText(data: Intent?): String? {
        val results = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        return results?.firstOrNull()?.takeIf { it.isNotBlank() }
    }

    fun noResult() {
        Toast.makeText(activity, "没有识别到语音，请重试", Toast.LENGTH_SHORT).show()
    }
}

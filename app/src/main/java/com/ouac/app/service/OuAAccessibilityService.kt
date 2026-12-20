package com.ouac.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.atomic.AtomicReference

/**
 * 无障碍服务：设备操控的核心通道。
 * 仅在用户主动发起任务时由 Agent 调用，不会后台自行扫描。
 */
class OuAAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* 不主动处理事件 */ }
    override fun onInterrupt() { }
    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /** 点击坐标 */
    fun click(x: Int, y: Int, onDone: ((Boolean) -> Unit)? = null) {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onDone?.invoke(true)
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                onDone?.invoke(false)
            }
        }, null)
    }

    /** 滑动 */
    fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, duration: Long = 300L, onDone: ((Boolean) -> Unit)? = null) {
        val path = Path().apply {
            moveTo(x1.toFloat(), y1.toFloat())
            lineTo(x2.toFloat(), y2.toFloat())
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) = onDone?.invoke(true).let { }
            override fun onCancelled(gestureDescription: GestureDescription?) = onDone?.invoke(false).let { }
        }, null)
    }

    /** 在焦点输入框输入文本 */
    fun inputText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findFocused(root)
            ?: findFirstEditable(root)
            ?: return false
        val args = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                text
            )
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFocused(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isFocused && node.isEditable) return node
        for (i in 0 until node.childCount) {
            findFocused(node.getChild(i) ?: continue)?.let { return it }
        }
        return null
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            findFirstEditable(node.getChild(i) ?: continue)?.let { return it }
        }
        return null
    }

    /** 读取当前屏幕文字 */
    fun readScreen(): String {
        val root = rootInActiveWindow ?: return "（无法读取当前界面，可能无障碍未授予或界面为空）"
        val sb = StringBuilder()
        collect(root, sb, 0)
        return sb.toString().ifBlank { "（当前界面没有可读取的文字）" }
    }

    private fun collect(node: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (node == null || depth > 30) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { sb.append(it).append('\n') }
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() && it != node.text?.toString() }
            ?.let { sb.append("[描述] ").append(it).append('\n') }
        for (i in 0 until node.childCount) {
            collect(node.getChild(i), sb, depth + 1)
        }
    }

    /** 启动应用 */
    fun launchApp(packageName: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        return true
    }

    fun back() = performGlobalAction(GLOBAL_ACTION_BACK)
    fun home() = performGlobalAction(GLOBAL_ACTION_HOME)

    /** 展开通知栏 */
    fun notifications() = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    /** 展开快捷设置 */
    fun quickSettings() = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
    /** 最近任务 / 多任务 */
    fun recents() = performGlobalAction(GLOBAL_ACTION_RECENTS)
    /** 锁屏（Android 9+，低版本返回 false） */
    fun lockScreen(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else false

    /** 读取当前前台应用的包名（来自无障碍窗口根节点） */
    fun foregroundPackage(): String? = rootInActiveWindow?.packageName?.toString()

    /** 屏幕文字节点查找：返回匹配文本的节点（供「按文本点击」工具使用） */
    fun findNodeByText(text: String): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        return findByText(root, text)
    }

    private fun findByText(node: AccessibilityNodeInfo?, text: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val nodeText = node.text?.toString()
        if (nodeText != null && (nodeText == text || nodeText.contains(text, ignoreCase = true))) return node
        if (node.contentDescription?.toString()?.contains(text, ignoreCase = true) == true) return node
        for (i in 0 until node.childCount) {
            findByText(node.getChild(i), text)?.let { return it }
        }
        return null
    }

    /** 点击一个节点（供「按文本点击」工具使用） */
    fun clickNode(node: AccessibilityNodeInfo): Boolean =
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)

    companion object {
        @Volatile
        var instance: OuAAccessibilityService? = null
            private set
    }
}

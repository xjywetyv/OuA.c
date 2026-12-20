package com.ouac.app.security

import com.ouac.app.device.DeviceAction
import com.ouac.app.device.RiskLevel
import com.ouac.app.util.SettingsStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 危险操作授权管理：中/高风险操作执行前暂停，等待用户在弹窗中确认。
 */
class ApprovalManager(private val store: SettingsStore) {

    data class ApprovalRequest(
        val action: DeviceAction,
        val risk: RiskLevel,
        val id: Long = System.currentTimeMillis()
    )

    private val _requests = MutableSharedFlow<ApprovalRequest>(extraBufferCapacity = 1)
    val requests = _requests.asSharedFlow()

    private var pending: CompletableDeferred<Decision>? = null

    data class Decision(val approved: Boolean, val rememberSession: Boolean)

    /**
     * 请求授权。安全操作直接放行；中/高风险挂起等待用户确认。
     */
    suspend fun authorize(action: DeviceAction, risk: RiskLevel): Boolean {
        if (risk == RiskLevel.SAFE || store.sessionAllowAll) return true

        val deferred = CompletableDeferred<Decision>()
        pending = deferred
        _requests.emit(ApprovalRequest(action, risk))

        return try {
            val decision = deferred.await()
            if (decision.rememberSession) store.sessionAllowAll = true
            decision.approved
        } finally {
            pending = null
        }
    }

    /** UI 在用户点击后调用 */
    fun resolve(decision: Decision) {
        pending?.takeIf { !it.isCompleted }?.complete(decision)
    }

    fun resetSession() {
        store.sessionAllowAll = false
    }
}

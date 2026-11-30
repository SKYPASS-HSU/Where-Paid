package com.wherepaid.app.core.notification

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 알림 접근 권한의 현재 상태를 관리한다.
 * 앱이 다시 활성화될 때 refresh()로 상태를 갱신한다.
 */
class NotificationAccessMonitor(context: Context) {

    private val appContext = context.applicationContext

    private val _enabled =
        MutableStateFlow(NotificationAccess.isGranted(appContext))

    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun refresh() {
        _enabled.value = NotificationAccess.isGranted(appContext)
    }
}
package com.wherepaid.app.feature.onboarding

import android.content.Intent

/**
 * S-01 권한 다섯 가지. 순서가 화면 순서다 (시안 4:2에 [Battery]를 더했다).
 * [Battery]는 시안 밖 추가: 삼성 등은 오래 안 쓴 앱을 재워서 결제 알림을 놓치거나 위치를 늦게 잰다.
 */
enum class PermissionKind(val title: String, val description: String) {
    NotificationAccess("알림 접근", "토스 결제 알림을 읽어서 자동으로\n기록해요"),
    Location("위치 · 항상 허용", "결제한 순간의 위치로 가게를\n찾아요"),
    Battery("배터리 사용 제한 해제", "앱이 잠들지 않아야 결제 알림을\n놓치지 않아요"),
    PostNotifications("알림 표시", "장소 확인과 리포트 도착을\n알려 드려요"),
    TossCardAlerts("토스 카드 알림", "토스 > 카드 알림 받기에서\n켜 주세요"),
}

enum class PermissionStatus {
    /** 허용됨 (초록 ✓). 토스 카드 알림은 확인할 방법이 없어서 [토스 열기]를 한 번 누르면 이 상태로 본다. */
    Granted,

    /** 아직 안 함 (번호 + [허용하기]). */
    Pending,

    /** 위치를 거절함 (시안 62:89: 노란 테두리 카드, [다시 허용] [나중에]). 위치만 이 상태가 된다. */
    Denied,
}

data class PermissionStep(val kind: PermissionKind, val number: Int, val status: PermissionStatus)

data class OnboardingUiState(val steps: List<PermissionStep>) {
    /** 거절 카드가 펼쳐지면 자리가 모자라서 위쪽 그림을 숨긴다 (시안 62:89). */
    val showIllustration: Boolean get() = steps.none { it.status == PermissionStatus.Denied }
}

/** 지금 기기의 권한 상태. [OnboardingPermissions]에서 읽는다. */
data class PermissionSnapshot(
    val notificationAccess: Boolean,
    val locationAlways: Boolean,
    val postNotifications: Boolean,
    /** 이 앱이 배터리 최적화에서 빠져 있음 (PowerManager.isIgnoringBatteryOptimizations). */
    val batteryUnrestricted: Boolean = false,
)

/**
 * @param locationDenied 이번에 위치 권한 창에서 거절했고 [나중에]를 누르지 않았음.
 * @param tossOpened [토스 열기]를 한 번이라도 누름.
 */
fun toOnboardingUiState(snapshot: PermissionSnapshot, locationDenied: Boolean, tossOpened: Boolean): OnboardingUiState {
    fun status(kind: PermissionKind): PermissionStatus = when (kind) {
        PermissionKind.NotificationAccess -> granted(snapshot.notificationAccess)
        PermissionKind.Location -> when {
            snapshot.locationAlways -> PermissionStatus.Granted
            locationDenied -> PermissionStatus.Denied
            else -> PermissionStatus.Pending
        }
        PermissionKind.Battery -> granted(snapshot.batteryUnrestricted)
        PermissionKind.PostNotifications -> granted(snapshot.postNotifications)
        PermissionKind.TossCardAlerts -> granted(tossOpened)
    }
    return OnboardingUiState(PermissionKind.entries.mapIndexed { i, kind -> PermissionStep(kind, i + 1, status(kind)) })
}

private fun granted(value: Boolean) = if (value) PermissionStatus.Granted else PermissionStatus.Pending

/**
 * 권한 확인과 설정 화면. 화면 모듈은 `core:notification`·`core:location`을 의존하지 않으므로
 * `app`이 그 모듈의 함수(NotificationAccess, LocationPermissions)로 만들어 넘긴다.
 */
class OnboardingPermissions(
    val hasNotificationAccess: () -> Boolean,
    /** 위치 권한이 하나라도 있는지 (대략적 위치 포함). */
    val hasLocationForeground: () -> Boolean,
    /** 정확한 위치 + 항상 허용. */
    val isLocationAlwaysAllowed: () -> Boolean,
    /** Android 11 이상은 "항상 허용"을 앱 설정 화면에서 골라야 한다. */
    val backgroundNeedsSettings: Boolean,
    /** 알림 접근 설정 화면. */
    val notificationAccessSettings: () -> Intent,
    /** 이 앱의 설정 화면 (권한 → 위치 → 항상 허용). */
    val appSettings: () -> Intent,
    /** 권한 상태가 바뀌었을 수 있을 때 (지도 홈 배너 모니터 새로 고침). */
    val onChanged: () -> Unit = {},
)

package com.wherepaid.app.feature.onboarding

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.annotation.SuppressLint
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.wherepaid.app.core.designsystem.component.ButtonSize
import com.wherepaid.app.core.designsystem.component.ButtonStyle
import com.wherepaid.app.core.designsystem.component.OutlinedChipButton
import com.wherepaid.app.core.designsystem.component.StatusBadge
import com.wherepaid.app.core.designsystem.component.WherePaidButton
import com.wherepaid.app.core.designsystem.theme.WherePaidShapes
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme

/**
 * S-01 온보딩 (첫 실행에만). 권한 다섯 가지를 차례로 켠다 (인계 문서 §4 요청 순서 + 배터리 사용 제한 해제).
 *
 * 저장소가 없고 상태는 권한 확인 결과뿐이라 ViewModel 없이 여기서 계산한다 ([toOnboardingUiState]는 순수 함수).
 * 설정 화면에서 돌아오면(ON_RESUME) 다시 확인한다.
 *
 * @param onStart [시작하기]. 권한을 다 켜지 않아도 누를 수 있다 (꺼진 것은 지도 홈 배너가 다시 알려 준다).
 *   호출한 쪽이 "온보딩 끝남"을 저장하고 지도 홈으로 보낸다.
 */
@Composable
fun OnboardingRoute(permissions: OnboardingPermissions, onStart: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var checks by remember { mutableIntStateOf(0) }
    var locationDenied by rememberSaveable { mutableStateOf(false) }
    var tossOpened by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        checks++
        permissions.onChanged()
        onPauseOrDispose { }
    }
    val snapshot = remember(checks) {
        PermissionSnapshot(
            notificationAccess = permissions.hasNotificationAccess(),
            locationAlways = permissions.isLocationAlwaysAllowed(),
            postNotifications = hasPostNotifications(context),
            batteryUnrestricted = isBatteryUnrestricted(context),
        )
    }
    fun recheck() {
        checks++
        permissions.onChanged()
    }

    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) locationDenied = true
        recheck()
    }
    val foregroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        when {
            result.values.none { it } -> locationDenied = true
            permissions.isLocationAlwaysAllowed() -> Unit
            // 다음 단계 "항상 허용": Android 11 이상은 앱 설정 화면, 10은 권한 창.
            permissions.backgroundNeedsSettings -> context.startSafely(permissions.appSettings())
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
        recheck()
    }
    val postNotificationsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { recheck() }

    OnboardingScreen(
        state = toOnboardingUiState(snapshot, locationDenied, tossOpened),
        onAllow = { kind ->
            when (kind) {
                PermissionKind.NotificationAccess -> context.startSafely(permissions.notificationAccessSettings())
                PermissionKind.Location ->
                    if (permissions.hasLocationForeground() && permissions.backgroundNeedsSettings) {
                        context.startSafely(permissions.appSettings())
                    } else {
                        foregroundLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                        )
                    }
                PermissionKind.Battery -> context.requestBatteryUnrestricted()
                PermissionKind.PostNotifications ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        postNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                PermissionKind.TossCardAlerts -> {
                    context.openToss()
                    tossOpened = true
                }
            }
        },
        // 한 번 거절하면 권한 창이 다시 안 뜰 수 있어서 앱 설정 화면으로 보낸다.
        onRetryLocation = {
            locationDenied = false
            context.startSafely(permissions.appSettings())
        },
        onLocationLater = { locationDenied = false },
        onStart = onStart,
        modifier = modifier,
    )
}

/** 시안 프레임: 기본 4:2, 권한 거절(위치) 62:89. */
@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onAllow: (PermissionKind) -> Unit,
    onRetryLocation: () -> Unit,
    onLocationLater: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Column(modifier.fillMaxSize().background(colors.background).systemBarsPadding()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 44.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.showIllustration) {
                Illustration()
                Spacer(Modifier.height(8.dp))
            }
            Text("결제하면 알아서\n지도에 찍어드려요", style = type.headline26, color = colors.textPrimary)
            Text("다섯 가지만 켜 두면 끝이에요", style = type.body15, color = colors.textSecondary)
            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.steps.forEach { step ->
                    if (step.status == PermissionStatus.Denied) {
                        DeniedCard(step, onRetryLocation, onLocationLater)
                    } else {
                        PermissionCard(step, onAllow = { onAllow(step.kind) })
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("결제 내역과 위치는 내 폰에만 저장돼요.", style = type.caption12, color = colors.textSecondary)
            WherePaidButton("시작하기", onClick = onStart, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** 시안 illust: 연한 주황 64 사각형 + 흰 테두리 주황 점. */
@Composable
private fun Illustration() {
    val colors = WherePaidTheme.colors
    Box(
        Modifier.size(64.dp).clip(WherePaidShapes.dialog).background(colors.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(colors.background)
                .padding(2.dp)
                .clip(CircleShape)
                .background(colors.primary),
        )
    }
}

@Composable
private fun StepMark(text: String, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color) {
    Box(Modifier.size(28.dp).clip(CircleShape).background(container), contentAlignment = Alignment.Center) {
        Text(text, style = WherePaidTheme.typography.label13, color = content)
    }
}

@Composable
private fun PermissionCard(step: PermissionStep, onAllow: () -> Unit) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    val granted = step.status == PermissionStatus.Granted
    Row(
        Modifier
            .fillMaxWidth()
            .clip(WherePaidShapes.card)
            .background(colors.surfaceMuted)
            .padding(start = 16.dp, end = 14.dp, top = 16.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (granted) {
            StepMark("✓", colors.success, colors.onPrimary)
        } else {
            StepMark("${step.number}", colors.background, colors.textSecondary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(step.kind.title, style = type.body15Strong, color = colors.textPrimary)
            Text(step.kind.description, style = type.caption12, color = colors.textSecondary)
        }
        when {
            step.kind == PermissionKind.TossCardAlerts -> OutlinedChipButton("토스 열기", onAllow)
            granted -> StatusBadge("허용됨", colors.successContainer, colors.success)
            else -> OutlinedChipButton("허용하기", onAllow)
        }
    }
}

@Composable
private fun DeniedCard(step: PermissionStep, onRetry: () -> Unit, onLater: () -> Unit) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WherePaidShapes.card)
            .background(colors.background)
            .border(BorderStroke(1.5.dp, colors.warning), WherePaidShapes.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            StepMark("!", colors.warningContainer, colors.onWarningContainer)
            Text(step.kind.title, style = type.body15Strong, color = colors.textPrimary, modifier = Modifier.weight(1f))
            StatusBadge("거절됨", colors.warningContainer, colors.onWarningContainer)
        }
        Column(Modifier.padding(start = 40.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("위치 없이도 기록은 돼요", style = type.body15Strong, color = colors.textPrimary)
            Text("대신 결제한 장소를 직접 찾아야 해요", style = type.caption13, color = colors.textSecondary)
        }
        Row(Modifier.padding(start = 40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WherePaidButton("다시 허용", onRetry, size = ButtonSize.Medium, modifier = Modifier.weight(1f))
            WherePaidButton("나중에", onLater, style = ButtonStyle.Secondary, size = ButtonSize.Medium, modifier = Modifier.weight(1f))
        }
    }
}

private fun hasPostNotifications(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun isBatteryUnrestricted(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

/**
 * 이 앱만 배터리 최적화에서 빼 달라는 시스템 창. 못 띄우면 배터리 최적화 목록 화면, 그것도 없으면 앱 설정.
 * 돌아오면(ON_RESUME) 다시 확인해서 허용됨으로 바뀐다.
 */
@SuppressLint("BatteryLife") // Play 스토어에 올리지 않는 시연용 앱이라 시스템 창으로 바로 묻는다.
private fun Context.requestBatteryUnrestricted() {
    if (startSafely(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))) return
    if (startSafely(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) return
    startSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
}

private const val TOSS_PACKAGE = "viva.republica.toss"

/** 토스 앱을 연다. 없으면 플레이 스토어의 토스 페이지. */
private fun Context.openToss() {
    val launch = packageManager.getLaunchIntentForPackage(TOSS_PACKAGE)
    if (launch != null && startSafely(launch)) return
    if (startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$TOSS_PACKAGE")))) return
    startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$TOSS_PACKAGE")))
}

private fun Context.startSafely(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}

private val previewGranted = PermissionSnapshot(notificationAccess = true, locationAlways = false, postNotifications = false)

@Preview(name = "기본 (4:2)", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun OnboardingPreview() {
    WherePaidTheme { OnboardingScreen(toOnboardingUiState(previewGranted, locationDenied = false, tossOpened = false), {}, {}, {}, {}) }
}

@Preview(name = "권한 거절 · 위치 (62:89)", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun OnboardingDeniedPreview() {
    WherePaidTheme { OnboardingScreen(toOnboardingUiState(previewGranted, locationDenied = true, tossOpened = false), {}, {}, {}, {}) }
}

package com.wherepaid.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wherepaid.app.core.designsystem.component.BottomTab
import com.wherepaid.app.core.designsystem.component.WherePaidBottomBar
import com.wherepaid.app.core.designsystem.component.WherePaidIcons
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme
import com.wherepaid.app.core.location.LocationPermissions
import com.wherepaid.app.core.notification.DebugTestNotification
import com.wherepaid.app.core.notification.NotificationAccess
import com.wherepaid.app.debug.SampleDataSeeder
import com.wherepaid.app.core.notification.NotificationPaymentSource
import com.wherepaid.app.feature.map.candidate.CandidatePickerRoute
import com.wherepaid.app.feature.map.home.MapBannerKind
import com.wherepaid.app.feature.map.home.MapHomeRoute
import com.wherepaid.app.feature.map.picker.PlacePickerMap
import com.wherepaid.app.feature.map.home.KakaoMapSurface
import com.wherepaid.app.feature.map.home.rememberKakaoMapHolder
import com.wherepaid.app.feature.map.online.OnlinePaymentsRoute
import com.wherepaid.app.feature.map.home.MapSignals
import com.wherepaid.app.feature.onboarding.OnboardingPermissions
import com.wherepaid.app.feature.onboarding.OnboardingRoute
import com.wherepaid.app.feature.placecheck.PlaceCheckRoute
import com.wherepaid.app.feature.placecheck.find.FindPlaceRoute
import com.wherepaid.app.feature.report.ReportRoute
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WherePaidTheme {
                WherePaidNav(appContainer)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 설정 화면에서 돌아오면 권한 상태를 다시 확인한다.
        appContainer.locationAccess.refresh()
        appContainer.notificationAccess.refresh()
    }
}

/** 화면 경로. 하위 화면(S-06 매장 찾기, S-07 온라인 결제, S-09 공유)은 화면을 만들 때 여기에 추가한다. */
private object Routes {
    const val ONBOARDING = "onboarding"
    const val MAP = "map"
    const val PLACE_CHECK = "place-check"
    const val REPORT = "report"

    /** S-06 매장 찾기. 탭이 아니라 하단 탭 바가 없다. */
    const val FIND_PLACE = "find-place/{transactionId}"

    /** S-07 온라인 결제. 지도 홈에서 고른 달("2026-10"). */
    const val ONLINE = "online/{month}"
    fun online(month: java.time.YearMonth) = "online/$month"
    fun findPlace(transactionId: String) = "find-place/$transactionId"
}

/** 하단 탭 (피그마 시안: 지도 / 장소 확인 / 리포트). */
private enum class TopLevelDestination(val route: String, val tab: BottomTab) {
    MAP(Routes.MAP, BottomTab("지도", WherePaidIcons.tabMap)),
    PLACE_CHECK(Routes.PLACE_CHECK, BottomTab("장소 확인", WherePaidIcons.tabPlace)),
    REPORT(Routes.REPORT, BottomTab("리포트", WherePaidIcons.tabReport)),
}

@Composable
private fun WherePaidNav(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val selectedTab = TopLevelDestination.entries.indexOfFirst { top ->
        destination?.hierarchy?.any { it.route == top.route } == true
    }
    val startDestination = remember { if (container.onboardingStore.isDone) Routes.MAP else Routes.ONBOARDING }
    // S-04 후보 고르기 시트는 지도와 장소 확인 어디서든 열리므로 화면 경로가 아니라 여기서 띄운다.
    var candidateSheetFor by rememberSaveable { mutableStateOf<String?>(null) }
    // 데이터 초기화는 탭을 옮겨도 끝까지 하도록 탭 화면이 아니라 내비게이션 쪽 코루틴에서 돌린다.
    val scope = rememberCoroutineScope()
    // 지도 엔진은 탭보다 오래 산다: 장소 확인 ↔ 지도를 오갈 때 지도가 처음부터 다시 뜨지 않게.
    val mapHolder = rememberKakaoMapHolder()
    // 하단 탭 알림 숫자: 장소 확인 = 고른 달의 장소 확인 대상 수, 리포트 = 새로 도착한 리포트(한 번 열면 사라짐)
    val needsPlaceCount by container.needsPlaceCount.collectAsStateWithLifecycle(initialValue = 0)
    val arrivedReport by container.arrivedReport.collectAsStateWithLifecycle(initialValue = null)

    Scaffold(
        // 화면이 상태 바 영역을 직접 다룬다 (지도는 상태 바 밑까지 그린다).
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (selectedTab >= 0) {
                WherePaidBottomBar(
                    tabs = TopLevelDestination.entries.map { it.tab },
                    selectedIndex = selectedTab,
                    onSelect = { navController.navigateToTab(TopLevelDestination.entries[it].route) },
                    badges = TopLevelDestination.entries.map { top ->
                        when (top) {
                            TopLevelDestination.MAP -> null
                            TopLevelDestination.PLACE_CHECK -> needsPlaceCount
                            TopLevelDestination.REPORT -> if (arrivedReport != null) 1 else null
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            // 지도는 화면들 뒤에 한 번만 놓고 지도 탭에서만 보인다 (탭을 오가도 다시 뜨지 않게)
            KakaoMapSurface(mapHolder, Modifier.fillMaxSize().padding(innerPadding))
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.padding(innerPadding),
                // 화면을 바로 바꾼다. 기본 페이드(0.7초)는 카카오맵(GL 화면)에 먹지 않아서 지도와 다음 화면이 겹쳐 보였다.
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None },
            ) {
                composable(Routes.ONBOARDING) {
                    val context = LocalContext.current
                    val permissions = remember {
                        OnboardingPermissions(
                            hasNotificationAccess = { NotificationAccess.isGranted(context) },
                            hasLocationForeground = { LocationPermissions.hasForeground(context) },
                            isLocationAlwaysAllowed = { LocationPermissions.isAlwaysAllowed(context) },
                            backgroundNeedsSettings = LocationPermissions.backgroundNeedsSettings(),
                            notificationAccessSettings = { Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                            appSettings = { LocationPermissions.appSettingsIntent(context) },
                            onChanged = {
                                container.notificationAccess.refresh()
                                container.locationAccess.refresh()
                            },
                        )
                    }
                    OnboardingRoute(permissions, onStart = {
                        container.onboardingStore.markDone()
                        navController.navigate(Routes.MAP) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                    })
                }
                composable(Routes.MAP) {
                    val context = LocalContext.current
                    val signals = remember {
                        combine(
                            container.autoRecordEnabled,
                            container.locationAlwaysAllowed,
                            container.arrivedReport,
                            container.networkMonitor.isOnline,
                        ) { autoRecord, locationAlways, report, online -> MapSignals(autoRecord, locationAlways, report, online) }
                    }
                    MapHomeRoute(
                        repository = container.transactionRepository,
                        signals = signals,
                        location = container.locationProvider,
                        resolver = container.placeResolver,
                        onOpenCandidates = { candidateSheetFor = it },
                        onChangePlace = { navController.navigate(Routes.findPlace(it)) },
                        onOpenOnline = { month -> navController.navigate(Routes.online(month)) },
                        onOpenPlaceCheck = { navController.navigateToTab(Routes.PLACE_CHECK) },
                        onBannerAction = { kind ->
                            when (kind) {
                                // 알림 접근 권한 설정 화면으로 이동
                                MapBannerKind.AutoRecordOff ->
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    )
                                // 앱 설정 화면 → 권한 → 위치 → "항상 허용"과 "정확한 위치 사용"
                                MapBannerKind.LocationNotAlways ->
                                    context.startActivity(LocationPermissions.appSettingsIntent(context))
                                MapBannerKind.ReportArrived -> navController.navigateToTab(Routes.REPORT)
                                MapBannerKind.Offline -> Unit
                            }
                        },
                        mapHolder = mapHolder,
                        selectedMonth = container.selectedMonth,
                    )
                }
                composable(Routes.PLACE_CHECK) {
                    PlaceCheckRoute(
                        repository = container.transactionRepository,
                        isOnline = container.networkMonitor.isOnline,
                        onChooseCandidate = { candidateSheetFor = it },
                        onFindPlace = { navController.navigate(Routes.findPlace(it)) },
                        onOpenMap = { navController.navigateToTab(Routes.MAP) },
                        month = container.selectedMonth,
                        modifier = Modifier.statusBarsPadding(),
                    )
                }
                composable(Routes.REPORT) {
                    ReportRoute(
                        repository = container.transactionRepository,
                        writer = container.reportWriter,
                        onSeen = container.reportArrivalStore::markSeen,
                        onOpenMap = { navController.navigateToTab(Routes.MAP) },
                        onResetData = {
                            container.reportArrivalStore.clear()
                            container.reportCache.clear()
                            scope.launch { container.transactionRepository.clearAll() }
                        },
                        modifier = Modifier.statusBarsPadding(),
                    )
                }
                composable(
                    Routes.ONLINE,
                    arguments = listOf(navArgument("month") { type = NavType.StringType }),
                ) { entry ->
                    OnlinePaymentsRoute(
                        month = java.time.YearMonth.parse(entry.arguments?.getString("month")),
                        repository = container.transactionRepository,
                        onBack = { navController.popBackStack() },
                        modifier = Modifier.statusBarsPadding(),
                    )
                }
                composable(
                    Routes.FIND_PLACE,
                    arguments = listOf(navArgument("transactionId") { type = NavType.StringType }),
                ) { entry ->
                    FindPlaceRoute(
                        transactionId = entry.arguments?.getString("transactionId").orEmpty(),
                        repository = container.transactionRepository,
                        resolver = container.placeResolver,
                        onFinished = { navController.popBackStack() },
                        modifier = Modifier.statusBarsPadding(),
                        map = { places, selectedId, onSelect, mapModifier ->
                            PlacePickerMap(places, selectedId, onSelect, mapModifier)
                        },
                    )
                }
            }

            // 개발용 임시 패널 (Debug 빌드에서만). 실제 결제 없이
            // Notification → Listener → Parser → PaymentSource 흐름을 확인한다.
            if (BuildConfig.DEBUG) {
                DebugNotificationPanel(
                    onAddSampleData = { SampleDataSeeder.seed(container.transactionRepository) },
                    modifier = Modifier
                        // 지도 위 검색 칸·카드, 아래 범례·칩을 가리지 않는 왼쪽 가운데
                        .align(Alignment.CenterStart)
                        .padding(start = 8.dp),
                )
            }
        }
    }

    candidateSheetFor?.let { id ->
        CandidatePickerRoute(
            transactionId = id,
            repository = container.transactionRepository,
            onDismiss = { candidateSheetFor = null },
        )
    }
}

/**
 * 실제 토스 결제 없이 알림 파싱 흐름을 확인하기 위한 개발용 패널.
 *
 * 가짜 Notification
 * → PaymentNotificationListener
 * → TossNotificationParser
 * → NotificationPaymentSource
 */
@Composable
private fun DebugNotificationPanel(
    onAddSampleData: suspend () -> Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var expanded by rememberSaveable {
        mutableStateOf(false)
    }

    var lastResult by remember {
        mutableStateOf("아직 수신 없음")
    }

    var hasNotificationAccess by remember {
        mutableStateOf(
            NotificationAccess.isGranted(context)
        )
    }

    // PaymentSource 수신 결과 확인
    LaunchedEffect(Unit) {
        NotificationPaymentSource.debugPayments.collectLatest { payment ->
            lastResult =
                "${payment.kind} / " +
                        "${payment.amount}원 / " +
                        (payment.merchant ?: "-")
        }
    }

    // 알림 접근 설정 화면에서 돌아오면 권한 상태 다시 확인
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    hasNotificationAccess =
                        NotificationAccess.isGranted(context)
                }
            }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Android 13 이상 알림 권한
    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            // 허용 후 테스트 버튼을 다시 누르면 됨
        }

    fun sendNotification(
        action: () -> Unit,
    ) {
        val needsPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED

        if (needsPermission) {
            notificationPermissionLauncher.launch(
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            action()
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
    ) {
        // DEV를 눌렀을 때만 펼쳐짐 (버튼 위로)
        AnimatedVisibility(
            visible = expanded
        ) {
            Card(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .width(190.dp),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement =
                        Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "DEBUG",
                        style =
                            MaterialTheme.typography.titleSmall,
                    )

                    Text(
                        text = lastResult,
                        style =
                            MaterialTheme.typography.bodySmall,
                    )

                    Text(
                        text =
                            if (hasNotificationAccess) {
                                "알림 접근: 허용됨"
                            } else {
                                "알림 접근: 필요"
                            },
                        style =
                            MaterialTheme.typography.bodySmall,
                    )

                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("알림 접근 설정")
                    }

                    OutlinedButton(
                        onClick = {
                            sendNotification {
                                DebugTestNotification
                                    .sendPayment(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("가짜 결제")
                    }

                    OutlinedButton(
                        onClick = {
                            sendNotification {
                                DebugTestNotification
                                    .sendCancel(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("가짜 취소")
                    }

                    OutlinedButton(
                        onClick = {
                            sendNotification {
                                DebugTestNotification
                                    .sendFailed(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("가짜 실패")
                    }

                    OutlinedButton(
                        onClick = {
                            sendNotification {
                                DebugTestNotification
                                    .sendPoint(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("가짜 포인트")
                    }

                    // 시연용 샘플 결제(2026년 10·11월)를 이 기기 저장소에 넣는다. 여러 번 눌러도 한 번만 들어간다.
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val added = onAddSampleData()
                                lastResult = "샘플 데이터 ${added}건 추가 (10·11월)"
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("샘플 데이터 넣기")
                    }
                }
            }
        }

        // 평소에는 이것만 보임. 작고 반투명하게.
        SmallFloatingActionButton(
            onClick = {
                expanded = !expanded
            },
            modifier = Modifier.alpha(if (expanded) 1f else 0.6f),
        ) {
            Text(
                if (expanded) "닫기" else "DEV",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

/**
 * 탭을 오갈 때 백스택이 쌓이지 않게 하고 각 탭의 상태를 유지한다.
 * 그래프의 시작 화면은 첫 실행 때 온보딩이라, 항상 지도 홈을 기준으로 정리한다.
 */
private fun NavHostController.navigateToTab(route: String) = navigate(route) {
    popUpTo(Routes.MAP) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

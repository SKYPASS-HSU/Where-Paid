package com.wherepaid.app

import android.app.Application
import android.content.Context
import com.wherepaid.app.core.data.createTransactionRepository
import com.wherepaid.app.core.location.FusedLocationProvider
import com.wherepaid.app.core.location.LocationAccessMonitor
import com.wherepaid.app.core.model.KOREA_ZONE
import com.wherepaid.app.core.model.yearMonthOf
import com.wherepaid.app.core.model.LocationProvider
import com.wherepaid.app.core.model.PaymentSource
import com.wherepaid.app.core.model.PlaceResolver
import com.wherepaid.app.core.model.ReportArrival
import com.wherepaid.app.core.model.ReportWriter
import com.wherepaid.app.core.model.Transaction
import com.wherepaid.app.core.model.TransactionRepository
import com.wherepaid.app.core.notification.NotificationPaymentSource
import com.wherepaid.app.core.notification.NotificationAccessMonitor
import com.wherepaid.app.core.model.fake.FakePlaceResolver
import com.wherepaid.app.core.model.fake.FakeReportWriter
import com.wherepaid.app.core.model.fake.FakeTransactionRepository
import com.wherepaid.app.core.model.fake.SampleData
import com.wherepaid.app.core.place.MerchantNames
import com.wherepaid.app.core.place.createPlaceResolver
import com.wherepaid.app.core.report.CachingReportWriter
import com.wherepaid.app.core.report.SharedPreferencesReportCache
import com.wherepaid.app.core.report.createReportWriter
import com.wherepaid.app.feature.map.home.initKakaoMap
import com.wherepaid.app.pipeline.PaymentPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.YearMonth

class WherePaidApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // 카카오맵 SDK는 Application에서 한 번 초기화한다 (공식 문서 권장). 키가 없으면 지도 자리에 안내가 나온다.
        initKakaoMap(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
        // 알림 리스너도 이 프로세스에서 돌아서, 앱 화면이 꺼져 있어도 결제 알림이 오면 여기서 처리된다.
        container.paymentPipeline.start(appScope)
    }

    /** 앱 프로세스가 살아 있는 동안 도는 작업 (결제 파이프라인). 한 작업이 실패해도 다른 작업은 계속된다. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

val Context.appContainer: AppContainer get() = (applicationContext as WherePaidApp).container

/**
 * 수동 의존성 주입. 인터페이스마다 어떤 구현을 쓸지 여기 한 곳에서 정한다.
 * 실제 구현이 생기면 해당 줄의 가짜 구현을 바꿔 끼운다.
 */
class AppContainer(context: Context) {
    /**
     * 가짜 데이터 모드의 샘플: 이번 달 + 지난달. 리포트 탭(S-08)은 지난달을 보여 주므로 지난달에도 결제가 있어야 시연할 수 있다.
     * 두 달 샘플의 id가 겹치지 않게 지난달 것에 접두어를 붙인다.
     */
    private fun fakeSample(): List<Transaction> {
        val thisMonth = YearMonth.now(KOREA_ZONE)
        return SampleData.transactions(thisMonth) +
            SampleData.transactions(thisMonth.minusMonths(1)).map { it.copy(id = "last-month-${it.id}") }
    }

    /** local.properties의 wherepaid.useFakeData (기본 true). */
    val usesFakeData: Boolean = BuildConfig.USE_FAKE_DATA

    val transactionRepository: TransactionRepository by lazy {
        if (usesFakeData) FakeTransactionRepository(fakeSample()) else createTransactionRepository(context)
    }

    /** 첫 실행 온보딩을 끝냈는지. 기기에만 저장하는 작은 설정값이라 SharedPreferences로 둔다. */
    val onboardingStore = OnboardingStore(context)

    /** 인터넷 연결 여부 (오프라인 안내, 매칭 대기 재검색). */
    val networkMonitor = NetworkMonitor(context)

    // --- 지도 홈 배너 입력값 (분석서 NFR-04, UC-01 5a, FR-04). 아직 만들 사람이 없어 가짜 값이다. ---

    /** 알림 접근 권한 상태를 관리한다. */
    val notificationAccess = NotificationAccessMonitor(context)

    /** false면 "자동 기록이 꺼져 있어요" 배너를 표시한다. */
    val autoRecordEnabled: Flow<Boolean> = notificationAccess.enabled

    /** 위치 권한이 "정확한 위치 + 항상 허용"인지. MainActivity.onResume에서 다시 확인한다. */
    val locationAccess = LocationAccessMonitor(context)

    /** false면 "위치를 항상 허용해 주세요" 배너. */
    val locationAlwaysAllowed: Flow<Boolean> = locationAccess.alwaysAllowed

    /**
     * 지도 홈에서 고른 달 (기본 이번 달). 장소 확인 탭과 하단 탭 숫자도 이 달 기준이라 앱 전체가 같이 쓴다.
     * 앱을 다시 켜면 이번 달로 돌아간다.
     */
    val selectedMonth = MutableStateFlow(YearMonth.now(KOREA_ZONE))

    /** 하단 [장소 확인] 탭 숫자: 고른 달의 장소 확인 대상 수. 하나씩 정하면 줄어든다. */
    val needsPlaceCount: Flow<Int> by lazy {
        combine(selectedMonth, transactionRepository.observeNeedsPlace()) { month, list ->
            list.count { yearMonthOf(it.paidAt) == month }
        }
    }

    /** 마지막으로 본 리포트의 달. 리포트 화면(S-08)을 열면 markSeen을 부른다. */
    val reportArrivalStore = ReportArrivalStore(context)

    /** 새로 도착한 월간 리포트의 달. 있으면 지도 홈에 "○월 리포트가 도착했어요" 배너 (FR-04). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val arrivedReport: Flow<YearMonth?> by lazy {
        reportArrivalStore.lastSeen.flatMapLatest { lastSeen ->
            val thisMonth = YearMonth.now(KOREA_ZONE)
            transactionRepository.observeMonth(thisMonth.minusMonths(1)).map { lastMonth ->
                ReportArrival.arrivedMonth(thisMonth, lastMonth.isNotEmpty(), lastSeen)
            }
        }
    }

    /** 실제 토스 결제·취소 알림을 전달한다. */
    val paymentSource: PaymentSource by lazy {
        NotificationPaymentSource
    }

    /** 결제 알림마다 위치 1회 측정 (고정확도, 캐시 금지, 10초). 가짜 데이터 모드와 상관없이 실제 측정한다. */
    val locationProvider: LocationProvider by lazy { FusedLocationProvider(context) }

    /** local.properties의 kakao.restApiKey가 있으면 카카오 로컬 API, 없으면 샘플 장소에서 찾는 가짜. */
    val placeResolver: PlaceResolver by lazy { createPlaceResolver() ?: FakePlaceResolver() }

    /** local.properties의 wherepaid.relayUrl이 있으면 LLM 중계 서버, 없으면 가짜 칭호·요약. */
    /** 같은 달·같은 집계면 처음 받은 칭호를 계속 쓴다 (부를 때마다 칭호가 바뀌지 않게). */
    val reportWriter: ReportWriter by lazy { CachingReportWriter(createReportWriter() ?: FakeReportWriter(), reportCache) }

    /** 받은 칭호·요약. [데이터 초기화] 때 함께 지운다. */
    val reportCache = SharedPreferencesReportCache(context)

    /**
     * 결제 알림 → 위치 1회 측정 → 저장 → 장소 판정 (분석서 FR-02 판정 순서표), 인터넷이 돌아오면 매칭 대기 재검색.
     * 알림 대기열은 한 곳에서만 받아야 해서 [WherePaidApp.onCreate]에서 한 번만 시작한다.
     */
    val paymentPipeline: PaymentPipeline by lazy {
        PaymentPipeline(
            source = paymentSource,
            location = locationProvider,
            repository = transactionRepository,
            resolver = placeResolver,
            isPaymentGateway = MerchantNames::isPaymentGateway,
            isOnline = networkMonitor.isOnline,
        )
    }
}

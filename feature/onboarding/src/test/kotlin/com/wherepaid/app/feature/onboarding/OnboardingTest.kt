package com.wherepaid.app.feature.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    private val none = PermissionSnapshot(notificationAccess = false, locationAlways = false, postNotifications = false)

    private fun OnboardingUiState.status(kind: PermissionKind) = steps.first { it.kind == kind }.status

    @Test
    fun `네 가지를 시안 순서대로 번호를 붙인다`() {
        val state = toOnboardingUiState(none, locationDenied = false, tossOpened = false)
        assertEquals(PermissionKind.entries.toList(), state.steps.map { it.kind })
        assertEquals(listOf(1, 2, 3, 4), state.steps.map { it.number })
        assertTrue(state.steps.all { it.status == PermissionStatus.Pending })
        assertTrue(state.showIllustration)
    }

    @Test
    fun `허용한 것은 허용됨`() {
        val state = toOnboardingUiState(
            PermissionSnapshot(notificationAccess = true, locationAlways = true, postNotifications = true),
            locationDenied = false,
            tossOpened = true,
        )
        assertTrue(state.steps.all { it.status == PermissionStatus.Granted })
    }

    @Test
    fun `위치를 거절하면 거절 카드, 그림은 숨긴다`() {
        val state = toOnboardingUiState(none.copy(notificationAccess = true), locationDenied = true, tossOpened = false)
        assertEquals(PermissionStatus.Denied, state.status(PermissionKind.Location))
        assertEquals(PermissionStatus.Granted, state.status(PermissionKind.NotificationAccess))
        assertFalse(state.showIllustration)
    }

    @Test
    fun `설정에서 항상 허용을 켜고 돌아오면 거절보다 허용이 먼저`() {
        val state = toOnboardingUiState(none.copy(locationAlways = true), locationDenied = true, tossOpened = false)
        assertEquals(PermissionStatus.Granted, state.status(PermissionKind.Location))
        assertTrue(state.showIllustration)
    }
}

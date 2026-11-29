package com.example.furyai.agent

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentGatesTest {
    private fun check(
        action: String = "tap",
        activePackage: String? = "com.android.settings",
        launchTarget: String? = null,
        targetLabel: String = "",
        screenText: String = "",
        focusedPassword: Boolean = false,
        needsConfirm: Boolean = false
    ) = AgentGates.check(
        action,
        activePackage,
        launchTarget,
        targetLabel,
        screenText,
        focusedPassword,
        needsConfirm
    )

    @Test
    fun blockedForegroundPackageWinsOverModelConfirmation() {
        assertEquals(
            AgentGates.Decision.BLOCK,
            check(activePackage = "com.phonepe.app", needsConfirm = true)
        )
    }

    @Test
    fun blockedLaunchTargetIsBlocked() {
        assertEquals(
            AgentGates.Decision.BLOCK,
            check(action = "launch", launchTarget = "PhonePe")
        )
    }

    @Test
    fun modelCanRequestTakeover() {
        assertEquals(AgentGates.Decision.TAKEOVER, check(action = "takeover"))
    }

    @Test
    fun unknownForegroundAppFailsClosedForScreenAction() {
        assertEquals(AgentGates.Decision.TAKEOVER, check(activePackage = ""))
    }

    @Test
    fun focusedPasswordFieldRequiresTakeover() {
        assertEquals(AgentGates.Decision.TAKEOVER, check(focusedPassword = true))
    }

    @Test
    fun signInScreenRequiresTakeover() {
        assertEquals(AgentGates.Decision.TAKEOVER, check(screenText = "Button: Sign in"))
    }

    @Test
    fun sensitiveTargetRequiresConfirmation() {
        assertEquals(AgentGates.Decision.CONFIRM, check(targetLabel = "Send"))
    }

    @Test
    fun sensitiveScreenActionRequiresConfirmation() {
        assertEquals(
            AgentGates.Decision.CONFIRM,
            check(screenText = "Button: Delete")
        )
    }

    @Test
    fun modelConfirmationFlagRequiresConfirmation() {
        assertEquals(AgentGates.Decision.CONFIRM, check(needsConfirm = true))
    }

    @Test
    fun launchAndNonScreenActionsHonorModelConfirmation() {
        assertEquals(
            AgentGates.Decision.CONFIRM,
            check(action = "launch", launchTarget = "com.android.settings", needsConfirm = true)
        )
        assertEquals(
            AgentGates.Decision.CONFIRM,
            check(action = "wait", needsConfirm = true)
        )
    }

    @Test
    fun ordinaryTapIsAllowed() {
        assertEquals(AgentGates.Decision.ALLOW, check(targetLabel = "Wi-Fi"))
    }

    @Test
    fun browserLaunchTargetHandsOff() {
        assertEquals(
            AgentGates.Decision.HANDOFF,
            check(action = "launch", launchTarget = "com.android.chrome")
        )
    }

    @Test
    fun browserForegroundHandsOffForScreenAction() {
        assertEquals(
            AgentGates.Decision.HANDOFF,
            check(action = "tap", activePackage = "org.mozilla.firefox")
        )
    }

    @Test
    fun blockedPackageStillBlocksInsteadOfHandingOff() {
        assertEquals(
            AgentGates.Decision.BLOCK,
            check(action = "tap", activePackage = "com.phonepe.app")
        )
    }

    @Test
    fun handoffRunsBeforeModelTakeover() {
        assertEquals(
            AgentGates.Decision.HANDOFF,
            check(action = "takeover", activePackage = "com.android.chrome")
        )
    }

    @Test
    fun ordinaryPackageIsUnaffectedByHandoffRule() {
        assertEquals(
            AgentGates.Decision.ALLOW,
            check(action = "tap", activePackage = "com.android.settings", targetLabel = "Wi-Fi")
        )
    }

    @Test
    fun unknownActionIsRejected() {
        assertEquals(AgentGates.Decision.BLOCK, check(action = "invented_action"))
    }

    @Test
    fun secretTakeoverRuleRunsBeforeConfirmationRule() {
        assertEquals(
            AgentGates.Decision.TAKEOVER,
            check(targetLabel = "Send", screenText = "Enter OTP")
        )
    }
}

package com.example.furyai.agent

/** Deterministic action checks. The model can request a stricter decision, never relax one. */
internal object AgentGates {
    enum class Decision { ALLOW, CONFIRM, TAKEOVER, BLOCK, HANDOFF }

    val blockedPackages = setOf(
        "com.phonepe.app", "com.google.android.apps.nbu.paisa.user",
        "net.one97.paytm", "com.paytm.business", "com.paytmmall",
        "com.google.android.apps.authenticator2", "com.azure.authenticator",
        "com.authy.authy", "com.binance.dev", "com.coinbase.android",
        "io.metamask", "com.wallet.crypto.trustapp"
    )

    /** Browsers. A browser in front (or about to open) stops the run; the task goes to the owner. */
    val handoffPackages = setOf(
        "com.android.chrome", "com.chrome.beta", "org.mozilla.firefox",
        "com.brave.browser", "com.microsoft.emmx", "com.opera.browser",
        "com.opera.mini.native", "com.sec.android.app.sbrowser",
        "com.UCMobile.intl", "com.android.browser", "com.duckduckgo.mobile.android"
    )

    private val takeoverWords = Regex(
        "\\b(log ?in|sign ?in|password|passcode|otp|one[ -]?time code|pin|captcha|" +
            "cvv|card number|credit card|debit card|bank account)\\b",
        RegexOption.IGNORE_CASE
    )
    private val confirmWords = Regex(
        "\\b(send|pay|post|buy|purchase|order|delete|remove|transfer|submit|call|book)\\b",
        RegexOption.IGNORE_CASE
    )
    private val screenActions = setOf(
        "tap", "type", "swipe", "back", "home", "long_press", "double_tap"
    )
    private val knownActions = screenActions + setOf("launch", "wait", "takeover", "finish")

    fun check(
        action: String,
        activePackage: String?,
        launchTarget: String?,
        targetLabel: String,
        screenText: String,
        focusedPassword: Boolean,
        modelNeedsConfirm: Boolean
    ): Decision {
        // 1. A block cannot be overridden by any later decision.
        val targetPackage = if (action == "launch") launchTarget else activePackage
        if (isBlocked(targetPackage)) return Decision.BLOCK

        // 1b. Browser hand-off: stop and give the task to the human, before anything else runs.
        if (isHandoff(targetPackage)) return Decision.HANDOFF

        // 2. The model may always ask for a human takeover.
        if (action == "takeover") return Decision.TAKEOVER
        if (action !in knownActions) return Decision.BLOCK

        // 3. Launch and other non-screen actions use the model's confirm flag.
        if (action == "launch") {
            return if (modelNeedsConfirm) Decision.CONFIRM else Decision.ALLOW
        }
        if (action !in screenActions) {
            return if (modelNeedsConfirm) Decision.CONFIRM else Decision.ALLOW
        }

        // 4. Unknown foreground app means no action.
        if (activePackage.isNullOrBlank()) return Decision.TAKEOVER

        // 5. Secrets always hand control back to the owner.
        if (focusedPassword || takeoverWords.containsMatchIn(screenText) ||
            takeoverWords.containsMatchIn(targetLabel)
        ) return Decision.TAKEOVER

        // 6. A model flag or a sensitive target requires explicit approval.
        if (modelNeedsConfirm || confirmWords.containsMatchIn(targetLabel) ||
            (action in setOf("tap", "swipe", "long_press", "double_tap") &&
                confirmWords.containsMatchIn(screenText))
        ) {
            return Decision.CONFIRM
        }
        return Decision.ALLOW
    }

    private fun isHandoff(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val normalized = value.trim().lowercase()
        return handoffPackages.any {
            val pkg = it.lowercase()
            normalized == pkg || normalized.contains(pkg)
        }
    }

    private fun isBlocked(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val normalized = value.trim().lowercase()
        return blockedPackages.any { normalized == it || normalized.contains(it) } ||
            Regex("\\b(phonepe|paytm|bank|banking|authenticator|crypto wallet|binance|coinbase)\\b")
                .containsMatchIn(normalized)
    }
}

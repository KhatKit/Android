package heizige.kk.khatkit.app.navigation

internal enum class StartupAction { WAIT, SHOW_GREETING, DELIVER_PENDING }

/** A restored stack or an external intent must not bypass consent. Replay is evaluated once per launch. */
internal fun startupAction(
    loading: Boolean,
    consentCompleted: Boolean,
    replayRequested: Boolean,
    greetingHandled: Boolean,
    greetingVisible: Boolean,
    hasPending: Boolean,
): StartupAction = when {
    loading -> StartupAction.WAIT
    !consentCompleted || (replayRequested && !greetingHandled) ->
        if (greetingVisible) StartupAction.WAIT else StartupAction.SHOW_GREETING
    greetingVisible -> StartupAction.WAIT
    hasPending -> StartupAction.DELIVER_PENDING
    else -> StartupAction.WAIT
}

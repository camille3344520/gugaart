package com.gugugaga.app.nav

import com.gugugaga.app.session.SessionStatus
import com.gugugaga.app.ui.sessionInFlux













sealed interface AuthStep {

    data object Hold : AuthStep


    data object Stay : AuthStep


    data class ToDiscover(val remember: String) : AuthStep


    data class LeaveLogin(val path: String) : AuthStep


    data class ResumeLink(val path: String) : AuthStep
}






fun authStep(
    route: Route,
    path: String,
    status: SessionStatus,
    signedIn: Boolean,
    discover: Boolean,
    returnTo: String?,
    heldLink: String?,
): AuthStep {

    if (sessionInFlux(status, signedIn)) return AuthStep.Hold
    if (route is Route.Login) {
        return if (signedIn && !route.switch) AuthStep.LeaveLogin(safeReturnPath(returnTo)) else AuthStep.Stay
    }
    if (!signedIn && !discover) return AuthStep.ToDiscover(remember = path)

    if (signedIn && heldLink != null && path != heldLink) return AuthStep.ResumeLink(heldLink)
    return AuthStep.Stay
}






fun holdLaunchLink(path: String): String? {
    if (path.isEmpty() || path == "/") return null
    if (isDiscoverPath(path) || path.startsWith("/login")) return null
    if (path == "/servers" || path.startsWith("/servers/") || path.startsWith("/servers?")) return null
    return path
}
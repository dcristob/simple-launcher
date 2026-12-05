package io.github.simplelauncher.gestures

/** What each gesture does: the user's choice, or the gesture's default. */
data class GestureBindings(val overrides: Map<Gesture, LauncherAction> = emptyMap()) {

    operator fun get(gesture: Gesture): LauncherAction = overrides[gesture] ?: gesture.default

    companion object {
        val DEFAULT = GestureBindings()

        /** Stored tokens that don't decode (e.g. from a newer version) are ignored: the default applies. */
        fun fromTokens(tokens: Map<Gesture, String?>): GestureBindings =
            GestureBindings(tokens.mapNotNull { (g, t) -> ActionCodec.decode(t)?.let { g to it } }.toMap())
    }
}

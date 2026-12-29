package com.orbitstrike.game

internal object PushPolicy {
    const val ID = 17
    const val PACKAGE = "com.orbitstrike.game"
    private const val BASE = "https://ads.24test.kz/api/v1/push/mobile/"
    private val actions = setOf("config", "register", "refresh", "status", "unregister")

    fun url(action: String): String {
        require(action in actions)
        return BASE + action
    }

    fun shouldAsk(sdk: Int, granted: Boolean, asked: Boolean, wanted: Boolean) =
        sdk >= 33 && !granted && !asked && wanted

    fun supported(pkg: String, keyPresent: Boolean, firebaseReady: Boolean) =
        pkg == PACKAGE && keyPresent && firebaseReady
}

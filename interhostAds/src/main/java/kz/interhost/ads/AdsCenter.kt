package kz.interhost.ads

import android.app.Application
import kz.interhost.ads.core.Interhost

object AdsCenter {
    @JvmStatic fun start(app: Application) {
        val debug = (app.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        require(app.packageName == "com.orbitstrike.game" ||
            (debug && app.packageName.startsWith("com.orbitstrike.game.test")))
        Interhost.pin("4a50c04c02638c57", "sjPmcNAcpGbdkDh00ndX1ik7veE7CP+Z4dSvG832xfw=")
        Interhost.initialize(app, "game", "https://ads.24test.kz/api/v1/")
    }
}

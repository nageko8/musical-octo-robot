package app.yoinks

import android.app.Application
import android.content.Context

class YoinksApplication : Application() {
    lateinit var controller: YoinksController
        private set

    override fun onCreate() {
        super.onCreate()
        val prefs = Prefs(this)
        controller = YoinksController(this, YtDlpEngine(this, prefs), prefs)
        controller.warmUp()
    }
}

val Context.yoinks: YoinksController
    get() = (applicationContext as YoinksApplication).controller

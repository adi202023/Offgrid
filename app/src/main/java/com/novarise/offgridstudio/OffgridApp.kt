package com.novarise.offgridstudio

import android.app.Application
import com.novarise.offgridstudio.data.Store
import com.novarise.offgridstudio.platform.Reminders

class OffgridApp : Application() {
    lateinit var store: Store
        private set

    override fun onCreate() {
        super.onCreate()
        com.novarise.offgridstudio.platform.Bundled.init(this)
        com.novarise.offgridstudio.i18n.I18n.load(this)
        store = Store(this)
        Reminders.createChannel(this)
    }
}

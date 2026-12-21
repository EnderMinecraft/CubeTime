package com.enderdev.cubetime

import android.app.Application
import com.enderdev.cubetime.data.CubeTimeDatabase
import com.enderdev.cubetime.data.SettingsStore

class CubeTimeApp : Application() {
    val database: CubeTimeDatabase by lazy { CubeTimeDatabase.getInstance(this) }
    val settingsStore: SettingsStore by lazy { SettingsStore(this) }
}

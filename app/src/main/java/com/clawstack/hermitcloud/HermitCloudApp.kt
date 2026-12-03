package com.clawstack.hermitcloud

import android.app.Application
import android.util.Log
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.di.DefaultAppContainer

class HermitCloudApp : Application() {

    val container: AppContainer by lazy {
        DefaultAppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()
        if (!isRobolectric()) {
            try {
                System.loadLibrary("sqlcipher")
            } catch (t: Throwable) {
                Log.w("HermitCloudApp", "SQLCipher native preload skipped: ${t.message}")
            }
        }
    }

    private fun isRobolectric(): Boolean {
        return try {
            Class.forName("org.robolectric.Robolectric") != null
        } catch (_: Throwable) {
            false
        }
    }
}

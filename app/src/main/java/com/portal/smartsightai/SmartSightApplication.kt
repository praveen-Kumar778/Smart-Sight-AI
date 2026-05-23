package com.portal.smartsightai

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SmartSightApplication : Application() {
    override fun onCreate() {
        super.onCreate()
    }
}
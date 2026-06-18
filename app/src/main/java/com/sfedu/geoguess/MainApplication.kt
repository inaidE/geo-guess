package com.sfedu.geoguess

import android.app.Application
import com.yandex.mapkit.MapKitFactory

class MainApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MapKitFactory.setApiKey("974543e0-a824-413d-897f-f390c85c31e7")
        MapKitFactory.initialize(this)
    }
}
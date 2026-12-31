package com.zahira.launcher

import android.app.Application
import android.content.Context
import android.content.ComponentCallbacks2
import com.zahira.launcher.data.PerformanceProfile
import com.zahira.launcher.data.AppRepository
import com.zahira.launcher.data.PrefsRepository
import com.zahira.launcher.data.WeatherRepository

class ZahiraApp : Application() {
    val prefs by lazy { PrefsRepository(this) }
    val performanceProfile by lazy { PerformanceProfile.detect(this) }
    private val repository = lazy { AppRepository(this, performanceProfile) }
    val appRepository by repository

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (repository.isInitialized() && (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)) appRepository.trimArtwork()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (repository.isInitialized()) appRepository.trimArtwork()
    }
    val weatherRepository by lazy { WeatherRepository() }
}

val Context.zahira: ZahiraApp
    get() = applicationContext as ZahiraApp

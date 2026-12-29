package com.zahira.launcher

import android.app.Application
import android.content.Context
import com.zahira.launcher.data.AppRepository
import com.zahira.launcher.data.PrefsRepository
import com.zahira.launcher.data.WeatherRepository

class ZahiraApp : Application() {
    val prefs by lazy { PrefsRepository(this) }
    val appRepository by lazy { AppRepository(this) }
    val weatherRepository by lazy { WeatherRepository() }
}

val Context.zahira: ZahiraApp
    get() = applicationContext as ZahiraApp

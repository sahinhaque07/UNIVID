package com.univid.app

import android.app.Application
import com.univid.app.data.AppSettings
import com.univid.app.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        startKoin { androidContext(this@App); modules(appModule) }
    }
}
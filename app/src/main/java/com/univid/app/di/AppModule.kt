package com.univid.app.di

import androidx.room.Room
import com.univid.app.data.*
import com.univid.app.domain.*
import com.univid.app.ui.HomeViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    single { Room.databaseBuilder(androidContext(), AppDatabase::class.java, "univid.db").build() }
    single { get<AppDatabase>().downloadDao() }
    single<DownloadRepository>(createdAtStart = true) { DownloadRepositoryImpl(androidContext(), get()) }
    single { DownloadTracker() }
    viewModel { HomeViewModel(get(), get()) }
}

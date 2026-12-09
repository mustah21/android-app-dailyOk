package com.example.dailyok

import android.content.Context
import com.example.dailyok.data.repository.DataStoreActivityRepository
import com.example.dailyok.data.repository.activityDataStore
import com.example.dailyok.domain.interfaces.ActivityRepository
import com.example.dailyok.domain.interfaces.ActivitySource
import com.example.dailyok.domain.useCase.SyncLastActivity
import com.example.dailyok.platform.check.ActivityTracker
import com.example.dailyok.platform.usage.UsageActivitySource

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val activitySource: ActivitySource = UsageActivitySource(appContext)
    val activityRepository: ActivityRepository =
        DataStoreActivityRepository(appContext.activityDataStore)
    val syncLastActivity = SyncLastActivity(
        source = activitySource,
        repo = activityRepository,
        onNewActivity = { ActivityTracker.record(appContext, "app usage") },
    )
}
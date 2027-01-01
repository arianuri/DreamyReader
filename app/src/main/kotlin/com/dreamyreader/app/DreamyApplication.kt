package com.dreamyreader.app

import android.app.Application
import com.dreamyreader.app.data.DreamyRepository
import com.dreamyreader.app.data.LibraryUpdateWorker
import com.dreamyreader.app.data.LocalStore
import com.dreamyreader.app.data.UpdateNotificationHelper
import com.dreamyreader.app.extensions.SourceRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(context: Application) {
    val sourceRegistry = SourceRegistry.defaultRegistry(cacheDir = context.cacheDir)
    val localStore = LocalStore(context)
    val repository = DreamyRepository(sourceRegistry, localStore)
}

class DreamyApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        UpdateNotificationHelper.ensureChannel(this)
        appScope.launch {
            container.repository.ensureInitialized()
            val settings = container.repository.settingsFlow.first()
            LibraryUpdateWorker.schedule(this@DreamyApplication, settings)
        }
    }
}

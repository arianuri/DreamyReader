package com.dreamyreader.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dreamyreader.app.data.UpdateNotificationHelper
import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID

class MainActivity : ComponentActivity() {
    private var pendingSlug by mutableStateOf<String?>(null)
    private var pendingSourceId by mutableStateOf(DEFAULT_SOURCE_ID)
    private var pendingOpenUpdates by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        enableEdgeToEdge()
        val repository = (application as DreamyApplication).container.repository
        setContent {
            DreamyReaderApp(
                repository = repository,
                initialNovelSlug = pendingSlug,
                initialSourceId = pendingSourceId,
                initialOpenUpdates = pendingOpenUpdates,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val extraSlug = intent.getStringExtra(UpdateNotificationHelper.EXTRA_NOVEL_SLUG)
        if (!extraSlug.isNullOrBlank()) {
            pendingSourceId = intent.getStringExtra(UpdateNotificationHelper.EXTRA_SOURCE_ID)
                ?: DEFAULT_SOURCE_ID
            pendingSlug = extraSlug
            return
        }
        if (intent.getBooleanExtra(UpdateNotificationHelper.EXTRA_OPEN_UPDATES, false)) {
            pendingOpenUpdates = true
            return
        }
        // Resolve deep links via all registered extensions
        val uri = intent.data?.toString() ?: return
        val registry = (application as DreamyApplication).container.sourceRegistry
        val match = registry.resolveDeepLink(uri)
        if (match != null) {
            pendingSourceId = match.sourceId
            pendingSlug = match.slug
        }
    }
}

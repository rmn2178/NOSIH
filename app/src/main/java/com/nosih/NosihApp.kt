package com.nosih

import android.content.ComponentCallbacks2
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.nosih.app.AppGraph
import com.nosih.engine.NosihEngineApp
import com.nosih.evolution.NightEvolutionScheduler
import com.nosih.i18n.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import java.io.File

/**
 * Unified NOSIH Application container.
 *
 * Subclasses [com.nosih.engine.NosihEngineApp] directly so all classes in `:nosih-engine`
 * (VirtualDisplay, Headless CDP Browser, Linux PRoot Sandbox, Offline Sherpa-ONNX Voice,
 * AI Phone Calls, Floating Capsule, MiniApps, MCP, WeChat/Telegram/Slack/Discord channels,
 * Proactive Triage, Teach, and Workflows) resolve `applicationContext as NosihEngineApp` and every
 * NOSIH Engine `Owner` interface natively inside the single NOSIH APK process.
 *
 * Proactively handles Android memory-pressure callbacks ([onTrimMemory], [onLowMemory]) to shed
 * idle VirtualDisplay frame buffers, SQLite page caches, and cached native LLM sessions before
 * Android's LMKD kills the process during 4.7 GB MoE inference.
 */
class NosihApp : NosihEngineApp() {
    override fun onCreate() {
        super.onCreate()
        updateLanguage(baseContext.resources.configuration)
        Configuration.getInstance().apply {
            userAgentValue = "NOSIH/${BuildConfig.VERSION_NAME}"
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }
        AppGraph.init(this)
        NosihRuntime.init(this)
        // Offload non-urgent WorkManager scheduling & startup sweeps to Dispatchers.IO.
        val app = this
        appScope.launch(Dispatchers.IO) {
            runCatching { com.nosih.understand.UnderstandScheduler.ensureSweep(app) }
                .onFailure { err -> Log.w(TAG, "Failed to schedule Understand sweep", err) }
            runCatching { NightEvolutionScheduler.ensureNightly(app) }
                .onFailure { err -> Log.w(TAG, "Failed to schedule Night Evolution", err) }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        updateLanguage(newConfig)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!NosihRuntime.isReady) return

        val isUiHidden = level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        val isRunningLow = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        val isRunningCritical = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        val isBackgroundTrim = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        val isCritical = isRunningCritical || level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE

        if (isUiHidden || isRunningLow || isRunningCritical || isBackgroundTrim) {
            releaseIdleVirtualDisplay(level = level, respectFloatingPip = isUiHidden)
        }

        if (isRunningLow || isRunningCritical || level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            runCatching { SQLiteDatabase.releaseMemory() }
        }

        if (isCritical) {
            evictCachedLocalLlmSession(level = level)
        }
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        if (!NosihRuntime.isReady) return
        releaseIdleVirtualDisplay(
            level = ComponentCallbacks2.TRIM_MEMORY_COMPLETE,
            respectFloatingPip = false,
        )
        runCatching { SQLiteDatabase.releaseMemory() }
        evictCachedLocalLlmSession(level = ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }

    private fun releaseIdleVirtualDisplay(level: Int, respectFloatingPip: Boolean) {
        val display = runCatching { NosihRuntime.lazyVirtualDisplay }.getOrNull() ?: return
        if (!display.isCreated) return
        val hasActiveTask = runCatching { !NosihRuntime.taskCoordinator.isIdle() }.getOrDefault(false)
        if (hasActiveTask) return
        if (respectFloatingPip && NosihRuntime.floatingPipVisible.value) return

        runCatching {
            display.release()
            Log.i(TAG, "Released idle VirtualDisplay buffers under memory pressure (level=$level)")
        }.onFailure { err ->
            Log.w(TAG, "Failed to release idle VirtualDisplay on trim (level=$level)", err)
        }
    }

    private fun evictCachedLocalLlmSession(level: Int) {
        val client = runCatching { NosihRuntime.localLlmClient }.getOrNull() ?: return
        // Run off the main thread so waiting on nativeLock never triggers a main-thread ANR.
        appScope.launch(Dispatchers.IO) {
            runCatching {
                client.invalidateCachedSession()
                Log.i(TAG, "Invalidated cached local LLM session under critical memory pressure (level=$level)")
            }.onFailure { err ->
                Log.w(TAG, "Failed to invalidate cached local LLM session (level=$level)", err)
            }
        }
    }

    private fun updateLanguage(config: android.content.res.Configuration) {
        val perApp = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            getSystemService(android.app.LocaleManager::class.java)?.applicationLocales
                ?: android.os.LocaleList.getEmptyLocaleList()
        } else {
            android.os.LocaleList.getEmptyLocaleList()
        }
        Lang.update(if (perApp.isEmpty) config.locales else perApp)
        com.nosih.i18n.Region.update(android.content.res.Resources.getSystem().configuration.locales)
    }

    companion object {
        private const val TAG = "NosihApp"
    }
}

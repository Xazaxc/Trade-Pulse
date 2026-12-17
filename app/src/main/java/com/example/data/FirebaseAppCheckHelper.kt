package com.example.data

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val APP_CHECK_TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEFAULT_DEBUG_STORE = "com.google.firebase.appcheck.debug.store"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile
private var releaseProviderInstalled = false

@Volatile
private var appCheckWarmupDeferred: CompletableDeferred<Boolean>? = null

enum class AppCheckConnectionStatus {
    UNINITIALIZED,
    PROVIDER_INSTALLED,
    TOKEN_VERIFIED,
    TOKEN_FAILED,
    CONFIG_ERROR
}

object FirebaseAiDiagnostics {
    @Volatile
    var projectId: String = ""
        private set

    @Volatile
    var providerName: String = "NONE"
        private set

    @Volatile
    var connectionStatus: AppCheckConnectionStatus = AppCheckConnectionStatus.UNINITIALIZED
        private set

    @Volatile
    var lastDiagnosticMessage: String = ""
        private set

    internal fun record(
        projectId: String,
        providerName: String,
        status: AppCheckConnectionStatus,
        message: String
    ) {
        this.projectId = projectId
        this.providerName = providerName
        this.connectionStatus = status
        this.lastDiagnosticMessage = message
    }
}

fun configureAppCheckAsync(context: Context, intent: Intent?, scope: CoroutineScope) {
    val appCtx = context.applicationContext
    val debugToken = runCatching { intent?.getStringExtra(DEBUG_TOKEN_EXTRA) }.getOrNull()
    val warmup = if (FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.TOKEN_VERIFIED &&
        appCheckWarmupDeferred?.isCompleted == true
    ) {
        return
    } else {
        CompletableDeferred<Boolean>().also { appCheckWarmupDeferred = it }
    }
    scope.launch(Dispatchers.IO) {
        configureAppCheckInternal(appCtx, debugToken, warmup)
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    val debugToken = runCatching { intent?.getStringExtra(DEBUG_TOKEN_EXTRA) }.getOrNull()
    val existingWarmup = appCheckWarmupDeferred
    if (FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.TOKEN_VERIFIED &&
        existingWarmup?.isCompleted == true
    ) {
        return
    }
    val warmup = CompletableDeferred<Boolean>().also { appCheckWarmupDeferred = it }
    configureAppCheckInternal(context.applicationContext, debugToken, warmup)
}

@Synchronized
private fun configureAppCheckInternal(
    context: Context,
    debugToken: String?,
    warmup: CompletableDeferred<Boolean>
) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val firebaseApp = FirebaseApp.getInstance()
        val projectId = firebaseApp.options.projectId.orEmpty()

        val providerName: String
        if (BuildConfig.DEBUG) {
            val persistenceKey = firebaseApp.persistenceKey
            val scopedPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val defaultPrefs = context.getSharedPreferences(
                DEFAULT_DEBUG_STORE,
                Context.MODE_PRIVATE
            )
            if (!debugToken.isNullOrEmpty()) {
                // Synchronous commit() ensures the secret is written before provider factory reads it.
                scopedPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                defaultPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.i(APP_CHECK_TAG, "[ConnectionState] App Check debug secret committed synchronously (project=$projectId).")
            } else {
                Log.i(APP_CHECK_TAG, "[ConnectionState] Installing DebugAppCheckProviderFactory without Intent override (project=$projectId).")
            }

            providerName = AppCheckDebugProviderBridge.installIfDebug()
            FirebaseAiDiagnostics.record(
                projectId = projectId,
                providerName = providerName,
                status = AppCheckConnectionStatus.PROVIDER_INSTALLED,
                message = "Debug App Check provider active"
            )
        } else {
            val recaptchaInstalled = if (releaseProviderInstalled) {
                true
            } else {
                installRecaptchaProviderIfAvailable(context).also { installed ->
                    if (installed) releaseProviderInstalled = true
                }
            }
            providerName = if (recaptchaInstalled) "RecaptchaAppCheckProvider" else "MissingRecaptchaKey"
            if (FirebaseAiDiagnostics.connectionStatus != AppCheckConnectionStatus.TOKEN_VERIFIED) {
                FirebaseAiDiagnostics.record(
                    projectId = projectId,
                    providerName = providerName,
                    status = if (recaptchaInstalled) AppCheckConnectionStatus.PROVIDER_INSTALLED else AppCheckConnectionStatus.CONFIG_ERROR,
                    message = if (recaptchaInstalled) "reCAPTCHA Enterprise App Check provider active" else "Missing recaptcha_site_key"
                )
            }
        }

        // Probe App Check attestation asynchronously to warm up reCAPTCHA/Debug token before Gemini calls
        FirebaseAppCheck.getInstance().getAppCheckToken(false)
            .addOnSuccessListener { appCheckToken ->
                val valid = appCheckToken?.token?.isNotBlank() == true
                FirebaseAiDiagnostics.record(
                    projectId = projectId,
                    providerName = providerName,
                    status = if (valid) AppCheckConnectionStatus.TOKEN_VERIFIED else AppCheckConnectionStatus.TOKEN_FAILED,
                    message = if (valid) "App Check token verified" else "Empty App Check token returned"
                )
                if (valid) {
                    com.example.domain.GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                }
                warmup.complete(valid)
                if (BuildConfig.DEBUG) {
                    Log.i(
                        APP_CHECK_TAG,
                        "[ConnectionState] AppCheck token=${if (valid) "VERIFIED" else "EMPTY"} (project=$projectId, provider=$providerName)"
                    )
                }
            }
            .addOnFailureListener { e ->
                val reason = e.message?.take(140)?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
                FirebaseAiDiagnostics.record(
                    projectId = projectId,
                    providerName = providerName,
                    status = AppCheckConnectionStatus.TOKEN_FAILED,
                    message = "App Check token failed: $reason"
                )
                warmup.complete(false)
                if (BuildConfig.DEBUG) {
                    Log.e(
                        APP_CHECK_TAG,
                        "[ConnectionState] AppCheck token FAILED (project=$projectId, provider=$providerName): $reason",
                        e
                    )
                } else {
                    Log.w(APP_CHECK_TAG, "[ConnectionState] AppCheck token verification failed: $reason")
                }
            }
    } catch (e: Exception) {
        val reason = e.message?.take(140)?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
        appCheckWarmupDeferred?.complete(false)
        FirebaseAiDiagnostics.record(
            projectId = "",
            providerName = "ERROR",
            status = AppCheckConnectionStatus.CONFIG_ERROR,
            message = "Firebase App Check init error: $reason"
        )
        if (BuildConfig.DEBUG) {
            Log.e(APP_CHECK_TAG, "[ConnectionState] Failed to initialize Firebase App Check", e)
        } else {
            Log.w(APP_CHECK_TAG, "[ConnectionState] Firebase App Check initialization error: $reason")
        }
    }
}

/**
 * Briefly waits for initial App Check attestation on cold start (critical for Release APKs using
 * reCAPTCHA Enterprise so the first Gemini AI request does not race ahead of token acquisition).
 * If the initial cold-start probe failed (e.g., network came online after launch), retries once.
 */
suspend fun awaitAppCheckWarmupIfNeeded(maxWaitMs: Long = 4_000L) {
    if (FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.TOKEN_VERIFIED) return
    val pending = appCheckWarmupDeferred
    if (pending != null && !pending.isCompleted) {
        val ok = withTimeoutOrNull(maxWaitMs) { pending.await() }
        if (ok == true) return
    }
    if (FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.TOKEN_FAILED) {
        val retryDeferred = CompletableDeferred<Boolean>()
        runCatching {
            FirebaseAppCheck.getInstance().getAppCheckToken(false)
                .addOnSuccessListener { tok ->
                    val valid = tok?.token?.isNotBlank() == true
                    if (valid) {
                        FirebaseAiDiagnostics.record(
                            projectId = FirebaseAiDiagnostics.projectId,
                            providerName = FirebaseAiDiagnostics.providerName,
                            status = AppCheckConnectionStatus.TOKEN_VERIFIED,
                            message = "App Check token verified on retry"
                        )
                        com.example.domain.GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                    }
                    retryDeferred.complete(valid)
                }
                .addOnFailureListener { retryDeferred.complete(false) }
        }.onFailure { retryDeferred.complete(false) }
        withTimeoutOrNull(2_500L) { retryDeferred.await() }
    }
}

/**
 * Triggers a non-blocking App Check token refresh when a transient 403/App Check error occurs.
 */
fun triggerAppCheckTokenRefreshAsync() {
    runCatching {
        FirebaseAppCheck.getInstance().getAppCheckToken(true)
            .addOnSuccessListener { token ->
                if (token?.token?.isNotBlank() == true) {
                    FirebaseAiDiagnostics.record(
                        projectId = FirebaseAiDiagnostics.projectId,
                        providerName = FirebaseAiDiagnostics.providerName,
                        status = AppCheckConnectionStatus.TOKEN_VERIFIED,
                        message = "App Check token refreshed"
                    )
                    com.example.domain.GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                }
            }
            .addOnFailureListener { err ->
                Log.w(APP_CHECK_TAG, "[ConnectionState] Async App Check refresh failed: ${err.message}")
            }
    }
}

private fun installRecaptchaProviderIfAvailable(context: Context): Boolean {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId != 0) {
        val siteKey = context.getString(resId)
        if (siteKey.isNotBlank()) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            Log.i(APP_CHECK_TAG, "[ConnectionState] RecaptchaAppCheckProviderFactory installed.")
            return true
        }
    }
    Log.w(APP_CHECK_TAG, "[ConnectionState] recaptcha_site_key resource not configured for release build.")
    return false
}

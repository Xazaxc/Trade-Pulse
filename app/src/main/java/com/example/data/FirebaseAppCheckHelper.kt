package com.example.data

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val APP_CHECK_TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEFAULT_DEBUG_STORE = "com.google.firebase.appcheck.debug.store"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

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

fun configureAppCheck(context: Context, intent: Intent?) {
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
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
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
            val recaptchaInstalled = installRecaptchaProviderIfAvailable(context)
            providerName = if (recaptchaInstalled) "RecaptchaAppCheckProvider" else "MissingRecaptchaKey"
            FirebaseAiDiagnostics.record(
                projectId = projectId,
                providerName = providerName,
                status = if (recaptchaInstalled) AppCheckConnectionStatus.PROVIDER_INSTALLED else AppCheckConnectionStatus.CONFIG_ERROR,
                message = if (recaptchaInstalled) "reCAPTCHA Enterprise App Check provider active" else "Missing recaptcha_site_key"
            )
        }

        // Probe App Check attestation asynchronously to log real connection readiness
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
                if (BuildConfig.DEBUG) {
                    Log.i(
                        APP_CHECK_TAG,
                        "[ConnectionState] AppCheck token=${if (valid) "VERIFIED" else "EMPTY"} (project=$projectId, provider=$providerName)"
                    )
                }
            }
            .addOnFailureListener { e ->
                FirebaseAiDiagnostics.record(
                    projectId = projectId,
                    providerName = providerName,
                    status = AppCheckConnectionStatus.TOKEN_FAILED,
                    message = "App Check token verification failed"
                )
                if (BuildConfig.DEBUG) {
                    Log.e(
                        APP_CHECK_TAG,
                        "[ConnectionState] AppCheck token FAILED (project=$projectId, provider=$providerName): ${e.message}",
                        e
                    )
                } else {
                    Log.w(APP_CHECK_TAG, "[ConnectionState] AppCheck token verification failed.")
                }
            }
    } catch (e: Exception) {
        FirebaseAiDiagnostics.record(
            projectId = "",
            providerName = "ERROR",
            status = AppCheckConnectionStatus.CONFIG_ERROR,
            message = "Firebase App Check initialization error"
        )
        if (BuildConfig.DEBUG) {
            Log.e(APP_CHECK_TAG, "[ConnectionState] Failed to initialize Firebase App Check", e)
        } else {
            Log.w(APP_CHECK_TAG, "[ConnectionState] Firebase App Check initialization error.")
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

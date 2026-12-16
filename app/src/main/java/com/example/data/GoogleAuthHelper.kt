package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean

object GoogleAuthHelper {
    private const val TAG = "Auth"
    private const val WEB_CLIENT_ID_RES_NAME = "default_web_client_id"
    internal const val FIREBASE_SIGN_IN_TIMEOUT_MS = 15_000L
    private val signInInProgress = AtomicBoolean(false)

    internal tailrec fun Context?.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    /**
     * Extracts the Google ID token from either a direct [GoogleIdTokenCredential]
     * or a [CustomCredential] carrying [TYPE_GOOGLE_ID_TOKEN_CREDENTIAL].
     */
    internal fun extractGoogleIdToken(credential: Credential): String? {
        return when {
            credential is GoogleIdTokenCredential -> {
                credential.idToken.trim().takeIf { it.isNotBlank() }
            }
            credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL -> {
                runCatching { GoogleIdTokenCredential.createFrom(credential.data).idToken }
                    .getOrNull()
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
            else -> null
        }
    }

    /**
     * Ensures [FirebaseApp] is initialized on the application context before accessing [FirebaseAuth].
     */
    internal fun resolveFirebaseAuth(context: Context): FirebaseAuth? {
        val appCtx = context.applicationContext ?: context
        if (FirebaseApp.getApps(appCtx).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(appCtx) }
        }
        return runCatching { Firebase.auth }.getOrNull()
    }

    /**
     * Resolves Firebase-generated `default_web_client_id`.
     * Uses compile-time [R.string.default_web_client_id] directly on the real app package
     * (immune to R8 resource shrinking and applicationId/namespace differences), while
     * preserving package-scoped resource lookup for isolated test contexts.
     */
    internal fun resolveWebClientId(context: Context): String? {
        val appPkg = context.applicationContext?.packageName
        if (appPkg != null && context.packageName == appPkg) {
            val direct = runCatching { context.getString(R.string.default_web_client_id) }
                .getOrNull()
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            if (direct != null) return direct
        }
        val resId = context.resources.getIdentifier(
            WEB_CLIENT_ID_RES_NAME,
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    internal fun formatFriendlySignInError(
        primary: Throwable,
        fallback: Throwable? = null
    ): String {
        val err = fallback ?: primary
        val raw = buildString {
            append(primary.message.orEmpty())
            if (fallback != null) {
                append(" ")
                append(fallback.message.orEmpty())
            }
        }.lowercase()

        return when {
            err is TimeoutCancellationException || primary is TimeoutCancellationException -> {
                "Waktu koneksi ke server Google/Firebase habis (timeout 15 detik). Periksa koneksi internet Anda lalu coba lagi."
            }
            err is FirebaseNetworkException || primary is FirebaseNetworkException ||
                raw.contains("network error") || raw.contains("timeout") || raw.contains("timed out") -> {
                "Gagal terhubung ke server Google/Firebase. Periksa koneksi internet Anda lalu coba lagi."
            }
            err is GetCredentialProviderConfigurationException ||
                primary is GetCredentialProviderConfigurationException -> {
                "Layanan Google Play Services / Credential Manager belum aktif di perangkat ini. Pastikan Google Play Services sudah diperbarui."
            }
            err is NoCredentialException || primary is NoCredentialException ||
                raw.contains("no credentials available") -> {
                "Tidak ada akun Google yang aktif di perangkat ini. Tambahkan akun Google di Pengaturan Android terlebih dahulu, lalu coba masuk lagi."
            }
            raw.contains("28444") || raw.contains("developer_error") ||
                raw.contains("reauth failed") || raw.contains("sha") || raw.contains("10:") -> {
                "Verifikasi OAuth Google gagal (kode 10/28444). Pastikan aplikasi diinstal dari build bertanda tangan resmi proyek ini."
            }
            else -> {
                err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: primary.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Gagal masuk akun Google. Silakan coba lagi."
            }
        }
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit,
        scope: CoroutineScope
    ) {
        val firebaseAuth = resolveFirebaseAuth(context)
        if (firebaseAuth == null) {
            onUnauthenticated()
            return
        }
        if (firebaseAuth.currentUser != null) {
            onAuthSuccess()
            return
        }
        val clientId = resolveWebClientId(context) ?: run {
            onUnauthenticated()
            return
        }
        val activity = context.findActivity() ?: run {
            onUnauthenticated()
            return
        }
        val activeCredentialManager = runCatching { CredentialManager.create(activity) }
            .getOrDefault(credentialManager)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        scope.launch {
            try {
                val cred = activeCredentialManager.getCredential(activity, request).credential
                val token = extractGoogleIdToken(cred)
                if (token != null) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        withTimeout(FIREBASE_SIGN_IN_TIMEOUT_MS) {
                            firebaseAuth.signInWithCredential(
                                GoogleAuthProvider.getCredential(token, null)
                            ).await()
                        }
                    }
                    withContext(Dispatchers.Main.immediate) { onAuthSuccess() }
                } else {
                    withContext(Dispatchers.Main.immediate) { onUnauthenticated() }
                }
            } catch (_: TimeoutCancellationException) {
                withContext(Dispatchers.Main.immediate) { onUnauthenticated() }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                withContext(Dispatchers.Main.immediate) { onUnauthenticated() }
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {}
    ) {
        if (!signInInProgress.compareAndSet(false, true)) {
            Log.d(TAG, "Google Sign-In already in progress; ignoring duplicate tap.")
            return
        }

        val firebaseAuth = resolveFirebaseAuth(context)
        if (firebaseAuth == null) {
            signInInProgress.set(false)
            onAuthError(
                "Konfigurasi Firebase belum aktif pada build ini (google-services.json tidak disertakan saat build)."
            )
            return
        }
        val clientId = resolveWebClientId(context)
        if (clientId == null) {
            signInInProgress.set(false)
            onAuthError(
                "Konfigurasi Google Sign-In tidak ditemukan pada build ini (default_web_client_id belum tersedia)."
            )
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            signInInProgress.set(false)
            onAuthError(
                "Gagal membuka dialog akun Google karena Activity tidak aktif. Tutup lalu buka kembali Pengaturan dan coba lagi."
            )
            return
        }

        // Always create/bind CredentialManager with the unwrapped Activity for reliable UI attachment.
        val activeCredentialManager = runCatching { CredentialManager.create(activity) }
            .getOrDefault(credentialManager)

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val primaryRequest = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                // Phase 1: Acquire Google ID credential via Credential Manager (strictly separated from Firebase Auth).
                val credential: Credential = try {
                    activeCredentialManager.getCredential(activity, primaryRequest).credential
                } catch (ce: CancellationException) {
                    throw ce
                } catch (cancel: GetCredentialCancellationException) {
                    Log.w(TAG, "Google Sign-In flow cancelled by user: ${cancel.message}")
                    withContext(Dispatchers.Main.immediate) { onAuthCancelled() }
                    return@launch
                } catch (primaryErr: GetCredentialException) {
                    Log.w(TAG, "Primary SignInWithGoogle failed (${primaryErr.type}), retrying with unfiltered GetGoogleIdOption", primaryErr)
                    val fallbackOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(clientId)
                        .setAutoSelectEnabled(false)
                        .build()
                    val fallbackRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(fallbackOption)
                        .build()
                    try {
                        activeCredentialManager.getCredential(activity, fallbackRequest).credential
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (cancel: GetCredentialCancellationException) {
                        Log.w(TAG, "Google Sign-In fallback cancelled by user: ${cancel.message}")
                        withContext(Dispatchers.Main.immediate) { onAuthCancelled() }
                        return@launch
                    } catch (fallbackErr: Exception) {
                        Log.e(TAG, "Google Sign-In credential retrieval failed", fallbackErr)
                        withContext(Dispatchers.Main.immediate) {
                            onAuthError(formatFriendlySignInError(primaryErr, fallbackErr))
                        }
                        return@launch
                    }
                }

                // Phase 2: Parse Google ID token (direct or CustomCredential) & complete Firebase Auth handshake on IO with 15s timeout + safe 1x auto-retry on transient network/timeout.
                val idToken = extractGoogleIdToken(credential)
                if (idToken != null) {
                    val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
                    withContext(NonCancellable + Dispatchers.IO) {
                        var attempt = 0
                        var lastErr: Throwable? = null
                        while (attempt < 2) {
                            try {
                                withTimeout(FIREBASE_SIGN_IN_TIMEOUT_MS) {
                                    firebaseAuth.signInWithCredential(firebaseCred).await()
                                }
                                lastErr = null
                                break
                            } catch (ce: CancellationException) {
                                if (ce is TimeoutCancellationException && attempt == 0) {
                                    Log.w(TAG, "Firebase signInWithCredential timed out on attempt 1; retrying once...")
                                    lastErr = ce
                                    attempt++
                                    kotlinx.coroutines.delay(600L)
                                } else {
                                    throw ce
                                }
                            } catch (e: Exception) {
                                val msg = (e.message ?: "").lowercase()
                                val isTransientNetwork = e is com.google.firebase.FirebaseNetworkException ||
                                    msg.contains("network") ||
                                    msg.contains("timeout") ||
                                    msg.contains("unable to resolve") ||
                                    msg.contains("connection")
                                if (isTransientNetwork && attempt == 0) {
                                    Log.w(TAG, "Transient network error during Firebase sign-in; retrying once...", e)
                                    lastErr = e
                                    attempt++
                                    kotlinx.coroutines.delay(600L)
                                } else {
                                    throw e
                                }
                            }
                        }
                        if (lastErr != null) throw lastErr
                    }
                    withContext(Dispatchers.Main.immediate) { onAuthSuccess() }
                } else {
                    Log.e(TAG, "Unexpected credential type returned: ${credential.type}")
                    withContext(Dispatchers.Main.immediate) {
                        onAuthError("Tipe kredensial Google tidak dikenali (${credential.type}). Silakan coba lagi.")
                    }
                }
            } catch (timeoutErr: TimeoutCancellationException) {
                Log.e(TAG, "Firebase Google Sign-In handshake timed out after ${FIREBASE_SIGN_IN_TIMEOUT_MS}ms", timeoutErr)
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    onAuthError(formatFriendlySignInError(timeoutErr))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (authErr: Exception) {
                Log.e(TAG, "Firebase Google Sign-In handshake failed", authErr)
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    onAuthError(formatFriendlySignInError(authErr))
                }
            } finally {
                signInInProgress.set(false)
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    runCatching { Firebase.auth.signOut() }
                    withContext(Dispatchers.Main.immediate) {
                        onSignOutComplete()
                    }
                }
            }
        }
    }
}

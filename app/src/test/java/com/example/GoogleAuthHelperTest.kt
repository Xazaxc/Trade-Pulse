package com.example

import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.CloudBackupRepository
import com.example.data.GoogleAuthHelper
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.local.AppPreferencesStore
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleAuthHelperTest {

    @Test
    fun resolveWebClientIdReturnsNullCleanlyWhenMissingFromPackageResources() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val missingPackageContext = object : ContextWrapper(base) {
            override fun getPackageName(): String = "com.example.missing.resource.pkg"
        }

        val resolved = GoogleAuthHelper.resolveWebClientId(missingPackageContext)
        assertNull(resolved)
    }

    @Test
    fun onGoogleSignInClickedReportsGracefulErrorWhenFirebaseNotInitialized() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        FirebaseApp.getApps(base).forEach { app -> runCatching { app.delete() } }

        val missingPackageContext = object : ContextWrapper(base) {
            override fun getPackageName(): String = "com.example.missing.resource.pkg"
        }
        val credentialManager = CredentialManager.create(base)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var capturedError: String? = null
        var authSucceeded = false

        GoogleAuthHelper.onGoogleSignInClicked(
            context = missingPackageContext,
            credentialManager = credentialManager,
            onAuthSuccess = { authSucceeded = true },
            onAuthError = { err -> capturedError = err },
            scope = scope
        )

        assertFalse(authSucceeded)
        assertTrue(!capturedError.isNullOrBlank())
    }

    @Test
    fun cloudBackupAndErrorHandlerNeverThrowWithoutFirebaseApp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        FirebaseApp.getApps(context).forEach { app -> runCatching { app.delete() } }

        val repo = CloudBackupRepository(context, AppPreferencesStore(context))
        assertNull(repo.getSignedInAccount())
        assertTrue(repo.isInitialReconcileCompleted())

        val backupRes = repo.backupAllToCloud(silent = true)
        assertTrue(backupRes.isFailure)

        val restoreRes = repo.restoreFromCloud()
        assertTrue(restoreRes.isFailure)

        val errJson = handleFirestoreError(
            exception = IllegalStateException("Test error without FirebaseApp"),
            operationType = OperationType.GET,
            path = "users/test"
        )
        assertTrue(errJson.contains("Test error without FirebaseApp"))
    }

    @Test
    fun formatFriendlySignInErrorTranslatesCommonCredentialAndOAuthFailures() {
        val noCredMsg = GoogleAuthHelper.formatFriendlySignInError(
            androidx.credentials.exceptions.NoCredentialException("No credentials available")
        )
        assertTrue(noCredMsg.contains("akun Google", ignoreCase = true))

        val devErrMsg = GoogleAuthHelper.formatFriendlySignInError(
            IllegalStateException("Developer console is not set up correctly. [28444]")
        )
        assertTrue(devErrMsg.contains("28444"))

        val providerErrMsg = GoogleAuthHelper.formatFriendlySignInError(
            androidx.credentials.exceptions.GetCredentialProviderConfigurationException("Provider missing")
        )
        assertTrue(providerErrMsg.contains("Google Play Services", ignoreCase = true))
    }

    @Test
    fun extractGoogleIdTokenSupportsCustomCredentialAndRejectsUnknownTypes() {
        val fakeToken = "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTYifQ.sig"
        val bundle = android.os.Bundle().apply {
            putString(
                "com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID",
                "trader@example.com"
            )
            putString(
                "com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID_TOKEN",
                fakeToken
            )
        }
        val customCred = androidx.credentials.CustomCredential(
            type = com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            data = bundle
        )
        val extracted = GoogleAuthHelper.extractGoogleIdToken(customCred)
        org.junit.Assert.assertEquals(fakeToken, extracted)

        val unknownCred = androidx.credentials.CustomCredential(
            type = "com.example.UNKNOWN_CREDENTIAL",
            data = android.os.Bundle()
        )
        assertNull(GoogleAuthHelper.extractGoogleIdToken(unknownCred))
    }

    @Test
    fun cloudBackupStatusSnapshotCarriesSigningInAndErrorStateCleanly() {
        val loadingSnap = com.example.data.CloudBackupStatusSnapshot(
            isSigningIn = true,
            statusMessage = "Menghubungkan akun Google..."
        )
        assertTrue(loadingSnap.isSigningIn)
        assertNull(loadingSnap.account)

        val errorSnap = com.example.data.CloudBackupStatusSnapshot(
            isSigningIn = false,
            errorMessage = "OAuth SHA-1 tidak cocok (kode 10)"
        )
        assertFalse(errorSnap.isSigningIn)
        assertTrue(errorSnap.errorMessage?.contains("SHA-1") == true)
    }
}

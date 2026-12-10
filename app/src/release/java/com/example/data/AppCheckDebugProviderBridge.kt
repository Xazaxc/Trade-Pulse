package com.example.data

internal object AppCheckDebugProviderBridge {
    fun installIfDebug(): String {
        // Release builds never bundle DebugAppCheckProviderFactory.
        return "ReleaseRecaptchaRequired"
    }
}

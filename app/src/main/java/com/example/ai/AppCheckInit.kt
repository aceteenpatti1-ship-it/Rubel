package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun ensureFirebaseAppInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }

    val directInit = runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()
    if (directInit != null) return directInit

    FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }

    // Fallback when StringResourceValueReader fails to resolve google_app_id due to package/R mismatch.
    val appId = resolveFirebaseString(appContext, "google_app_id")
    val apiKey = resolveFirebaseString(appContext, "google_api_key")
    if (appId.isNotBlank() && apiKey.isNotBlank()) {
        val options = FirebaseOptions.Builder()
            .setApplicationId(appId)
            .setApiKey(apiKey)
            .apply {
                resolveFirebaseString(appContext, "project_id").takeIf { it.isNotBlank() }?.let { setProjectId(it) }
                resolveFirebaseString(appContext, "gcm_defaultSenderId").takeIf { it.isNotBlank() }?.let { setGcmSenderId(it) }
                resolveFirebaseString(appContext, "google_storage_bucket").takeIf { it.isNotBlank() }?.let { setStorageBucket(it) }
            }
            .build()
        return runCatching { FirebaseApp.initializeApp(appContext, options) }.getOrNull()
            ?: FirebaseApp.getApps(appContext).firstOrNull()
    }
    return null
}

private fun resolveFirebaseString(context: Context, resName: String): String {
    val packagesToCheck = listOf(context.packageName, "com.example").distinct()
    for (pkg in packagesToCheck) {
        val resId = context.resources.getIdentifier(resName, "string", pkg)
        if (resId != 0) {
            val value = runCatching { context.getString(resId) }.getOrDefault("").trim()
            if (value.isNotBlank()) return value
        }
    }
    return ""
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = ensureFirebaseAppInitialized(context)
        if (firebaseApp == null) {
            Log.e(TAG, "FirebaseApp could not be initialized from google-services resources.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit ensures DebugAppCheckProviderFactory reads the secret immediately.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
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
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

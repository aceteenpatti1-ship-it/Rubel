package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.R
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

private val firebaseInitLock = Any()

@Volatile
private var lastInitFailureMessage: String = ""

@Volatile
private var debugTokenDeliveredViaIntent: Boolean = false

@Volatile
private var appCheckConfigured: Boolean = false

fun firebaseInitDiagnostic(): String = lastInitFailureMessage

fun isDebugBuildMissingIntentToken(): Boolean =
    BuildConfig.DEBUG && !debugTokenDeliveredViaIntent

fun isAppCheckConfigured(): Boolean = appCheckConfigured

fun ensureFirebaseAppInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }

    synchronized(firebaseInitLock) {
        FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }

        val errors = mutableListOf<String>()

        try {
            val directInit = FirebaseApp.initializeApp(appContext)
            if (directInit != null) {
                lastInitFailureMessage = ""
                return directInit
            }
            errors.add("FirebaseApp.initializeApp(context) returned null")
        } catch (t: Throwable) {
            Log.w(TAG, "Direct FirebaseApp.initializeApp(context) failed", t)
            errors.add("directInit: ${t.javaClass.simpleName}: ${t.message}")
        }

        FirebaseApp.getApps(appContext).firstOrNull()?.let {
            lastInitFailureMessage = ""
            return it
        }

        val appId = resolveFirebaseString(
            context = appContext,
            primaryName = "google_app_id",
            fallbackResId = R.string.popup_firebase_app_id
        )
        val apiKey = resolveFirebaseString(
            context = appContext,
            primaryName = "google_api_key",
            fallbackResId = R.string.popup_firebase_api_key
        )
        val projectId = resolveFirebaseString(
            context = appContext,
            primaryName = "project_id",
            fallbackResId = R.string.popup_firebase_project_id
        )
        val senderId = resolveFirebaseString(
            context = appContext,
            primaryName = "gcm_defaultSenderId",
            fallbackResId = R.string.popup_firebase_sender_id
        )
        val storageBucket = resolveFirebaseString(
            context = appContext,
            primaryName = "google_storage_bucket",
            fallbackResId = R.string.popup_firebase_storage_bucket
        )

        if (appId.isNotBlank() && apiKey.isNotBlank()) {
            try {
                val options = FirebaseOptions.Builder()
                    .setApplicationId(appId)
                    .setApiKey(apiKey)
                    .apply {
                        if (projectId.isNotBlank()) setProjectId(projectId)
                        if (senderId.isNotBlank()) setGcmSenderId(senderId)
                        if (storageBucket.isNotBlank()) setStorageBucket(storageBucket)
                    }
                    .build()
                val manualInit = FirebaseApp.initializeApp(appContext, options)
                lastInitFailureMessage = ""
                Log.i(TAG, "FirebaseApp initialized via FirebaseOptions fallback.")
                return manualInit
            } catch (t: Throwable) {
                Log.e(TAG, "FirebaseApp.initializeApp(context, options) failed", t)
                errors.add("optionsInit: ${t.javaClass.simpleName}: ${t.message}")
                FirebaseApp.getApps(appContext).firstOrNull()?.let {
                    lastInitFailureMessage = ""
                    return it
                }
            }
        } else {
            errors.add("Missing appId(${appId.isNotBlank()}) or apiKey(${apiKey.isNotBlank()})")
        }

        lastInitFailureMessage = errors.joinToString(" | ")
        return null
    }
}

private fun resolveFirebaseString(
    context: Context,
    primaryName: String,
    fallbackResId: Int
): String {
    val packagesToCheck = listOf(context.packageName, "com.example").distinct()
    for (pkg in packagesToCheck) {
        val resId = context.resources.getIdentifier(primaryName, "string", pkg)
        if (resId != 0) {
            val value = runCatching { context.getString(resId) }.getOrDefault("").trim()
            if (value.isNotBlank()) return value
        }
    }
    return runCatching { context.getString(fallbackResId) }.getOrDefault("").trim()
}

private fun resolveRecaptchaSiteKey(context: Context): String {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId != 0) {
        val fromPkg = runCatching { context.getString(resId) }.getOrDefault("").trim()
        if (fromPkg.isNotBlank()) return fromPkg
    }
    return runCatching { context.getString(R.string.recaptcha_site_key) }.getOrDefault("").trim()
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = ensureFirebaseAppInitialized(context)
        if (firebaseApp == null) {
            Log.e(TAG, "FirebaseApp could not be initialized: $lastInitFailureMessage")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                debugTokenDeliveredViaIntent = true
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
            appCheckConfigured = true
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val siteKey = resolveRecaptchaSiteKey(context)
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                appCheckConfigured = true
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found or blank.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

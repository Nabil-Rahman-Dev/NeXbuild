package com.example.core.security

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// Firebase SDK & runtime harness contract keys — do not rename.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

// NexBuild metadata tracking whether DEBUG_SECRET came from Intent or explicit user entry
// (distinguishes valid tokens from random unregistered UUIDs created by DebugAppCheckProviderFactory).
private const val NEX_META_PREFS = "nexbuild_appcheck_meta"
private const val KEY_VERIFIED_TOKEN_SET = "verified_debug_token_set"
private const val KEY_TOKEN_SOURCE = "verified_debug_token_source"

enum class AppCheckProviderMode(val label: String) {
    DEBUG_TOKEN_INTENT("Debug Token (AI Studio Harness)"),
    DEBUG_TOKEN_CUSTOM("Debug Token (Custom)"),
    RECAPTCHA_ENTERPRISE("reCAPTCHA Enterprise"),
    UNCONFIGURED("Not Configured")
}

data class AppCheckStatus(
    val mode: AppCheckProviderMode,
    val projectId: String,
    val packageName: String,
    val hasRecaptchaKey: Boolean,
    val hasVerifiedDebugToken: Boolean,
    val maskedDebugToken: String? = null,
    val detail: String
)

@Volatile
private var currentMode: AppCheckProviderMode = AppCheckProviderMode.UNCONFIGURED

private fun ensureFirebaseApp(context: Context): FirebaseApp? {
    return try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        FirebaseApp.getInstance()
    } catch (e: Exception) {
        Log.e(TAG, "FirebaseApp initialization failed", e)
        null
    }
}

private fun debugStorePrefs(context: Context, app: FirebaseApp) =
    context.getSharedPreferences("$DEBUG_STORE_PREFIX${app.persistenceKey}", Context.MODE_PRIVATE)

private fun metaPrefs(context: Context) =
    context.getSharedPreferences(NEX_META_PREFS, Context.MODE_PRIVATE)

private fun resolveValidRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) return null
    val key = context.getString(resId).trim()
    if (key.isBlank() || key.contains("pending-publish", ignoreCase = true)) return null
    return key
}

private fun installRecaptcha(context: Context): Boolean {
    val siteKey = resolveValidRecaptchaSiteKey(context)
    return if (siteKey != null) {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
        )
        currentMode = AppCheckProviderMode.RECAPTCHA_ENTERPRISE
        Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
        true
    } else {
        Log.e(TAG, "recaptcha_site_key missing, blank, or pending publish.")
        false
    }
}

/**
 * Configures Firebase App Check before Compose UI, ViewModels, or Firebase AI calls.
 * - In AI Studio / test harness launches with FIREBASE_APPCHECK_DEBUG_TOKEN extra:
 *   persists the token synchronously via .commit() and uses DebugAppCheckProviderFactory.
 * - On sideloaded debug APKs without an injected or user-configured debug token:
 *   clears any stale random unregistered UUID and falls back to reCAPTCHA Enterprise
 *   so Firebase AI Logic does not fail with HTTP 403 "App Check token is invalid".
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val app = ensureFirebaseApp(context) ?: return
        val store = debugStorePrefs(context, app)
        val meta = metaPrefs(context)

        if (BuildConfig.DEBUG) {
            val intentToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            if (!intentToken.isNullOrEmpty()) {
                // CRITICAL: synchronous commit() ensures the secret is written before provider init.
                store.edit().putString(DEBUG_SECRET_KEY, intentToken).commit()
                meta.edit()
                    .putBoolean(KEY_VERIFIED_TOKEN_SET, true)
                    .putString(KEY_TOKEN_SOURCE, "intent")
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                currentMode = AppCheckProviderMode.DEBUG_TOKEN_INTENT
                Log.d(TAG, "App Check configured with Intent debug token.")
                return
            }

            val hasVerifiedToken = meta.getBoolean(KEY_VERIFIED_TOKEN_SET, false)
            val savedToken = store.getString(DEBUG_SECRET_KEY, null)?.trim()
            if (hasVerifiedToken && !savedToken.isNullOrEmpty()) {
                val source = meta.getString(KEY_TOKEN_SOURCE, "custom")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                currentMode = if (source == "intent") {
                    AppCheckProviderMode.DEBUG_TOKEN_INTENT
                } else {
                    AppCheckProviderMode.DEBUG_TOKEN_CUSTOM
                }
                Log.d(TAG, "App Check configured with persisted verified debug token ($source).")
                return
            }

            // No verified debug token exists (e.g. sideloaded NexBuild-debug.apk launched from home screen).
            // Clear any random unregistered secret previously generated by DebugAppCheckProviderFactory
            // and install reCAPTCHA Enterprise with the provisioned site key.
            if (!savedToken.isNullOrEmpty()) {
                store.edit().remove(DEBUG_SECRET_KEY).commit()
                Log.w(TAG, "Cleared stale unregistered debug token before falling back to reCAPTCHA.")
            }

            if (!installRecaptcha(context)) {
                // Last resort if no reCAPTCHA key exists in resources.
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                currentMode = AppCheckProviderMode.UNCONFIGURED
                Log.w(TAG, "No debug token or reCAPTCHA key available; installed DebugAppCheckProviderFactory fallback.")
            }
        } else {
            if (!installRecaptcha(context)) {
                currentMode = AppCheckProviderMode.UNCONFIGURED
            }
        }
    } catch (e: Exception) {
        currentMode = AppCheckProviderMode.UNCONFIGURED
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

fun applyCustomDebugToken(context: Context, rawToken: String): AppCheckStatus {
    val token = rawToken.trim()
    if (token.length < 8) {
        return getAppCheckStatus(context).copy(detail = "Token looks too short. Paste the full UUID from Firebase Console.")
    }
    return try {
        val app = ensureFirebaseApp(context)
            ?: return getAppCheckStatus(context).copy(detail = "FirebaseApp is not initialized.")
        debugStorePrefs(context, app).edit().putString(DEBUG_SECRET_KEY, token).commit()
        metaPrefs(context).edit()
            .putBoolean(KEY_VERIFIED_TOKEN_SET, true)
            .putString(KEY_TOKEN_SOURCE, "custom")
            .commit()
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        currentMode = AppCheckProviderMode.DEBUG_TOKEN_CUSTOM
        getAppCheckStatus(context).copy(detail = "Custom App Check debug token saved and activated.")
    } catch (e: Exception) {
        Log.e(TAG, "Failed to apply custom debug token", e)
        getAppCheckStatus(context).copy(detail = "Failed to apply token: ${e.message}")
    }
}

fun clearCustomDebugToken(context: Context): AppCheckStatus {
    return try {
        val app = ensureFirebaseApp(context)
            ?: return getAppCheckStatus(context).copy(detail = "FirebaseApp is not initialized.")
        debugStorePrefs(context, app).edit().remove(DEBUG_SECRET_KEY).commit()
        metaPrefs(context).edit()
            .putBoolean(KEY_VERIFIED_TOKEN_SET, false)
            .remove(KEY_TOKEN_SOURCE)
            .commit()
        val ok = installRecaptcha(context)
        if (!ok) currentMode = AppCheckProviderMode.UNCONFIGURED
        getAppCheckStatus(context).copy(
            detail = if (ok) "Debug token cleared. Switched back to reCAPTCHA Enterprise." else "Debug token cleared."
        )
    } catch (e: Exception) {
        Log.e(TAG, "Failed to clear custom debug token", e)
        getAppCheckStatus(context).copy(detail = "Failed to clear token: ${e.message}")
    }
}

fun getAppCheckStatus(context: Context): AppCheckStatus {
    val app = ensureFirebaseApp(context)
    val projectId = app?.options?.projectId ?: "unknown"
    val hasRecaptcha = resolveValidRecaptchaSiteKey(context) != null
    val meta = metaPrefs(context)
    val verified = meta.getBoolean(KEY_VERIFIED_TOKEN_SET, false)
    val rawToken = app?.let { debugStorePrefs(context, it).getString(DEBUG_SECRET_KEY, null)?.trim() }
    val masked = if (verified && !rawToken.isNullOrEmpty()) {
        if (rawToken.length > 10) "${rawToken.take(6)}••••${rawToken.takeLast(4)}" else "••••••"
    } else null

    val detail = when (currentMode) {
        AppCheckProviderMode.DEBUG_TOKEN_INTENT -> "Active via AI Studio App Check debug token."
        AppCheckProviderMode.DEBUG_TOKEN_CUSTOM -> "Active via your saved custom debug token."
        AppCheckProviderMode.RECAPTCHA_ENTERPRISE -> "Using provisioned reCAPTCHA Enterprise attestation."
        AppCheckProviderMode.UNCONFIGURED -> "No valid App Check provider active."
    }

    return AppCheckStatus(
        mode = currentMode,
        projectId = projectId,
        packageName = context.packageName,
        hasRecaptchaKey = hasRecaptcha,
        hasVerifiedDebugToken = verified && !rawToken.isNullOrEmpty(),
        maskedDebugToken = masked,
        detail = detail
    )
}

fun formatFirebaseAiError(e: Exception, fallback: String): String {
    val raw = e.localizedMessage ?: e.message ?: fallback
    val lower = raw.lowercase()
    return if ("app check" in lower || "attestation" in lower || "token is invalid" in lower || "403" in lower) {
        "$raw\n\nFix: Open Tools → Gemini Configuration to verify App Check status or enter a registered Firebase App Check debug token."
    } else {
        raw
    }
}

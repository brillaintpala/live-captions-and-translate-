package com.voxlive.captions.service

import android.content.Intent

/**
 * Transient in-process handoff for MediaProjection consent result from MainActivity
 * to CaptionForegroundService without serializing privileged tokens through broadcasts.
 */
object MediaProjectionHolder {
    @Volatile
    var resultCode: Int = 0
        private set

    @Volatile
    var resultData: Intent? = null
        private set

    fun store(code: Int, data: Intent?) {
        resultCode = code
        resultData = data
    }

    fun hasConsent(): Boolean = resultCode != 0 && resultData != null

    fun clear() {
        resultCode = 0
        resultData = null
    }
}

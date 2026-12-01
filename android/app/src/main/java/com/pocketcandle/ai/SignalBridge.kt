package com.pocketcandle.ai

import android.content.Context
import android.content.Intent

/**
 * Bridge for the main analyzer to publish its already-computed decision to the overlay.
 * This class does not inspect charts or calculate signals.
 */
object SignalBridge {
    const val ACTION_PUBLISH = "com.pocketcandle.ai.PUBLISH_SIGNAL"
    const val EXTRA_DIRECTION = "direction"
    const val EXTRA_ASSET = "asset"
    const val EXTRA_TIME = "signal_time"
    const val EXTRA_NOTE = "note"

    fun publish(context: Context, direction: String, asset: String, signalTimeMillis: Long, note: String = "") {
        val safe = direction.uppercase()
        require(safe in setOf("LONG", "SHORT", "WAIT"))
        val intent = Intent(context, FloatingControlService::class.java).apply {
            action = ACTION_PUBLISH
            putExtra(EXTRA_DIRECTION, safe)
            putExtra(EXTRA_ASSET, asset.take(40))
            putExtra(EXTRA_TIME, signalTimeMillis)
            putExtra(EXTRA_NOTE, note.take(120))
        }
        context.startService(intent)
    }
}

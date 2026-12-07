package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/**
 * Runs suspending work from a BroadcastReceiver without the process being killed mid-way.
 * Android allows about 10 seconds after onReceive returns when goAsync() is used.
 */
fun BroadcastReceiver.goAsyncSafely(context: Context, block: suspend (Context) -> Unit) {
    val pending = goAsync()
    val appContext = context.applicationContext
    receiverScope.launch {
        try {
            withTimeout(9_000) { block(appContext) }
        } catch (e: Exception) {
            Log.e("ReceiverUtils", "Receiver work failed", e)
        } finally {
            pending.finish()
        }
    }
}

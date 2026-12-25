package app.today.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import java.time.LocalDateTime

private fun broadcasts(context: Context, vararg actions: String): Flow<Intent> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { trySend(intent) }
    }
    val filter = IntentFilter().apply { actions.forEach(::addAction) }
    // Jen chráněné systémové broadcasty, proto bez příznaku exportu. Lepivý (baterie) se vrátí rovnou.
    context.registerReceiver(receiver, filter)?.let { trySend(it) }
    awaitClose { context.unregisterReceiver(receiver) }
}

fun clock(context: Context): Flow<LocalDateTime> =
    broadcasts(context, Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
        .map { LocalDateTime.now() }
        .onStart { emit(LocalDateTime.now()) }

fun battery(context: Context): Flow<Battery> =
    broadcasts(context, Intent.ACTION_BATTERY_CHANGED).mapNotNull { intent ->
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) null
        else Battery(level * 100 / scale, intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

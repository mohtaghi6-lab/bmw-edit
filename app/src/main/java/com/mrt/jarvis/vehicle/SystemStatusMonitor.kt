package com.mrt.jarvis.vehicle

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.mrt.jarvis.dashboard.Link
import com.mrt.jarvis.diagnostics.AppLog

/** Internet (ConnectivityManager callback, validated networks) and Bluetooth adapter state. */
class SystemStatusMonitor(private val ctx: Context) {
    @Volatile var internet = Link.UNKNOWN; private set
    private val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val cb = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) {
            internet = if (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) Link.OK else Link.SEARCHING
        }
        override fun onAvailable(n: Network) { if (internet != Link.OK) internet = Link.SEARCHING }
        override fun onLost(n: Network) { internet = Link.OFF }
    }

    fun start() {
        try {
            internet = if (cm.activeNetwork == null) Link.OFF else Link.SEARCHING
            cm.getNetworkCapabilities(cm.activeNetwork)?.let { if (it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) internet = Link.OK }
            cm.registerDefaultNetworkCallback(cb)
        } catch (t: Throwable) { AppLog.e("net", "callback failed", t) }
    }

    val bluetooth: Link
        get() = try {
            val a = BluetoothAdapter.getDefaultAdapter()
            when { a == null -> Link.UNKNOWN; a.isEnabled -> Link.OK; else -> Link.OFF }
        } catch (t: Throwable) { Link.UNKNOWN }

    /** connected (validated, or connected but unvalidated: Android's Google connectivity check may be unreachable in Iran) */
    val online: Boolean get() = internet == Link.OK || internet == Link.SEARCHING
}

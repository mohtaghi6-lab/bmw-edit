package com.mrt.jarvis.can

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import com.mrt.jarvis.diagnostics.AppLog
import com.mrt.jarvis.vehicle.Source
import com.mrt.jarvis.vehicle.VehicleDataRepository
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Runtime CAN discovery — no invented APIs:
 *  1. PackageManager scan for head-unit CAN apps (com.xygala.*, com.microntek.*, com.syu.*, hiworld …),
 *     listing their exported receivers/services, and action-like strings inside their dex files;
 *  2. a dynamic receiver for known + discovered broadcast actions (decoded heuristically, recorded raw);
 *  3. /dev/ttyS*, /dev/ttyUSB*, /dev/can* nodes (reported only: they are not opened, because the
 *     MCU/CAN-box serial port is owned by the system and reading it could disturb it);
 *  4. USB serial devices (listed; a USB-serial driver is not implemented);
 *  5. SocketCAN interfaces in /sys/class/net (listed; opening AF_CAN needs native code, not used).
 * If none gives data, the status says «CAN: در دسترس نیست» with the reason.
 */
class CanManager(private val ctx: Context, private val repo: VehicleDataRepository) : CanProvider {
    private val st = CanStatus()
    override val status: CanStatus get() = synchronized(st) { st.copy() }

    private val thread = HandlerThread("can-rx").apply { start() }
    private val h = Handler(thread.looper)
    private var rx: BroadcastReceiver? = null
    @Volatile private var lastDecodedMs = 0L
    private val recent = ArrayDeque<String>()
    val capture = CanCapture(ctx)
    @Volatile var enabled = true

    override fun start() {
        h.post {
            if (!enabled) { set(CanState.DISABLED, "can_reason_disabled"); return@post }
            if (rx != null) return@post
            set(CanState.SEARCHING, "can_reason_searching")
            val actions = LinkedHashSet<String>(KNOWN_ACTIONS)
            try { discoverPackages(actions) } catch (t: Throwable) { AppLog.e("can", "package scan failed", t) }
            try { scanDevices() } catch (t: Throwable) { AppLog.e("can", "device scan failed", t) }
            register(actions)
            h.postDelayed(watchdog, 2000)
        }
    }

    override fun stop() {
        h.post {
            try { rx?.let { ctx.unregisterReceiver(it) } } catch (ignored: Throwable) {}
            rx = null
            h.removeCallbacks(watchdog)
            repo.clear(Source.CAN)
            set(if (enabled) CanState.SEARCHING else CanState.DISABLED, if (enabled) "can_reason_searching" else "can_reason_disabled")
        }
    }

    fun restart() { stop(); start() }

    fun recentMessages(): List<String> = synchronized(recent) { ArrayList(recent) }

    private fun set(state: CanState, reason: String) = synchronized(st) { st.state = state; st.reasonKey = reason }

    private fun discoverPackages(actions: MutableSet<String>) {
        val pm = ctx.packageManager
        // list names first (flags=0 keeps the binder transaction small), then query components per match
        val names = pm.getInstalledPackages(0).map { it.packageName }.filter { name ->
            CanDecoder.PREFIXES.any { name.startsWith(it) } || name.contains("hiworld") || name.contains("canbus")
        }
        val found = ArrayList<String>(); val comps = ArrayList<String>()
        for (name in names) {
            val pi = try { pm.getPackageInfo(name, PackageManager.GET_RECEIVERS or PackageManager.GET_SERVICES) } catch (t: Throwable) { AppLog.w("can", "info $name", t); continue }
            found.add("$name ${pi.versionName ?: ""}".trim())
            pi.receivers?.filter { it.exported }?.forEach { comps.add("R " + it.name) }
            pi.services?.filter { it.exported }?.forEach { comps.add("S " + it.name) }
            actions.add("$name.action")
            val src = pi.applicationInfo?.sourceDir ?: continue
            try {
                ZipFile(src).use { z ->
                    val en = z.entries()
                    while (en.hasMoreElements() && actions.size < 400) {
                        val e = en.nextElement()
                        if (!e.name.matches(Regex("classes\\d*\\.dex")) || e.size > 30_000_000L) continue
                        z.getInputStream(e).use { scanStrings(it, actions, name) }
                    }
                }
            } catch (t: Throwable) { AppLog.w("can", "cannot read $src", t) }
        }
        synchronized(st) {
            st.packages.clear(); st.packages.addAll(found)
            st.components.clear(); st.components.addAll(comps)
            st.serviceStatus = if (found.isEmpty()) "" else "${comps.count { it.startsWith("R") }} receiver, ${comps.count { it.startsWith("S") }} service (exported)"
            if (found.isNotEmpty()) {
                st.provider = "Broadcast: " + found.joinToString(", ")
                st.protocol = "Android broadcast (CAN app re-broadcast, heuristic decode)"
            }
        }
        AppLog.i("can", if (found.isEmpty()) "no CAN app packages found" else "CAN apps: $found")
    }

    private fun scanStrings(inp: InputStream, out: MutableSet<String>, pkg: String) {
        val buf = ByteArray(65536)
        val cur = StringBuilder()
        while (true) {
            val n = inp.read(buf); if (n <= 0) break
            for (i in 0 until n) {
                val b = buf[i].toInt() and 0xff
                val ok = (b in 'a'.code..'z'.code) || (b in 'A'.code..'Z'.code) || (b in '0'.code..'9'.code) || b == '.'.code || b == '_'.code
                if (ok) { if (cur.length < 120) cur.append(b.toChar()) }
                else {
                    if (cur.length >= 10 && out.size < 400) { val s = cur.toString(); if (CanDecoder.looksLikeAction(s, pkg)) out.add(s) }
                    cur.setLength(0)
                }
            }
        }
    }

    private fun scanDevices() {
        val nodes = ArrayList<String>()
        File("/dev").listFiles()?.filter { f ->
            val n = f.name
            n.startsWith("ttyS") || n.startsWith("ttyUSB") || n.startsWith("ttyACM") || n.startsWith("ttyMT") || n.startsWith("ttyHS") || n.startsWith("can") || n.startsWith("ttyGS")
        }?.sortedBy { it.name }?.forEach { f ->
            nodes.add("${f.path}  r=${f.canRead()} w=${f.canWrite()}")
        }
        val usb = ArrayList<String>()
        try {
            val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
            for (d in um.deviceList.values) {
                val kind = when (d.vendorId) { 0x1a86 -> "CH34x serial"; 0x0403 -> "FTDI serial"; 0x10c4 -> "CP210x serial"; 0x067b -> "PL2303 serial"; else -> "USB" }
                usb.add(String.format("%04X:%04X %s %s", d.vendorId, d.productId, kind, d.productName ?: ""))
            }
        } catch (t: Throwable) { AppLog.w("can", "usb list failed", t) }
        val socket = File("/sys/class/net").list()?.filter { it.startsWith("can") || it.startsWith("vcan") }.orEmpty()
        synchronized(st) {
            st.devNodes.clear(); st.devNodes.addAll(nodes)
            st.usb.clear(); st.usb.addAll(usb)
            st.socketCan = if (socket.isEmpty()) "no can*/vcan* interface" else socket.joinToString() + " (AF_CAN needs native code; not opened)"
        }
    }

    private fun register(actions: Set<String>) {
        val f = IntentFilter()
        actions.forEach { f.addAction(it) }
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                try { got(i) } catch (t: Throwable) { synchronized(st) { st.errCount++ }; AppLog.e("can", "rx", t) }
            }
        }
        try {
            ctx.registerReceiver(r, f, null, h)
            rx = r
            synchronized(st) {
                st.actionsListened = actions.size
                if (st.packages.isEmpty()) { st.state = CanState.UNAVAILABLE; st.reasonKey = "can_reason_no_source" }
                else { st.state = CanState.WAITING; st.reasonKey = "can_reason_listening" }
            }
            AppLog.i("can", "listening to ${actions.size} actions")
        } catch (t: Throwable) {
            AppLog.e("can", "register failed", t)
            synchronized(st) { st.errCount++; st.state = CanState.UNAVAILABLE; st.reasonKey = "can_reason_error" }
        }
    }

    private fun got(i: Intent) {
        val now = System.currentTimeMillis()
        val action = i.action ?: "?"
        val b: Bundle? = i.extras
        val fields = LinkedHashMap<String, String>()
        val values = LinkedHashMap<String, Any?>()
        var raw = ""
        if (b != null) for (k in b.keySet().take(80)) {
            @Suppress("DEPRECATION") val v = try { b.get(k) } catch (t: Throwable) { null }
            values[k] = v
            fields[k] = when (v) {
                null -> "null"
                is ByteArray -> { val hx = CanDecoder.hex(v); if (raw.isEmpty()) raw = "$k=$hx"; "byte[${v.size}] $hx" }
                is IntArray -> "int[] " + v.take(32).joinToString(",")
                else -> v.javaClass.simpleName + "=" + v.toString().take(200)
            }
        }
        val decoded = CanDecoder.decode(values)
        for (s in decoded) repo.put(Source.CAN, s.signal, s.value, now)
        val line = action + " {" + fields.entries.joinToString("; ") { "${it.key}:${it.value}" }.take(600) + "}"
        synchronized(st) {
            st.msgCount++
            st.lastMsgMs = now
            st.lastRaw = if (raw.isNotEmpty()) raw else line.take(300)
            if (decoded.isNotEmpty()) {
                st.rxCount++
                st.lastDecoded = decoded.joinToString(", ") { "${it.signal.name}=${it.value} ←${it.fromKey}" }
                st.state = CanState.LIVE; st.reasonKey = "can_reason_live"
                if (!st.provider.contains(action)) st.provider = "Broadcast: $action"
            }
        }
        if (decoded.isNotEmpty()) lastDecodedMs = now
        synchronized(recent) {
            recent.addLast(com.mrt.jarvis.dashboard.Fa.time(now) + " " + line.take(240))
            while (recent.size > 40) recent.removeFirst()
        }
        capture.write(CanMessage(now, action, fields, raw))
    }

    private val watchdog = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            synchronized(st) {
                if (st.state == CanState.LIVE && now - lastDecodedMs > 10_000) {
                    st.state = CanState.STALE; st.reasonKey = "can_reason_stale"
                    repo.clear(Source.CAN)
                    AppLog.w("can", "CAN data stopped")
                }
            }
            h.postDelayed(this, 2000)
        }
    }

    companion object {
        /** plausible broadcast actions used by common head-unit CAN apps (unverified per firmware) */
        val KNOWN_ACTIONS = listOf(
            "com.xygala.canbus.action", "com.xygala.canbus.CANBUS", "com.xygala.canbus.CAN_DATA", "com.xygala.canbus.DATA",
            "com.xygala.canbus.CARINFO", "com.xygala.canbus.CAR_INFO", "com.xygala.canbus.DOOR", "com.xygala.canbus.AIR",
            "com.xygala.action.CANBUS", "com.xygala.canbus.update", "com.xygala.canbus2.action",
            "com.microntek.sync", "com.microntek.canbusdisplay", "com.microntek.canbus", "com.microntek.carinfo",
            "com.syu.canbus", "com.syu.ms.CANBUS", "com.syu.canbus.action", "com.syu.ipc.CANBUS",
            "com.hiworld.canbus", "com.hiworld.canbus.action", "com.hzbhd.canbus", "com.raise.canbus",
            "android.intent.action.CANBUS", "android.intent.action.CANBUS_DATA", "android.intent.action.CAN_INFO",
            "android.intent.action.CANBUS_INFO", "com.android.canbus", "com.ts.can.DATA", "com.fyt.canbus", "com.nwd.action.CANBUS"
        )
    }
}

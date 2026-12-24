package com.mrt.jarvis.can

import com.mrt.jarvis.vehicle.Signal

/** Connection state shown on the dashboard CAN chip and in diagnostics. */
enum class CanState {
    /** start-up: scanning packages / device nodes */
    SEARCHING,
    /** no usable source found; [CanStatus.reasonKey] explains why */
    UNAVAILABLE,
    /** a source was found and we listen, but nothing decodable arrived yet */
    WAITING,
    /** decodable data within the last 10 s */
    LIVE,
    /** data arrived earlier but stopped */
    STALE,
    /** user set CAN provider = none */
    DISABLED
}

/** One received message, as captured (broadcast action or device read). */
class CanMessage(
    val timeMs: Long,
    val origin: String,
    /** extras as text (key -> "Type=value"), for diagnostics/capture */
    val fields: Map<String, String>,
    val rawHex: String
)

/** A decoded value from a message. */
class CanSignal(val signal: Signal, val value: Double, val fromKey: String)

/** The abstraction the repository/UI see. Implementations must never invent values. */
interface CanProvider {
    val status: CanStatus
    fun start()
    fun stop()
}

/** Snapshot of the CAN subsystem for UI/diagnostics (pure data). */
class CanStatus {
    var state = CanState.SEARCHING
    /** strings.xml key explaining UNAVAILABLE / WAITING */
    var reasonKey = "can_reason_searching"
    var provider = ""            // e.g. "Broadcast: com.xygala.canbus 3.7"
    var protocol = ""            // e.g. "Android broadcast (XY/Raise re-broadcast)"
    var serviceStatus = ""       // exported receivers/services found
    var lastMsgMs = 0L
    var msgCount = 0L
    var rxCount = 0L             // messages that produced at least one decoded signal
    var txCount = 0L             // we never transmit to the CAN bus: always 0 (shown for completeness)
    var errCount = 0L
    var lastRaw = ""
    var lastDecoded = ""
    val packages = ArrayList<String>()
    val components = ArrayList<String>()
    val devNodes = ArrayList<String>()
    val usb = ArrayList<String>()
    var socketCan = ""
    var actionsListened = 0

    fun copy(): CanStatus = CanStatus().also {
        it.state = state; it.reasonKey = reasonKey; it.provider = provider; it.protocol = protocol
        it.serviceStatus = serviceStatus; it.lastMsgMs = lastMsgMs; it.msgCount = msgCount; it.rxCount = rxCount
        it.txCount = txCount; it.errCount = errCount; it.lastRaw = lastRaw; it.lastDecoded = lastDecoded
        it.packages.addAll(packages); it.components.addAll(components); it.devNodes.addAll(devNodes)
        it.usb.addAll(usb); it.socketCan = socketCan; it.actionsListened = actionsListened
    }
}

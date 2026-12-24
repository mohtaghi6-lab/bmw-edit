package com.mrt.jarvis.dashboard

import com.mrt.jarvis.can.CanState
import com.mrt.jarvis.vehicle.VehicleSnapshot

enum class Link { OK, SEARCHING, OFF, NO_PERMISSION, UNKNOWN }

enum class AssistantState { IDLE, LISTENING, THINKING, SPEAKING, WAKE_LISTENING }

/** Everything the dashboard renderer draws. Filled by DashboardViewModel; pure data. */
class DisplayState {
    var now = 0L
    var snap: VehicleSnapshot = VehicleSnapshot.EMPTY
    var gps = Link.UNKNOWN
    var internet = Link.UNKNOWN
    var bluetooth = Link.UNKNOWN
    var can = CanState.SEARCHING
    var canReasonKey = "can_reason_searching"
    var demo = false
    var reverse = false
    var metric = true
    var redline = 6000
    var accent = Theme.ACCENTS[0]
    var assistant = AssistantState.IDLE
    var micLevel = 0
    var userText = ""
    var answerText = ""
    var bubbleUntil = 0L
    var wakeWord = false
}

/** Display-only animation values (owned by the view, not by the data layer). */
class Anim {
    var speed = Float.NaN
    var rpm = Float.NaN
    var pulse = 0f
}

object Theme {
    const val BG_TOP = 0xFF070B14.toInt()
    const val BG_BOTTOM = 0xFF02040A.toInt()
    const val TEXT = 0xFFEAF2FF.toInt()
    const val TEXT2 = 0xFF9DB0CC.toInt()
    const val DIM = 0xFF55647A.toInt()
    const val GLASS_TOP = 0x26FFFFFF
    const val GLASS_BOTTOM = 0x0CFFFFFF
    const val GLASS_EDGE = 0x33FFFFFF
    const val RED = 0xFFFF4D5E.toInt()
    const val AMBER = 0xFFFFB020.toInt()
    const val GREEN = 0xFF3DDC97.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val HIGHBEAM = 0xFF4D8DFF.toInt()
    /** selectable accents: ice blue, cyan, amber, champagne */
    val ACCENTS = intArrayOf(0xFF3DA9FF.toInt(), 0xFF22D3EE.toInt(), 0xFFFFA62B.toInt(), 0xFFD9C3A0.toInt())
}

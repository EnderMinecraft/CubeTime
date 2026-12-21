package com.enderdev.cubetime.logic

import com.enderdev.cubetime.data.Penalty
import java.util.Locale
import kotlin.math.floor
import kotlin.math.pow

object TimeFormatter {
    fun format(secs: Double, dp: Int = 3, penalty: Penalty = Penalty.NONE): String {
        if (penalty == Penalty.DNF || secs.isNaN() || secs.isInfinite()) {
            return "DNF"
        }
        val ratio = 10.0.pow(dp.toDouble())
        val truncated = floor(secs * ratio) / ratio
        val suffix = if (penalty == Penalty.PLUS_TWO) "+" else ""

        return if (truncated < 60.0) {
            String.format(Locale.US, "%.${dp}f%s", truncated, suffix)
        } else {
            val mins = (truncated / 60.0).toInt()
            val rem = truncated - mins * 60
            val width = dp + if (dp == 0) 2 else 3
            String.format(Locale.US, "%d:%0${width}.${dp}f%s", mins, rem, suffix)
        }
    }

    fun formatSolve(timeSecs: Double, penalty: Penalty, dp: Int = 3): String {
        return when (penalty) {
            Penalty.DNF -> "DNF"
            Penalty.PLUS_TWO -> format(timeSecs + 2.0, dp, Penalty.PLUS_TWO)
            Penalty.NONE -> format(timeSecs, dp, Penalty.NONE)
        }
    }
}

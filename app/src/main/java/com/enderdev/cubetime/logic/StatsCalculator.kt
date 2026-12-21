package com.enderdev.cubetime.logic

import com.enderdev.cubetime.data.Penalty
import com.enderdev.cubetime.data.SolveEntity
import kotlin.math.ceil

data class CalculatedAverage(
    val name: String,
    val average: Double?,
    val penalty: Penalty
) : Comparable<CalculatedAverage> {
    override fun compareTo(other: CalculatedAverage): Int {
        if (this.penalty == Penalty.DNF && other.penalty != Penalty.DNF) return 1
        if (this.penalty != Penalty.DNF && other.penalty == Penalty.DNF) return -1
        val a = this.average ?: return 1
        val b = other.average ?: return -1
        return a.compareTo(b)
    }
}

data class SessionStats(
    val solveCount: Int = 0,
    val dnfCount: Int = 0,
    val sessionMean: Double? = null,
    val bestSingle: SolveEntity? = null,
    val currentAo5: CalculatedAverage? = null,
    val bestAo5: CalculatedAverage? = null,
    val currentAo12: CalculatedAverage? = null,
    val bestAo12: CalculatedAverage? = null,
    val currentAo100: CalculatedAverage? = null,
    val bestAo100: CalculatedAverage? = null
)

object StatsCalculator {
    fun computeAverage(solves: List<SolveEntity>, name: String): CalculatedAverage? {
        if (solves.size < 3) return null
        val trim = ceil(solves.size * 0.05).toInt()
        val dnfCount = solves.count { it.isDnf }
        if (dnfCount > trim) {
            return CalculatedAverage(name, null, Penalty.DNF)
        }
        val sorted = solves.sortedBy { if (it.isDnf) Double.POSITIVE_INFINITY else it.timeIncPen }
        val accounted = sorted.subList(trim, sorted.size - trim)
        if (accounted.any { it.isDnf }) {
            return CalculatedAverage(name, null, Penalty.DNF)
        }
        val avg = accounted.sumOf { it.timeIncPen } / accounted.size
        return CalculatedAverage(name, avg, Penalty.NONE)
    }

    fun computeSessionStats(solvesDesc: List<SolveEntity>): SessionStats {
        if (solvesDesc.isEmpty()) return SessionStats()
        val solvesAsc = solvesDesc.sortedBy { it.dateEpochMillis }
        val valid = solvesAsc.filter { !it.isDnf }
        val mean = if (valid.isNotEmpty()) valid.sumOf { it.timeIncPen } / valid.size else null
        val bestSingle = valid.minByOrNull { it.timeIncPen }

        fun curAndBest(size: Int): Pair<CalculatedAverage?, CalculatedAverage?> {
            if (solvesAsc.size < size) return null to null
            val current = computeAverage(solvesAsc.takeLast(size), "Ao$size")
            var best: CalculatedAverage? = null
            for (start in 0..(solvesAsc.size - size)) {
                val window = solvesAsc.subList(start, start + size)
                val avg = computeAverage(window, "Ao$size") ?: continue
                if (best == null || avg < best) {
                    best = avg
                }
            }
            return current to best
        }

        val (cur5, best5) = curAndBest(5)
        val (cur12, best12) = curAndBest(12)
        val (cur100, best100) = curAndBest(100)

        return SessionStats(
            solveCount = solvesAsc.size,
            dnfCount = solvesAsc.size - valid.size,
            sessionMean = mean,
            bestSingle = bestSingle,
            currentAo5 = cur5,
            bestAo5 = best5,
            currentAo12 = cur12,
            bestAo12 = best12,
            currentAo100 = cur100,
            bestAo100 = best100
        )
    }
}

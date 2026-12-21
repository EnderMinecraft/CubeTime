package com.enderdev.cubetime.logic

import com.enderdev.cubetime.data.PUZZLE_TYPES
import com.enderdev.cubetime.data.Penalty
import com.enderdev.cubetime.data.SessionEntity
import com.enderdev.cubetime.data.SessionType
import com.enderdev.cubetime.data.SolveEntity
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ImportedSessionBundle(
    val session: SessionEntity,
    val solves: List<SolveEntity>
)

object ImportExportManager {
    private fun isoFormatter(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    fun buildTextSummary(session: SessionEntity, solvesDesc: List<SolveEntity>, dp: Int = 3): String {
        val stats = StatsCalculator.computeSessionStats(solvesDesc)
        val puzzle = PUZZLE_TYPES.getOrNull(session.scrambleType)?.name ?: "3x3"
        val lines = mutableListOf(
            "CubeTime Statistics — ${session.name} ($puzzle)",
            "Solves: ${stats.solveCount}"
        )
        stats.sessionMean?.let { lines.add("Session Mean: ${TimeFormatter.format(it, dp)}") }
        stats.bestSingle?.let {
            lines.add("Best Single: ${TimeFormatter.formatSolve(it.time, it.penaltyEnum, dp)}")
        }
        stats.currentAo5?.average?.let { lines.add("Current Ao5: ${TimeFormatter.format(it, dp, stats.currentAo5.penalty)}") }
        stats.bestAo5?.average?.let { lines.add("Best Ao5: ${TimeFormatter.format(it, dp, stats.bestAo5.penalty)}") }
        stats.currentAo12?.average?.let { lines.add("Current Ao12: ${TimeFormatter.format(it, dp, stats.currentAo12.penalty)}") }
        stats.bestAo12?.average?.let { lines.add("Best Ao12: ${TimeFormatter.format(it, dp, stats.bestAo12.penalty)}") }
        stats.currentAo100?.average?.let { lines.add("Current Ao100: ${TimeFormatter.format(it, dp, stats.currentAo100.penalty)}") }
        stats.bestAo100?.average?.let { lines.add("Best Ao100: ${TimeFormatter.format(it, dp, stats.bestAo100.penalty)}") }
        return lines.joinToString("\n")
    }

    fun exportCubeTimeJson(session: SessionEntity, solvesDesc: List<SolveEntity>, dp: Int = 3): String {
        val iso = isoFormatter()
        val solvesAsc = solvesDesc.sortedBy { it.dateEpochMillis }
        val stats = StatsCalculator.computeSessionStats(solvesAsc)

        val statsObj = JSONObject().apply {
            put("solveCount", stats.solveCount)
            put("dnfCount", stats.dnfCount)
            stats.sessionMean?.let { put("sessionMean", it) }
            stats.bestSingle?.let {
                put("bestSingle", JSONObject().apply {
                    put("time", it.time)
                    put("penalty", it.penalty)
                    put("formatted", TimeFormatter.formatSolve(it.time, it.penaltyEnum, dp))
                })
            }
            fun putAvg(key: String, cur: CalculatedAverage?, best: CalculatedAverage?) {
                if (cur == null && best == null) return
                put(key, JSONObject().apply {
                    cur?.let {
                        put("current", TimeFormatter.format(it.average ?: Double.NaN, dp, it.penalty))
                        put("currentSeconds", if (it.penalty == Penalty.DNF) -1.0 else it.average ?: -1.0)
                    }
                    best?.let {
                        put("best", TimeFormatter.format(it.average ?: Double.NaN, dp, it.penalty))
                        put("bestSeconds", if (it.penalty == Penalty.DNF) -1.0 else it.average ?: -1.0)
                    }
                })
            }
            putAvg("ao5", stats.currentAo5, stats.bestAo5)
            putAvg("ao12", stats.currentAo12, stats.bestAo12)
            putAvg("ao100", stats.currentAo100, stats.bestAo100)
        }

        val solvesArray = JSONArray()
        solvesAsc.forEach { solve ->
            solvesArray.put(JSONObject().apply {
                put("time", solve.time)
                put("penalty", solve.penalty)
                put("scramble", solve.scramble)
                put("scrambleType", solve.scrambleType)
                put("date", iso.format(Date(solve.dateEpochMillis)))
                if (!solve.comment.isNullOrEmpty()) {
                    put("comment", solve.comment)
                }
            })
        }

        val sessionObj = JSONObject().apply {
            put("name", session.name)
            put("sessionType", session.sessionType)
            put("scrambleType", session.scrambleType)
            put("pinned", session.pinned)
            put("statistics", statsObj)
            put("solves", solvesArray)
            session.target?.let { put("target", it) }
            session.phaseCount?.let { put("phaseCount", it) }
        }

        return JSONObject().apply {
            put("app", "CubeTime")
            put("formatVersion", 1)
            put("exportedAt", iso.format(Date()))
            put("sessions", JSONArray().put(sessionObj))
        }.toString(2)
    }

    fun exportCsv(solvesDesc: List<SolveEntity>): String {
        val iso = isoFormatter()
        val sb = StringBuilder("Time,Penalty,Comment,Scramble,Date")
        solvesDesc.sortedBy { it.dateEpochMillis }.forEach { solve ->
            val pen = solve.penaltyEnum.exportName ?: ""
            val comment = (solve.comment ?: "").replace("\"", "\"\"")
            val scramble = solve.scramble.replace("\"", "\"\"")
            val dateStr = iso.format(Date(solve.dateEpochMillis))
            sb.append("\n${solve.time},$pen,\"$comment\",\"$scramble\",$dateStr")
        }
        return sb.toString()
    }

    fun parseImport(rawText: String, defaultSessionName: String = "Imported Session"): List<ImportedSessionBundle> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("{")) {
            val root = runCatching { JSONObject(trimmed) }.getOrNull()
            if (root != null) {
                if (root.has("sessions")) {
                    return parseCubeTimeJson(root)
                }
                if (root.keys().asSequence().any { it.startsWith("session") }) {
                    return parseCsTimerJson(root)
                }
            }
        }
        return parseCsv(trimmed, defaultSessionName)
    }

    private fun parseCubeTimeJson(root: JSONObject): List<ImportedSessionBundle> {
        val iso = isoFormatter()
        val arr = root.optJSONArray("sessions") ?: return emptyList()
        val results = mutableListOf<ImportedSessionBundle>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val session = SessionEntity(
                name = obj.optString("name", "Imported Session"),
                sessionType = obj.optInt("sessionType", SessionType.STANDARD.rawValue),
                scrambleType = obj.optInt("scrambleType", 1),
                pinned = obj.optBoolean("pinned", false),
                target = if (obj.has("target")) obj.optDouble("target") else null,
                phaseCount = if (obj.has("phaseCount")) obj.optInt("phaseCount") else null
            )
            val solvesArr = obj.optJSONArray("solves") ?: JSONArray()
            val solves = mutableListOf<SolveEntity>()
            for (j in 0 until solvesArr.length()) {
                val s = solvesArr.optJSONObject(j) ?: continue
                val dateStr = s.optString("date", "")
                val epoch = runCatching { iso.parse(dateStr)?.time }.getOrNull() ?: System.currentTimeMillis()
                solves.add(
                    SolveEntity(
                        sessionId = 0,
                        time = s.optDouble("time", 0.0),
                        penalty = s.optInt("penalty", Penalty.NONE.rawValue),
                        scramble = s.optString("scramble", ""),
                        scrambleType = s.optInt("scrambleType", session.scrambleType),
                        comment = s.optString("comment").takeIf { it.isNotEmpty() },
                        dateEpochMillis = epoch
                    )
                )
            }
            results.add(ImportedSessionBundle(session, solves))
        }
        return results
    }

    private fun parseCsTimerJson(root: JSONObject): List<ImportedSessionBundle> {
        val metaMap = mutableMapOf<String, JSONObject>()
        val props = root.optJSONObject("properties")
        val sessionDataStr = props?.optString("sessionData")
        if (!sessionDataStr.isNullOrEmpty()) {
            runCatching { JSONObject(sessionDataStr) }.getOrNull()?.let { metaObj ->
                metaObj.keys().forEach { k ->
                    metaObj.optJSONObject(k)?.let { metaMap[k] = it }
                }
            }
        }

        val results = mutableListOf<ImportedSessionBundle>()
        val keys = root.keys().asSequence().filter { it.startsWith("session") }.toList()
            .sortedBy { it.removePrefix("session").toIntOrNull() ?: 0 }

        for (key in keys) {
            val rawSolves = root.optJSONArray(key) ?: continue
            if (rawSolves.length() == 0) continue
            val idx = key.removePrefix("session")
            val meta = metaMap[idx]
            val name = (meta?.optString("name") ?: "csTimer $idx").removePrefix("CubeTime Export - ")
            val scrTypeStr = meta?.optString("scrType") ?: "333"
            val scrambleType = PUZZLE_TYPES.indexOfFirst { it.cstimerName == scrTypeStr }.takeIf { it >= 0 } ?: 1

            val solves = mutableListOf<SolveEntity>()
            for (i in 0 until rawSolves.length()) {
                val entry = rawSolves.optJSONArray(i) ?: continue
                if (entry.length() < 2) continue
                val timeArr = entry.optJSONArray(0) ?: continue
                val penCode = timeArr.optInt(0, 0)
                val ms = timeArr.optDouble(1, 0.0)
                val penalty = when (penCode) {
                    -1 -> Penalty.DNF.rawValue
                    2000 -> Penalty.PLUS_TWO.rawValue
                    else -> Penalty.NONE.rawValue
                }
                val scramble = entry.optString(1, "")
                val comment = if (entry.length() >= 3) entry.optString(2).takeIf { it.isNotEmpty() } else null
                val ts = if (entry.length() >= 4) entry.optLong(3, 0L) else 0L
                val epoch = if (ts > 0L) ts * 1000L else System.currentTimeMillis()
                solves.add(
                    SolveEntity(
                        sessionId = 0,
                        time = ms / 1000.0,
                        penalty = penalty,
                        scramble = scramble,
                        scrambleType = scrambleType,
                        comment = comment,
                        dateEpochMillis = epoch
                    )
                )
            }
            if (solves.isNotEmpty()) {
                results.add(
                    ImportedSessionBundle(
                        SessionEntity(name = name, scrambleType = scrambleType),
                        solves
                    )
                )
            }
        }
        return results
    }

    private fun parseCsv(text: String, defaultName: String): List<ImportedSessionBundle> {
        val iso = isoFormatter()
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        val header = splitCsvLine(lines[0]).map { it.trim().lowercase(Locale.US) }
        val hasHeader = header.contains("time") || header.contains("scramble")
        val hasPenalty = header.contains("penalty")
        val start = if (hasHeader) 1 else 0

        val solves = mutableListOf<SolveEntity>()
        for (i in start until lines.size) {
            val cols = splitCsvLine(lines[i])
            if (cols.isEmpty()) continue
            val rawTime = cols[0].trim()
            var penalty = Penalty.NONE
            val timeSec = when {
                rawTime.equals("DNF", ignoreCase = true) -> {
                    penalty = Penalty.DNF
                    0.0
                }
                rawTime.endsWith("+") -> {
                    penalty = Penalty.PLUS_TWO
                    (rawTime.dropLast(1).toDoubleOrNull() ?: continue).let { (it - 2.0).coerceAtLeast(0.0) }
                }
                else -> rawTime.toDoubleOrNull() ?: continue
            }

            val comment: String?
            val scramble: String
            val dateStr: String?
            if (hasPenalty) {
                val p = cols.getOrNull(1)?.trim()?.lowercase(Locale.US) ?: ""
                if (p == "dnf") penalty = Penalty.DNF
                else if (p == "plustwo" || p == "+2") penalty = Penalty.PLUS_TWO
                comment = cols.getOrNull(2)?.takeIf { it.isNotEmpty() }
                scramble = cols.getOrNull(3) ?: ""
                dateStr = cols.getOrNull(4)
            } else {
                comment = cols.getOrNull(1)?.takeIf { it.isNotEmpty() }
                scramble = cols.getOrNull(2) ?: ""
                dateStr = cols.getOrNull(3)
            }

            val epoch = dateStr?.let { runCatching { iso.parse(it)?.time }.getOrNull() } ?: System.currentTimeMillis()
            solves.add(
                SolveEntity(
                    sessionId = 0,
                    time = timeSec,
                    penalty = penalty.rawValue,
                    scramble = scramble,
                    scrambleType = 1,
                    comment = comment,
                    dateEpochMillis = epoch
                )
            )
        }
        if (solves.isEmpty()) return emptyList()
        return listOf(ImportedSessionBundle(SessionEntity(name = defaultName), solves))
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        result.add(cur.toString())
        return result
    }
}

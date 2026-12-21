package com.enderdev.cubetime.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class Penalty(val rawValue: Int, val exportName: String?) {
    NONE(0, null),
    PLUS_TWO(1, "PlusTwo"),
    DNF(2, "DNF");

    companion object {
        fun fromRaw(raw: Int): Penalty = entries.firstOrNull { it.rawValue == raw } ?: NONE
    }
}

enum class SessionType(val rawValue: Int, val displayName: String) {
    STANDARD(0, "Standard"),
    ALG_TRAINER(1, "Algorithm Trainer"),
    MULTIPHASE(2, "Multiphase"),
    PLAYGROUND(3, "Playground"),
    COMPSIM(4, "Compsim"),
    TIMER_ONLY(5, "Timer Only");

    companion object {
        fun fromRaw(raw: Int): SessionType = entries.firstOrNull { it.rawValue == raw } ?: STANDARD
    }
}

data class PuzzleType(
    val index: Int,
    val name: String,
    val cstimerName: String
)

// Matches iOS CubeTime PUZZLE_TYPES order verbatim
val PUZZLE_TYPES = listOf(
    PuzzleType(0, "2x2", "222so"),
    PuzzleType(1, "3x3", "333"),
    PuzzleType(2, "4x4", "444wca"),
    PuzzleType(3, "5x5", "555wca"),
    PuzzleType(4, "6x6", "666wca"),
    PuzzleType(5, "7x7", "777wca"),
    PuzzleType(6, "Square-1", "sqrs"),
    PuzzleType(7, "Megaminx", "mgmp"),
    PuzzleType(8, "Pyraminx", "pyrso"),
    PuzzleType(9, "Clock", "clkwca"),
    PuzzleType(10, "Skewb", "skbso"),
    PuzzleType(11, "3x3 OH", "333oh"),
    PuzzleType(12, "3x3 BLD", "333bld"),
    PuzzleType(13, "4x4 BLD", "444bld"),
    PuzzleType(14, "5x5 BLD", "555bld")
)

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sessionType: Int = SessionType.STANDARD.rawValue,
    val scrambleType: Int = 1, // 3x3 default
    val pinned: Boolean = false,
    val lastUsed: Long = System.currentTimeMillis(),
    val target: Double? = null,
    val phaseCount: Int? = null
)

@Entity(
    tableName = "solves",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class SolveEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val time: Double,
    val penalty: Int = Penalty.NONE.rawValue,
    val scramble: String = "",
    val scrambleType: Int = 1,
    val comment: String? = null,
    val dateEpochMillis: Long = System.currentTimeMillis()
) {
    val penaltyEnum: Penalty get() = Penalty.fromRaw(penalty)
    val timeIncPen: Double get() = time + if (penaltyEnum == Penalty.PLUS_TWO) 2.0 else 0.0
    val isDnf: Boolean get() = penaltyEnum == Penalty.DNF
}

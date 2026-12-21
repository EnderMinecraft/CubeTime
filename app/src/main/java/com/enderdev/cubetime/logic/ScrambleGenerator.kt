package com.enderdev.cubetime.logic

import kotlin.random.Random

/**
 * Pure-Kotlin scramble generator covering all 15 puzzle types matching iOS PUZZLE_TYPES order.
 * Keeps Android CI fast and dependency-free; can be swapped with TNoodle Java library later.
 */
object ScrambleGenerator {
    fun generate(puzzleType: Int): String = when (puzzleType) {
        0 -> generateNxN(faces = listOf("U", "R", "F"), length = 11) // 2x2
        1, 11, 12 -> generateNxN(faces = listOf("U", "D", "L", "R", "F", "B"), length = 20) // 3x3, OH, BLD
        2, 13 -> generateWideNxN(length = 40, allowTriple = false) // 4x4, 4BLD
        3, 14 -> generateWideNxN(length = 60, allowTriple = false) // 5x5, 5BLD
        4 -> generateWideNxN(length = 80, allowTriple = true) // 6x6
        5 -> generateWideNxN(length = 100, allowTriple = true) // 7x7
        6 -> generateSquare1() // Square-1
        7 -> generateMegaminx() // Megaminx
        8 -> generatePyraminx() // Pyraminx
        9 -> generateClock() // Clock
        10 -> generateSkewb() // Skewb
        else -> generateNxN(faces = listOf("U", "D", "L", "R", "F", "B"), length = 20)
    }

    private fun generateNxN(faces: List<String>, length: Int): String {
        val suffixes = listOf("", "'", "2")
        val moves = mutableListOf<String>()
        var lastAxis = -1
        var lastFace = -1

        while (moves.size < length) {
            val faceIdx = Random.nextInt(faces.size)
            val axis = if (faces.size == 6) faceIdx / 2 else faceIdx
            if (faceIdx == lastFace) continue
            if (faces.size == 6 && axis == lastAxis && moves.size >= 2) {
                val prevFace = faces.indexOf(moves[moves.size - 2].take(1))
                if (prevFace / 2 == axis) continue
            }
            lastFace = faceIdx
            lastAxis = axis
            moves.add(faces[faceIdx] + suffixes.random())
        }
        return moves.joinToString(" ")
    }

    private fun generateWideNxN(length: Int, allowTriple: Boolean): String {
        val baseFaces = listOf("U", "D", "L", "R", "F", "B")
        val suffixes = listOf("", "'", "2")
        val moves = mutableListOf<String>()
        var lastAxis = -1

        while (moves.size < length) {
            val faceIdx = Random.nextInt(baseFaces.size)
            val axis = faceIdx / 2
            if (axis == lastAxis) continue
            lastAxis = axis
            val face = baseFaces[faceIdx]
            val layer = when {
                allowTriple -> listOf("", "w", "3$face".take(1)).random()
                else -> if (Random.nextBoolean()) "w" else ""
            }
            val move = if (allowTriple && layer == "3") {
                "3${face}w${suffixes.random()}"
            } else {
                "$face$layer${suffixes.random()}"
            }
            moves.add(move)
        }
        return moves.joinToString(" ")
    }

    private fun generatePyraminx(): String {
        val faces = listOf("U", "L", "R", "B")
        val tips = listOf("u", "l", "r", "b")
        val suffixes = listOf("", "'")
        val moves = mutableListOf<String>()
        var last = -1
        repeat(10) {
            var idx = Random.nextInt(faces.size)
            while (idx == last) idx = Random.nextInt(faces.size)
            last = idx
            moves.add(faces[idx] + suffixes.random())
        }
        tips.forEach { tip ->
            val turn = Random.nextInt(3)
            if (turn == 1) moves.add(tip)
            else if (turn == 2) moves.add("$tip'")
        }
        return moves.joinToString(" ")
    }

    private fun generateSkewb(): String {
        val faces = listOf("U", "L", "R", "B")
        val suffixes = listOf("", "'")
        val moves = mutableListOf<String>()
        var last = -1
        repeat(9) {
            var idx = Random.nextInt(faces.size)
            while (idx == last) idx = Random.nextInt(faces.size)
            last = idx
            moves.add(faces[idx] + suffixes.random())
        }
        return moves.joinToString(" ")
    }

    private fun generateClock(): String {
        val front = listOf("UR", "DR", "DL", "UL", "U", "R", "D", "L", "ALL")
        val back = listOf("U", "R", "D", "L", "ALL")
        fun randTick(): String {
            val v = Random.nextInt(-5, 7)
            return if (v >= 0) "${v}+" else "${-v}-"
        }
        val parts = mutableListOf<String>()
        front.forEach { parts.add("$it${randTick()}") }
        parts.add("y2")
        back.forEach { parts.add("$it${randTick()}") }
        return parts.joinToString(" ")
    }

    private fun generateMegaminx(): String {
        val lines = mutableListOf<String>()
        repeat(7) {
            val row = mutableListOf<String>()
            repeat(5) {
                row.add(if (Random.nextBoolean()) "R++" else "R--")
                row.add(if (Random.nextBoolean()) "D++" else "D--")
            }
            row.add(if (Random.nextBoolean()) "U" else "U'")
            lines.add(row.joinToString(" "))
        }
        return lines.joinToString("\n")
    }

    private fun generateSquare1(): String {
        val parts = mutableListOf<String>()
        repeat(12) {
            val top = Random.nextInt(-5, 7)
            val bot = Random.nextInt(-5, 7)
            parts.add("($top,$bot)")
        }
        return parts.joinToString(" / ")
    }
}

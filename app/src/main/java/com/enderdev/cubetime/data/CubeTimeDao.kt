package com.enderdev.cubetime.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CubeTimeDao {
    @Query("SELECT * FROM sessions ORDER BY pinned DESC, lastUsed DESC, name ASC")
    fun observeSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY pinned DESC, lastUsed DESC, name ASC")
    suspend fun getAllSessions(): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Long): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Delete
    suspend fun deleteSession(session: SessionEntity)

    @Query("SELECT * FROM solves WHERE sessionId = :sessionId ORDER BY dateEpochMillis DESC")
    fun observeSolvesForSession(sessionId: Long): Flow<List<SolveEntity>>

    @Query("SELECT * FROM solves WHERE sessionId = :sessionId ORDER BY dateEpochMillis ASC")
    suspend fun getSolvesForSessionAsc(sessionId: Long): List<SolveEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSolve(solve: SolveEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSolves(solves: List<SolveEntity>)

    @Update
    suspend fun updateSolve(solve: SolveEntity)

    @Delete
    suspend fun deleteSolve(solve: SolveEntity)
}

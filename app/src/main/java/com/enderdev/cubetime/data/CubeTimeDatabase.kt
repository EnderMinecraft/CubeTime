package com.enderdev.cubetime.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SessionEntity::class, SolveEntity::class],
    version = 1,
    exportSchema = false
)
abstract class CubeTimeDatabase : RoomDatabase() {
    abstract fun dao(): CubeTimeDao

    companion object {
        @Volatile
        private var INSTANCE: CubeTimeDatabase? = null

        fun getInstance(context: Context): CubeTimeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CubeTimeDatabase::class.java,
                    "cubetime.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

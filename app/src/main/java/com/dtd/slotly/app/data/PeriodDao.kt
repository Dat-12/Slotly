package com.dtd.slotly.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PeriodDao {
    @Query("SELECT * FROM periods WHERE `day` = :day ORDER BY startMinute")
    fun observeDay(day: Int): Flow<List<PeriodEntity>>

    @Query("SELECT * FROM periods ORDER BY `day`, startMinute")
    suspend fun all(): List<PeriodEntity>

    @Query("SELECT * FROM periods ORDER BY `day`, startMinute")
    fun observeAll(): Flow<List<PeriodEntity>>

    @Query("DELETE FROM periods WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Insert
    suspend fun insert(entity: PeriodEntity): Long

    @Update
    suspend fun update(entity: PeriodEntity)

    @Delete
    suspend fun delete(entity: PeriodEntity)

    @Query("UPDATE periods SET note = :note WHERE id = :id")
    suspend fun updateNote(id: Long, note: String)

    @Query("DELETE FROM periods")
    suspend fun clearAll()
}

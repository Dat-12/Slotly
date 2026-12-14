package com.dtd.slotly.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    // Sự kiện không giờ xếp trước, rồi theo giờ.
    @Query("SELECT * FROM events WHERE dateIso = :iso ORDER BY timeIso IS NULL DESC, timeIso ASC, id ASC")
    suspend fun byDate(iso: String): List<EventEntity>

    // Sự kiện còn dùng (hôm nay trở đi) cho màn danh sách.
    @Query("SELECT * FROM events WHERE dateIso >= :iso ORDER BY dateIso ASC, timeIso IS NULL DESC, timeIso ASC, id ASC")
    fun observeFrom(iso: String): Flow<List<EventEntity>>

    @Query("SELECT * FROM events ORDER BY dateIso DESC, timeIso ASC")
    fun observeAll(): Flow<List<EventEntity>>

    @Insert
    suspend fun insert(entity: EventEntity): Long

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun deleteById(id: Long)
}

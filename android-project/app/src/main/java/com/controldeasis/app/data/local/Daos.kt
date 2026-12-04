package com.controldeasis.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Query("SELECT * FROM events ORDER BY date ASC, time ASC")
    fun observeAllEvents(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events ORDER BY date ASC, time ASC")
    suspend fun getAllEvents(): List<EventEntity>

    @Query("SELECT * FROM events WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): EventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: EventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(events: List<EventEntity>)

    @Delete
    suspend fun delete(event: EventEntity)

    @Query("DELETE FROM events")
    suspend fun clearAll()
}

@Dao
interface PersonDao {
    @Query("SELECT * FROM people ORDER BY fullName ASC")
    fun observeAllPeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people ORDER BY fullName ASC")
    suspend fun getAllPeople(): List<PersonEntity>

    @Query("SELECT * FROM people WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun findByNormalizedName(normalizedName: String): PersonEntity?

    @Query("SELECT * FROM people WHERE employeeNumber = :employeeNumber AND employeeNumber != '' LIMIT 1")
    suspend fun findByEmployeeNumber(employeeNumber: String): PersonEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(person: PersonEntity)

    @Update
    suspend fun update(person: PersonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(people: List<PersonEntity>)

    @Delete
    suspend fun delete(person: PersonEntity)

    @Query("DELETE FROM people")
    suspend fun clearAll()
}

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendances")
    fun observeAllAttendances(): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendances WHERE eventId = :eventId")
    fun observeByEvent(eventId: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendances")
    suspend fun getAllAttendances(): List<AttendanceEntity>

    @Query("SELECT * FROM attendances WHERE eventId = :eventId")
    suspend fun getByEvent(eventId: String): List<AttendanceEntity>

    @Query("SELECT * FROM attendances WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AttendanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: AttendanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<AttendanceEntity>)

    @Query("DELETE FROM attendances WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM attendances")
    suspend fun clearAll()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM attendance_history ORDER BY timestamp DESC")
    fun observeAllHistory(): Flow<List<AttendanceHistoryEntity>>

    @Query("SELECT * FROM attendance_history WHERE eventId = :eventId ORDER BY timestamp DESC")
    fun observeByEvent(eventId: String): Flow<List<AttendanceHistoryEntity>>

    @Query("SELECT * FROM attendance_history WHERE attendanceId = :attendanceId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestForAttendance(attendanceId: String): AttendanceHistoryEntity?

    @Query("SELECT * FROM attendance_history ORDER BY timestamp DESC")
    suspend fun getAllHistory(): List<AttendanceHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AttendanceHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<AttendanceHistoryEntity>)

    @Query("DELETE FROM attendance_history")
    suspend fun clearAll()
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 'app_settings' LIMIT 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 'app_settings' LIMIT 1")
    suspend fun getSettings(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)
}

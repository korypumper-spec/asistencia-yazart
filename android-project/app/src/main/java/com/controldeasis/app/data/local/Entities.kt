package com.controldeasis.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
enum class AttendanceStatus(val labelEs: String) {
    PENDIENTE("Pendiente"),
    CONFIRMADO("Confirmado"),
    ASISTIO("Asistió"),
    NO_ASISTIO("No asistió"),
    CANCELADO("Cancelado")
}

@Serializable
@Entity(
    tableName = "events",
    indices = [
        Index(value = ["date"]),
        Index(value = ["name"])
    ]
)
data class EventEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val date: String, // YYYY-MM-DD
    val time: String, // HH:mm
    val location: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "people",
    indices = [
        Index(value = ["normalizedName"], unique = true),
        Index(value = ["employeeNumber"])
    ]
)
data class PersonEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val normalizedName: String,
    val employeeNumber: String,
    val phone: String,
    val department: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
    val idPhotoUri: String = "",
    val gender: String = "",
    val height: String = "",
    val shirtSize: String = ""
)

@Serializable
@Entity(
    tableName = "attendances",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["eventId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["eventId", "personId"], unique = true),
        Index(value = ["eventId"]),
        Index(value = ["personId"]),
        Index(value = ["status"])
    ]
)
data class AttendanceEntity(
    @PrimaryKey val id: String,
    val eventId: String,
    val personId: String,
    val status: AttendanceStatus,
    val confirmedAt: Long?,
    val attendedAt: Long?,
    val updatedAt: Long,
    val notes: String = ""
)

@Serializable
@Entity(
    tableName = "attendance_history",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["eventId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["eventId"]),
        Index(value = ["attendanceId"]),
        Index(value = ["timestamp"])
    ]
)
data class AttendanceHistoryEntity(
    @PrimaryKey val id: String,
    val eventId: String,
    val personId: String,
    val attendanceId: String,
    val previousStatus: AttendanceStatus?,
    val newStatus: AttendanceStatus,
    val actionLabel: String,
    val timestamp: Long,
    val note: String = ""
)

@Serializable
@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: String = "app_settings",
    val commercialName: String = "Control de Asistencia",
    val organizationName: String = "Mi Organización",
    val logoBase64: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

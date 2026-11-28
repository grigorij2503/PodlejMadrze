package pl.pointblank.podlejmadrze.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import pl.pointblank.podlejmadrze.domain.Hemisphere
import pl.pointblank.podlejmadrze.domain.MoistureCheck
import pl.pointblank.podlejmadrze.domain.Plant
import pl.pointblank.podlejmadrze.domain.PlantCategory
import pl.pointblank.podlejmadrze.domain.PlantDetails
import pl.pointblank.podlejmadrze.domain.Settings

@Entity(tableName = "user_plants")
data class UserPlant(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val speciesId: String?,
    val name: String,
    val location: String,
    val notes: String,
    val photoName: String?,
    val preferredMoisture: Int,
    val winterMultiplier: Double,
    val learnedDays: Double,
    val lastWateredDay: Long? = null,
    val followUpDay: Long? = null,
    val createdDay: Long,
) {
    fun toDomain(category: PlantCategory? = null, lastCheckedDay: Long? = null) = Plant(
        id, speciesId, name, location, notes, photoName, preferredMoisture, winterMultiplier, learnedDays,
        lastWateredDay?.let(LocalDate::ofEpochDay), followUpDay?.let(LocalDate::ofEpochDay),
        LocalDate.ofEpochDay(createdDay),
        category, lastCheckedDay?.let(LocalDate::ofEpochDay),
    )
}

@Entity(
    tableName = "moisture_logs",
    foreignKeys = [ForeignKey(
        entity = UserPlant::class,
        parentColumns = ["id"],
        childColumns = ["plantId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["plantId", "checkedAtMillis"])],
)
data class MoistureLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plantId: Long,
    val checkedAtMillis: Long,
    val checkedDay: Long,
    val moisture: Int,
    val watered: Boolean,
    val learnedDays: Double,
) {
    fun toDomain() = MoistureCheck(
        id, Instant.ofEpochMilli(checkedAtMillis), LocalDate.ofEpochDay(checkedDay),
        moisture, watered, learnedDays,
    )
}

data class PlantWithLogs(
    @Embedded val plant: UserPlant,
    @Relation(parentColumn = "id", entityColumn = "plantId") val logs: List<MoistureLog>,
) {
    fun toDomain(category: PlantCategory?) = PlantDetails(
        plant.toDomain(category, logs.maxByOrNull { it.id }?.checkedDay),
        logs.sortedWith(compareByDescending<MoistureLog> { it.checkedAtMillis }.thenByDescending { it.id })
            .map(MoistureLog::toDomain),
    )
}

data class PlantWithLatestCheck(@Embedded val plant: UserPlant, val lastCheckedDay: Long?) {
    fun toDomain(categories: Map<String, PlantCategory>) =
        plant.toDomain(categories[plant.speciesId], lastCheckedDay)
}

private const val SCHEDULED_PLANTS = """
    SELECT p.*, (SELECT checkedDay FROM moisture_logs WHERE plantId = p.id
                 ORDER BY id DESC LIMIT 1) AS lastCheckedDay FROM user_plants AS p
"""

@Entity(tableName = "app_settings")
data class SettingsRow(
    @PrimaryKey val id: Int = 1,
    val hemisphere: String = Hemisphere.NORTH.name,
    val remindersEnabled: Boolean = false,
    val reminderMinuteOfDay: Int = 9 * 60,
    val lastSummaryDay: Long? = null,
    val pro: Boolean = false,
    val rewardedSlots: Int = 0,
) {
    fun toDomain() = Settings(
        Hemisphere.valueOf(hemisphere), remindersEnabled,
        LocalTime.ofSecondOfDay(reminderMinuteOfDay * 60L),
        lastSummaryDay?.let(LocalDate::ofEpochDay), pro, rewardedSlots,
    )
}

@Dao
interface PlantDao {
    @Query(SCHEDULED_PLANTS)
    fun observeAll(): Flow<List<PlantWithLatestCheck>>

    @Transaction
    @Query("SELECT * FROM user_plants WHERE id = :id")
    fun observeDetails(id: Long): Flow<PlantWithLogs?>

    @Query(SCHEDULED_PLANTS)
    suspend fun all(): List<PlantWithLatestCheck>

    @Query("SELECT * FROM user_plants WHERE id = :id")
    suspend fun find(id: Long): UserPlant?

    @Query("SELECT COUNT(*) FROM user_plants")
    suspend fun count(): Int

    @Insert
    suspend fun insert(plant: UserPlant): Long

    @Update
    suspend fun update(plant: UserPlant)

    @Query("DELETE FROM user_plants WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertCheck(log: MoistureLog): Long

    @Query("SELECT MAX(id) FROM moisture_logs WHERE plantId = :plantId")
    suspend fun latestCheckId(plantId: Long): Long?

    @Query("DELETE FROM moisture_logs WHERE id = :id")
    suspend fun deleteCheck(id: Long)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observe(): Flow<SettingsRow?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun get(): SettingsRow?

    @Upsert
    suspend fun save(settings: SettingsRow)
}

@Database(entities = [UserPlant::class, MoistureLog::class, SettingsRow::class], version = 1)
abstract class SoilDatabase : RoomDatabase() {
    abstract fun plants(): PlantDao
    abstract fun preferences(): SettingsDao
}

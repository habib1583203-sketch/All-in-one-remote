package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HomeDao {
    @Query("SELECT * FROM homes ORDER BY isDefault DESC, name ASC")
    fun observeHomes(): Flow<List<HomeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHome(home: HomeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHomes(homes: List<HomeEntity>)

    @Query("DELETE FROM homes WHERE id = :id AND isDefault = 0")
    suspend fun deleteHome(id: String)

    @Query("SELECT * FROM rooms ORDER BY sortOrder ASC, name ASC")
    fun observeRooms(): Flow<List<RoomEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoom(room: RoomEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRooms(rooms: List<RoomEntity>)

    @Query("UPDATE rooms SET name = :name WHERE id = :id")
    suspend fun renameRoom(id: String, name: String)

    @Query("DELETE FROM rooms WHERE id = :id")
    suspend fun deleteRoom(id: String)
}

@Dao
interface DeviceProfileDao {
    @Query("SELECT * FROM device_profiles ORDER BY category ASC, brand ASC, model ASC")
    fun observeProfiles(): Flow<List<DeviceProfileEntity>>

    @Query("SELECT COUNT(*) FROM device_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(profiles: List<DeviceProfileEntity>)
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices ORDER BY isFavorite DESC, name ASC")
    fun observeDevices(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DeviceEntity?

    @Query("SELECT COUNT(*) FROM devices")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(devices: List<DeviceEntity>)

    @Query("UPDATE devices SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE devices SET connectionState = :state, isOnline = :online, lastSeenAt = :seenAt WHERE id = :id")
    suspend fun updateConnection(id: String, state: String, online: Boolean, seenAt: Long)

    @Query("UPDATE devices SET isPaired = :paired, connectionState = :state, isOnline = :online WHERE id = :id")
    suspend fun updatePaired(id: String, paired: Boolean, state: String, online: Boolean)

    @Query("UPDATE devices SET name = :name WHERE id = :id")
    suspend fun renameDevice(id: String, name: String)

    @Query("UPDATE devices SET roomId = :roomId WHERE id = :id")
    suspend fun assignRoom(id: String, roomId: String?)

    @Query("DELETE FROM devices WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM devices")
    suspend fun deleteAll()
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM trusted_sessions ORDER BY isActive DESC, createdAt DESC")
    fun observeSessions(): Flow<List<TrustedSessionEntity>>

    @Query("SELECT * FROM trusted_sessions WHERE deviceId = :deviceId AND isActive = 1 LIMIT 1")
    suspend fun getActiveForDevice(deviceId: String): TrustedSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: TrustedSessionEntity)

    @Query("UPDATE trusted_sessions SET isActive = 0 WHERE sessionId = :sessionId")
    suspend fun revoke(sessionId: String)

    @Query("UPDATE trusted_sessions SET isActive = 0")
    suspend fun revokeAll()

    @Query("DELETE FROM trusted_sessions WHERE expiresAt < :now AND isTrusted = 0")
    suspend fun purgeExpired(now: Long)
}

@Dao
interface GroupDao {
    @Query("SELECT * FROM device_groups ORDER BY name ASC")
    fun observeGroups(): Flow<List<DeviceGroupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(group: DeviceGroupEntity)

    @Query("DELETE FROM device_groups WHERE groupId = :groupId")
    suspend fun delete(groupId: String)
}

@Dao
interface CustomLayoutDao {
    @Query("SELECT * FROM custom_remote_layouts")
    fun observeLayouts(): Flow<List<CustomRemoteLayoutEntity>>

    @Query("SELECT * FROM custom_remote_layouts WHERE deviceId = :deviceId LIMIT 1")
    suspend fun getForDevice(deviceId: String): CustomRemoteLayoutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(layout: CustomRemoteLayoutEntity)
}

@Dao
interface CommandHistoryDao {
    @Query("SELECT * FROM command_history ORDER BY timestamp DESC LIMIT 200")
    fun observeHistory(): Flow<List<CommandHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: CommandHistoryEntity)

    @Query("DELETE FROM command_history WHERE timestamp < :olderThan")
    suspend fun purgeOlderThan(olderThan: Long)

    @Query("DELETE FROM command_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM command_history")
    suspend fun clearAll()
}

@Dao
interface AutomationDao {
    @Query("SELECT * FROM automations ORDER BY isEnabled DESC, name ASC")
    fun observeAutomations(): Flow<List<AutomationEntity>>

    @Query("SELECT * FROM automation_runs ORDER BY startedAt DESC LIMIT 100")
    fun observeRuns(): Flow<List<AutomationRunEntity>>

    @Query("SELECT COUNT(*) FROM automations")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(automation: AutomationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(automations: List<AutomationEntity>)

    @Query("UPDATE automations SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE automations SET lastRunAt = :runAt, lastRunStatus = :status WHERE id = :id")
    suspend fun updateLastRun(id: String, runAt: Long, status: String)

    @Query("DELETE FROM automations WHERE id = :id")
    suspend fun delete(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRun(run: AutomationRunEntity)

    @Query("DELETE FROM automation_runs")
    suspend fun clearRuns()
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY timestamp DESC LIMIT 100")
    fun observeNotifications(): Flow<List<AppNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: AppNotificationEntity)

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM notifications")
    suspend fun clearAll()
}

@Dao
interface SecurityLogDao {
    @Query("SELECT * FROM security_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeLogs(): Flow<List<SecurityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: SecurityLogEntity)

    @Query("DELETE FROM security_logs WHERE timestamp < :olderThan")
    suspend fun purgeOlderThan(olderThan: Long)

    @Query("DELETE FROM security_logs")
    suspend fun clearAll()
}

@Dao
interface PluginDao {
    @Query("SELECT * FROM plugin_registry ORDER BY name ASC")
    fun observePlugins(): Flow<List<PluginEntity>>

    @Query("SELECT COUNT(*) FROM plugin_registry")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(plugins: List<PluginEntity>)

    @Query("UPDATE plugin_registry SET isEnabled = :enabled WHERE pluginId = :pluginId")
    suspend fun setEnabled(pluginId: String, enabled: Boolean)
}

@Dao
interface PendingSyncDao {
    @Query("SELECT * FROM pending_sync_ops WHERE userId = :userId ORDER BY createdAt ASC")
    fun observeForUser(userId: String): Flow<List<PendingSyncOpEntity>>

    @Query("SELECT * FROM pending_sync_ops WHERE userId = :userId ORDER BY createdAt ASC")
    suspend fun listForUser(userId: String): List<PendingSyncOpEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(op: PendingSyncOpEntity)

    @Query("DELETE FROM pending_sync_ops WHERE opId = :opId")
    suspend fun remove(opId: String)

    @Query("UPDATE pending_sync_ops SET retryCount = retryCount + 1, lastError = :error WHERE opId = :opId")
    suspend fun markFailed(opId: String, error: String)

    @Query("DELETE FROM pending_sync_ops WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

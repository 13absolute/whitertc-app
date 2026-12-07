package com.whitertc.data.db

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.Migration
import androidx.sqlite.execSQL
import com.whitertc.data.db.dao.ConnectionProfileDao
import com.whitertc.data.db.dao.VpnConfigDao
import com.whitertc.data.db.entity.ConnectionProfileEntity
import com.whitertc.data.db.entity.VpnConfigEntity

@Database(
    entities = [VpnConfigEntity::class, ConnectionProfileEntity::class],
    version = 11,
    exportSchema = false
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun vpnConfigDao(): VpnConfigDao
    abstract fun connectionProfileDao(): ConnectionProfileDao

    companion object {
        val MIGRATION_10_11: Migration = Migration(10, 11) { connection ->
            val tables = listOf("connection_profiles", "vpn_config")
            for (table in tables) {
                connection.execSQL("ALTER TABLE $table ADD COLUMN dnsDomain TEXT NOT NULL DEFAULT ''")
                connection.execSQL("ALTER TABLE $table ADD COLUMN dnsResolvers TEXT NOT NULL DEFAULT ''")
                connection.execSQL("ALTER TABLE $table ADD COLUMN dnsStealthLabels INTEGER NOT NULL DEFAULT 0")
                connection.execSQL("ALTER TABLE $table ADD COLUMN dnsMaxQps REAL NOT NULL DEFAULT 0.0")
                connection.execSQL("ALTER TABLE $table ADD COLUMN dnsAutoScan INTEGER NOT NULL DEFAULT 1")
                connection.execSQL("ALTER TABLE $table ADD COLUMN dnsSyncUrl TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

package com.gameadshield.data

import android.content.Context
import androidx.room.*
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

@Entity data class Rule(@PrimaryKey val domain: String, val allow: Boolean)
@Entity data class GameProfile(@PrimaryKey val pkg: String, val label: String, val bypass: Boolean)

@Dao interface RuleDao {
    @Query("SELECT * FROM Rule ORDER BY domain") fun all(): Flow<List<Rule>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(r: Rule)
    @Delete suspend fun del(r: Rule)
}
@Dao interface ProfileDao {
    @Query("SELECT * FROM GameProfile ORDER BY label") fun all(): Flow<List<GameProfile>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(p: GameProfile)
    @Query("DELETE FROM GameProfile WHERE pkg = :pkg") suspend fun del(pkg: String)
}
@Database(entities = [Rule::class, GameProfile::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun rules(): RuleDao
    abstract fun profiles(): ProfileDao
    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "shield.db").build().also { inst = it }
        }
    }
}

/** Encrypted settings (AES-256). Nothing here leaves the device. */
class Settings(ctx: Context) {
    private val p = EncryptedSharedPreferences.create(
        ctx, "secure_settings", MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    var upstreamDns: String get() = p.getString("dns", "1.1.1.1")!!; set(v) = p.edit().putString("dns", v).apply()
    var gamingMode: Boolean get() = p.getBoolean("gaming", false); set(v) = p.edit().putBoolean("gaming", v).apply()
    var autoUpdate: Boolean get() = p.getBoolean("auto", true); set(v) = p.edit().putBoolean("auto", v).apply()
    var totalBlocked: Long get() = p.getLong("blocked", 0); set(v) = p.edit().putLong("blocked", v).apply()
    var totalQueries: Long get() = p.getLong("queries", 0); set(v) = p.edit().putLong("queries", v).apply()
    var lists: Set<String>
        get() = p.getStringSet("lists", setOf("https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"))!!
        set(v) = p.edit().putStringSet("lists", v).apply()
}

data class LogEntry(val domain: String, val blocked: Boolean, val time: Long)
object Stats {
    val blocked = MutableStateFlow(0L)
    val total = MutableStateFlow(0L)
    val recent = MutableStateFlow<List<LogEntry>>(emptyList())
    fun record(domain: String, wasBlocked: Boolean) {
        total.update { it + 1 }
        if (wasBlocked) blocked.update { it + 1 }
        recent.update { (listOf(LogEntry(domain, wasBlocked, System.currentTimeMillis())) + it).take(40) }
    }
}

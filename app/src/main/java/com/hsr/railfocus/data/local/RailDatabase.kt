package com.hsr.railfocus.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.hsr.railfocus.data.local.dataaccess.EdgeDataAccess
import com.hsr.railfocus.data.local.dataaccess.EdgeGeometryDataAccess
import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.entity.EdgeEntity
import com.hsr.railfocus.data.local.entity.EdgeGeometryEntity
import com.hsr.railfocus.data.local.entity.StationEntity

/**
 * Rail Focus 静态资源数据库
 *
 * 预置数据库方案：包含车站和线路等只读数据。
 * 更新策略：每次启动对 assets 中的 rail_focus.db 计算 SHA-256，
 * 与上次复制时保存的哈希比较；不一致说明数据文件有更新，
 * 删除本地副本让 Room 重新从 assets 复制，无需手动提升 versionCode。
 *
 * 注意：不使用 fallbackToDestructiveMigration()。这是只读预置库，
 * 如果实体结构与 assets 中的数据库文件不一致（例如升级了表结构却忘了
 * 重新生成 rail_focus.db），应该在开发阶段直接崩溃暴露问题，
 * 而不是静默删表导致线上数据"看似正常实则全空"。
 */
@Database(
    entities = [
        StationEntity::class,
        EdgeEntity::class,
        EdgeGeometryEntity::class,
    ],
    version = 2, // 升级至真实 OSM 物理铁路路网 + edge_geometries 折线表
    exportSchema = false,
)
abstract class RailDatabase : RoomDatabase() {
    abstract fun stationDataAccess(): StationDataAccess
    abstract fun edgeDataAccess(): EdgeDataAccess
    abstract fun edgeGeometryDataAccess(): EdgeGeometryDataAccess

    companion object {
        const val DATABASE_NAME = "rail_static.db"
        private const val ASSET_PATH = "databases/rail_focus.db"
        private const val PREFS_NAME = "rail_db_prefs"
        private const val KEY_ASSET_HASH = "last_asset_hash"
        private const val KEY_APK_STAMP = "last_apk_stamp"

        @Volatile
        private var INSTANCE: RailDatabase? = null

        fun getInstance(context: Context): RailDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): RailDatabase {
            val appContext = context.applicationContext

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val currentApkStamp = computeApkStamp(appContext)
            val savedApkStamp = prefs.getString(KEY_APK_STAMP, null)
            val dbExists = appContext.getDatabasePath(DATABASE_NAME).exists()

            // 仅在首次安装、APK 覆盖更新（versionCode/lastUpdateTime 变化）或本地库缺失时才计算 SHA-256，
            // 日常冷启动直接跳过 3.36MB 全文件哈希，消除主线程 I/O 阻塞。
            var assetChanged = false
            var computedHash: String? = null
            if (!dbExists || currentApkStamp == null || currentApkStamp != savedApkStamp) {
                computedHash = computeAssetHash(appContext)
                assetChanged = computedHash != null &&
                    computedHash != prefs.getString(KEY_ASSET_HASH, null)
                if (assetChanged) {
                    appContext.deleteDatabase(DATABASE_NAME)
                }
            }

            val database = Room.databaseBuilder(
                appContext,
                RailDatabase::class.java,
                DATABASE_NAME
            )
                .createFromAsset(ASSET_PATH)
                .build()

            if (computedHash != null || (currentApkStamp != null && currentApkStamp != savedApkStamp)) {
                prefs.edit().apply {
                    if (computedHash != null) putString(KEY_ASSET_HASH, computedHash)
                    if (currentApkStamp != null) putString(KEY_APK_STAMP, currentApkStamp)
                }.apply()
            }

            return database
        }

        private fun computeApkStamp(context: Context): String? {
            return try {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                "${info.longVersionCode}_${info.lastUpdateTime}"
            } catch (_: Exception) {
                null
            }
        }

        /** 计算 assets 中预置数据库文件的 SHA-256；读取失败返回 null（不动现有数据库）。 */
        private fun computeAssetHash(context: Context): String? {
            return try {
                context.assets.open(ASSET_PATH).use { input ->
                    val md = java.security.MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        md.update(buffer, 0, read)
                    }
                    md.digest().joinToString("") { "%02x".format(it) }
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

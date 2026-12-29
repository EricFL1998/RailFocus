package com.hsr.railfocus.weather

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.data.local.UserDatabase
import com.hsr.railfocus.data.remote.BackendHttpClient
import com.hsr.railfocus.data.remote.weather.WeatherApi
import com.hsr.railfocus.data.repository.WeatherRepository
import com.hsr.railfocus.util.GeoGrid
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WeatherInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun versionNineKeepsExistingWeatherAsAnUnattributedFallback() = runBlocking {
        // Create an isolated copy of the old schema. Never delete rows from the real user database.
        val name = "weather-migration-" + System.nanoTime() + ".db"
        val before = Room.databaseBuilder(context, UserDatabase::class.java, name).build()
        try {
            val sql = before.openHelper.writableDatabase
            sql.execSQL("DROP TABLE weather_cache")
            sql.execSQL(
                """CREATE TABLE weather_cache (
                    gridKey TEXT NOT NULL PRIMARY KEY, locationKey TEXT NOT NULL,
                    areaName TEXT NOT NULL, cityName TEXT NOT NULL, provinceName TEXT NOT NULL,
                    weatherCode INTEGER NOT NULL, temperatureC REAL NOT NULL,
                    geoFetchedAt INTEGER NOT NULL DEFAULT 0, weatherFetchedAt INTEGER NOT NULL
                )"""
            )
            sql.execSQL(
                "INSERT INTO weather_cache VALUES ('34.7,113.6','weathercn:101180109','中原','郑州','河南',7,21,1,2)"
            )
            sql.version = 9
            before.close()
            val after = Room.databaseBuilder(context, UserDatabase::class.java, name)
                .addMigrations(UserDatabase.MIGRATION_9_10)
                .build()
            try {
                val repository = WeatherRepository(WeatherApi(BackendHttpClient()), after.weatherDataAccess())
                val cached = checkNotNull(repository.getCachedWeather(34.7, 113.6))
                assertTrue(cached.stale)
                assertEquals("郑州", cached.cityName)
                assertEquals(7, cached.weatherCode)
                assertEquals("", cached.source)
                assertTrue(cached.attributions.isEmpty())
            } finally {
                after.close()
            }
        } finally {
            if (before.isOpen) before.close()
            context.deleteDatabase(name)
        }
    }

    /** Opt in with -e weather true. Exercise only a public station coordinate. */
    @Test(timeout = 35_000)
    fun stationObservationSurvivesARepositoryRestart() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("weather") == "true")
        val db = Room.inMemoryDatabaseBuilder(context, UserDatabase::class.java).build()
        try {
            val api = WeatherApi(BackendHttpClient())
            val repository = WeatherRepository(api, db.weatherDataAccess())
            val first = checkNotNull(repository.getWeather(31.9728, 118.8047)) { "No station observation" }
            assertEquals("和风天气", first.source)
            assertTrue(first.weatherCode in 0..58)
            assertTrue(first.temperatureC in -90.0..90.0)
            assertTrue(first.observedAt > 0L)
            val restarted = WeatherRepository(api, db.weatherDataAccess())
            val cached = restarted.getCachedWeather(31.9728, 118.8047)
            assertNotNull(cached)
            assertEquals(first, cached)
        } finally {
            db.close()
        }
    }

    @Test
    fun geoGrid_sameStationAreaSharesOneCell() {
        assertEquals(GeoGrid.keyOf(34.7594, 113.7736), GeoGrid.keyOf(34.7620, 113.7690))
    }
}

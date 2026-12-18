package com.shibma.launcher.core.system

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Optional lightweight weather fetcher (no API key, disabled by default on Low RAM devices).
 */
object WeatherRepository {
    private val executor = Executors.newSingleThreadExecutor()

    fun fetchWeatherAsync(coordsPair: String, onResult: (String?) -> Unit) {
        executor.execute {
            val parts = coordsPair.split(",").mapNotNull { it.trim().toDoubleOrNull() }
            if (parts.size != 2) {
                onResult(null)
                return@execute
            }
            val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=${parts[0]}&longitude=${parts[1]}&current_weather=true"
            val result = runCatching {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                }
                conn.inputStream.bufferedReader().use { reader ->
                    val json = JSONObject(reader.readText())
                    val cw = json.optJSONObject("current_weather") ?: return@use null
                    val temp = cw.optDouble("temperature")
                    val wind = cw.optDouble("windspeed")
                    "${temp.toInt()}°C · Wind ${wind.toInt()} km/h"
                }
            }.getOrNull()
            onResult(result)
        }
    }
}

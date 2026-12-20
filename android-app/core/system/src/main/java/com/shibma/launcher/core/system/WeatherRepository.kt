package com.shibma.launcher.core.system

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

data class WeatherCityResult(
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double
) {
    fun coordsPair(): String = "$latitude,$longitude"
    fun displayLabel(): String = listOf(name, region, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

/**
 * Keyless global weather & geocoding repository (Open-Meteo).
 * Supports city search worldwide, °C / °F toggle, and friendly sky conditions.
 */
object WeatherRepository {
    private val executor = Executors.newSingleThreadExecutor()

    fun searchCitiesAsync(query: String, onResult: (List<WeatherCityResult>) -> Unit) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            onResult(emptyList())
            return
        }
        executor.execute {
            val results = runCatching {
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val urlStr = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=6&language=en&format=json"
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 6000
                }
                try {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val arr = JSONObject(body).optJSONArray("results")
                    if (arr == null) {
                        emptyList()
                    } else {
                        val out = ArrayList<WeatherCityResult>(arr.length())
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            out.add(
                                WeatherCityResult(
                                    name = o.optString("name", ""),
                                    region = o.optString("admin1", ""),
                                    country = o.optString("country_code", o.optString("country", "")),
                                    latitude = o.optDouble("latitude", 0.0),
                                    longitude = o.optDouble("longitude", 0.0)
                                )
                            )
                        }
                        out
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(emptyList())
            onResult(results)
        }
    }

    fun fetchWeatherAsync(
        coordsPair: String,
        useFahrenheit: Boolean = false,
        onResult: (String?) -> Unit
    ) {
        if (coordsPair.isBlank()) {
            onResult(null)
            return
        }
        executor.execute {
            val parts = coordsPair.split(",").mapNotNull { it.trim().toDoubleOrNull() }
            if (parts.size != 2) {
                onResult(null)
                return@execute
            }
            val unitParam = if (useFahrenheit) "&temperature_unit=fahrenheit&wind_speed_unit=mph" else ""
            val unitSym = if (useFahrenheit) "°F" else "°C"
            val urlStr =
                "https://api.open-meteo.com/v1/forecast?latitude=${parts[0]}&longitude=${parts[1]}&current_weather=true$unitParam"
            val result = runCatching {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 5000
                }
                try {
                    conn.inputStream.bufferedReader().use { reader ->
                        val json = JSONObject(reader.readText())
                        val cw = json.optJSONObject("current_weather") ?: return@use null
                        val temp = cw.optDouble("temperature")
                        val code = cw.optInt("weathercode", -1)
                        val sky = describeWmoCode(code)
                        if (sky.isNotBlank()) "${temp.toInt()}$unitSym · $sky" else "${temp.toInt()}$unitSym"
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            onResult(result)
        }
    }

    private fun describeWmoCode(code: Int): String = when (code) {
        0 -> "Clear"
        1, 2 -> "Partly Cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
        71, 73, 75, 77, 85, 86 -> "Snow"
        95, 96, 99 -> "Storm"
        else -> ""
    }
}

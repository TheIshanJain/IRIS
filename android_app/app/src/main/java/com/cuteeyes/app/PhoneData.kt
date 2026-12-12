package com.cuteeyes.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.TimeZone

/**
 * Time, location and weather looked up on the PHONE, over the phone's own internet.
 * Used while IRIS's Wi-Fi is switched off (or not connected): the app sends them to
 * IRIS over Bluetooth so its clock, greeting and weather keep working.
 *
 * Same free services IRIS uses itself, no account or key needed:
 *   - Open-Meteo: weather and city search (open-meteo.com)
 *   - ipapi.co, with GeoJS as backup: rough location from the internet address
 */
object PhoneData {

    private data class Place(
        val city: String, val region: String, val country: String, val cc: String,
        val lat: Double, val lon: Double, val manual: Boolean,
    )

    private var cachedPlace: Place? = null
    private var cachedFor = ""
    private var cachedAt = 0L
    private const val PLACE_MAX_AGE_MS = 6 * 60 * 60 * 1000L     // look the location up again every 6 h

    /** The phone's clock and time zone: {"cmd":"time","epoch":...,"offset":...} */
    fun timeCommand(): JSONObject {
        val now = System.currentTimeMillis()
        return JSONObject()
            .put("cmd", "time")
            .put("epoch", now / 1000)
            .put("offset", TimeZone.getDefault().getOffset(now) / 1000)
    }

    /**
     * Location + current weather as a {"cmd":"wx",...} message, or null if nothing could be found.
     * Blocking network calls: run it on Dispatchers.IO.
     */
    fun weatherCommand(manualCity: String): JSONObject? {
        val place = place(manualCity.trim()) ?: return null
        val out = JSONObject()
            .put("cmd", "wx")
            .put("city", ascii(place.city)).put("region", ascii(place.region))
            .put("country", ascii(place.country)).put("cc", place.cc.uppercase())
            .put("lat", place.lat).put("lon", place.lon).put("manual", place.manual)

        val url = "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f".format(java.util.Locale.US, place.lat, place.lon) +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,is_day" +
            "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset&timezone=auto&forecast_days=1"
        val w = getJson(url)
        val c = w?.optJSONObject("current")
        if (c != null) {
            val daily = w?.optJSONObject("daily")
            fun first(key: String) = daily?.optJSONArray(key)?.opt(0)
            fun hhmm(v: Any?) = (v as? String)?.takeIf { it.length >= 16 }?.substring(11, 16) ?: ""
            out.put("temp", c.optDouble("temperature_2m", 0.0))
                .put("feels", c.optDouble("apparent_temperature", 0.0))
                .put("hum", c.optDouble("relative_humidity_2m", 0.0))
                .put("wind", c.optDouble("wind_speed_10m", 0.0))
                .put("code", c.optInt("weather_code", -1))
                .put("isDay", c.optInt("is_day", 1) == 1)
                .put("tmax", (first("temperature_2m_max") as? Number)?.toDouble() ?: 0.0)
                .put("tmin", (first("temperature_2m_min") as? Number)?.toDouble() ?: 0.0)
                .put("sunrise", hhmm(first("sunrise")))
                .put("sunset", hhmm(first("sunset")))
        }
        return out
    }

    // ------------------------------------------------------------ location

    private fun place(manualCity: String): Place? {
        val fresh = System.currentTimeMillis() - cachedAt < PLACE_MAX_AGE_MS
        cachedPlace?.let { if (fresh && cachedFor == manualCity) return it }
        val p = (if (manualCity.isNotEmpty()) cityPlace(manualCity) else ipPlace()) ?: return cachedPlace
        cachedPlace = p
        cachedFor = manualCity
        cachedAt = System.currentTimeMillis()
        return p
    }

    private fun cityPlace(city: String): Place? {
        val o = getJson(
            "https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name=" +
                URLEncoder.encode(city, "UTF-8")
        ) ?: return null
        val r = o.optJSONArray("results")?.optJSONObject(0) ?: return null
        return Place(
            r.optString("name", city), r.optString("admin1"), r.optString("country"), r.optString("country_code"),
            r.optDouble("latitude", 0.0), r.optDouble("longitude", 0.0), manual = true,
        )
    }

    private fun ipPlace(): Place? {
        getJson("https://ipapi.co/json/")?.takeIf { !it.has("error") && it.has("latitude") }?.let {
            return Place(
                it.optString("city"), it.optString("region"), it.optString("country_name"), it.optString("country_code"),
                it.optDouble("latitude", 0.0), it.optDouble("longitude", 0.0), manual = false,
            )
        }
        getJson("https://get.geojs.io/v1/ip/geo.json")?.takeIf { it.has("latitude") }?.let {
            return Place(
                it.optString("city"), it.optString("region"), it.optString("country"), it.optString("country_code"),
                it.optDouble("latitude", 0.0), it.optDouble("longitude", 0.0), manual = false,
            )
        }
        return null
    }

    // ------------------------------------------------------------ helpers

    private fun getJson(url: String): JSONObject? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "IRIS-Android")
        try {
            if (c.responseCode != 200) null
            else JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    /** IRIS's screen font is plain English letters: drop accents and other scripts. */
    private fun ascii(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .filter { it.code in 32..126 }.trim()
}

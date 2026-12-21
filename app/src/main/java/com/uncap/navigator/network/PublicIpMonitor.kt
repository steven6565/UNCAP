package com.uncap.navigator.network

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class PublicIpInfo(
    val ip: String = "Checking…",
    val countryCode: String = "",
    val countryName: String = "",
    val latencyMs: Long = -1L,
    val online: Boolean = false,
    val error: String = ""
) {
    fun flagEmoji(): String {
        val code = countryCode.trim().uppercase()
        if (code.length != 2 || !code[0].isLetter() || !code[1].isLetter()) return "🌐"
        return String(Character.toChars(0x1F1E6 + (code[0] - 'A'))) +
            String(Character.toChars(0x1F1E6 + (code[1] - 'A')))
    }
}

object PublicIpMonitor {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun fetch(): PublicIpInfo = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder().url("https://ipwho.is/").header("User-Agent", "UNCAP/1.1").build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                val o = JsonParser.parseString(r.body?.string().orEmpty()).asJsonObject
                PublicIpInfo(
                    ip = o.get("ip")?.asString.orEmpty(),
                    countryCode = o.get("country_code")?.asString.orEmpty(),
                    countryName = o.get("country")?.asString.orEmpty(),
                    latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                    online = true
                )
            }
        }.getOrElse {
            runCatching {
                val req = Request.Builder().url("https://ipinfo.io/json").header("User-Agent", "UNCAP/1.1").build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) error("HTTP ${r.code}")
                    val o = JsonParser.parseString(r.body?.string().orEmpty()).asJsonObject
                    PublicIpInfo(
                        ip = o.get("ip")?.asString.orEmpty(),
                        countryCode = o.get("country")?.asString.orEmpty(),
                        countryName = o.get("country")?.asString.orEmpty(),
                        latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                        online = true
                    )
                }
            }.getOrElse { err ->
                PublicIpInfo(ip = "Offline", online = false, error = err.message ?: "Unreachable")
            }
        }
    }
}

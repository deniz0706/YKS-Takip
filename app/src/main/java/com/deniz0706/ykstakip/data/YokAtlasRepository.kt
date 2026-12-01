package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class YokAtlasProgramGroup(
    val id: Int,
    val name: String,
    val scoreType: String
)

data class YokAtlasProgramResult(
    val guideCode: Long,
    val university: String,
    val program: String,
    val city: String,
    val scoreType: String,
    val year: Int,
    val baseScore: Double?,
    val baseRank: Int?
) {
    val displayName: String
        get() = "$university · $program"
    val detail: String
        get() = listOfNotNull(city.takeIf { it.isNotBlank() }, scoreType, year.takeIf { it > 0 }?.toString(),
            baseRank?.let { "Sıra ${String.format("%,d", it).replace(',', '.')}" },
            baseScore?.let { "Puan ${String.format("%.3f", it)}" }).joinToString(" · ")
}

/**
 * Read-only client for YÖK Atlas' public tercih-kılavuz JSON endpoints.
 * No ranking data is written back into the app's ranking engine.
 */
class YokAtlasRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_yokatlas_cache", Context.MODE_PRIVATE)

    /** Drops stale lookup/program responses so the picker can force a fresh server read. */
    fun clearCache() {
        prefs.edit().clear().apply()
    }

    fun searchProgramGroups(scoreType: String): List<YokAtlasProgramGroup> {
        val raw = cachedJson("program_groups_v2") {
            request("GET", "$BASE/api/tercih-kilavuz/universite-programlar")
        }
        val array = asArray(raw)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val group = YokAtlasProgramGroup(
                id = item.optInt("birimGrupId", item.optInt("birim_grup_id")),
                name = item.optString("birimGrupAdi", item.optString("birim_grup_adi")).trim(),
                scoreType = normalizeScore(item.optString("puanTuru", item.optString("puan_turu")))
            )
            group.takeIf { it.id > 0 && it.name.isNotBlank() && it.scoreType == normalizeScore(scoreType) }
        }.distinctBy { it.id }.sortedBy { it.name.lowercase(java.util.Locale("tr", "TR")) }
    }

    fun searchPrograms(groupId: Int, scoreType: String): List<YokAtlasProgramResult> {
        require(groupId > 0)
        val body = JSONObject().apply {
            put("filters", JSONObject().apply {
                put("puanTuru", normalizeScore(scoreType))
                put("universiteId", JSONArray())
                put("birimGrupId", JSONArray().put(groupId))
                put("ilKodu", JSONArray())
                put("birimTuruId", if (normalizeScore(scoreType) == "TYT") 47 else 46)
                put("universiteTuru", JSONObject.NULL)
                put("bursOraniId", JSONObject.NULL)
                put("ogrenimTuruId", JSONObject.NULL)
                put("kilavuzKodu", JSONObject.NULL)
                put("minBasariSirasi", JSONObject.NULL)
                put("maxBasariSirasi", JSONObject.NULL)
            })
            put("page", 0)
            put("size", 50)
            put("sortBy", "basariSirasi")
            put("direction", "ASC")
        }
        val response = cachedJson("programs_v2_${normalizeScore(scoreType)}_${groupId}") {
            val collected = JSONArray()
            var page = 0
            var totalPages = 1
            while (page < totalPages && page < 12) {
                body.put("page", page)
                val pageJson = JSONObject(request("POST", "$BASE/api/tercih-kilavuz/search", body.toString()))
                val content = pageJson.optJSONArray("content")
                    ?: pageJson.optJSONArray("data")
                    ?: pageJson.optJSONArray("items")
                    ?: JSONArray()
                for (index in 0 until content.length()) collected.put(content.getJSONObject(index))
                totalPages = pageJson.optInt("totalPages", pageJson.optInt("total_pages", page + 1))
                    .coerceAtLeast(page + 1)
                page++
            }
            JSONObject().put("content", collected).toString()
        }
        val responseObject = JSONObject(response)
        val rows = asArray(responseObject)
        if (rows.length() == 0 && responseObject.optInt("totalElements", responseObject.optInt("total_elements", 0)) > 0) {
            throw IllegalStateException("YÖK Atlas kayıt döndürdü ancak program listesi okunamadı.")
        }
        return (0 until rows.length()).mapNotNull { index ->
            val item = rows.optJSONObject(index) ?: return@mapNotNull null
            val current = item.optJSONObject("current") ?: item
            // Prefer the latest year's values, but fall back to the newest available
            // historical value when the current-year placement is null or zero.
            val rank = sequenceOf(
                current.optNullableInt("basariSirasi"),
                current.optNullableInt("basari_sirasi"),
                item.optNullableInt("basariSirasi"),
                item.optNullableInt("basari_sirasi")
            ).plus((1..3).asSequence().flatMap { offset ->
                sequenceOf(
                    item.optNullableInt("basariSirasi$offset"),
                    item.optNullableInt("basari_sirasi_$offset")
                )
            }).firstNotNullOfOrNull { it?.takeIf { value -> value > 0 } }
            val score = sequenceOf(
                current.optNullableDouble("minPuan"),
                current.optNullableDouble("min_puan"),
                item.optNullableDouble("minPuan"),
                item.optNullableDouble("min_puan")
            ).plus((1..3).asSequence().flatMap { offset ->
                sequenceOf(
                    item.optNullableDouble("minPuan$offset"),
                    item.optNullableDouble("min_puan_$offset")
                )
            }).firstNotNullOfOrNull { it?.takeIf { value -> value > 0.0 } }
            val university = item.optString("universiteAdi", item.optString("universite_adi")).trim()
            val program = item.optString("birimAdi", item.optString("birim_adi")).trim()
            val guideCode = item.optLong("kilavuzKodu", item.optLong("kilavuz_kodu"))
                .takeIf { it > 0L }
                ?: ((university + "|" + program).hashCode().toLong() and 0x7fffffffL) + 9_000_000_000L
            YokAtlasProgramResult(
                guideCode = guideCode,
                university = university,
                program = program,
                city = item.optString(
                    "ilAdi",
                    item.optString("il_adi", item.optString("uniIlAdi", item.optString("uni_il_adi", item.optString("fymkIlAdi"))))
                ).trim(),
                scoreType = normalizeScore(item.optString("puanTuru", item.optString("puan_turu", scoreType))),
                year = current.optInt("year", current.optInt("yil", item.optInt("yil"))),
                baseScore = score,
                baseRank = rank
            ).takeIf { it.university.isNotBlank() && it.program.isNotBlank() }
        }.distinctBy { it.guideCode }.sortedBy { it.baseRank ?: Int.MAX_VALUE }
    }

    private fun cachedJson(key: String, fetch: () -> String): String {
        val now = System.currentTimeMillis()
        val savedAt = prefs.getLong("${key}_at", 0L)
        val saved = prefs.getString(key, null)
        if (!saved.isNullOrBlank() && now - savedAt < CACHE_TTL_MS) return saved
        return runCatching { fetch() }.getOrElse { error ->
            // Stale read-only Atlas data is preferable to an empty picker while offline.
            if (!saved.isNullOrBlank()) saved else throw error
        }.also {
            prefs.edit().putString(key, it).putLong("${key}_at", now).apply()
        }
    }

    private fun request(method: String, endpoint: String, body: String? = null): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "YKS-Takip-Android")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val payload = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = payload.replace(Regex("\\s+"), " ").take(240)
                throw IllegalStateException(
                    if (detail.isBlank()) "YÖK Atlas yanıtı: HTTP $status"
                    else "YÖK Atlas yanıtı: HTTP $status · $detail"
                )
            }
            if (payload.isBlank()) throw IllegalStateException("YÖK Atlas boş yanıt döndürdü.")
            return payload
        } finally {
            connection.disconnect()
        }
    }

    private fun asArray(value: Any?): JSONArray = when (value) {
        is JSONArray -> value
        is JSONObject -> value.optJSONArray("content")
            ?: value.optJSONArray("data")
            ?: value.optJSONArray("items")
            ?: JSONArray()
        else -> JSONArray()
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return optString(key).toDoubleOrNull()?.toInt()
    }

    private fun JSONObject.optNullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        return optString(key).replace(',', '.').toDoubleOrNull()
    }

    private fun normalizeScore(value: String): String {
        // UI labels use Turkish diacritics (Eşit Ağırlık / Sözel / Dil),
        // while the API uses compact enum values (EA / SÖZ / DİL).
        val normalized = java.text.Normalizer.normalize(
            value.trim().lowercase(java.util.Locale("tr", "TR")).replace('ı', 'i'),
            java.text.Normalizer.Form.NFD
        ).replace(Regex("\\p{M}+"), "").uppercase(java.util.Locale.ROOT)
        return when (normalized.replace(Regex("[^A-Z]"), "")) {
            "SAYISAL", "SAY" -> "SAY"
            "ESITAGIRLIK", "EA" -> "EA"
            "SOZEL", "SOZ" -> "SÖZ"
            "DIL" -> "DİL"
            "TYT" -> "TYT"
            else -> normalized
        }
    }

    companion object {
        private const val BASE = "https://yokatlas.yok.gov.tr"
        private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L
    }
}

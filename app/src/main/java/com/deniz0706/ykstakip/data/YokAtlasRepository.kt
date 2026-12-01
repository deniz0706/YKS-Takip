package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.Locale

data class YokAtlasProgramGroup(val id: Int, val name: String, val scoreType: String)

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
    val displayName: String get() = "$university · $program"
    val detail: String
        get() = listOfNotNull(
            city.takeIf { it.isNotBlank() }, scoreType,
            year.takeIf { it > 0 }?.toString(),
            baseRank?.let { "Sıra ${String.format("%,d", it).replace(',', '.')}" },
            baseScore?.let { "Puan ${String.format("%.3f", it)}" }
        ).joinToString(" · ")
}

/** Read-only client for YÖK Atlas' public tercih-kılavuz JSON endpoints. */
class YokAtlasRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_yokatlas_cache", Context.MODE_PRIVATE)

    fun clearCache() { prefs.edit().clear().apply() }

    fun searchProgramGroups(scoreType: String): List<YokAtlasProgramGroup> {
        val raw = cachedJson(
            "program_groups_v3",
            { YokAtlasJson.parseProgramGroups(it).isNotEmpty() }
        ) { request("GET", "$BASE/api/tercih-kilavuz/universite-programlar") }
        return YokAtlasJson.selectGroups(YokAtlasJson.parseProgramGroups(raw), scoreType)
    }

    fun searchPrograms(groupId: Int, scoreType: String): List<YokAtlasProgramResult> {
        require(groupId > 0)
        val type = YokAtlasJson.normalizeScore(scoreType)
        val raw = cachedJson(
            "programs_v4_${type}_$groupId",
            { YokAtlasJson.isUsableProgramPayload(it) }
        ) { fetchAllProgramPages(type, groupId) }
        return YokAtlasJson.parsePrograms(raw, type)
    }

    private fun fetchAllProgramPages(scoreType: String, groupId: Int): String {
        val collected = JSONArray()
        val seen = HashSet<Long>()
        var page = 0
        var totalPages: Int? = null
        var totalElements: Int? = null
        var lastPageSize = 0
        while (page < (totalPages ?: MAX_PROGRAM_PAGES) && page < MAX_PROGRAM_PAGES) {
            val body = YokAtlasJson.programSearchBody(scoreType, groupId, page, PROGRAM_PAGE_SIZE)
            val response = request("POST", "$BASE/api/tercih-kilavuz/search", body.toString())
            val obj = runCatching { JSONObject(response) }.getOrElse {
                throw IllegalStateException("YÖK Atlas program yanıtı JSON olarak okunamadı.")
            }
            val rows = YokAtlasJson.rowsOf(obj)
            lastPageSize = rows.length()
            val pageTotalPages = obj.optInt("totalPages", obj.optInt("total_pages", -1))
            val pageTotalElements = obj.optInt("totalElements", obj.optInt("total_elements", -1))
            if (page == 0) {
                if (pageTotalPages >= 0) totalPages = pageTotalPages.coerceAtLeast(1)
                if (pageTotalElements >= 0) totalElements = pageTotalElements
            }
            if (rows.length() == 0) {
                if (totalElements != null && collected.length() < totalElements!!) {
                    throw IllegalStateException("YÖK Atlas sayfalama sırasında eksik kayıt döndürdü.")
                }
                page++
                break
            }
            for (i in 0 until rows.length()) {
                val item = rows.optJSONObject(i) ?: continue
                val code = item.optLong("kilavuzKodu", item.optLong("kilavuz_kodu", 0L))
                if (code > 0L && !seen.add(code)) continue
                collected.put(YokAtlasJson.compactRow(item))
            }
            page++
            if (totalPages == null && rows.length() < PROGRAM_PAGE_SIZE) break
        }
        if (totalPages != null && page < totalPages!!) {
            throw IllegalStateException("YÖK Atlas program listesi çok fazla sayfa döndürdü; liste eksik kalmasın diye işlem durduruldu.")
        }
        if (totalPages == null && page >= MAX_PROGRAM_PAGES && lastPageSize == PROGRAM_PAGE_SIZE) {
            throw IllegalStateException("YÖK Atlas sayfa sınırına ulaşıldı; listenin eksik olma ihtimali nedeniyle işlem durduruldu.")
        }
        if (totalElements != null && collected.length() < totalElements!!) {
            throw IllegalStateException("YÖK Atlas eksik program listesi döndürdü (${collected.length()}/$totalElements).")
        }
        return JSONObject().put("content", collected).put("totalElements", totalElements ?: collected.length()).toString()
    }

    private fun cachedJson(key: String, isUsable: (String) -> Boolean, fetch: () -> String): String {
        val now = System.currentTimeMillis()
        val savedAt = prefs.getLong("${key}_at", 0L)
        val saved = prefs.getString(key, null)
            ?.takeIf { it.isNotBlank() && runCatching { isUsable(it) }.getOrDefault(false) }
        if (saved != null && now - savedAt < CACHE_TTL_MS) return saved
        val fresh = runCatching {
            fetch().also { payload ->
                check(isUsable(payload)) { "YÖK Atlas yanıtı beklenen biçimde değil veya boş döndü." }
            }
        }
        val payload = fresh.getOrNull()
        if (payload != null) {
            prefs.edit().putString(key, payload).putLong("${key}_at", now).apply()
            return payload
        }
        return saved ?: throw (fresh.exceptionOrNull()
            ?: IllegalStateException("YÖK Atlas verisi alınamadı."))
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
                throw IllegalStateException(if (detail.isBlank()) "YÖK Atlas yanıtı: HTTP $status" else "YÖK Atlas yanıtı: HTTP $status · $detail")
            }
            check(payload.isNotBlank()) { "YÖK Atlas boş yanıt döndürdü." }
            return payload
        } finally { connection.disconnect() }
    }

    companion object {
        private const val BASE = "https://yokatlas.yok.gov.tr"
        private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L
        private const val PROGRAM_PAGE_SIZE = 500
        private const val MAX_PROGRAM_PAGES = 40
    }
}

internal object YokAtlasJson {
    private val tr = Locale("tr", "TR")
    private val cachedKeys = buildSet {
        add("current"); add("history")
        listOf("kilavuzKodu", "kilavuz_kodu", "universiteAdi", "universite_adi", "birimAdi", "birim_adi",
            "puanTuru", "puan_turu", "yil", "year", "ilAdi", "il_adi", "uniIlAdi", "uni_il_adi",
            "fymkIlAdi", "fymk_il_adi").forEach { add(it) }
        listOf("basariSirasi", "minPuan").forEach { key ->
            add(key); for (n in 1..3) add("$key$n")
        }
        listOf("basari_sirasi", "min_puan").forEach { key ->
            add(key); for (n in 1..3) add("${key}_$n")
        }
    }

    fun normalizeScore(value: String): String {
        val normalized = Normalizer.normalize(value.trim().lowercase(tr).replace('ı', 'i'), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").uppercase(Locale.ROOT)
        return when (normalized.replace(Regex("[^A-Z]"), "")) {
            "SAYISAL", "SAY" -> "SAY"
            "ESITAGIRLIK", "EA" -> "EA"
            "SOZEL", "SOZ" -> "SÖZ"
            "DIL" -> "DİL"
            "TYT" -> "TYT"
            else -> normalized
        }
    }

    fun parseRows(raw: String): JSONArray {
        val text = raw.trim().removePrefix("\uFEFF").trim()
        return when {
            text.startsWith("[") -> JSONArray(text)
            text.startsWith("{") -> rowsOf(JSONObject(text))
            else -> throw IllegalStateException("YÖK Atlas JSON yerine beklenmeyen bir yanıt döndürdü.")
        }
    }

    fun rowsOf(value: JSONObject): JSONArray =
        value.optJSONArray("content") ?: value.optJSONArray("data") ?: value.optJSONArray("items") ?: JSONArray()

    fun parseProgramGroups(raw: String): List<YokAtlasProgramGroup> {
        val rows = parseRows(raw)
        return (0 until rows.length()).mapNotNull { i ->
            val item = rows.optJSONObject(i) ?: return@mapNotNull null
            val group = YokAtlasProgramGroup(
                item.firstInt("birimGrupId", "birim_grup_id") ?: 0,
                item.firstString("birimGrupAdi", "birim_grup_adi").orEmpty(),
                normalizeScore(item.firstString("puanTuru", "puan_turu").orEmpty())
            )
            group.takeIf { it.id > 0 && it.name.isNotBlank() && it.scoreType.isNotBlank() }
        }
    }

    fun selectGroups(all: List<YokAtlasProgramGroup>, scoreType: String): List<YokAtlasProgramGroup> {
        check(all.isNotEmpty()) { "YÖK Atlas program grubu listesi boş döndü veya okunamadı." }
        val wanted = normalizeScore(scoreType)
        val matching = all.filter { it.scoreType == wanted }.distinctBy { it.id }
        check(matching.isNotEmpty()) {
            "YÖK Atlas'ta $wanted puan türü için bölüm grubu bulunamadı (gelen türler: ${all.map { it.scoreType }.distinct().sorted().joinToString(", ")})."
        }
        return matching.sortedBy { it.name.lowercase(tr) }
    }

    fun birimTuruIdFor(scoreType: String): Int = if (normalizeScore(scoreType) == "TYT") 47 else 46

    fun programSearchBody(scoreType: String, groupId: Int, page: Int, size: Int): JSONObject {
        val type = normalizeScore(scoreType)
        val filters = JSONObject()
            .put("puanTuru", type).put("universiteId", JSONArray())
            .put("birimGrupId", JSONArray().put(groupId)).put("ilKodu", JSONArray())
            .put("birimTuruId", birimTuruIdFor(type))
            .put("universiteTuru", JSONObject.NULL).put("bursOraniId", JSONObject.NULL)
            .put("ogrenimTuruId", JSONObject.NULL).put("kilavuzKodu", JSONObject.NULL)
            .put("minBasariSirasi", JSONObject.NULL).put("maxBasariSirasi", JSONObject.NULL)
        return JSONObject().put("filters", filters).put("page", page).put("size", size)
            .put("sortBy", "basariSirasi").put("direction", "ASC")
    }

    fun compactRow(item: JSONObject): JSONObject {
        val out = JSONObject()
        for (key in cachedKeys) if (!item.isNull(key)) out.put(key, item.get(key))
        return out
    }

    fun isUsableProgramPayload(raw: String): Boolean {
        val obj = JSONObject(raw)
        val rows = obj.optJSONArray("content") ?: return false
        val total = obj.optInt("totalElements", rows.length())
        return rows.length() > 0 || total == 0
    }

    fun parsePrograms(raw: String, fallbackScoreType: String): List<YokAtlasProgramResult> {
        val rows = parseRows(raw)
        return (0 until rows.length()).mapNotNull { i ->
            val item = rows.optJSONObject(i) ?: return@mapNotNull null
            val current = item.optJSONObject("current") ?: item
            val history = historyRows(item.opt("history"))
            val rank = sequenceOf(current.optNullableInt("basariSirasi"), current.optNullableInt("basari_sirasi"),
                item.optNullableInt("basariSirasi"), item.optNullableInt("basari_sirasi"))
                .plus(history.sortedByDescending { it.optInt("year", it.optInt("yil")) }.asSequence()
                    .flatMap { h -> sequenceOf(h.optNullableInt("basariSirasi"), h.optNullableInt("basari_sirasi")) })
                .plus((1..3).asSequence().flatMap { n ->
                    sequenceOf(item.optNullableInt("basariSirasi$n"), item.optNullableInt("basari_sirasi_$n"))
                }).firstNotNullOfOrNull { it?.takeIf { v -> v > 0 } }
            val score = sequenceOf(current.optNullableDouble("minPuan"), current.optNullableDouble("min_puan"),
                item.optNullableDouble("minPuan"), item.optNullableDouble("min_puan"))
                .plus(history.sortedByDescending { it.optInt("year", it.optInt("yil")) }.asSequence()
                    .flatMap { h -> sequenceOf(h.optNullableDouble("minPuan"), h.optNullableDouble("min_puan")) })
                .plus((1..3).asSequence().flatMap { n ->
                    sequenceOf(item.optNullableDouble("minPuan$n"), item.optNullableDouble("min_puan_$n"))
                }).firstNotNullOfOrNull { it?.takeIf { v -> v > 0.0 } }
            val university = item.firstString("universiteAdi", "universite_adi").orEmpty()
            val program = item.firstString("birimAdi", "birim_adi").orEmpty()
            val code = item.firstLong("kilavuzKodu", "kilavuz_kodu")
                ?: (((university + "|" + program).hashCode().toLong() and 0x7fffffffL) + 9_000_000_000L)
            YokAtlasProgramResult(
                code, university, program,
                item.firstString("ilAdi", "il_adi", "uniIlAdi", "uni_il_adi", "fymkIlAdi", "fymk_il_adi").orEmpty(),
                normalizeScore(item.firstString("puanTuru", "puan_turu") ?: fallbackScoreType),
                current.optInt("year", current.optInt("yil", item.optInt("yil"))), score, rank
            ).takeIf { it.university.isNotBlank() && it.program.isNotBlank() }
        }.distinctBy { it.guideCode }.sortedBy { it.baseRank ?: Int.MAX_VALUE }
    }

    private fun historyRows(value: Any?): List<JSONObject> = when (value) {
        is JSONArray -> (0 until value.length()).mapNotNull { value.optJSONObject(it) }
        is JSONObject -> value.keys().asSequence().mapNotNull { key ->
            value.optJSONObject(key)?.apply { if (!has("year") && !has("yil")) put("year", key.toIntOrNull() ?: 0) }
        }.toList()
        else -> emptyList()
    }

    private fun JSONObject.firstString(vararg keys: String): String? {
        for (key in keys) {
            if (isNull(key)) continue
            val value = optString(key).trim()
            if (value.isNotEmpty() && !value.equals("null", true)) return value
        }
        return null
    }
    private fun JSONObject.firstInt(vararg keys: String): Int? =
        firstString(*keys)?.toDoubleOrNull()?.toInt()
    private fun JSONObject.firstLong(vararg keys: String): Long? =
        firstString(*keys)?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
    private fun JSONObject.optNullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optString(key).toDoubleOrNull()?.toInt()
    private fun JSONObject.optNullableDouble(key: String): Double? =
        if (!has(key) || isNull(key)) null else optString(key).replace(',', '.').toDoubleOrNull()
}

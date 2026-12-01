package com.deniz0706.ykstakip.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class YokAtlasJsonTest {
    private val lookupJson = """
        [
          {"birimGrupId":1001,"birimGrupAdi":"Bilgisayar Mühendisliği","puanTuru":"SAY"},
          {"birimGrupId":1002,"birimGrupAdi":"Tıp","puanTuru":"SAY"},
          {"birimGrupId":2001,"birimGrupAdi":"İşletme","puanTuru":"EA"},
          {"birimGrupId":2002,"birimGrupAdi":"Hukuk","puanTuru":"EA"},
          {"birimGrupId":3001,"birimGrupAdi":"Türk Dili ve Edebiyatı","puanTuru":"SÖZ"},
          {"birimGrupId":4001,"birimGrupAdi":"İngilizce Öğretmenliği","puanTuru":"DİL"},
          {"birimGrupId":5001,"birimGrupAdi":"Bilgisayar Programcılığı","puanTuru":"TYT"}
        ]
    """.trimIndent()

    @Test fun bareArrayLookupIsParsed() {
        assertEquals(7, YokAtlasJson.parseProgramGroups(lookupJson).size)
    }

    @Test fun everyScoreTypeSelectsItsOwnGroups() {
        val groups = YokAtlasJson.parseProgramGroups(lookupJson)
        val expected = mapOf("TYT" to 1, "SAY" to 2, "EA" to 2, "SÖZ" to 1, "DİL" to 1)
        expected.forEach { (type, count) ->
            val selected = YokAtlasJson.selectGroups(groups, type)
            assertEquals(count, selected.size)
            assertTrue(selected.all { it.scoreType == type })
        }
    }

    @Test fun TurkishUiLabelsNormalizeToApiEnums() {
        val cases = mapOf(
            "Sayısal" to "SAY", "SAYISAL" to "SAY", "Eşit Ağırlık" to "EA",
            "Sözel" to "SÖZ", "SOZ" to "SÖZ", "Dil" to "DİL", "DIL" to "DİL", "TYT" to "TYT"
        )
        cases.forEach { (input, expected) -> assertEquals(expected, YokAtlasJson.normalizeScore(input)) }
    }

    @Test fun requestBodyUsesCorrectProgramTypeAndGroup() {
        val expected = mapOf("TYT" to 47, "SAY" to 46, "EA" to 46, "SÖZ" to 46, "DİL" to 46)
        expected.forEach { (type, unitType) ->
            val body = YokAtlasJson.programSearchBody(type, 1001, 2, 500)
            val filters = body.getJSONObject("filters")
            assertEquals(type, filters.getString("puanTuru"))
            assertEquals(unitType, filters.getInt("birimTuruId"))
            assertEquals(1001, filters.getJSONArray("birimGrupId").getInt(0))
            assertEquals(2, body.getInt("page"))
            assertEquals(500, body.getInt("size"))
        }
    }

    @Test fun missingScoreTypeIsAnExplicitError() {
        val groups = YokAtlasJson.parseProgramGroups(
            """[{"birimGrupId":1,"birimGrupAdi":"Tıp","puanTuru":"SAY"}]"""
        )
        try {
            YokAtlasJson.selectGroups(groups, "EA")
            fail("Eksik puan türü sessizce boş liste olmamalı")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("SAY"))
        }
    }

    @Test fun htmlResponseFailsInsteadOfLookingEmpty() {
        try {
            YokAtlasJson.parseProgramGroups("<!DOCTYPE html><html></html>")
            fail("HTML yanıtı boş liste olarak kabul edilmemeli")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().isNotBlank())
        }
    }

    @Test fun nullCityFallsBackToNextAvailableField() {
        val raw = """[{"kilavuzKodu":1,"universiteAdi":"A Üniversitesi","birimAdi":"Tıp","puanTuru":"SAY","ilAdi":null,"uniIlAdi":"ANKARA","basariSirasi":10,"minPuan":500.5,"yil":2026}]"""
        assertEquals("ANKARA", YokAtlasJson.parsePrograms(raw, "SAY").single().city)
    }

    @Test fun programsWithoutPlacementAreKeptAndSortLast() {
        val raw = """{"content":[
          {"kilavuzKodu":3,"universiteAdi":"C Üni","birimAdi":"Bölüm C","puanTuru":"SAY","basariSirasi":null,"minPuan":null},
          {"kilavuzKodu":1,"universiteAdi":"A Üni","birimAdi":"Bölüm A","puanTuru":"SAY","basariSirasi":120,"minPuan":"512,345"},
          {"kilavuzKodu":2,"universiteAdi":"B Üni","birimAdi":"Bölüm B","puanTuru":"SAY","basariSirasi":0,"basariSirasi1":4500,"minPuan":0,"minPuan1":"420.5"}
        ],"totalElements":3}"""
        val programs = YokAtlasJson.parsePrograms(raw, "SAY")
        assertEquals(listOf(1L, 2L, 3L), programs.map { it.guideCode })
        assertEquals(120, programs[0].baseRank)
        assertEquals(512.345, programs[0].baseScore!!, 1e-9)
        assertEquals(4500, programs[1].baseRank)
        assertEquals(420.5, programs[1].baseScore!!, 1e-9)
        assertNull(programs[2].baseRank)
        assertNull(programs[2].baseScore)
    }

    @Test fun historyIsPreservedWhenRowsAreCompactedAndUsedAsFallback() {
        val row = JSONObject("""{
          "kilavuzKodu":8,"universiteAdi":"A Üniversitesi","birimAdi":"Bilgisayar Mühendisliği",
          "puanTuru":"SAY","current":{"year":2026,"basariSirasi":null,"minPuan":null},
          "history":[{"year":2025,"basariSirasi":1250,"minPuan":510.25}],
          "kontenjan":10
        }""")
        val compact = YokAtlasJson.compactRow(row)
        assertTrue(compact.has("history"))
        assertFalse(compact.has("kontenjan"))
        val result = YokAtlasJson.parsePrograms(JSONArray().put(compact).toString(), "SAY").single()
        assertEquals(1250, result.baseRank)
        assertEquals(510.25, result.baseScore!!, 1e-9)
    }

    @Test fun historyObjectKeyedByYearIsSupported() {
        val raw = """[{"kilavuzKodu":9,"universiteAdi":"A","birimAdi":"B","current":{"year":2026},
          "history":{"2025":{"basariSirasi":77,"minPuan":400.1}}}]"""
        val result = YokAtlasJson.parsePrograms(raw, "EA").single()
        assertEquals(77, result.baseRank)
        assertEquals(400.1, result.baseScore!!, 1e-9)
    }

    @Test fun unusableProgramPayloadsAreRejected() {
        assertTrue(YokAtlasJson.isUsableProgramPayload("""{"content":[],"totalElements":0}"""))
        assertFalse(YokAtlasJson.isUsableProgramPayload("""{"content":[],"totalElements":5}"""))
        assertFalse(YokAtlasJson.isUsableProgramPayload("""{"data":[]}"""))
    }

    @Test fun compactedRowsRetainAllFieldsUsedByMapper() {
        val full = JSONObject("""{"kilavuzKodu":9,"universiteAdi":"A","birimAdi":"B","puanTuru":"EA","ilAdi":"İZMİR","basariSirasi":77,"minPuan":400.1,"yil":2026,"history":[],"kontenjan":10}""")
        val compact = YokAtlasJson.compactRow(full)
        assertFalse(compact.has("kontenjan"))
        assertEquals(
            YokAtlasJson.parsePrograms(JSONArray().put(full).toString(), "EA").single(),
            YokAtlasJson.parsePrograms(JSONArray().put(compact).toString(), "EA").single()
        )
    }
}

package com.lushi.citoyenne.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.util.TimeZone
import org.junit.Test

class DateUtilsTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val lubumbashi = TimeZone.getTimeZone("Africa/Lubumbashi") // UTC+2

    @Test
    fun `chaine vide renvoie vide`() {
        assertEquals("", DateUtils.formaterDateIso(null, utc))
        assertEquals("", DateUtils.formaterDateIso("", utc))
        assertEquals("", DateUtils.formaterDateIso("   ", utc))
    }

    @Test
    fun `horodatage ISO formate en UTC`() {
        val res = DateUtils.formaterDateIso("2026-06-04T12:34:56.789Z", utc)
        assertTrue("attendu jour 4 / 2026 / 12:34, obtenu: $res",
            res.startsWith("4 ") && res.contains("2026") && res.endsWith("12:34"))
    }

    @Test
    fun `le fuseau cible decale l'heure`() {
        // 12:34 UTC → 14:34 à Lubumbashi (UTC+2)
        val res = DateUtils.formaterDateIso("2026-06-04T12:34:56Z", lubumbashi)
        assertTrue("attendu 14:34, obtenu: $res", res.endsWith("14:34"))
    }

    @Test
    fun `entree illisible renvoyee telle quelle`() {
        assertEquals("pas-une-date", DateUtils.formaterDateIso("pas-une-date", utc))
    }
}

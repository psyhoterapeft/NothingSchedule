package ru.romas.nothingschedule

import org.junit.Assert.*
import org.junit.Test

class ThemeCatalogTest {
    @Test fun persistedIdsKeepTheirMeaning() {
        assertArrayEquals(intArrayOf(0,1,2,3,6,7),ThemeCatalog.IDS)
        for (old in listOf(4,5,99)) assertEquals(0,ThemeCatalog.normalize(old))
        assertEquals("nothing", ThemeCatalog.KEYS[4])
        assertEquals("mikhail", ThemeCatalog.KEYS[6])
        assertEquals("aleksey", ThemeCatalog.KEYS[7])
        for (id in ThemeCatalog.IDS) {
            assertTrue(ThemeCatalog.NAMES[id].isNotBlank())
            assertTrue(ThemeCatalog.DESCRIPTIONS[id].isNotBlank())
        }
    }
}

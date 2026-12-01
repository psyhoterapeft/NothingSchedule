package ru.romas.nothingschedule

import okhttp3.Headers.Companion.headersOf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response

class ScheduleNetworkTest {
    @Test fun preservesUtf8AndServerMetadata() {
        val raw="""[{"subject":"Математика"}]"""
        val response=Response.success(raw.toResponseBody("application/json; charset=utf-8".toMediaType()),
            headersOf("X-Schedule-Fetched-At","2026-12-01T10:00:00Z","X-Schedule-Stale","TRUE"))
        val result=ScheduleNetwork.read(response)
        assertEquals(raw,result.body)
        assertEquals("2026-12-01T10:00:00Z",result.fetchedAt)
        assertTrue(result.stale)
    }
    @Test fun freshResponseWithoutHeadersIsNotStale() {
        val result=ScheduleNetwork.read(Response.success("[]".toResponseBody()))
        assertEquals("[]",result.body)
        assertNull(result.fetchedAt)
        assertFalse(result.stale)
    }
    @Test fun oversizedResponseIsRejected() {
        assertThrows(IllegalStateException::class.java) {
            ScheduleNetwork.read(Response.success("x".repeat(262145).toResponseBody()))
        }
    }
    @Test fun httpFailureIsRejected() {
        assertThrows(IllegalStateException::class.java) {
            ScheduleNetwork.read(Response.error(503,"unavailable".toResponseBody()))
        }
    }
}

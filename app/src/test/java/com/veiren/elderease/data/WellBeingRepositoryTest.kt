package com.veiren.elderease.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class WellBeingRepositoryTest {

    @Test fun `history survives an encode and decode round trip`() {
        val entries = listOf(
            WellBeingResponse(date = Date(1_000L), mood = Mood.GOOD, notes = "walked"),
            WellBeingResponse(date = Date(2_000L), mood = Mood.BAD),
        )
        val decoded = WellBeingRepository.decode(WellBeingRepository.encode(entries))
        assertEquals(listOf(Mood.GOOD, Mood.BAD), decoded.map { it.mood })
        assertEquals(listOf(1_000L, 2_000L), decoded.map { it.date.time })
        assertEquals("walked", decoded.first().notes)
    }

    @Test fun `bad or unknown data is ignored instead of crashing`() {
        assertTrue(WellBeingRepository.decode("not json").isEmpty())
        assertTrue(WellBeingRepository.decode(null).isEmpty())
        val withUnknownMood = """[{"date":1,"mood":"FANTASTIC"},{"date":2,"mood":"OKAY"}]"""
        assertEquals(listOf(Mood.OKAY), WellBeingRepository.decode(withUnknownMood).map { it.mood })
    }

    @Test fun `mood scores run from 1 to 5`() {
        assertEquals((1..5).toList(), Mood.entries.map { it.score }.sorted())
    }
}

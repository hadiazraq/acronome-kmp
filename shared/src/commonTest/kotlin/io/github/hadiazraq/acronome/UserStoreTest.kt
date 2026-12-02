package io.github.hadiazraq.acronome

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UserStoreTest {
    private var clock = 1_000_000_000_000.0
    private fun store(storage: StateStorage = MemoryStorage()) = UserStore(storage) { clock }
    private val day = 86_400_000.0

    private fun entry(abbr: String = "VTA", long: String = "ventral tegmental area") =
        Entry(abbr, long, listOf("neuro"), definition = "Dopaminergic midbrain region.", german = "VTA", source = Source.Core)

    @Test fun cardLifecycle() {
        val s = store()
        val e = entry()
        s.toggleCard(e)
        assertTrue(s.hasCard(e.id))
        assertEquals(listOf(e.id), s.dueIds)
        s.toggleCard(e)
        assertFalse(s.hasCard(e.id))
    }

    @Test fun gradingFollowsLeitnerIntervals() {
        val s = store()
        val e = entry()
        s.toggleCard(e)
        s.grade(e.id, 3)                       // box 1 -> 2, 1 day
        assertEquals(2, s.cards[e.id]!!.box)
        assertEquals(clock + 1 * day, s.cards[e.id]!!.due)
        assertTrue(s.dueIds.isEmpty())
        s.grade(e.id, 4)                       // box 2 -> 4, 3 days
        assertEquals(4, s.cards[e.id]!!.box)
        assertEquals(clock + 7 * day, s.cards[e.id]!!.due)
        s.grade(e.id, 2)                       // hard: same box, half interval (7/2 days)
        assertEquals(4, s.cards[e.id]!!.box)
        assertEquals(clock + 3.5 * day, s.cards[e.id]!!.due)
        s.grade(e.id, 1)                       // again: box 1, 10 minutes
        assertEquals(1, s.cards[e.id]!!.box)
        assertEquals(clock + 600_000.0, s.cards[e.id]!!.due)
        s.makeAllDue()
        assertEquals(listOf(e.id), s.dueIds)
    }

    @Test fun boxNeverExceedsSix() {
        val s = store()
        val e = entry()
        s.toggleCard(e)
        repeat(5) { s.grade(e.id, 4) }
        assertEquals(6, s.cards[e.id]!!.box)
    }

    @Test fun mineUpsertEditDelete() {
        val s = store()
        val m = MineEntry.blank("XYZ").copy(l = "xylophone zone", d = "A test")
        s.upsertMine(m, addCard = true)
        assertEquals(listOf(m), s.mine)
        assertTrue(s.hasCard("mine:XYZ:xylophone zone"))
        // renaming the long form moves the card and keeps its progress
        s.grade("mine:XYZ:xylophone zone", 3)
        s.upsertMine(m.copy(l = "xenon zone"), addCard = true)
        assertFalse(s.hasCard("mine:XYZ:xylophone zone"))
        assertEquals(2, s.cards["mine:XYZ:xenon zone"]!!.box)
        s.deleteMine(setOf(m.id))
        assertTrue(s.mine.isEmpty())
    }

    @Test fun recentsAreDeduplicatedByNormalisedKeyAndCapped() {
        val s = store()
        s.pushRecent("TNF-α"); s.pushRecent("VTA"); s.pushRecent("tnfa"); s.pushRecent("   ")
        assertEquals(listOf("tnfa", "VTA"), s.recent)
        for (i in 1..30) s.pushRecent("q$i")
        assertEquals(20, s.recent.size)
        assertEquals("q30", s.recent.first())
    }

    @Test fun persistsAndReloads() {
        val storage = MemoryStorage()
        val a = store(storage)
        a.upsertMine(MineEntry.blank("QQ").copy(l = "quick query"), addCard = true)
        a.pushRecent("QQ")
        val b = store(storage)
        assertEquals(a.mine, b.mine)
        assertEquals(a.cards, b.cards)
        assertEquals(listOf("QQ"), b.recent)
    }

    @Test fun readsABackupWrittenByTheSwiftApp() {
        val swift = """{"app":"acronome","v":1,"mine":[{"id":"m1a2b3c4d","a":"CPP","l":"cell-penetrating peptide","f":"mol","t":1760000000000,"ai":true}],
            "cards":{"core:DNA:deoxyribonucleic acid":{"a":"DNA","l":"deoxyribonucleic acid","d":"Double-stranded polymer.","de":"DNS","f":["mol","gen"],"box":3,"due":1760000000000}},
            "recent":["VTA","DNA"],"unknownFutureField":1}"""
        val s = store(MemoryStorage(swift))
        assertEquals("CPP", s.mine.single().a)
        assertEquals(true, s.mine.single().ai)
        assertNull(s.mine.single().d)
        assertEquals(3, s.cards["core:DNA:deoxyribonucleic acid"]!!.box)
        assertEquals(listOf("VTA", "DNA"), s.recent)
    }

    @Test fun importMergesWithoutDuplicates() {
        val s = store()
        val m = MineEntry.blank("AAA").copy(l = "alpha alpha alpha")
        s.upsertMine(m, addCard = false)
        val backup = """{"mine":[{"id":"${m.id}","a":"AAA","l":"alpha alpha alpha"},{"id":"mNEW00001","a":"BBB","l":"beta beta beta"}]}"""
        assertEquals(1, s.importData(backup))
        assertEquals(setOf("AAA", "BBB"), s.mine.map { it.a }.toSet())
    }

    @Test fun localCardsForTextDefinedAbbreviations() {
        val s = store()
        assertTrue(s.addLocalCard("LTP", "long-term potentiation"))
        assertFalse(s.addLocalCard("LTP", "long-term potentiation"))   // already there
        val c = s.cards["mine:LTP:long-term potentiation"]!!
        assertEquals("Defined in a pasted text", c.d)
        assertEquals(1, c.box)
    }

    @Test fun importingAGarbageFileChangesNothing() {
        val s = store()
        s.upsertMine(MineEntry.blank("KEEP").copy(l = "keep me"), addCard = true)
        val before = s.mine to s.cards
        assertEquals("Couldn’t read that file.", importMessage(s, "this is not json"))
        assertEquals("Couldn’t read that file.", importMessage(s, """{"mine":"nope"}"""))
        assertEquals("Couldn’t read that file.", importMessage(s, ""))
        assertEquals(before, s.mine to s.cards)
    }

    @Test fun importMessagesUseTheRightPlural() {
        val s = store()
        val one = """{"mine":[{"id":"m1","a":"AAA","l":"alpha"}]}"""
        val two = """{"mine":[{"id":"m2","a":"BBB","l":"beta"},{"id":"m3","a":"CCC","l":"gamma"}]}"""
        assertEquals("Imported 1 entry.", importMessage(s, one))
        assertEquals("Imported 2 entries.", importMessage(s, two))
        assertEquals("Imported 0 entries.", importMessage(s, one))   // already there
    }

    @Test fun cardsFromABackupAreMergedAndTheBackupWins() {
        val s = store()
        s.toggleCard(entry())
        val id = entry().id
        s.grade(id, 3)   // local progress: box 2
        val backup = """{"mine":[],"cards":{"$id":{"a":"VTA","l":"ventral tegmental area","box":5,"due":1.0}}}"""
        s.importData(backup)
        assertEquals(5, s.cards[id]!!.box)   // same behaviour as the Swift app
    }

    @Test fun exportRoundTrips() {
        val s = store()
        s.upsertMine(MineEntry.blank("RT").copy(l = "round trip", d = "d", de = "de"), addCard = true)
        val t = store()
        assertEquals(1, t.importData(s.exportData()))
        assertEquals(s.mine, t.mine)
        assertEquals(s.cards, t.cards)
    }
}

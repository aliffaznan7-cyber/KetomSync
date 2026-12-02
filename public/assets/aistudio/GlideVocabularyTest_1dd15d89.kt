// GlideVocabularyTest.kt — NEW (Phase 5). Location: app/src/test/java/com/example/keyboard/
// Assumes JUnit4 and kotlinx-coroutines (already used by the app). Pure JVM; no Android classes.
package com.example.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GlideVocabularyTest {

    private fun dict() = UserDictionary(persistence = null, seedBaseline = true)

    @Test fun learningDoesNotRebuildBaselineBuckets() {
        val d = dict()
        val before = d.getGlideVocabulary(null)
        d.recordWord("zorblax", previousWord = null, isIncognito = false)
        val after = d.getGlideVocabulary(null)
        assertSame(before.baselineByFirstLetter, after.baselineByFirstLetter)
        assertTrue(after.learned.any { it.lowerWord == "zorblax" })
        assertFalse(before.learned.any { it.lowerWord == "zorblax" })
    }

    @Test fun learnedBaselineWordAppearsOnceInMergedView() {
        val d = dict()
        d.recordWord("hello", previousWord = null, isIncognito = false)
        val snap = d.getGlideVocabulary(null)
        assertEquals(1, snap.entries.count { it.lowerWord == "hello" })
        assertTrue(snap.entries.first { it.lowerWord == "hello" }.isLearned)
    }

    @Test fun removingBaselineWordRebuildsBucketsWithoutIt() {
        val d = dict()
        val before = d.getGlideVocabulary(null)
        assertTrue(before.entries.any { it.lowerWord == "hello" })
        assertTrue(d.removeWord("hello", isIncognito = true))
        val after = d.getGlideVocabulary(null)
        assertNotSame(before.baselineByFirstLetter, after.baselineByFirstLetter)
        assertFalse(after.entries.any { it.lowerWord == "hello" })
    }

    @Test fun relearningSuppressedBaselineWordBringsItBack() {
        val d = dict()
        d.removeWord("hello", isIncognito = true)
        assertFalse(d.getGlideVocabulary(null).entries.any { it.lowerWord == "hello" })
        d.recordWord("hello", previousWord = null, isIncognito = false)
        assertTrue(d.getGlideVocabulary(null).entries.any { it.lowerWord == "hello" })
    }

    // --- Engine: a clean glide through h-e-l-o must rank "hello" in the top 3 (QWERTY grid, 100x120 px keys). ---
    private fun geometry(): GlideKeyboardGeometry {
        val rows = listOf("qwertyuiop" to 0f, "asdfghjkl" to 50f, "zxcvbnm" to 150f)
        val keys = HashMap<Char, GlideKeyCoordinate>()
        rows.forEachIndexed { r, (letters, xOff) ->
            letters.forEachIndexed { c, ch ->
                keys[ch] = GlideKeyCoordinate(ch, xOff + 50f + c * 100f, 60f + r * 120f, 100f, 120f)
            }
        }
        return GlideKeyboardGeometry(keys, avgKeyWidth = 100f, avgKeyHeight = 120f)
    }

    private fun path(geo: GlideKeyboardGeometry, letters: String): List<GlidePoint> {
        val pts = ArrayList<GlidePoint>()
        for (i in 0 until letters.length - 1) {
            val a = geo.keys.getValue(letters[i])
            val b = geo.keys.getValue(letters[i + 1])
            for (s in 0 until 10) {
                val t = s / 10f
                pts.add(GlidePoint(a.centerX + (b.centerX - a.centerX) * t, a.centerY + (b.centerY - a.centerY) * t))
            }
        }
        val last = geo.keys.getValue(letters.last())
        pts.add(GlidePoint(last.centerX, last.centerY))
        return pts
    }

    @Test fun glideThroughHeloRanksHello() {
        val geo = geometry()
        val engine = GlideTypingEngine(dict())
        val out = engine.rankCandidates(geo, path(geo, "helo"), null, capitalizeFirst = false, allCaps = false, limit = 3)
        assertTrue(out.map { it.word.lowercase() }.contains("hello"))
    }

    @Test fun learnedWordWinsAndIsNotDuplicated() {
        val geo = geometry()
        val d = dict()
        repeat(3) { d.recordWord("hello", null, isIncognito = false) }
        val out = GlideTypingEngine(d).rankCandidates(geo, path(geo, "helo"), null, false, false, limit = 3)
        assertEquals(1, out.count { it.word.lowercase() == "hello" })
        assertEquals("hello", out.first().word.lowercase())
    }
}

package dev.dillieo.wallpaperbuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RotationQueueTest {

    @Test
    fun `encode decode round trip`() {
        val ids = listOf(3L, 1L, 2L)
        assertEquals(ids, RotationQueue.decode(RotationQueue.encode(ids)))
    }

    @Test
    fun `decode tolerates blank and junk`() {
        assertEquals(emptyList<Long>(), RotationQueue.decode(""))
        assertEquals(listOf(5L), RotationQueue.decode("5,abc,"))
    }

    @Test
    fun `empty pool yields no pick`() {
        val pick = RotationQueue.next(listOf(1L, 2L), emptyList())
        assertNull(pick.id)
        assertTrue(pick.remainingQueue.isEmpty())
    }

    @Test
    fun `pops head of existing queue`() {
        val pick = RotationQueue.next(listOf(2L, 3L), poolIds = listOf(1L, 2L, 3L))
        assertEquals(2L, pick.id)
        assertEquals(listOf(3L), pick.remainingQueue)
    }

    @Test
    fun `deleted images are skipped`() {
        val pick = RotationQueue.next(listOf(99L, 3L), poolIds = listOf(1L, 2L, 3L))
        assertEquals(3L, pick.id)
        assertTrue(pick.remainingQueue.isEmpty())
    }

    @Test
    fun `exhausted queue reshuffles the pool`() {
        val pool = listOf(1L, 2L, 3L, 4L)
        val pick = RotationQueue.next(emptyList(), pool, random = Random(42))
        assertTrue(pick.id in pool)
        assertEquals(3, pick.remainingQueue.size)
        // Picked id is not still pending.
        assertTrue(pick.id !in pick.remainingQueue)
        // Together they cover the whole pool.
        assertEquals(pool.toSet(), pick.remainingQueue.toSet() + pick.id!!)
    }

    @Test
    fun `reshuffle avoids immediate repeat when pool has multiple images`() {
        repeat(100) { seed ->
            val pick = RotationQueue.next(
                queue = emptyList(),
                poolIds = listOf(1L, 2L, 3L),
                lastAppliedId = 2L,
                random = Random(seed),
            )
            assertNotEquals(2L, pick.id)
        }
    }

    @Test
    fun `single image pool repeats that image`() {
        val pick = RotationQueue.next(emptyList(), listOf(7L), lastAppliedId = 7L)
        assertEquals(7L, pick.id)
    }

    @Test
    fun `full cycle shows every wallpaper exactly once`() {
        val pool = (1L..10L).toList()
        val random = Random(7)
        val seen = mutableListOf<Long>()
        var queue = emptyList<Long>()
        repeat(10) {
            val pick = RotationQueue.next(queue, pool, seen.lastOrNull(), random)
            seen += pick.id!!
            queue = pick.remainingQueue
        }
        assertEquals(pool.toSet(), seen.toSet())
    }
}

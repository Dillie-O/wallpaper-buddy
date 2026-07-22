package dev.dillieo.wallpaperbuddy.domain

import kotlin.random.Random

/**
 * Shuffle-without-repeat picking for wallpaper rotation.
 *
 * The pending queue is persisted as a comma-separated id string. Each rotation
 * pops the head of the queue (skipping ids no longer in the pool); when the
 * queue runs dry the pool is reshuffled, avoiding an immediate repeat of the
 * previously shown wallpaper when possible.
 */
object RotationQueue {

    fun encode(queue: List<Long>): String = queue.joinToString(",")

    fun decode(encoded: String): List<Long> =
        encoded.split(',').mapNotNull { it.trim().toLongOrNull() }

    data class Pick(val id: Long?, val remainingQueue: List<Long>)

    /**
     * Pick the next wallpaper id.
     *
     * @param queue previously persisted pending ids (may reference deleted images)
     * @param poolIds ids currently eligible for rotation
     * @param lastAppliedId the id shown by the previous rotation, to avoid
     *   back-to-back repeats across reshuffles when the pool has 2+ images
     */
    fun next(
        queue: List<Long>,
        poolIds: List<Long>,
        lastAppliedId: Long? = null,
        random: Random = Random.Default,
    ): Pick {
        if (poolIds.isEmpty()) return Pick(null, emptyList())

        val valid = queue.filter { it in poolIds.toSet() }
        val working = valid.ifEmpty {
            val shuffled = poolIds.shuffled(random).toMutableList()
            if (shuffled.size > 1 && shuffled.first() == lastAppliedId) {
                // Move the would-be repeat somewhere later in the cycle.
                val swapWith = 1 + random.nextInt(shuffled.size - 1)
                shuffled[0] = shuffled[swapWith].also { shuffled[swapWith] = shuffled[0] }
            }
            shuffled
        }
        return Pick(working.first(), working.drop(1))
    }

    /**
     * Sequential ("in order") rotation: the wallpaper after [lastAppliedId] in
     * [orderedPoolIds], wrapping at the end. Starts from the beginning when
     * there is no last id or it left the pool.
     */
    fun nextInOrder(orderedPoolIds: List<Long>, lastAppliedId: Long?): Long? {
        if (orderedPoolIds.isEmpty()) return null
        val lastIndex = lastAppliedId?.let { orderedPoolIds.indexOf(it) } ?: -1
        return orderedPoolIds[(lastIndex + 1) % orderedPoolIds.size]
    }
}

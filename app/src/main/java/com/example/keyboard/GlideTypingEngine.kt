package com.example.keyboard

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Spatial coordinates of a single letter key on the active QWERTY layout.
 */
data class GlideKeyCoordinate(
    val letter: Char,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float
)

/**
 * Snapshot of the currently laid-out letter keys (`a`–`z`) in Canvas pixel coordinates.
 * Computed once per layout/orientation change so glide scoring stays allocation-light.
 */
data class GlideKeyboardGeometry(
    val keys: Map<Char, GlideKeyCoordinate>,
    val avgKeyWidth: Float,
    val avgKeyHeight: Float
) {
    val avgKeySpan: Float = ((avgKeyWidth + avgKeyHeight) * 0.5f).coerceAtLeast(1f)
}

/**
 * Raw touch sample captured during a glide gesture.
 */
data class GlidePoint(
    val x: Float,
    val y: Float,
    val timeMs: Long = 0L
)

private class GlideScratchBuffers {
    var srcX = FloatArray(128)
    var srcY = FloatArray(128)
    var cumDist = FloatArray(128)
    val resampledX = FloatArray(RESAMPLE_POINTS)
    val resampledY = FloatArray(RESAMPLE_POINTS)
    val normFingerX = FloatArray(RESAMPLE_POINTS)
    val normFingerY = FloatArray(RESAMPLE_POINTS)
    val idealRawX = FloatArray(MAX_WORD_LETTERS)
    val idealRawY = FloatArray(MAX_WORD_LETTERS)
    val idealResX = FloatArray(RESAMPLE_POINTS)
    val idealResY = FloatArray(RESAMPLE_POINTS)
    val normIdealX = FloatArray(RESAMPLE_POINTS)
    val normIdealY = FloatArray(RESAMPLE_POINTS)
    val dtwPrevRow = FloatArray(MAX_WORD_LETTERS)
    val dtwCurrRow = FloatArray(MAX_WORD_LETTERS)

    fun ensureTrajectoryCapacity(size: Int) {
        if (size > srcX.size) {
            val newCap = maxOf(size, srcX.size * 2)
            srcX = FloatArray(newCap)
            srcY = FloatArray(newCap)
            cumDist = FloatArray(newCap)
        }
    }

    companion object {
        const val RESAMPLE_POINTS = 20
        const val MAX_WORD_LETTERS = 28
    }
}

/**
 * Fast, on-device gesture/glide typing engine.
 *
 * Ranks candidate words off the Main Thread ([computeDispatcher]) by fusing:
 * 1. Elastic monotonic path alignment (DTW against ideal letter key centers).
 * 2. Scale/translation-normalized polyline shape matching (SHARK2-inspired channel).
 * 3. Start/end key proximity anchoring.
 * 4. Adaptive user dictionary frequency, recency, and bigram context (respecting [isIncognito] on write).
 */
class GlideTypingEngine(
    private val dictionary: UserDictionary,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val scratchThreadLocal = object : ThreadLocal<GlideScratchBuffers>() {
        override fun initialValue(): GlideScratchBuffers = GlideScratchBuffers()
    }

    suspend fun rankCandidatesAsync(
        geometry: GlideKeyboardGeometry,
        trajectory: List<GlidePoint>,
        previousWord: String?,
        capitalizeFirst: Boolean,
        allCaps: Boolean,
        limit: Int = 3
    ): List<WordPrediction> = withContext(computeDispatcher) {
        rankCandidates(
            geometry = geometry,
            trajectory = trajectory,
            previousWord = previousWord,
            capitalizeFirst = capitalizeFirst,
            allCaps = allCaps,
            limit = limit
        )
    }

    fun rankCandidates(
        geometry: GlideKeyboardGeometry,
        trajectory: List<GlidePoint>,
        previousWord: String?,
        capitalizeFirst: Boolean,
        allCaps: Boolean,
        limit: Int = 3
    ): List<WordPrediction> {
        if (trajectory.size < 2 || geometry.keys.isEmpty() || limit <= 0) return emptyList()

        val firstRaw = trajectory.first()
        val lastRaw = trajectory.last()
        val totalArcPx = computePolylineLength(trajectory)
        if (totalArcPx < geometry.avgKeyWidth * 0.45f) return emptyList()

        val scratch = scratchThreadLocal.get() ?: GlideScratchBuffers()
        val resampledX = scratch.resampledX
        val resampledY = scratch.resampledY
        resamplePolyline(trajectory, RESAMPLE_POINTS, scratch, resampledX, resampledY)

        val normFingerX = scratch.normFingerX
        val normFingerY = scratch.normFingerY
        normalizeShape(resampledX, resampledY, geometry.avgKeySpan, normFingerX, normFingerY)

        val vocabSnapshot = dictionary.getGlideVocabulary(previousWord)
        if (vocabSnapshot.learned.isEmpty() && vocabSnapshot.baselineByFirstLetter.isEmpty()) return emptyList()

        val nowMillis = System.currentTimeMillis()
        val avgSpan = geometry.avgKeySpan
        val maxEndpointDist = avgSpan * MAX_ENDPOINT_KEYS
        val keep = limit + TOP_K_SLACK
        val top = ArrayList<ScoredGlideCandidate>(keep + 1)

        val idealRawX = scratch.idealRawX
        val idealRawY = scratch.idealRawY
        val idealResX = scratch.idealResX
        val idealResY = scratch.idealResY
        val normIdealX = scratch.normIdealX
        val normIdealY = scratch.normIdealY
        val dtwPrevRow = scratch.dtwPrevRow
        val dtwCurrRow = scratch.dtwCurrRow
        val invArcDenom = 1f / (avgSpan * 3.5f).coerceAtLeast(1f)

        // Sources: learned list (index 0) + only the baseline buckets whose first key is within endpoint tolerance
        // of the finger start (same test the per-entry loop applies, hoisted to once per letter).
        val sources = ArrayList<List<UserDictionary.GlideVocabEntry>>(8)
        sources.add(vocabSnapshot.learned)
        for ((letter, bucket) in vocabSnapshot.baselineByFirstLetter) {
            val key = geometry.keys[letter] ?: continue
            val dx = firstRaw.x - key.centerX
            val dy = firstRaw.y - key.centerY
            if (abs(dx) > maxEndpointDist || abs(dy) > maxEndpointDist) continue
            if (fastDist(dx, dy) / avgSpan > MAX_ENDPOINT_KEYS) continue
            sources.add(bucket)
        }
        val learnedKeys = vocabSnapshot.learnedKeys
        val bigramMap = vocabSnapshot.previousWordBigrams

        for (sIdx in sources.indices) {
            val entries = sources[sIdx]
            val isBaselineBucket = sIdx > 0
            for (eIdx in entries.indices) {
                val entry = entries[eIdx]
                val lower = entry.lowerWord
                val dedup = entry.dedupLetters
                if (lower.length < 2 || lower.length > MAX_WORD_LETTERS || dedup.length < 2) continue

                val firstCoord = geometry.keys[dedup[0]] ?: continue
                val lastCoord = geometry.keys[dedup[dedup.length - 1]] ?: continue

                val startDx = firstRaw.x - firstCoord.centerX
                val startDy = firstRaw.y - firstCoord.centerY
                if (abs(startDx) > maxEndpointDist || abs(startDy) > maxEndpointDist) continue
                val startDistNorm = fastDist(startDx, startDy) / avgSpan
                if (startDistNorm > MAX_ENDPOINT_KEYS) continue

                val endDx = lastRaw.x - lastCoord.centerX
                val endDy = lastRaw.y - lastCoord.centerY
                if (abs(endDx) > maxEndpointDist || abs(endDy) > maxEndpointDist) continue
                val endDistNorm = fastDist(endDx, endDy) / avgSpan
                if (endDistNorm > MAX_ENDPOINT_KEYS) continue

                // A baseline word that is also learned is scored once, via its learned entry.
                if (isBaselineBucket && learnedKeys.contains(lower)) continue

                val keySeqLen = dedup.length
                var missingKey = false
                for (idx in 0 until keySeqLen) {
                    val coord = geometry.keys[dedup[idx]]
                    if (coord == null) {
                        missingKey = true
                        break
                    }
                    idealRawX[idx] = coord.centerX
                    idealRawY[idx] = coord.centerY
                }
                if (missingKey) continue

                val dtwAvgNorm = computeMonotonicDtw(
                    sampleX = resampledX,
                    sampleY = resampledY,
                    sampleCount = RESAMPLE_POINTS,
                    targetX = idealRawX,
                    targetY = idealRawY,
                    targetCount = keySeqLen,
                    prevRowBuf = dtwPrevRow,
                    currRowBuf = dtwCurrRow
                ) / avgSpan
                if (dtwAvgNorm > MAX_DTW_ERROR_KEYS) continue

                resampleFloatArrays(
                    srcX = idealRawX,
                    srcY = idealRawY,
                    srcCount = keySeqLen,
                    targetCount = RESAMPLE_POINTS,
                    cumDistBuf = scratch.cumDist,
                    outX = idealResX,
                    outY = idealResY
                )
                normalizeShape(idealResX, idealResY, avgSpan, normIdealX, normIdealY)
                var shapeSum = 0f
                for (k in 0 until RESAMPLE_POINTS) {
                    shapeSum += fastDist(normFingerX[k] - normIdealX[k], normFingerY[k] - normIdealY[k])
                }
                val shapeDistNorm = shapeSum / RESAMPLE_POINTS

                val idealArcPx = computeArrayLength(idealRawX, idealRawY, keySeqLen)
                val arcDiffNorm = abs(totalArcPx - idealArcPx) * invArcDenom

                val combinedError = (0.48f * dtwAvgNorm) +
                    (0.24f * shapeDistNorm) +
                    (0.16f * startDistNorm) +
                    (0.20f * endDistNorm) +
                    (0.08f * arcDiffNorm)
                if (combinedError > MAX_COMBINED_ERROR) continue

                val spatialScore = ((2.25f - combinedError) * 560f).roundToInt()

                val learnedBoost = if (entry.isLearned) {
                    val ageHours = ((nowMillis - entry.lastUsedMillis).coerceAtLeast(0L)) / 3_600_000L
                    val recencyBonus = (75 - ageHours.toInt()).coerceIn(0, 75)
                    260 + entry.learnedFrequency * 48 + recencyBonus
                } else {
                    0
                }
                val bigramBoost = if (bigramMap.isNotEmpty()) (bigramMap[lower] ?: 0) * 95 else 0
                val baselinePrior = (entry.baseRank / 3).coerceAtLeast(0)
                val doubleLetterBonus = if (lower.length > keySeqLen && entry.isLearned) 15 else 0

                val finalScore = spatialScore + learnedBoost + bigramBoost + baselinePrior + doubleLetterBonus

                // Bounded top-K: skip allocation when it cannot make the cut (ties keep the earlier entry).
                if (top.size >= keep && finalScore <= top[top.size - 1].score) continue
                var at = top.size
                while (at > 0 && finalScore > top[at - 1].score) at--
                top.add(at, ScoredGlideCandidate(entry.canonicalWord, entry.isLearned, finalScore))
                if (top.size > keep) top.removeAt(top.size - 1)
            }
        }

        if (top.isEmpty()) return emptyList()

        val topResults = ArrayList<WordPrediction>(min(limit, top.size))
        val seenLower = HashSet<String>(limit * 2)
        for (i in top.indices) {
            val candidate = top[i]
            val lowerKey = candidate.canonicalWord.lowercase()
            if (!seenLower.add(lowerKey)) continue
            val display = when {
                allCaps -> candidate.canonicalWord.uppercase()
                capitalizeFirst -> formatLeadingTitleCase(candidate.canonicalWord)
                else -> candidate.canonicalWord
            }
            topResults.add(
                WordPrediction(
                    word = candidate.canonicalWord,
                    displayWord = display,
                    isLearned = candidate.isLearned,
                    score = candidate.score
                )
            )
            if (topResults.size >= limit) break
        }
        return topResults
    }

    private data class ScoredGlideCandidate(
        val canonicalWord: String,
        val isLearned: Boolean,
        val score: Int
    )

    companion object {
        private const val RESAMPLE_POINTS = GlideScratchBuffers.RESAMPLE_POINTS
        private const val MAX_WORD_LETTERS = GlideScratchBuffers.MAX_WORD_LETTERS
        private const val MAX_ENDPOINT_KEYS = 2.05f
        private const val MAX_DTW_ERROR_KEYS = 1.95f
        private const val MAX_COMBINED_ERROR = 1.95f
        private const val TOP_K_SLACK = 4
        private const val DTW_INF = Float.MAX_VALUE * 0.25f

        private inline fun fastDist(dx: Float, dy: Float): Float = sqrt(dx * dx + dy * dy)

        private fun formatLeadingTitleCase(word: String): String {
            if (word.isEmpty()) return word
            val first = word[0]
            return if (first.isLowerCase()) first.titlecaseChar() + word.substring(1) else word
        }

        private fun computePolylineLength(points: List<GlidePoint>): Float {
            var sum = 0f
            for (i in 1 until points.size) {
                sum += fastDist(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
            }
            return sum
        }

        private fun computeArrayLength(xs: FloatArray, ys: FloatArray, count: Int): Float {
            var sum = 0f
            for (i in 1 until count) {
                sum += fastDist(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
            }
            return sum
        }

        private fun resamplePolyline(
            points: List<GlidePoint>,
            targetCount: Int,
            scratch: GlideScratchBuffers,
            outX: FloatArray,
            outY: FloatArray
        ) {
            val count = points.size
            scratch.ensureTrajectoryCapacity(count)
            val srcX = scratch.srcX
            val srcY = scratch.srcY
            for (i in 0 until count) {
                val pt = points[i]
                srcX[i] = pt.x
                srcY[i] = pt.y
            }
            resampleFloatArrays(srcX, srcY, count, targetCount, scratch.cumDist, outX, outY)
        }

        private fun resampleFloatArrays(
            srcX: FloatArray,
            srcY: FloatArray,
            srcCount: Int,
            targetCount: Int,
            cumDistBuf: FloatArray,
            outX: FloatArray,
            outY: FloatArray
        ) {
            if (srcCount <= 0 || targetCount <= 0) return
            if (srcCount == 1) {
                for (i in 0 until targetCount) {
                    outX[i] = srcX[0]
                    outY[i] = srcY[0]
                }
                return
            }

            cumDistBuf[0] = 0f
            var totalLen = 0f
            for (i in 1 until srcCount) {
                totalLen += fastDist(srcX[i] - srcX[i - 1], srcY[i] - srcY[i - 1])
                cumDistBuf[i] = totalLen
            }
            if (totalLen <= 0.001f) {
                for (i in 0 until targetCount) {
                    outX[i] = srcX[0]
                    outY[i] = srcY[0]
                }
                return
            }

            outX[0] = srcX[0]
            outY[0] = srcY[0]
            var segIdx = 1
            val invTargetSpan = 1f / (targetCount - 1)
            for (i in 1 until targetCount - 1) {
                val targetDist = (i * invTargetSpan) * totalLen
                while (segIdx < srcCount - 1 && cumDistBuf[segIdx] < targetDist) {
                    segIdx++
                }
                val prevDist = cumDistBuf[segIdx - 1]
                val segLen = (cumDistBuf[segIdx] - prevDist).coerceAtLeast(0.0001f)
                val t = ((targetDist - prevDist) / segLen).coerceIn(0f, 1f)
                outX[i] = srcX[segIdx - 1] + (srcX[segIdx] - srcX[segIdx - 1]) * t
                outY[i] = srcY[segIdx - 1] + (srcY[segIdx] - srcY[segIdx - 1]) * t
            }
            outX[targetCount - 1] = srcX[srcCount - 1]
            outY[targetCount - 1] = srcY[srcCount - 1]
        }

        private fun normalizeShape(
            xs: FloatArray,
            ys: FloatArray,
            minScale: Float,
            outX: FloatArray,
            outY: FloatArray
        ) {
            val count = xs.size
            var minX = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            var sumX = 0f
            var sumY = 0f
            for (i in 0 until count) {
                val x = xs[i]
                val y = ys[i]
                sumX += x
                sumY += y
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            val cx = sumX / count
            val cy = sumY / count
            val scale = maxOf(maxX - minX, maxY - minY, minScale)
            val invScale = 1f / scale
            for (i in 0 until count) {
                outX[i] = (xs[i] - cx) * invScale
                outY[i] = (ys[i] - cy) * invScale
            }
        }

        /**
         * Monotonic DTW aligning [sampleCount] resampled trajectory points onto [targetCount]
         * letter key centers in order. Reuses caller-provided scratch rows for zero allocations.
         */
        private fun computeMonotonicDtw(
            sampleX: FloatArray,
            sampleY: FloatArray,
            sampleCount: Int,
            targetX: FloatArray,
            targetY: FloatArray,
            targetCount: Int,
            prevRowBuf: FloatArray,
            currRowBuf: FloatArray
        ): Float {
            var prevRow = prevRowBuf
            var currRow = currRowBuf
            for (j in 0 until targetCount) {
                prevRow[j] = DTW_INF
            }
            prevRow[0] = fastDist(sampleX[0] - targetX[0], sampleY[0] - targetY[0])

            for (i in 1 until sampleCount) {
                val sx = sampleX[i]
                val sy = sampleY[i]
                val maxReachableJ = min(i, targetCount - 1)
                for (j in 0 until targetCount) {
                    if (j > maxReachableJ) {
                        currRow[j] = DTW_INF
                        continue
                    }
                    val stepCost = fastDist(sx - targetX[j], sy - targetY[j])
                    val bestPrev = if (j > 0) {
                        min(prevRow[j], prevRow[j - 1])
                    } else {
                        prevRow[0]
                    }
                    currRow[j] = bestPrev + stepCost
                }
                val swap = prevRow
                prevRow = currRow
                currRow = swap
            }
            return prevRow[targetCount - 1] / sampleCount
        }
    }
}

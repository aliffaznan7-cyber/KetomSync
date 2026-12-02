package com.example.keyboard

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File

@Immutable
data class WordPrediction(
    val word: String,
    val displayWord: String,
    val isLearned: Boolean,
    val score: Int
)

data class PrefixContext(
    val currentPrefix: String,
    val previousWord: String?,
    val isSentenceStart: Boolean,
    val contextWords: List<String> = emptyList(),
    val paragraphContextWords: List<String> = emptyList()
)

data class LearnedWordRecord(
    val word: String,
    val frequency: Int,
    val lastUsedMillis: Long
)

data class UserDictionarySnapshot(
    val learnedWords: Map<String, LearnedWordRecord>,
    val bigrams: Map<String, Map<String, Int>>,
    val suppressedBaselineWords: Set<String>,
    val coOccurrences: Map<String, Map<String, Int>> = emptyMap()
)

interface UserDictionaryPersistence {
    suspend fun load(): UserDictionarySnapshot?
    suspend fun save(snapshot: UserDictionarySnapshot)
}

object LexiconTopic {
    const val NONE = 0
    const val WORK = 1 shl 0
    const val LOGIC = 1 shl 1
    const val TECH = 1 shl 2
    const val DESIGN = 1 shl 3
    const val FINANCE = 1 shl 4
    const val LEGAL = 1 shl 5
    const val TRAVEL = 1 shl 6
    const val FOOD = 1 shl 7
    const val HEALTH = 1 shl 8
    const val EDUCATION = 1 shl 9
    const val SOCIAL = 1 shl 10
    const val TIME = 1 shl 11
    const val TOPIC_COUNT = 12

    fun parseMask(rawTopics: String): Int {
        if (rawTopics.isBlank()) return NONE
        var mask = NONE
        var start = 0
        val len = rawTopics.length
        while (start < len) {
            val commaIdx = rawTopics.indexOf(',', start)
            val end = if (commaIdx >= 0) commaIdx else len
            val token = rawTopics.substring(start, end).trim().lowercase()
            mask = mask or when (token) {
                "work" -> WORK
                "logic" -> LOGIC
                "tech" -> TECH
                "design" -> DESIGN
                "finance" -> FINANCE
                "legal" -> LEGAL
                "travel" -> TRAVEL
                "food" -> FOOD
                "health" -> HEALTH
                "education" -> EDUCATION
                "social" -> SOCIAL
                "time" -> TIME
                else -> NONE
            }
            start = end + 1
        }
        return mask
    }
}

data class LexiconEntry(
    val word: String,
    val weight: Int,
    val topicMask: Int = LexiconTopic.NONE
)

interface LexiconLoader {
    suspend fun loadLexicon(): List<LexiconEntry>
}

class AssetLexiconLoader(
    private val context: Context,
    private val assetName: String = DEFAULT_ASSET_NAME
) : LexiconLoader {
    override suspend fun loadLexicon(): List<LexiconEntry> {
        return context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { reader ->
            parseLexiconTsv(reader)
        }
    }

    companion object {
        const val DEFAULT_ASSET_NAME = "english_lexicon.tsv"
    }
}

class FileLexiconLoader(
    private val file: File
) : LexiconLoader {
    override suspend fun loadLexicon(): List<LexiconEntry> {
        if (!file.exists()) return emptyList()
        return file.bufferedReader(Charsets.UTF_8).use { reader ->
            parseLexiconTsv(reader)
        }
    }
}

internal fun parseLexiconTsv(reader: BufferedReader): List<LexiconEntry> {
    val entries = ArrayList<LexiconEntry>(1600)
    reader.forEachLine { rawLine ->
        if (rawLine.isBlank() || rawLine.startsWith("#")) return@forEachLine
        val firstTab = rawLine.indexOf('\t')
        if (firstTab <= 0) return@forEachLine
        val word = rawLine.substring(0, firstTab).trim()
        if (word.isEmpty()) return@forEachLine

        val secondTab = rawLine.indexOf('\t', firstTab + 1)
        val weightStr = if (secondTab >= 0) {
            rawLine.substring(firstTab + 1, secondTab)
        } else {
            rawLine.substring(firstTab + 1)
        }
        val weight = weightStr.trim().toIntOrNull()?.coerceIn(1, 500) ?: 100
        val topicMask = if (secondTab >= 0 && secondTab + 1 < rawLine.length) {
            LexiconTopic.parseMask(rawLine.substring(secondTab + 1))
        } else {
            LexiconTopic.NONE
        }
        entries.add(LexiconEntry(word = word, weight = weight, topicMask = topicMask))
    }
    return entries
}

/**
 * Lightweight atomic file persistence for learned vocabulary, bigrams, and sentence co-occurrences.
 * Uses a compact tab-delimited format to avoid reflection or JSON overhead.
 */
class FileUserDictionaryPersistence(
    private val file: File
) : UserDictionaryPersistence {

    override suspend fun load(): UserDictionarySnapshot? {
        if (!file.exists()) return null
        val learned = LinkedHashMap<String, LearnedWordRecord>()
        val bigrams = HashMap<String, MutableMap<String, Int>>()
        val coOccurrences = HashMap<String, MutableMap<String, Int>>()
        val suppressed = HashSet<String>()

        file.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { rawLine ->
                if (rawLine.isBlank()) return@forEach
                val parts = rawLine.split('\t')
                when (parts.firstOrNull()) {
                    "W" -> {
                        if (parts.size >= 4) {
                            val word = parts[1]
                            val freq = parts[2].toIntOrNull() ?: 1
                            val ts = parts[3].toLongOrNull() ?: 0L
                            if (word.isNotEmpty()) {
                                learned[word] = LearnedWordRecord(word, freq.coerceAtLeast(1), ts)
                            }
                        }
                    }
                    "B" -> {
                        if (parts.size >= 4) {
                            val prev = parts[1]
                            val next = parts[2]
                            val count = parts[3].toIntOrNull() ?: 1
                            if (prev.isNotEmpty() && next.isNotEmpty()) {
                                val inner = bigrams.getOrPut(prev) { HashMap() }
                                inner[next] = count.coerceAtLeast(1)
                            }
                        }
                    }
                    "C" -> {
                        if (parts.size >= 4) {
                            val ctx = parts[1]
                            val target = parts[2]
                            val count = parts[3].toIntOrNull() ?: 1
                            if (ctx.isNotEmpty() && target.isNotEmpty()) {
                                val inner = coOccurrences.getOrPut(ctx) { HashMap() }
                                inner[target] = count.coerceAtLeast(1)
                            }
                        }
                    }
                    "S" -> {
                        if (parts.size >= 2 && parts[1].isNotEmpty()) {
                            suppressed.add(parts[1])
                        }
                    }
                }
            }
        }
        return UserDictionarySnapshot(learned, bigrams, suppressed, coOccurrences)
    }

    override suspend fun save(snapshot: UserDictionarySnapshot) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tempFile = File(file.parentFile, "${file.name}.tmp")
        tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            snapshot.learnedWords.values.forEach { entry ->
                val safeWord = entry.word.replace("\t", "").replace("\n", "")
                if (safeWord.isNotEmpty()) {
                    writer.write("W\t$safeWord\t${entry.frequency}\t${entry.lastUsedMillis}\n")
                }
            }
            snapshot.bigrams.forEach { (prev, nextMap) ->
                val safePrev = prev.replace("\t", "").replace("\n", "")
                nextMap.forEach { (next, count) ->
                    val safeNext = next.replace("\t", "").replace("\n", "")
                    if (safePrev.isNotEmpty() && safeNext.isNotEmpty()) {
                        writer.write("B\t$safePrev\t$safeNext\t$count\n")
                    }
                }
            }
            snapshot.coOccurrences.forEach { (ctx, targetMap) ->
                val safeCtx = ctx.replace("\t", "").replace("\n", "")
                targetMap.forEach { (target, count) ->
                    val safeTarget = target.replace("\t", "").replace("\n", "")
                    if (safeCtx.isNotEmpty() && safeTarget.isNotEmpty()) {
                        writer.write("C\t$safeCtx\t$safeTarget\t$count\n")
                    }
                }
            }
            snapshot.suppressedBaselineWords.forEach { word ->
                val safe = word.replace("\t", "").replace("\n", "")
                if (safe.isNotEmpty()) {
                    writer.write("S\t$safe\n")
                }
            }
        }
        if (!tempFile.renameTo(file)) {
            tempFile.copyTo(file, overwrite = true)
            tempFile.delete()
        }
    }
}

/**
 * Thread-safe, in-memory prefix Trie, English asset lexicon, topic bitmask index,
 * bigram & sentence co-occurrence user dictionary with background persistence on [ioDispatcher]
 * and strict [isIncognito] isolation.
 */
class UserDictionary(
    private val persistence: UserDictionaryPersistence? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    seedBaseline: Boolean = true,
    private val lexiconLoader: LexiconLoader? = null
) {
    private class TrieNode {
        val children = LinkedHashMap<Char, TrieNode>(8)
        val terminalWords = ArrayList<String>(2)
    }

    private val lock = Any()
    private val root = TrieNode()
    private val baselineWords = HashMap<String, Int>(2048)
    private val wordTopics = HashMap<String, Int>(2048)
    private val learnedWords = LinkedHashMap<String, LearnedWordRecord>(256)
    private val suppressedBaseline = HashSet<String>()
    private val bigrams = HashMap<String, HashMap<String, Int>>(128)
    private val coOccurrences = HashMap<String, HashMap<String, Int>>(128)
    // Glide vocabulary caches (guarded by `lock`). Baseline buckets survive learning; learned list is cheap to rebuild.
    private var cachedBaselineBuckets: Map<Char, List<GlideVocabEntry>>? = null
    private var cachedLearnedEntries: List<GlideVocabEntry>? = null
    private var cachedLearnedKeys: Set<String>? = null
    private var saveJob: Job? = null
    // Guards saveJob only. Lock order is saveLock -> lock (never the reverse), so no deadlock with `lock`.
    private val saveLock = Any()

    init {
        if (seedBaseline) {
            val count = BASELINE_VOCABULARY.size.coerceAtLeast(1)
            BASELINE_VOCABULARY.forEachIndexed { index, word ->
                val priorScore = ((count - index) * 320 / count).coerceAtLeast(15)
                val lower = word.lowercase()
                baselineWords[lower] = priorScore
                BASELINE_TOPICS[lower]?.let { mask ->
                    wordTopics[lower] = mask
                }
                insertIntoTrieLocked(lower, word)
            }
        }
    }

    suspend fun loadFromPersistence() {
        val assetEntries = lexiconLoader?.let { loader ->
            withContext(ioDispatcher) {
                runCatching { loader.loadLexicon() }.getOrNull()
            }
        }

        val snapshot = persistence?.let { store ->
            withContext(ioDispatcher) {
                runCatching { store.load() }.getOrNull()
            }
        }

        synchronized(lock) {
            snapshot?.suppressedBaselineWords?.forEach { suppressed ->
                suppressedBaseline.add(suppressed.lowercase())
            }

            assetEntries?.forEach { entry ->
                val cleaned = sanitizeWord(entry.word) ?: return@forEach
                val lower = cleaned.lowercase()
                val existingWeight = baselineWords[lower] ?: 0
                if (entry.weight > existingWeight) {
                    baselineWords[lower] = entry.weight
                }
                if (entry.topicMask != LexiconTopic.NONE) {
                    wordTopics[lower] = (wordTopics[lower] ?: LexiconTopic.NONE) or entry.topicMask
                }
                if (!suppressedBaseline.contains(lower)) {
                    insertIntoTrieLocked(lower, cleaned)
                }
            }

            snapshot?.learnedWords?.forEach { (key, record) ->
                val lower = key.lowercase()
                if (!suppressedBaseline.contains(lower)) {
                    val existing = learnedWords[lower]
                    if (existing == null || record.frequency > existing.frequency) {
                        learnedWords[lower] = record
                    }
                    insertIntoTrieLocked(lower, record.word)
                }
            }

            snapshot?.bigrams?.forEach { (prev, nextMap) ->
                val lowerPrev = prev.lowercase()
                val targetMap = bigrams.getOrPut(lowerPrev) { HashMap() }
                nextMap.forEach { (next, count) ->
                    targetMap[next] = maxOf(targetMap[next] ?: 0, count)
                }
            }

            snapshot?.coOccurrences?.forEach { (ctx, targetMap) ->
                val lowerCtx = ctx.lowercase()
                val destMap = coOccurrences.getOrPut(lowerCtx) { HashMap() }
                targetMap.forEach { (target, count) ->
                    destMap[target] = maxOf(destMap[target] ?: 0, count)
                }
            }
            cachedBaselineBuckets = null
            cachedLearnedEntries = null
            cachedLearnedKeys = null
        }
    }

    fun recordWord(
        rawWord: String,
        previousWord: String?,
        isIncognito: Boolean,
        scope: CoroutineScope? = null,
        contextWords: List<String> = emptyList()
    ) {
        if (isIncognito) return
        val cleaned = sanitizeWord(rawWord) ?: return
        val lower = cleaned.lowercase()
        val now = System.currentTimeMillis()
        val cleanPrev = previousWord?.let { sanitizeWord(it)?.lowercase() }

        synchronized(lock) {
            // Un-suppressing a baseline word changes the baseline buckets; ordinary learning does not.
            if (suppressedBaseline.remove(lower) && baselineWords.containsKey(lower)) {
                cachedBaselineBuckets = null
            }
            val existing = learnedWords[lower]
            val nextFreq = (existing?.frequency ?: 0) + 1
            // Preserve user's preferred casing if they consistently capitalize a proper noun,
            // otherwise store normalized form when typed mid-sentence or lowercase.
            val storedForm = when {
                existing != null && cleaned.first().isUpperCase() && !cleaned.all { it.isUpperCase() } -> existing.word
                cleaned.all { !it.isLetter() || it.isUpperCase() } && cleaned.length > 1 -> lower
                else -> if (existing != null) existing.word else cleaned.lowercase()
            }
            learnedWords[lower] = LearnedWordRecord(
                word = storedForm,
                frequency = nextFreq,
                lastUsedMillis = now
            )
            insertIntoTrieLocked(lower, storedForm)
            trimLearnedCacheIfNeededLocked()

            if (cleanPrev != null && cleanPrev != lower) {
                val nextMap = bigrams.getOrPut(cleanPrev) { HashMap() }
                nextMap[lower] = (nextMap[lower] ?: 0) + 1
            }

            // Record lightweight sentence-level co-occurrence between content words
            if (!STOP_WORDS.contains(lower) && contextWords.isNotEmpty()) {
                var recorded = 0
                for (rawCtx in contextWords) {
                    if (recorded >= MAX_CONTEXT_COOCCUR_PER_WORD) break
                    val ctxLower = sanitizeWord(rawCtx)?.lowercase() ?: continue
                    if (ctxLower == lower || STOP_WORDS.contains(ctxLower) || ctxLower.length < 2) continue
                    val targetMap = coOccurrences.getOrPut(ctxLower) { HashMap(8) }
                    targetMap[lower] = ((targetMap[lower] ?: 0) + 1).coerceAtMost(50)
                    if (targetMap.size > MAX_COOCCUR_TARGETS_PER_KEY) {
                        val weakest = targetMap.minByOrNull { it.value }?.key
                        if (weakest != null && weakest != lower) targetMap.remove(weakest)
                    }
                    recorded++
                }
                trimCoOccurrencesIfNeededLocked()
            }
            cachedLearnedEntries = null
            cachedLearnedKeys = null
        }

        scheduleBackgroundSave(scope)
    }

    fun removeWord(
        word: String,
        isIncognito: Boolean,
        scope: CoroutineScope? = null
    ): Boolean {
        val lower = word.trim().lowercase()
        if (lower.isEmpty()) return false

        val removed = synchronized(lock) {
            val hadLearned = learnedWords.remove(lower) != null
            val hadBaseline = baselineWords.containsKey(lower)
            if (hadBaseline) {
                suppressedBaseline.add(lower)
            }
            bigrams.values.forEach { it.remove(lower) }
            bigrams.remove(lower)
            coOccurrences.values.forEach { it.remove(lower) }
            coOccurrences.remove(lower)
            if (hadLearned) {
                cachedLearnedEntries = null
                cachedLearnedKeys = null
            }
            if (hadBaseline) {
                cachedBaselineBuckets = null
            }
            hadLearned || hadBaseline
        }

        if (removed && !isIncognito) {
            scheduleBackgroundSave(scope)
        }
        return removed
    }

    fun cancelPendingTasks() {
        synchronized(saveLock) {
            saveJob?.cancel()
            saveJob = null
        }
    }

    fun isLearnedWord(word: String): Boolean {
        val lower = word.trim().lowercase()
        return synchronized(lock) { learnedWords.containsKey(lower) }
    }

    fun getLearnedCount(): Int = synchronized(lock) { learnedWords.size }

    fun getLexiconSize(): Int = synchronized(lock) { baselineWords.size }

    fun getGlideVocabulary(previousWord: String?): GlideVocabularySnapshot {
        val lowerPrev = previousWord?.let { sanitizeWord(it)?.lowercase() }
        return synchronized(lock) {
            val baseline = cachedBaselineBuckets ?: buildBaselineBucketsLocked().also {
                cachedBaselineBuckets = it
            }
            var learned = cachedLearnedEntries
            var learnedKeys = cachedLearnedKeys
            if (learned == null || learnedKeys == null) {
                val built = buildLearnedEntriesLocked()
                learned = built
                learnedKeys = HashSet<String>(built.size * 2).also { keys -> built.forEach { keys.add(it.lowerWord) } }
                cachedLearnedEntries = learned
                cachedLearnedKeys = learnedKeys
            }
            // Bigram maps are mutated under `lock`, so a (tiny) per-call copy stays; it is NOT the hot cost.
            val prevBigrams = if (lowerPrev != null) {
                bigrams[lowerPrev]?.let { HashMap(it) } ?: emptyMap()
            } else {
                emptyMap()
            }
            GlideVocabularySnapshot(
                learned = learned,
                learnedKeys = learnedKeys,
                baselineByFirstLetter = baseline,
                previousWordBigrams = prevBigrams
            )
        }
    }

    private fun buildLearnedEntriesLocked(): List<GlideVocabEntry> {
        val entries = ArrayList<GlideVocabEntry>(learnedWords.size)
        for ((lower, record) in learnedWords) {
            if (suppressedBaseline.contains(lower)) continue
            if (!isAllAsciiOrLetters(lower) || lower.length < 2) continue
            entries.add(
                GlideVocabEntry(
                    canonicalWord = record.word,
                    lowerWord = lower,
                    dedupLetters = deduplicateLetters(lower),
                    baseRank = baselineWords[lower] ?: 0,
                    learnedFrequency = record.frequency,
                    lastUsedMillis = record.lastUsedMillis,
                    isLearned = true
                )
            )
        }
        return entries
    }

    /** Baseline words grouped by first letter (== first deduplicated letter). Includes words that are also learned;
     *  the engine skips those via [GlideVocabularySnapshot.learnedKeys]. */
    private fun buildBaselineBucketsLocked(): Map<Char, List<GlideVocabEntry>> {
        val buckets = HashMap<Char, ArrayList<GlideVocabEntry>>(32)
        for ((lower, priorRank) in baselineWords) {
            if (suppressedBaseline.contains(lower)) continue
            if (!isAllAsciiOrLetters(lower) || lower.length < 2) continue
            buckets.getOrPut(lower[0]) { ArrayList(256) }.add(
                GlideVocabEntry(
                    canonicalWord = lower,
                    lowerWord = lower,
                    dedupLetters = deduplicateLetters(lower),
                    baseRank = priorRank,
                    learnedFrequency = 0,
                    lastUsedMillis = 0L,
                    isLearned = false
                )
            )
        }
        return buckets
    }

    data class GlideVocabEntry(
        val canonicalWord: String,
        val lowerWord: String,
        val dedupLetters: String,
        val baseRank: Int,
        val learnedFrequency: Int,
        val lastUsedMillis: Long,
        val isLearned: Boolean
    )

    data class GlideVocabularySnapshot(
        val learned: List<GlideVocabEntry>,
        val learnedKeys: Set<String>,
        val baselineByFirstLetter: Map<Char, List<GlideVocabEntry>>,
        val previousWordBigrams: Map<String, Int>
    ) {
        /** Merged, de-duplicated view (learned first). Compatibility only; not used on the hot path. */
        val entries: List<GlideVocabEntry> by lazy(LazyThreadSafetyMode.NONE) {
            val out = ArrayList<GlideVocabEntry>(learned.size + baselineByFirstLetter.values.sumOf { it.size })
            out.addAll(learned)
            for (bucket in baselineByFirstLetter.values) {
                for (e in bucket) if (e.lowerWord !in learnedKeys) out.add(e)
            }
            out
        }
    }

    fun queryPrefix(
        prefix: String,
        previousWord: String?,
        limit: Int,
        contextWords: List<String> = emptyList(),
        paragraphContextWords: List<String> = emptyList()
    ): List<WordPredictionResult> {
        if (limit <= 0) return emptyList()
        val lowerPrefix = prefix.lowercase()
        val lowerPrev = previousWord?.let { sanitizeWord(it)?.lowercase() }
        val now = System.currentTimeMillis()

        return synchronized(lock) {
            val hasContextInput = contextWords.isNotEmpty() || paragraphContextWords.isNotEmpty()
            val topicScores = if (hasContextInput) {
                computeTopicScoresLocked(contextWords, paragraphContextWords)
            } else {
                EMPTY_TOPIC_SCORES
            }
            val hasTopicSignal = hasContextInput && topicScores.any { it > 0 }
            val affinityBoosts = if (lowerPrev != null || hasContextInput) {
                computeContextAffinityBoostsLocked(
                    lowerPrev = lowerPrev,
                    contextWords = contextWords,
                    paragraphContextWords = paragraphContextWords
                )
            } else {
                emptyMap()
            }

            if (lowerPrefix.isEmpty()) {
                val candidates = LinkedHashMap<String, WordPredictionResult>(24)

                // 1. User-learned bigram next words
                if (lowerPrev != null) {
                    bigrams[lowerPrev]?.forEach { (nextLower, count) ->
                        if (!suppressedBaseline.contains(nextLower)) {
                            val record = learnedWords[nextLower]
                            val wordText = record?.word ?: nextLower
                            val topicBoost = computeTopicBoostLocked(nextLower, topicScores)
                            val coBoost = affinityBoosts[nextLower] ?: 0
                            val score = 600 + count * 90 + (record?.frequency ?: 0) * 15 + topicBoost + coBoost
                            candidates[nextLower] = WordPredictionResult(
                                canonicalWord = wordText,
                                isLearned = record != null,
                                score = score
                            )
                        }
                    }

                    // 2. Starter & collocation bigrams
                    STARTER_BIGRAMS[lowerPrev]?.forEachIndexed { idx, starter ->
                        if (!suppressedBaseline.contains(starter) && !candidates.containsKey(starter)) {
                            val record = learnedWords[starter]
                            val topicBoost = computeTopicBoostLocked(starter, topicScores)
                            val coBoost = affinityBoosts[starter] ?: 0
                            candidates[starter] = WordPredictionResult(
                                canonicalWord = record?.word ?: starter,
                                isLearned = record != null,
                                score = 420 - idx * 35 + topicBoost + coBoost
                            )
                        }
                    }
                }

                // 3. Context co-occurrence & semantic affinity candidates
                affinityBoosts.forEach { (candidateLower, boost) ->
                    if (!suppressedBaseline.contains(candidateLower) &&
                        !candidates.containsKey(candidateLower) &&
                        candidateLower != lowerPrev
                    ) {
                        val record = learnedWords[candidateLower]
                        val basePrior = (baselineWords[candidateLower] ?: 120) / 2
                        val topicBoost = computeTopicBoostLocked(candidateLower, topicScores)
                        candidates[candidateLower] = WordPredictionResult(
                            canonicalWord = record?.word ?: candidateLower,
                            isLearned = record != null,
                            score = 260 + boost + topicBoost + basePrior
                        )
                    }
                }

                // 4. Fallback top personal / conversational words
                if (candidates.size < limit) {
                    val fallbackWords = if (lowerPrev == null) SENTENCE_STARTERS else NEXT_WORD_FALLBACKS
                    fallbackWords.forEachIndexed { idx, w ->
                        val lowerW = w.lowercase()
                        if (!suppressedBaseline.contains(lowerW) && !candidates.containsKey(lowerW)) {
                            val learned = learnedWords[lowerW]
                            val topicBoost = if (hasTopicSignal) computeTopicBoostLocked(lowerW, topicScores) else 0
                            candidates[lowerW] = WordPredictionResult(
                                canonicalWord = learned?.word ?: w,
                                isLearned = learned != null,
                                score = 200 - idx * 15 + (learned?.frequency ?: 0) * 10 + topicBoost
                            )
                        }
                    }
                }

                selectTopPredictionResults(candidates.values, limit)
            } else {
                var node: TrieNode = root
                for (ch in lowerPrefix) {
                    node = node.children[ch] ?: return@synchronized emptyList()
                }
                val collected = ArrayList<String>(96)
                collectWordsFromNodeLocked(node, collected, maxCollect = MAX_TRIE_COLLECT)

                val prevBigrams = if (lowerPrev != null) bigrams[lowerPrev] else null
                val starterList = if (lowerPrev != null) STARTER_BIGRAMS[lowerPrev] else null
                val results = ArrayList<WordPredictionResult>(collected.size + 8)
                val seen = HashSet<String>(collected.size + 8)

                fun evaluateAndAdd(rawCandidate: String) {
                    val lowerCandidate = rawCandidate.lowercase()
                    if (!seen.add(lowerCandidate)) return
                    if (suppressedBaseline.contains(lowerCandidate)) return

                    val learned = learnedWords[lowerCandidate]
                    val baseRank = baselineWords[lowerCandidate] ?: 0
                    val bigramBoost = (prevBigrams?.get(lowerCandidate) ?: 0) * 85
                    val starterBigramBoost = if (starterList != null && starterList.contains(lowerCandidate)) 110 else 0
                    val topicBoost = if (hasTopicSignal) computeTopicBoostLocked(lowerCandidate, topicScores) else 0
                    val contextBoost = affinityBoosts[lowerCandidate] ?: 0

                    val learnedScore = if (learned != null) {
                        val ageHours = ((now - learned.lastUsedMillis).coerceAtLeast(0L)) / 3_600_000L
                        val recencyBonus = (80 - ageHours.toInt()).coerceIn(0, 80)
                        320 + (learned.frequency * 55).coerceAtMost(900) + recencyBonus
                    } else {
                        0
                    }
                    val exactBonus = if (lowerCandidate == lowerPrefix) 115 else 0
                    val lengthPenalty = (lowerCandidate.length - lowerPrefix.length).coerceAtLeast(0) * 3

                    val totalScore = learnedScore +
                        baseRank +
                        bigramBoost +
                        starterBigramBoost +
                        topicBoost +
                        contextBoost +
                        exactBonus -
                        lengthPenalty

                    results.add(
                        WordPredictionResult(
                            canonicalWord = learned?.word ?: rawCandidate,
                            isLearned = learned != null,
                            score = totalScore
                        )
                    )
                }

                for (rawCandidate in collected) {
                    evaluateAndAdd(rawCandidate)
                }

                // Ensure high-frequency personal learned words are never truncated on broad 1-2 char prefixes
                if (collected.size >= MAX_TRIE_COLLECT) {
                    for ((lower, record) in learnedWords) {
                        if (lower.startsWith(lowerPrefix) && !seen.contains(lower)) {
                            evaluateAndAdd(record.word)
                        }
                    }
                }

                selectTopPredictionResults(results, limit)
            }
        }
    }

    private fun computeTopicScoresLocked(
        contextWords: List<String>,
        paragraphContextWords: List<String>
    ): IntArray {
        val scores = IntArray(LexiconTopic.TOPIC_COUNT)
        if (contextWords.isEmpty() && paragraphContextWords.isEmpty()) return scores

        contextWords.forEachIndexed { idx, rawWord ->
            val lower = rawWord.lowercase()
            if (STOP_WORDS.contains(lower)) return@forEachIndexed
            val mask = wordTopics[lower] ?: return@forEachIndexed
            if (mask == LexiconTopic.NONE) return@forEachIndexed
            val weight = if (idx < 4) 10 else 7
            for (bit in 0 until LexiconTopic.TOPIC_COUNT) {
                if ((mask and (1 shl bit)) != 0) {
                    scores[bit] += weight
                }
            }
        }

        paragraphContextWords.forEach { rawWord ->
            val lower = rawWord.lowercase()
            if (STOP_WORDS.contains(lower)) return@forEach
            val mask = wordTopics[lower] ?: return@forEach
            if (mask == LexiconTopic.NONE) return@forEach
            for (bit in 0 until LexiconTopic.TOPIC_COUNT) {
                if ((mask and (1 shl bit)) != 0) {
                    scores[bit] += 4
                }
            }
        }
        return scores
    }

    private fun computeTopicBoostLocked(
        lowerCandidate: String,
        topicScores: IntArray
    ): Int {
        val candMask = wordTopics[lowerCandidate] ?: return 0
        if (candMask == LexiconTopic.NONE) return 0
        var overlapWeight = 0
        for (bit in 0 until LexiconTopic.TOPIC_COUNT) {
            if ((candMask and (1 shl bit)) != 0) {
                overlapWeight += topicScores[bit]
            }
        }
        if (overlapWeight <= 0) return 0
        return (overlapWeight * 14).coerceAtMost(280)
    }

    private fun computeContextAffinityBoostsLocked(
        lowerPrev: String?,
        contextWords: List<String>,
        paragraphContextWords: List<String>
    ): Map<String, Int> {
        if (lowerPrev == null && contextWords.isEmpty() && paragraphContextWords.isEmpty()) {
            return emptyMap()
        }
        val boosts = HashMap<String, Int>(16)

        fun applyWord(lowerWord: String, scalePercent: Int) {
            if (lowerWord.length < 2 || STOP_WORDS.contains(lowerWord)) return
            coOccurrences[lowerWord]?.forEach { (target, count) ->
                val add = ((count * 38 * scalePercent) / 100).coerceAtMost(240)
                if (add > 0) {
                    boosts[target] = ((boosts[target] ?: 0) + add).coerceAtMost(320)
                }
            }
            CONTEXT_AFFINITIES[lowerWord]?.forEach { (target, weight) ->
                val add = (weight * scalePercent) / 100
                if (add > 0) {
                    boosts[target] = ((boosts[target] ?: 0) + add).coerceAtMost(340)
                }
            }
        }

        if (lowerPrev != null) {
            applyWord(lowerPrev, scalePercent = 115)
        }
        contextWords.forEachIndexed { idx, rawWord ->
            val lower = rawWord.lowercase()
            if (lower == lowerPrev) return@forEachIndexed
            val scale = if (idx < 4) 100 else 70
            applyWord(lower, scalePercent = scale)
        }
        paragraphContextWords.forEach { rawWord ->
            applyWord(rawWord.lowercase(), scalePercent = 45)
        }
        return boosts
    }

    private fun scheduleBackgroundSave(scope: CoroutineScope?) {
        val store = persistence ?: return
        val targetScope = scope ?: return
        synchronized(saveLock) {
            saveJob?.cancel()
            saveJob = targetScope.launch(ioDispatcher) {
                delay(SAVE_DEBOUNCE_MS)
                val snapshot = synchronized(lock) {
                    UserDictionarySnapshot(
                        learnedWords = HashMap(learnedWords),
                        bigrams = bigrams.mapValues { HashMap(it.value) },
                        suppressedBaselineWords = HashSet(suppressedBaseline),
                        coOccurrences = coOccurrences.mapValues { HashMap(it.value) }
                    )
                }
                runCatching { store.save(snapshot) }
            }
        }
    }

    private fun insertIntoTrieLocked(lowerKey: String, displayWord: String) {
        var node = root
        for (ch in lowerKey) {
            node = node.children.getOrPut(ch) { TrieNode() }
        }
        val existingIdx = node.terminalWords.indexOfFirst { it.equals(lowerKey, ignoreCase = true) }
        if (existingIdx >= 0) {
            node.terminalWords[existingIdx] = displayWord
        } else {
            node.terminalWords.add(displayWord)
        }
    }

    private fun collectWordsFromNodeLocked(
        node: TrieNode,
        out: MutableList<String>,
        maxCollect: Int
    ) {
        if (out.size >= maxCollect) return
        for (w in node.terminalWords) {
            out.add(w)
            if (out.size >= maxCollect) return
        }
        for (child in node.children.values) {
            collectWordsFromNodeLocked(child, out, maxCollect)
            if (out.size >= maxCollect) return
        }
    }

    private fun trimLearnedCacheIfNeededLocked() {
        if (learnedWords.size <= MAX_LEARNED_WORDS) return
        val oldestKey = learnedWords.entries
            .minByOrNull { it.value.frequency * 10_000L + (it.value.lastUsedMillis / 60_000L) }
            ?.key ?: return
        learnedWords.remove(oldestKey)
    }

    private fun trimCoOccurrencesIfNeededLocked() {
        if (coOccurrences.size <= MAX_COOCCUR_KEYS) return
        val weakestKey = coOccurrences.entries
            .minByOrNull { entry -> entry.value.values.sum() }
            ?.key ?: return
        coOccurrences.remove(weakestKey)
    }

    data class WordPredictionResult(
        val canonicalWord: String,
        val isLearned: Boolean,
        val score: Int
    )

    companion object {
        private const val MAX_LEARNED_WORDS = 2500
        private const val MAX_TRIE_COLLECT = 512
        private const val MAX_COOCCUR_KEYS = 800
        private const val MAX_COOCCUR_TARGETS_PER_KEY = 24
        private const val MAX_CONTEXT_COOCCUR_PER_WORD = 6
        private const val SAVE_DEBOUNCE_MS = 350L

        private val EMPTY_TOPIC_SCORES = IntArray(LexiconTopic.TOPIC_COUNT)

        private fun isAllAsciiOrLetters(word: String): Boolean {
            for (i in word.indices) {
                if (!word[i].isLetter()) return false
            }
            return true
        }

        private fun deduplicateLetters(lowerWord: String): String {
            var hasDup = false
            for (i in 1 until lowerWord.length) {
                if (lowerWord[i] == lowerWord[i - 1]) {
                    hasDup = true
                    break
                }
            }
            if (!hasDup) return lowerWord
            val sb = StringBuilder(lowerWord.length)
            var prev = '\u0000'
            for (i in lowerWord.indices) {
                val ch = lowerWord[i]
                if (i == 0 || ch != prev) {
                    sb.append(ch)
                    prev = ch
                }
            }
            return sb.toString()
        }

        private fun selectTopPredictionResults(
            items: Collection<WordPredictionResult>,
            limit: Int
        ): List<WordPredictionResult> {
            if (items.isEmpty() || limit <= 0) return emptyList()
            if (items.size <= 1 || limit > 8) {
                return items.sortedByDescending { it.score }.take(limit)
            }
            val cap = minOf(limit, items.size)
            val top = ArrayList<WordPredictionResult>(cap)
            for (item in items) {
                if (top.size < cap) {
                    var insertAt = top.size
                    while (insertAt > 0 && item.score > top[insertAt - 1].score) {
                        insertAt--
                    }
                    top.add(insertAt, item)
                } else if (item.score > top[cap - 1].score) {
                    var insertAt = cap - 1
                    while (insertAt > 0 && item.score > top[insertAt - 1].score) {
                        top[insertAt] = top[insertAt - 1]
                        insertAt--
                    }
                    top[insertAt] = item
                }
            }
            return top
        }

        fun sanitizeWord(token: String): String? {
            val trimmed = token.trim { ch ->
                !ch.isLetterOrDigit() && ch != '\''
            }
            if (trimmed.isEmpty() || trimmed.length > 48) return null
            if (!trimmed.any { it.isLetter() }) return null
            return trimmed
        }

        private val SENTENCE_STARTERS = listOf("I", "The", "Thanks", "Hello", "Hey", "Please", "Yes", "Sure")
        private val NEXT_WORD_FALLBACKS = listOf("the", "to", "and", "is", "for", "in", "you", "it")

        private val STOP_WORDS = setOf(
            "the", "to", "and", "you", "of", "in", "is", "it", "for", "that", "on", "with",
            "have", "this", "are", "be", "not", "but", "we", "can", "my", "at", "from", "or",
            "your", "all", "will", "as", "do", "so", "if", "about", "me", "just", "what", "up",
            "out", "a", "an", "i", "he", "she", "they", "them", "their", "our", "his", "her",
            "was", "were", "has", "had", "did", "does", "been", "being", "am", "by", "into"
        )

        private val STARTER_BIGRAMS: Map<String, List<String>> = mapOf(
            "i" to listOf("am", "will", "have", "think", "need"),
            "how" to listOf("are", "about", "is", "much", "to"),
            "thank" to listOf("you", "god", "goodness"),
            "thanks" to listOf("for", "so", "again"),
            "see" to listOf("you", "if", "what"),
            "good" to listOf("morning", "night", "luck", "idea"),
            "on" to listOf("the", "my", "it"),
            "let" to listOf("me", "us", "know"),
            "are" to listOf("you", "we", "they"),
            "can" to listOf("you", "we", "i"),
            "do" to listOf("you", "not", "this"),
            "we" to listOf("are", "can", "will"),
            "it" to listOf("is", "was", "will"),
            "this" to listOf("is", "was", "will"),
            "that" to listOf("is", "was", "would"),
            "what" to listOf("is", "are", "about"),
            "in" to listOf("the", "a", "my"),
            "to" to listOf("the", "be", "do", "get"),
            "logical" to listOf("contradiction", "conclusion", "reasoning", "argument"),
            "direct" to listOf("contradiction", "contrast", "message"),
            "high" to listOf("contrast", "priority", "quality"),
            "general" to listOf("contractor", "contract", "manager"),
            "independent" to listOf("contractor", "contract", "review"),
            "sign" to listOf("contract", "the", "agreement"),
            "signed" to listOf("contract", "agreement", "off")
        )

        // Semantic word affinities for strong sentence-context disambiguation
        private val CONTEXT_AFFINITIES: Map<String, List<Pair<String, Int>>> = mapOf(
            "hire" to listOf("contractor" to 210, "contractors" to 160, "developer" to 120, "manager" to 100),
            "hired" to listOf("contractor" to 210, "contractors" to 160, "engineer" to 110),
            "hiring" to listOf("contractor" to 190, "contractors" to 160),
            "renovation" to listOf("contractor" to 210, "contractors" to 160, "estimate" to 120),
            "construction" to listOf("contractor" to 210, "contractors" to 170, "project" to 120),
            "subcontractor" to listOf("contractor" to 200, "contract" to 140),
            "plumber" to listOf("contractor" to 180),
            "carpenter" to listOf("contractor" to 180),
            "freelance" to listOf("contractor" to 180, "contract" to 140),
            "project" to listOf("contractor" to 135, "contract" to 125, "deadline" to 120, "milestone" to 110),
            "deadline" to listOf("contractor" to 130, "contract" to 115, "deliverable" to 110),
            "client" to listOf("contract" to 150, "contractor" to 125, "proposal" to 110),
            "sign" to listOf("contract" to 190, "agreement" to 160, "clause" to 120),
            "signed" to listOf("contract" to 190, "agreement" to 160),
            "clause" to listOf("contract" to 190, "contractual" to 150, "agreement" to 140),
            "breach" to listOf("contract" to 190, "agreement" to 140),
            "logic" to listOf("contradiction" to 220, "contradictory" to 160, "premise" to 140, "paradox" to 130),
            "logical" to listOf("contradiction" to 230, "contradict" to 150, "conclusion" to 140),
            "argument" to listOf("contradiction" to 210, "contradict" to 160, "contrary" to 140, "premise" to 130),
            "arguments" to listOf("contradiction" to 200, "contradict" to 150),
            "premise" to listOf("contradiction" to 210, "conclusion" to 160, "logic" to 140),
            "theory" to listOf("contradiction" to 185, "contradict" to 150, "hypothesis" to 140),
            "claim" to listOf("contradiction" to 185, "contradict" to 160, "evidence" to 140),
            "statement" to listOf("contradiction" to 185, "contradict" to 150, "contrary" to 130),
            "inconsistent" to listOf("contradiction" to 200, "contradictory" to 160),
            "paradox" to listOf("contradiction" to 210, "contrary" to 130),
            "debate" to listOf("contradiction" to 175, "argument" to 150, "counterargument" to 140),
            "evidence" to listOf("contradict" to 165, "contradiction" to 155, "conclusion" to 140),
            "color" to listOf("contrast" to 220, "contrasting" to 150, "brightness" to 140, "palette" to 130),
            "brightness" to listOf("contrast" to 220, "sharpness" to 160),
            "sharpness" to listOf("contrast" to 210, "brightness" to 160),
            "shadow" to listOf("contrast" to 180, "brightness" to 130),
            "theme" to listOf("contrast" to 175, "color" to 140, "dark" to 120),
            "visual" to listOf("contrast" to 180, "layout" to 140),
            "display" to listOf("contrast" to 170, "brightness" to 160, "resolution" to 140)
        )

        private val BASELINE_TOPICS: Map<String, Int> = mapOf(
            "work" to LexiconTopic.WORK,
            "meeting" to (LexiconTopic.WORK or LexiconTopic.TIME),
            "project" to (LexiconTopic.WORK or LexiconTopic.TECH),
            "deadline" to (LexiconTopic.WORK or LexiconTopic.TIME),
            "manager" to LexiconTopic.WORK,
            "client" to (LexiconTopic.WORK or LexiconTopic.LEGAL),
            "budget" to (LexiconTopic.WORK or LexiconTopic.FINANCE),
            "contract" to (LexiconTopic.WORK or LexiconTopic.LEGAL),
            "contractor" to LexiconTopic.WORK,
            "contractors" to LexiconTopic.WORK,
            "contractual" to (LexiconTopic.LEGAL or LexiconTopic.WORK),
            "contrast" to (LexiconTopic.DESIGN or LexiconTopic.LOGIC),
            "contradiction" to LexiconTopic.LOGIC,
            "contradict" to LexiconTopic.LOGIC,
            "contradictory" to LexiconTopic.LOGIC,
            "contrary" to LexiconTopic.LOGIC,
            "argument" to LexiconTopic.LOGIC,
            "logic" to (LexiconTopic.LOGIC or LexiconTopic.TECH),
            "logical" to LexiconTopic.LOGIC,
            "premise" to LexiconTopic.LOGIC,
            "conclusion" to (LexiconTopic.LOGIC or LexiconTopic.EDUCATION),
            "evidence" to (LexiconTopic.LOGIC or LexiconTopic.LEGAL),
            "theory" to (LexiconTopic.LOGIC or LexiconTopic.EDUCATION),
            "color" to LexiconTopic.DESIGN,
            "brightness" to LexiconTopic.DESIGN,
            "layout" to (LexiconTopic.DESIGN or LexiconTopic.TECH),
            "code" to LexiconTopic.TECH,
            "android" to LexiconTopic.TECH,
            "kotlin" to LexiconTopic.TECH,
            "compose" to (LexiconTopic.TECH or LexiconTopic.DESIGN),
            "keyboard" to LexiconTopic.TECH
        )

        // Core fallback vocabulary used when seedBaseline=true (enriched on startup by AssetLexiconLoader)
        private val BASELINE_VOCABULARY = listOf(
            "the", "to", "and", "you", "is", "in", "it", "for", "that", "on",
            "with", "have", "this", "are", "be", "not", "but", "we", "can", "my",
            "at", "from", "or", "your", "all", "will", "as", "do", "so", "if",
            "about", "me", "just", "what", "up", "out", "get", "like", "time", "no",
            "know", "good", "now", "see", "how", "more", "when", "there", "some", "work",
            "thanks", "thank", "please", "hello", "hey", "hi", "sorry", "sure", "yes", "okay",
            "great", "awesome", "nice", "morning", "night", "today", "tomorrow", "yesterday",
            "meeting", "update", "project", "code", "android", "kotlin", "compose", "keyboard",
            "clipboard", "sync", "device", "pixel", "tablet", "xiaomi", "phone", "screen",
            "message", "email", "send", "sent", "check", "looking", "working", "building",
            "ready", "done", "fast", "clean", "need", "want", "think", "make", "take",
            "come", "going", "could", "would", "should", "really", "actually", "maybe",
            "always", "never", "still", "already", "right", "here", "where", "why", "who",
            "which", "their", "them", "they", "then", "than", "been", "being", "were",
            "was", "had", "has", "did", "does", "doing", "made", "said", "says", "tell",
            "told", "asked", "ask", "call", "called", "back", "soon", "later", "minute",
            "minutes", "hour", "hours", "week", "weeks", "month", "year", "home", "office",
            "school", "class", "lunch", "dinner", "coffee", "water", "sleep", "drive",
            "driving", "waiting", "almost", "everything", "anything", "something", "nothing",
            "everyone", "someone", "anyone", "because", "before", "after", "while", "during",
            "through", "between", "around", "under", "over", "again", "very", "much", "many",
            "most", "best", "better", "first", "last", "next", "new", "old", "long", "short",
            "high", "low", "small", "large", "full", "empty", "open", "close", "start",
            "stop", "help", "happy", "love", "hope", "feel", "feeling", "sounds", "looks",
            "seems", "means", "keep", "save", "copy", "paste", "share", "shared", "link",
            "file", "files", "folder", "app", "apps", "settings", "theme", "dark", "light",
            "custom", "prediction", "predict", "word", "words", "text", "typing", "type",
            "swipe", "emoji", "incognito", "privacy", "secure", "local", "cloud", "google",
            "github", "commit", "branch", "push", "pull", "merge", "build", "test", "tests",
            "contract", "contrast", "contractor", "contradiction", "contrary", "contradict",
            "contradictory", "contractors", "contracts", "contractual", "manager", "client",
            "deadline", "budget", "hire", "hired", "argument", "logic", "logical", "premise",
            "conclusion", "evidence", "theory", "color", "brightness", "layout",
            "KetomSync", "I'm", "I've", "I'll", "don't", "can't", "won't", "it's", "that's",
            "you're", "we're", "they're", "isn't", "aren't", "didn't", "haven't", "let's"
        )
    }
}

/**
 * Coordinates fast prefix & sentence-context parsing, prediction ranking, and adaptive learning
 * while keeping compute off the Main Thread via [computeDispatcher].
 */
class PredictionEngine(
    val dictionary: UserDictionary = UserDictionary(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    suspend fun loadDictionary() {
        dictionary.loadFromPersistence()
    }

    suspend fun predictAsync(
        prefix: String,
        previousWord: String?,
        capitalizeFirst: Boolean,
        limit: Int = 3,
        contextWords: List<String> = emptyList(),
        paragraphContextWords: List<String> = emptyList()
    ): List<WordPrediction> = withContext(computeDispatcher) {
        predict(
            prefix = prefix,
            previousWord = previousWord,
            capitalizeFirst = capitalizeFirst,
            limit = limit,
            contextWords = contextWords,
            paragraphContextWords = paragraphContextWords
        )
    }

    fun predict(
        prefix: String,
        previousWord: String?,
        capitalizeFirst: Boolean,
        limit: Int = 3,
        contextWords: List<String> = emptyList(),
        paragraphContextWords: List<String> = emptyList()
    ): List<WordPrediction> {
        val raw = dictionary.queryPrefix(
            prefix = prefix,
            previousWord = previousWord,
            limit = limit,
            contextWords = contextWords,
            paragraphContextWords = paragraphContextWords
        )
        if (raw.isEmpty()) return emptyList()

        val allCapsPrefix = prefix.length >= 2 && prefix.all { !it.isLetter() || it.isUpperCase() }
        val titleCasePrefix = prefix.isNotEmpty() && prefix.first().isUpperCase()

        return raw.map { entry ->
            val base = entry.canonicalWord
            val display = when {
                allCapsPrefix -> base.uppercase()
                titleCasePrefix || (prefix.isEmpty() && capitalizeFirst) -> capitalizeLeading(base)
                else -> base
            }
            WordPrediction(
                word = base,
                displayWord = display,
                isLearned = entry.isLearned,
                score = entry.score
            )
        }
    }

    fun recordCommittedWord(
        word: String,
        previousWord: String?,
        isIncognito: Boolean,
        scope: CoroutineScope? = null,
        contextWords: List<String> = emptyList()
    ) {
        dictionary.recordWord(
            rawWord = word,
            previousWord = previousWord,
            isIncognito = isIncognito,
            scope = scope,
            contextWords = contextWords
        )
    }

    fun removeLearnedWord(
        word: String,
        isIncognito: Boolean,
        scope: CoroutineScope? = null
    ): Boolean {
        return dictionary.removeWord(
            word = word,
            isIncognito = isIncognito,
            scope = scope
        )
    }

    companion object {
        private const val MAX_SENTENCE_CONTEXT_WORDS = 10
        private const val MAX_PARAGRAPH_CONTEXT_WORDS = 6

        private fun capitalizeLeading(word: String): String {
            if (word.isEmpty()) return word
            val first = word[0]
            return if (first.isLowerCase()) {
                first.titlecaseChar() + word.substring(1)
            } else {
                word
            }
        }

        /**
         * Extracts the active word prefix, immediate preceding word, and recent sentence/paragraph
         * words from the cached text slice without allocating excessively or performing IPC.
         */
        fun extractContext(textBeforeCursor: String): PrefixContext {
            if (textBeforeCursor.isEmpty()) {
                return PrefixContext(currentPrefix = "", previousWord = null, isSentenceStart = true)
            }

            var idx = textBeforeCursor.length
            // 1. Scan backwards for active word prefix characters
            val prefixEnd = idx
            while (idx > 0 && isWordChar(textBeforeCursor[idx - 1])) {
                idx--
            }
            val currentPrefix = if (idx < prefixEnd) {
                textBeforeCursor.substring(idx, prefixEnd)
            } else {
                ""
            }

            // 2. Determine if cursor/prefix starts at a sentence boundary (zero substring allocation)
            val isSentenceStart = KetomKeyboardController.shouldAutoCapitalizeSlice(textBeforeCursor, idx)

            // 3. Scan backwards across the current sentence (and previous sentence tail)
            //    to capture the immediate previous word and recent topic-bearing context words.
            var cursor = idx
            var previousWord: String? = null
            var crossedSentenceBoundary = false
            val sentenceWords = ArrayList<String>(MAX_SENTENCE_CONTEXT_WORDS)
            val paragraphWords = ArrayList<String>(MAX_PARAGRAPH_CONTEXT_WORDS)

            while (cursor > 0 &&
                (sentenceWords.size < MAX_SENTENCE_CONTEXT_WORDS ||
                    paragraphWords.size < MAX_PARAGRAPH_CONTEXT_WORDS)
            ) {
                while (cursor > 0 && !isWordChar(textBeforeCursor[cursor - 1])) {
                    val c = textBeforeCursor[cursor - 1]
                    if (c == '.' || c == '!' || c == '?' || c == '\n') {
                        crossedSentenceBoundary = true
                    }
                    cursor--
                }
                if (cursor == 0) break

                val wordEnd = cursor
                while (cursor > 0 && isWordChar(textBeforeCursor[cursor - 1])) {
                    cursor--
                }
                val token = UserDictionary.sanitizeWord(textBeforeCursor.substring(cursor, wordEnd))
                if (token != null) {
                    val lower = token.lowercase()
                    if (!crossedSentenceBoundary) {
                        if (previousWord == null) {
                            previousWord = token
                        }
                        if (sentenceWords.size < MAX_SENTENCE_CONTEXT_WORDS) {
                            sentenceWords.add(lower)
                        }
                    } else if (paragraphWords.size < MAX_PARAGRAPH_CONTEXT_WORDS) {
                        paragraphWords.add(lower)
                    } else {
                        break
                    }
                }
            }

            return PrefixContext(
                currentPrefix = currentPrefix,
                previousWord = previousWord,
                isSentenceStart = isSentenceStart,
                contextWords = sentenceWords,
                paragraphContextWords = paragraphWords
            )
        }

        fun isWordChar(ch: Char): Boolean {
            return ch.isLetterOrDigit() || ch == '\'' || ch == '_'
        }
    }
}

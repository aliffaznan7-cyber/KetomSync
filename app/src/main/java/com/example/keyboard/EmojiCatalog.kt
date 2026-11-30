package com.example.keyboard

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class EmojiCategory(
    val id: String,
    val label: String,
    val iconGlyph: String
) {
    RECENT("recent", "Recent", "🕒"),
    SMILEYS("smileys", "Smileys", "😀"),
    GESTURES("people", "People", "👋"),
    HEARTS_SYMBOLS("symbols", "Symbols", "❤️"),
    OBJECTS_WORK("objects", "Objects", "💻"),
    NATURE_FOOD("nature", "Food", "🌿")
}

@Immutable
data class EmojiItem(
    val symbol: String,
    val label: String,
    val category: EmojiCategory
)

data class RecentEmojiRecord(
    val symbol: String,
    val count: Int,
    val lastUsedMillis: Long
)

interface EmojiPersistence {
    suspend fun load(): List<RecentEmojiRecord>
    suspend fun save(records: List<RecentEmojiRecord>)
}

class FileEmojiPersistence(
    private val file: File
) : EmojiPersistence {
    override suspend fun load(): List<RecentEmojiRecord> {
        if (!file.exists()) return emptyList()
        val list = ArrayList<RecentEmojiRecord>()
        file.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { raw ->
                if (raw.isBlank()) return@forEach
                val parts = raw.split('\t')
                if (parts.size >= 3) {
                    val symbol = parts[0]
                    val count = parts[1].toIntOrNull() ?: 1
                    val ts = parts[2].toLongOrNull() ?: 0L
                    if (symbol.isNotEmpty()) {
                        list.add(RecentEmojiRecord(symbol, count.coerceAtLeast(1), ts))
                    }
                }
            }
        }
        return list
    }

    override suspend fun save(records: List<RecentEmojiRecord>) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tempFile = File(file.parentFile, "${file.name}.tmp")
        tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            records.forEach { record ->
                val cleanSymbol = record.symbol.replace("\t", "").replace("\n", "")
                if (cleanSymbol.isNotEmpty()) {
                    writer.write("$cleanSymbol\t${record.count}\t${record.lastUsedMillis}\n")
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
 * Thread-safe in-memory recent & frequently used emoji tracker with background
 * persistence on [ioDispatcher] and strict [isIncognito] skipping.
 */
class RecentEmojiStore(
    private val persistence: EmojiPersistence? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val lock = Any()
    private val records = LinkedHashMap<String, RecentEmojiRecord>(MAX_RECENT_EMOJIS)
    private var saveJob: Job? = null

    private val _recentEmojis = MutableStateFlow<List<String>>(emptyList())
    val recentEmojis: StateFlow<List<String>> = _recentEmojis.asStateFlow()

    suspend fun loadFromPersistence() {
        val store = persistence ?: return
        val loaded = withContext(ioDispatcher) {
            runCatching { store.load() }.getOrDefault(emptyList())
        }
        if (loaded.isEmpty()) return

        val ordered = synchronized(lock) {
            loaded.forEach { item ->
                val existing = records[item.symbol]
                if (existing == null || item.lastUsedMillis > existing.lastUsedMillis) {
                    records[item.symbol] = item
                }
            }
            trimToCapLocked()
            buildOrderedSymbolsLocked()
        }
        _recentEmojis.value = ordered
    }

    fun recordEmoji(
        symbol: String,
        isIncognito: Boolean,
        scope: CoroutineScope? = null
    ) {
        if (isIncognito || symbol.isBlank()) return
        val now = System.currentTimeMillis()
        val ordered = synchronized(lock) {
            val prev = records[symbol]
            records.remove(symbol)
            records[symbol] = RecentEmojiRecord(
                symbol = symbol,
                count = (prev?.count ?: 0) + 1,
                lastUsedMillis = now
            )
            trimToCapLocked()
            buildOrderedSymbolsLocked()
        }
        _recentEmojis.value = ordered
        scheduleSave(scope)
    }

    fun clearRecent(scope: CoroutineScope? = null) {
        synchronized(lock) {
            records.clear()
        }
        _recentEmojis.value = emptyList()
        scheduleSave(scope)
    }

    fun cancelPendingTasks() {
        saveJob?.cancel()
        saveJob = null
    }

    private fun trimToCapLocked() {
        while (records.size > MAX_RECENT_EMOJIS) {
            val firstKey = records.keys.firstOrNull() ?: break
            records.remove(firstKey)
        }
    }

    private fun buildOrderedSymbolsLocked(): List<String> {
        return records.values
            .sortedWith(
                compareByDescending<RecentEmojiRecord> { it.lastUsedMillis }
                    .thenByDescending { it.count }
            )
            .map { it.symbol }
    }

    private fun scheduleSave(scope: CoroutineScope?) {
        val store = persistence ?: return
        val targetScope = scope ?: return
        saveJob?.cancel()
        saveJob = targetScope.launch(ioDispatcher) {
            delay(SAVE_DEBOUNCE_MS)
            val snapshot = synchronized(lock) {
                records.values.toList()
            }
            runCatching { store.save(snapshot) }
        }
    }

    companion object {
        const val MAX_RECENT_EMOJIS = 36
        private const val SAVE_DEBOUNCE_MS = 350L
    }
}

/**
 * Compile-time lightweight emoji catalog with pre-grouped category buckets for zero-lag
 * scrolling inside Compose LazyVerticalGrid.
 */
object EmojiCatalog {
    val defaultQuickPicks: List<String> = listOf(
        "😂", "❤️", "👍", "🔥", "😊", "🙏", "✨", "🎉",
        "😭", "😍", "🤔", "🙌", "👌", "🥳", "🚀", "💻"
    )

    val smileys: List<EmojiItem> = listOf(
        "😀" to "grinning", "😃" to "smile", "😄" to "happy", "😁" to "beam",
        "😆" to "laugh", "😅" to "sweat smile", "🤣" to "rofl", "😂" to "joy",
        "🙂" to "slightly smiling", "🙃" to "upside down", "😉" to "wink", "😊" to "blush",
        "😇" to "halo", "🥰" to "love hearts", "😍" to "heart eyes", "🤩" to "star struck",
        "😘" to "kiss", "😋" to "yum", "😛" to "tongue", "😜" to "wink tongue",
        "🤪" to "zany", "😝" to "squint tongue", "🤗" to "hug", "🤭" to "giggle",
        "🤫" to "shush", "🤔" to "thinking", "🫡" to "salute", "🤐" to "zipper",
        "🤨" to "raised eyebrow", "😐" to "neutral", "😑" to "expressionless", "😶" to "no mouth",
        "😏" to "smirk", "😒" to "unamused", "🙄" to "eye roll", "😬" to "grimace",
        "😌" to "relieved", "😔" to "pensive", "😴" to "sleep", "🤤" to "drool",
        "😷" to "mask", "🤒" to "sick", "🤕" to "bandage", "🥳" to "party",
        "😎" to "cool", "🤓" to "nerd", "🧐" to "monocle", "😕" to "confused",
        "😟" to "worried", "😮" to "open mouth", "😲" to "astonished", "😳" to "flushed",
        "🥺" to "pleading", "😭" to "crying", "😢" to "sad", "😤" to "triumph",
        "😠" to "angry", "😡" to "rage", "🤯" to "mind blown", "😱" to "scream"
    ).map { EmojiItem(it.first, it.second, EmojiCategory.SMILEYS) }

    val gestures: List<EmojiItem> = listOf(
        "👋" to "wave", "🤚" to "raised back", "🖐️" to "hand", "✋" to "stop",
        "🖖" to "vulcan", "👌" to "ok", "🤌" to "pinched", "🤏" to "pinch",
        "✌️" to "peace", "🤞" to "crossed fingers", "🫰" to "finger heart", "🤟" to "love you",
        "🤘" to "rock", "🤙" to "call me", "👈" to "point left", "👉" to "point right",
        "👆" to "point up", "👇" to "point down", "👍" to "thumbs up", "👎" to "thumbs down",
        "✊" to "fist", "👊" to "punch", "🤛" to "left fist", "🤜" to "right fist",
        "👏" to "clap", "🙌" to "raised hands", "🫶" to "heart hands", "👐" to "open hands",
        "🤝" to "handshake", "🙏" to "pray thanks", "✍️" to "write", "💪" to "muscle",
        "👀" to "eyes", "🧠" to "brain", "🫂" to "hug", "🙋" to "raising hand",
        "💁" to "tipping hand", "🤦" to "facepalm", "🤷" to "shrug", "🧑‍💻" to "developer"
    ).map { EmojiItem(it.first, it.second, EmojiCategory.GESTURES) }

    val heartsAndSymbols: List<EmojiItem> = listOf(
        "❤️" to "red heart", "🧡" to "orange heart", "💛" to "yellow heart", "💚" to "green heart",
        "🩵" to "light blue heart", "💙" to "blue heart", "💜" to "purple heart", "🖤" to "black heart",
        "🤍" to "white heart", "🩷" to "pink heart", "💔" to "broken heart", "❤️‍🔥" to "heart fire",
        "💕" to "two hearts", "💞" to "revolving hearts", "💓" to "beating heart", "💖" to "sparkling heart",
        "✨" to "sparkles", "🔥" to "fire", "💯" to "hundred", "⭐" to "star",
        "🌟" to "glowing star", "⚡" to "lightning", "💥" to "boom", "🎉" to "party popper",
        "🎊" to "confetti", "✅" to "check", "❌" to "cross", "⚠️" to "warning",
        "❗" to "exclamation", "❓" to "question", "➕" to "plus", "➖" to "minus",
        "🔒" to "lock", "🔓" to "unlock", "🔔" to "bell", "🔕" to "mute",
        "♻️" to "recycle", "♾️" to "infinity", "🎵" to "music", "🎶" to "notes"
    ).map { EmojiItem(it.first, it.second, EmojiCategory.HEARTS_SYMBOLS) }

    val objectsAndWork: List<EmojiItem> = listOf(
        "💻" to "laptop", "🖥️" to "desktop", "📱" to "phone", "⌨️" to "keyboard",
        "🖱️" to "mouse", "🔋" to "battery", "🔌" to "plug", "💾" to "floppy",
        "📁" to "folder", "📄" to "page", "📋" to "clipboard", "📌" to "pin",
        "📎" to "paperclip", "✏️" to "pencil", "🖊️" to "pen", "📝" to "memo",
        "📅" to "calendar", "⏰" to "alarm", "⌛" to "hourglass", "🔍" to "search",
        "🔧" to "wrench", "🔨" to "hammer", "⚙️" to "gear", "🛠️" to "tools",
        "🧪" to "test tube", "🚀" to "rocket", "✈️" to "airplane", "🚗" to "car",
        "🏠" to "house", "🏢" to "office", "📦" to "package", "🎁" to "gift",
        "💡" to "idea bulb", "🔑" to "key", "💳" to "card", "💰" to "money",
        "📷" to "camera", "🎧" to "headphones", "🎮" to "game", "🏆" to "trophy"
    ).map { EmojiItem(it.first, it.second, EmojiCategory.OBJECTS_WORK) }

    val natureAndFood: List<EmojiItem> = listOf(
        "🌿" to "herb leaf", "🌱" to "seedling", "🌲" to "evergreen", "🌸" to "cherry blossom",
        "🌻" to "sunflower", "🌹" to "rose", "☀️" to "sun", "🌙" to "moon",
        "⛅" to "partly cloudy", "🌧️" to "rain", "❄️" to "snowflake", "🌊" to "wave",
        "🐶" to "dog", "🐱" to "cat", "🦊" to "fox", "🐼" to "panda",
        "🦋" to "butterfly", "🐝" to "bee", "☕" to "coffee", "🍵" to "tea",
        "🧋" to "boba", "🍕" to "pizza", "🍔" to "burger", "🍟" to "fries",
        "🍜" to "ramen", "🍣" to "sushi", "🌮" to "taco", "🥗" to "salad",
        "🍎" to "apple", "🍌" to "banana", "🍓" to "strawberry", "🥑" to "avocado",
        "🍰" to "cake", "🍩" to "donut", "🍪" to "cookie", "🍫" to "chocolate"
    ).map { EmojiItem(it.first, it.second, EmojiCategory.NATURE_FOOD) }

    fun itemsForCategory(
        category: EmojiCategory,
        recentSymbols: List<String>
    ): List<EmojiItem> {
        return when (category) {
            EmojiCategory.RECENT -> {
                val source = recentSymbols.ifEmpty { defaultQuickPicks }
                source.map { symbol -> EmojiItem(symbol, "recent", EmojiCategory.RECENT) }
            }
            EmojiCategory.SMILEYS -> smileys
            EmojiCategory.GESTURES -> gestures
            EmojiCategory.HEARTS_SYMBOLS -> heartsAndSymbols
            EmojiCategory.OBJECTS_WORK -> objectsAndWork
            EmojiCategory.NATURE_FOOD -> natureAndFood
        }
    }
}

package com.nurababy.app.data.sync

import com.nurababy.app.data.BabyEntity
import com.nurababy.app.data.BabySex
import com.nurababy.app.data.CareRecordEntity
import com.nurababy.app.data.CareType
import com.nurababy.app.data.RecordSource
import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import com.nurababy.app.data.SyncState

/**
 * Hand written JSON for the sync wire format. The project has no JSON library, so encoding and
 * decoding are explicit; every field name matches the server column names.
 */
object SyncJson {

    fun encodePushRequest(request: SyncPushRequest): String = buildString {
        append("{\"babies\":[")
        request.babies.forEachIndexed { index, baby ->
            if (index > 0) append(',')
            append(encodeBaby(baby))
        }
        append("],\"sleepRecords\":[")
        request.sleepRecords.forEachIndexed { index, record ->
            if (index > 0) append(',')
            append(encodeSleep(record))
        }
        append("],\"careRecords\":[")
        request.careRecords.forEachIndexed { index, record ->
            if (index > 0) append(',')
            append(encodeCare(record))
        }
        append("]}")
    }

    private fun encodeBaby(baby: BabyEntity): String = buildString {
        append("{\"id\":").append(str(baby.id))
        append(",\"name\":").append(str(baby.name))
        append(",\"birthDate\":").append(str(baby.birthDate))
        append(",\"sex\":").append(str(baby.sex.name))
        append(",\"profileImageUrl\":").append(nullable(baby.profileImageUrl))
        append(",\"createdAt\":").append(baby.createdAt)
        append(",\"updatedAt\":").append(baby.updatedAt)
        append(",\"deletedAt\":").append(baby.deletedAt?.toString() ?: "null")
        append('}')
    }

    private fun encodeSleep(record: SleepRecordEntity): String = buildString {
        append("{\"id\":").append(str(record.id))
        append(",\"babyId\":").append(str(record.babyId))
        append(",\"type\":").append(str(record.type.name))
        append(",\"startedAt\":").append(record.startedAt)
        append(",\"endedAt\":").append(record.endedAt?.toString() ?: "null")
        append(",\"source\":").append(str(record.source.name))
        append(",\"note\":").append(nullable(record.note))
        append(",\"isDeleted\":").append(record.isDeleted)
        append(",\"createdAt\":").append(record.createdAt)
        append(",\"updatedAt\":").append(record.updatedAt)
        append('}')
    }

    private fun encodeCare(record: CareRecordEntity): String = buildString {
        append("{\"id\":").append(str(record.id))
        append(",\"babyId\":").append(str(record.babyId))
        append(",\"type\":").append(str(record.type.name))
        append(",\"startedAt\":").append(record.startedAt)
        append(",\"endedAt\":").append(record.endedAt?.toString() ?: "null")
        append(",\"value\":").append(record.value?.toString() ?: "null")
        append(",\"unit\":").append(nullable(record.unit))
        append(",\"note\":").append(nullable(record.note))
        append(",\"isDeleted\":").append(record.isDeleted)
        append(",\"createdAt\":").append(record.createdAt)
        append(",\"updatedAt\":").append(record.updatedAt)
        append('}')
    }

    private fun str(value: String): String = "\"${escape(value)}\""

    private fun nullable(value: String?): String = if (value == null) "null" else str(value)

    private fun escape(value: String): String = buildString {
        value.forEach { ch ->
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }

    // ---- decoding ----

    /** Parses a `push` response body; returns null when the envelope or results are malformed. */
    fun decodePushResponse(body: String): SyncPushResponse? {
        val data = objectAt(body, "data") ?: return null
        val results = objectAt(data, "results") ?: return null
        val serverTime = numberAt(data, "serverTime")?.toLong() ?: return null
        return SyncPushResponse(
            results = SyncPushResults(
                babies = decodeResults(arrayAt(results, "babies")),
                sleepRecords = decodeResults(arrayAt(results, "sleepRecords")),
                careRecords = decodeResults(arrayAt(results, "careRecords"))
            ),
            serverTime = serverTime
        )
    }

    private fun decodeResults(array: String?): List<SyncPushResult> {
        if (array == null) return emptyList()
        return splitObjects(array).mapNotNull { item ->
            val id = stringAt(item, "id") ?: return@mapNotNull null
            val status = stringAt(item, "status") ?: return@mapNotNull null
            val updatedAt = numberAt(item, "updatedAt")?.toLong() ?: 0L
            SyncPushResult(id, status, updatedAt)
        }
    }

    /** Parses a `pull` response body; returns null when malformed. */
    fun decodePullResponse(body: String): SyncPullResponse? {
        val data = objectAt(body, "data") ?: return null
        val cursor = numberAt(data, "cursor")?.toLong() ?: return null
        return SyncPullResponse(
            cursor = cursor,
            babies = decodeBabies(arrayAt(data, "babies")),
            sleepRecords = decodeSleeps(arrayAt(data, "sleepRecords")),
            careRecords = decodeCares(arrayAt(data, "careRecords"))
        )
    }

    private fun decodeBabies(array: String?): List<BabyEntity> {
        if (array == null) return emptyList()
        return splitObjects(array).mapNotNull { item ->
            BabyEntity(
                id = stringAt(item, "id") ?: return@mapNotNull null,
                ownerUid = stringAt(item, "uid").orEmpty(),
                name = stringAt(item, "name") ?: return@mapNotNull null,
                birthDate = stringAt(item, "birthDate") ?: return@mapNotNull null,
                sex = enumAt(item, "sex", BabySex.UNSPECIFIED),
                profileImageUrl = stringAt(item, "profileImageUrl"),
                createdAt = numberAt(item, "createdAt")?.toLong() ?: 0L,
                updatedAt = numberAt(item, "updatedAt")?.toLong() ?: 0L,
                deletedAt = numberAt(item, "deletedAt")?.toLong()
            )
        }
    }

    private fun decodeSleeps(array: String?): List<SleepRecordEntity> {
        if (array == null) return emptyList()
        return splitObjects(array).mapNotNull { item ->
            SleepRecordEntity(
                id = stringAt(item, "id") ?: return@mapNotNull null,
                babyId = stringAt(item, "babyId") ?: return@mapNotNull null,
                type = enumAt(item, "type", SleepType.NAP),
                startedAt = numberAt(item, "startedAt")?.toLong() ?: 0L,
                endedAt = numberAt(item, "endedAt")?.toLong(),
                source = enumAt(item, "source", RecordSource.SYNC),
                note = stringAt(item, "note"),
                isDeleted = booleanAt(item, "isDeleted"),
                createdAt = numberAt(item, "createdAt")?.toLong() ?: 0L,
                updatedAt = numberAt(item, "updatedAt")?.toLong() ?: 0L,
                syncState = SyncState.SYNCED
            )
        }
    }

    private fun decodeCares(array: String?): List<CareRecordEntity> {
        if (array == null) return emptyList()
        return splitObjects(array).mapNotNull { item ->
            CareRecordEntity(
                id = stringAt(item, "id") ?: return@mapNotNull null,
                babyId = stringAt(item, "babyId") ?: return@mapNotNull null,
                type = enumAt(item, "type", CareType.FEEDING),
                startedAt = numberAt(item, "startedAt")?.toLong() ?: 0L,
                endedAt = numberAt(item, "endedAt")?.toLong(),
                value = numberAt(item, "value")?.toDouble(),
                unit = stringAt(item, "unit"),
                note = stringAt(item, "note"),
                isDeleted = booleanAt(item, "isDeleted"),
                createdAt = numberAt(item, "createdAt")?.toLong() ?: 0L,
                updatedAt = numberAt(item, "updatedAt")?.toLong() ?: 0L,
                syncState = SyncState.SYNCED
            )
        }
    }

    // ---- tiny JSON helpers ----

    /** Returns the raw `{...}` object value of [name], or null. */
    private fun objectAt(json: String, name: String): String? = rawValue(json, name, '{', '}')

    /** Returns the raw `[...]` array value of [name], or null. */
    private fun arrayAt(json: String, name: String): String? = rawValue(json, name, '[', ']')

    private fun rawValue(json: String, name: String, open: Char, close: Char): String? {
        val key = "\"$name\""
        var index = json.indexOf(key)
        while (index >= 0) {
            var cursor = index + key.length
            while (cursor < json.length && json[cursor].isWhitespace()) cursor++
            if (cursor < json.length && json[cursor] == ':') {
                cursor++
                while (cursor < json.length && json[cursor].isWhitespace()) cursor++
                if (cursor < json.length && json[cursor] == open) {
                    val end = matchingClose(json, cursor, open, close)
                    if (end > cursor) return json.substring(cursor, end + 1)
                }
            }
            index = json.indexOf(key, index + key.length)
        }
        return null
    }

    private fun matchingClose(json: String, start: Int, open: Char, close: Char): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until json.length) {
            val ch = json[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                open -> depth++
                close -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    /** Splits a `[{...},{...}]` array into its object elements. */
    private fun splitObjects(array: String): List<String> {
        val items = mutableListOf<String>()
        var i = 1
        while (i < array.length - 1) {
            if (array[i] == '{') {
                val end = matchingClose(array, i, '{', '}')
                if (end < 0) break
                items.add(array.substring(i, end + 1))
                i = end + 1
            } else {
                i++
            }
        }
        return items
    }

    private fun stringAt(json: String, name: String): String? {
        val key = "\"$name\""
        var index = json.indexOf(key)
        while (index >= 0) {
            var cursor = index + key.length
            while (cursor < json.length && json[cursor].isWhitespace()) cursor++
            if (cursor < json.length && json[cursor] == ':') {
                cursor++
                while (cursor < json.length && json[cursor].isWhitespace()) cursor++
                if (cursor < json.length && json[cursor] == '"') {
                    val end = stringEnd(json, cursor)
                    if (end > cursor) return unescape(json.substring(cursor + 1, end))
                }
            }
            index = json.indexOf(key, index + key.length)
        }
        return null
    }

    private fun stringEnd(json: String, start: Int): Int {
        var escaped = false
        for (i in start + 1 until json.length) {
            val ch = json[i]
            if (escaped) {
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == '"') {
                return i
            }
        }
        return -1
    }

    private fun unescape(value: String): String = value
        .replace("\\n", "\n")
        .replace("\\r", "\r")
        .replace("\\t", "\t")
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")

    private fun numberAt(json: String, name: String): Number? {
        val key = "\"$name\""
        var index = json.indexOf(key)
        while (index >= 0) {
            var cursor = index + key.length
            while (cursor < json.length && json[cursor].isWhitespace()) cursor++
            if (cursor < json.length && json[cursor] == ':') {
                cursor++
                while (cursor < json.length && json[cursor].isWhitespace()) cursor++
                val start = cursor
                while (cursor < json.length && (json[cursor].isDigit() || json[cursor] in "-+.eE")) {
                    cursor++
                }
                if (cursor > start) {
                    val text = json.substring(start, cursor)
                    return if (text.contains('.') || text.contains('e', true)) {
                        text.toDoubleOrNull()
                    } else {
                        text.toLongOrNull()
                    }
                }
            }
            index = json.indexOf(key, index + key.length)
        }
        return null
    }

    private fun booleanAt(json: String, name: String): Boolean {
        val key = "\"$name\""
        val index = json.indexOf(key)
        if (index < 0) return false
        val tail = json.substring(index + key.length).trimStart()
        if (!tail.startsWith(":")) return false
        return tail.substring(1).trimStart().startsWith("true")
    }

    private inline fun <reified T : Enum<T>> enumAt(json: String, name: String, fallback: T): T {
        val value = stringAt(json, name) ?: return fallback
        return enumValues<T>().firstOrNull { it.name == value } ?: fallback
    }
}

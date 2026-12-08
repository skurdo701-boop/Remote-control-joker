package com.remote.universal.ir

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object OnlineIrRepository {
    private const val TREE_URL =
        "https://api.github.com/repos/Lucaslhm/Flipper-IRDB/git/trees/main?recursive=1"
    private const val RAW_BASE =
        "https://raw.githubusercontent.com/Lucaslhm/Flipper-IRDB/main/"

    @Volatile
    private var cachedFiles: List<OnlineIrEntry>? = null

    suspend fun searchIrFiles(query: String): List<OnlineIrEntry> = withContext(Dispatchers.IO) {
        val terms = query.trim().lowercase().split(" ").filter { it.isNotBlank() }
        if (terms.isEmpty()) return@withContext emptyList()

        val allFiles = cachedFiles ?: fetchAllIrFiles().also { cachedFiles = it }
        allFiles.filter { entry ->
            val target = entry.path.lowercase()
            terms.all { target.contains(it) }
        }.take(40)
    }

    suspend fun fetchRemoteButtons(path: String): List<OnlineIrButton> = withContext(Dispatchers.IO) {
        val encodedPath = path.split("/").joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        val text = httpGet("$RAW_BASE$encodedPath")
        parseFlipperIrFile(text)
    }

    private fun fetchAllIrFiles(): List<OnlineIrEntry> {
        val jsonText = httpGet(TREE_URL)
        val root = JSONObject(jsonText)
        val tree = root.getJSONArray("tree")
        val results = ArrayList<OnlineIrEntry>()
        for (i in 0 until tree.length()) {
            val item = tree.getJSONObject(i)
            val path = item.optString("path", "")
            if (path.endsWith(".ir", ignoreCase = true) && !path.startsWith(".")) {
                val parts = path.split("/")
                val category = parts.firstOrNull() ?: ""
                val fileName = parts.lastOrNull()?.removeSuffix(".ir") ?: path
                val brand = if (parts.size >= 2) parts[parts.size - 2] else ""
                val display = if (brand.isNotBlank() && brand != category) "$brand — $fileName" else fileName
                results.add(OnlineIrEntry(path = path, displayName = display, categoryHint = category))
            }
        }
        return results
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "UniversalRemoteAndroid/1.1")
        }
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseFlipperIrFile(content: String): List<OnlineIrButton> {
        val buttons = ArrayList<OnlineIrButton>()
        val blocks = content.split(Regex("""\r?\n#\s*\r?\n"""))
        for (block in blocks) {
            var name = ""
            var type = ""
            var freq = 38000
            var rawData = ""
            var protocol = ""
            var address = ""
            var command = ""

            for (rawLine in block.lines()) {
                val line = rawLine.trim()
                when {
                    line.startsWith("name:") -> name = line.removePrefix("name:").trim()
                    line.startsWith("type:") -> type = line.removePrefix("type:").trim()
                    line.startsWith("frequency:") -> freq = line.removePrefix("frequency:").trim().toIntOrNull() ?: 38000
                    line.startsWith("data:") -> rawData = line.removePrefix("data:").trim()
                    line.startsWith("protocol:") -> protocol = line.removePrefix("protocol:").trim()
                    line.startsWith("address:") -> address = line.removePrefix("address:").trim()
                    line.startsWith("command:") -> command = line.removePrefix("command:").trim()
                }
            }

            if (name.isBlank()) continue

            if (type == "raw" && rawData.isNotBlank()) {
                val pattern = rawData.split(Regex("""\s+""")).mapNotNull { it.toIntOrNull() }.toIntArray()
                if (pattern.isNotEmpty()) {
                    buttons.add(OnlineIrButton(name = name, frequency = freq, pattern = pattern))
                }
            } else if (type == "parsed" && protocol.startsWith("NEC", ignoreCase = true)) {
                val addrBytes = address.split(Regex("""\s+""")).mapNotNull { it.toIntOrNull(16) }
                val cmdBytes = command.split(Regex("""\s+""")).mapNotNull { it.toIntOrNull(16) }
                if (addrBytes.isNotEmpty() && cmdBytes.isNotEmpty()) {
                    val addr0 = addrBytes[0]
                    val addr1 = if (addrBytes.size > 1 && protocol.equals("NECext", ignoreCase = true)) addrBytes[1] else addr0.inv() and 0xFF
                    val cmd0 = cmdBytes[0]
                    val cmd1 = if (cmdBytes.size > 1 && protocol.equals("NECext", ignoreCase = true)) cmdBytes[1] else cmd0.inv() and 0xFF
                    val pattern = buildNec4Bytes(addr0, addr1, cmd0, cmd1)
                    buttons.add(OnlineIrButton(name = name, frequency = 38000, pattern = pattern))
                }
            } else if (type == "parsed" && protocol.equals("Samsung32", ignoreCase = true)) {
                val addrBytes = address.split(Regex("""\s+""")).mapNotNull { it.toIntOrNull(16) }
                val cmdBytes = command.split(Regex("""\s+""")).mapNotNull { it.toIntOrNull(16) }
                if (addrBytes.isNotEmpty() && cmdBytes.isNotEmpty()) {
                    val a = addrBytes[0]
                    val c = cmdBytes[0]
                    val pattern = buildSamsung32(a, a, c, c.inv() and 0xFF)
                    buttons.add(OnlineIrButton(name = name, frequency = 38000, pattern = pattern))
                }
            }
        }
        return buttons
    }

    private fun buildNec4Bytes(b0: Int, b1: Int, b2: Int, b3: Int): IntArray {
        val list = ArrayList<Int>(68)
        list.add(9000); list.add(4500)
        for (b in intArrayOf(b0, b1, b2, b3)) {
            for (bit in 0 until 8) {
                list.add(560)
                list.add(if ((b shr bit) and 1 == 1) 1690 else 560)
            }
        }
        list.add(560)
        return list.toIntArray()
    }

    private fun buildSamsung32(b0: Int, b1: Int, b2: Int, b3: Int): IntArray {
        val list = ArrayList<Int>(68)
        list.add(4500); list.add(4500)
        for (b in intArrayOf(b0, b1, b2, b3)) {
            for (bit in 0 until 8) {
                list.add(560)
                list.add(if ((b shr bit) and 1 == 1) 1690 else 560)
            }
        }
        list.add(560)
        return list.toIntArray()
    }
}

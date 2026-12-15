package com.example.ui.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class BrowserStorage(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadDefaultEngine(): SearchEngineOption {
        return SearchEngineOption.fromId(prefs.getString(KEY_DEFAULT_ENGINE, SearchEngineOption.GOOGLE.id))
    }

    fun saveDefaultEngine(engine: SearchEngineOption) {
        prefs.edit().putString(KEY_DEFAULT_ENGINE, engine.id).apply()
    }

    fun loadAdBlockEnabled(): Boolean = prefs.getBoolean(KEY_AD_BLOCK_ENABLED, true)

    fun saveAdBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AD_BLOCK_ENABLED, enabled).apply()
    }

    fun loadDarkReaderEnabled(): Boolean = prefs.getBoolean(KEY_DARK_READER_ENABLED, false)

    fun saveDarkReaderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_READER_ENABLED, enabled).apply()
    }

    fun loadBookmarks(): List<BrowserBookmark> {
        val stored = prefs.getString(KEY_BOOKMARKS, null).orEmpty()
        val raw = com.example.security.CricPlaySecureStorage.decryptText(appContext, KEY_BOOKMARKS, stored)
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "").trim()
                    if (url.isEmpty()) continue
                    add(
                        BrowserBookmark(
                            id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                            title = obj.optString("title", "").ifBlank { BrowserEngineHelper.extractDomain(url).ifBlank { url } },
                            url = url,
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveBookmarks(bookmarks: List<BrowserBookmark>) {
        val arr = JSONArray()
        bookmarks.take(80).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("createdAtMillis", item.createdAtMillis)
                }
            )
        }
        val sealed = com.example.security.CricPlaySecureStorage.encryptText(appContext, KEY_BOOKMARKS, arr.toString())
        prefs.edit().putString(KEY_BOOKMARKS, sealed).apply()
    }

    fun toggleBookmark(title: String, url: String): List<BrowserBookmark> {
        val cleanUrl = url.trim()
        if (!BrowserEngineHelper.isValidNavigableWebUrl(cleanUrl)) return loadBookmarks()
        val existing = loadBookmarks()
        val match = existing.firstOrNull { it.url.equals(cleanUrl, ignoreCase = true) }
        val updated = if (match != null) {
            existing.filterNot { it.id == match.id }
        } else {
            val cleanTitle = title.trim().ifBlank {
                BrowserEngineHelper.extractDomain(cleanUrl).ifBlank { cleanUrl }
            }
            listOf(
                BrowserBookmark(
                    id = UUID.randomUUID().toString(),
                    title = cleanTitle,
                    url = cleanUrl
                )
            ) + existing
        }
        saveBookmarks(updated)
        return updated
    }

    fun removeBookmark(bookmarkId: String): List<BrowserBookmark> {
        val updated = loadBookmarks().filterNot { it.id == bookmarkId }
        saveBookmarks(updated)
        return updated
    }

    fun loadHistory(): List<BrowserHistoryEntry> {
        val stored = prefs.getString(KEY_HISTORY, null).orEmpty()
        val raw = com.example.security.CricPlaySecureStorage.decryptText(appContext, KEY_HISTORY, stored)
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "").trim()
                    if (url.isEmpty()) continue
                    add(
                        BrowserHistoryEntry(
                            id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                            title = obj.optString("title", "").ifBlank { BrowserEngineHelper.extractDomain(url).ifBlank { url } },
                            url = url,
                            visitedAtMillis = obj.optLong("visitedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun recordHistory(title: String, url: String): List<BrowserHistoryEntry> {
        val cleanUrl = url.trim()
        if (!BrowserEngineHelper.isValidNavigableWebUrl(cleanUrl)) return loadHistory()
        val cleanTitle = title.trim().ifBlank {
            BrowserEngineHelper.extractDomain(cleanUrl).ifBlank { cleanUrl }
        }
        val existing = loadHistory().filterNot { it.url.equals(cleanUrl, ignoreCase = true) }
        val updated = (listOf(
            BrowserHistoryEntry(
                id = UUID.randomUUID().toString(),
                title = cleanTitle,
                url = cleanUrl
            )
        ) + existing).take(60)
        saveHistory(updated)
        return updated
    }

    fun clearHistory(): List<BrowserHistoryEntry> {
        prefs.edit().remove(KEY_HISTORY).apply()
        return emptyList()
    }

    private fun saveHistory(history: List<BrowserHistoryEntry>) {
        val arr = JSONArray()
        history.take(60).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("visitedAtMillis", item.visitedAtMillis)
                }
            )
        }
        val sealed = com.example.security.CricPlaySecureStorage.encryptText(appContext, KEY_HISTORY, arr.toString())
        prefs.edit().putString(KEY_HISTORY, sealed).apply()
    }

    companion object {
        private const val PREFS_NAME = "cricplay_browser_prefs"
        private const val KEY_DEFAULT_ENGINE = "default_search_engine"
        private const val KEY_AD_BLOCK_ENABLED = "ad_block_enabled"
        private const val KEY_DARK_READER_ENABLED = "dark_reader_enabled"
        private const val KEY_BOOKMARKS = "bookmarks_json"
        private const val KEY_HISTORY = "history_json"
    }
}

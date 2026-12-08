package com.dtd.slotly.app

import android.content.Context
import com.dtd.slotly.isNewerVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Kiểm bản phát hành mới nhất trên GitHub; lỗi mạng thì im lặng trả null. */
object UpdateChecker {

    private const val API = "https://api.github.com/repos/Dat-12/Slotly/releases/latest"

    data class Release(val tag: String, val url: String, val current: String, val apkUrl: String)

    suspend fun newerRelease(context: Context): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(API).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            val json = conn.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val current = info.versionName ?: return@runCatching null
            val tag = json.getString("tag_name")
            // URL trực tiếp file .apk trong assets; thiếu asset thì rớt về trang release.
            val apkUrl = json.optJSONArray("assets")?.let { assets ->
                (0 until assets.length())
                    .map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk") }
                    ?.optString("browser_download_url")
            } ?: json.getString("html_url")
            if (isNewerVersion(tag, current)) Release(tag, json.getString("html_url"), current, apkUrl) else null
        }.getOrNull()
    }
}

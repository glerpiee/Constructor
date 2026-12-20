package com.bot.telegram.constructor.ui.components.dashboard

import java.net.HttpURLConnection
import java.net.URL

internal actual suspend fun fetchReleases(): String {
    val connection = URL("https://api.github.com/repos/glerpiee/Constructor/releases?per_page=100")
        .openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8000
        connection.readTimeout = 12000
        connection.setRequestProperty("User-Agent", "Constructor")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        check(connection.responseCode == 200)
        return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally { connection.disconnect() }
}

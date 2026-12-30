package com.example.share

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLEncoder

/** The little HTTP that the browser page needs. One request per connection. */

internal const val WEB_PORT = 48623
internal const val WEB_PEER = "iPhone"
private const val MAX_HEAD = 16 * 1024

internal class Request(val method: String, val path: String, val length: Long)

/** Reads the request line and headers, leaving the body in [input]. Null if nothing was sent. */
internal fun readRequest(input: InputStream): Request? {
    val head = ByteArrayOutputStream()
    var ending = 0
    while (ending < 4) {
        val next = input.read()
        if (next < 0) return null
        head.write(next)
        if (head.size() > MAX_HEAD) throw IOException("Request too large")
        ending = if (next == "\r\n\r\n"[ending].code) ending + 1 else if (next == '\r'.code) 1 else 0
    }
    val lines = head.toString("ISO-8859-1").split("\r\n")
    val first = lines[0].split(' ')
    if (first.size < 3) throw IOException("Bad request")
    val length = lines.firstOrNull { it.startsWith("content-length:", ignoreCase = true) }
        ?.substringAfter(':')?.trim()?.toLongOrNull() ?: 0L
    return Request(first[0], first[1].substringBefore('?'), length)
}

internal fun OutputStream.reply(status: String, type: String, body: ByteArray) {
    write(
        ("HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").toByteArray(),
    )
    write(body)
    flush()
}

/** Headers for a file the browser should save; the body follows. */
internal fun OutputStream.download(name: String, type: String, size: Long) {
    val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
    val plain = name.map { if (it in ' '..'~' && it != '"' && it != '\\') it else '_' }.joinToString("")
    val mime = type.filter { it in '!'..'~' }.ifEmpty { "application/octet-stream" }
    write(
        ("HTTP/1.1 200 OK\r\nContent-Type: $mime\r\nContent-Length: $size\r\n" +
            "Content-Disposition: attachment; filename=\"$plain\"; filename*=UTF-8''$encoded\r\n" +
            "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").toByteArray(),
    )
}

internal fun OutputStream.json(status: String = "200 OK", reason: String? = null) {
    val body = JSONObject().apply { if (reason != null) put("reason", reason) }
    reply(status, "application/json; charset=utf-8", body.toString().toByteArray())
}

/** This device's addresses on Wi-Fi or a hotspot, never on mobile data or a VPN. */
internal fun localAddresses(): List<String> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .filter { face -> listOf("wlan", "swlan", "ap", "softap", "eth").any { face.name.startsWith(it) } }
        .sortedBy { it.name }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .filter { it.isSiteLocalAddress }
        .mapNotNull { it.hostAddress }
}.getOrDefault(emptyList())

/** The text a phone camera reads as "join this Wi-Fi network". */
internal fun wifiCode(name: String, password: String): String {
    fun escape(text: String) = text.map { if (it in "\\;,:\"") "\\$it" else "$it" }.joinToString("")
    return "WIFI:T:WPA;S:${escape(name)};P:${escape(password)};;"
}

package com.example.share

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface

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

internal fun OutputStream.json(status: String = "200 OK", reason: String? = null) {
    val body = JSONObject().apply { if (reason != null) put("reason", reason) }
    reply(status, "application/json; charset=utf-8", body.toString().toByteArray())
}

/** This device's address on the Wi-Fi or hotspot, never on mobile data or a VPN. */
internal fun localAddress(): String? = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .filter { face -> listOf("wlan", "swlan", "ap", "softap", "eth").any { face.name.startsWith(it) } }
        .sortedBy { it.name }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .firstOrNull { it.isSiteLocalAddress }
        ?.hostAddress
}.getOrNull()

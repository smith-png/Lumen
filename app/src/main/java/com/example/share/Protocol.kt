package com.example.share

import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

internal const val PROTOCOL_VERSION = 2
internal const val SHARE_PORT = 48622
internal const val BUFFER_SIZE = 512 * 1024
private const val MAX_MESSAGE = 4 * 1024 * 1024

/** Control messages are a 4-byte length followed by JSON. File bytes go raw between them. */
internal fun DataOutputStream.send(type: String, fill: JSONObject.() -> Unit = {}) {
    val bytes = JSONObject().put("type", type).apply(fill).toString().toByteArray(Charsets.UTF_8)
    if (bytes.size > MAX_MESSAGE) throw ShareException("Too many files at once")
    writeInt(bytes.size)
    write(bytes)
    flush()
}

internal fun DataInputStream.receive(): JSONObject {
    val length = readInt()
    if (length !in 1..MAX_MESSAGE) throw IOException("Bad message")
    val bytes = ByteArray(length)
    readFully(bytes)
    return JSONObject(String(bytes, Charsets.UTF_8))
}

internal fun DataInputStream.expect(type: String): JSONObject {
    val message = receive()
    if (message.getString("type") != type) throw IOException("Unexpected reply")
    return message
}

/** A failure whose text is safe to show as it is. */
internal class ShareException(message: String) : Exception(message)

/** Everything the sender needs, carried by the receiver's QR code. */
internal data class Invite(
    val network: String,
    val passphrase: String,
    val port: Int,
    val certificate: String,
    val token: String,
    val name: String,
    val hotspot: Boolean = false,
) {
    fun encode(): String = JSONObject()
        .put("lumen", PROTOCOL_VERSION)
        .put("n", network).put("p", passphrase).put("o", port)
        .put("c", certificate).put("t", token).put("d", name).put("h", hotspot)
        .toString()

    companion object {
        fun decode(text: String): Invite? = runCatching {
            val json = JSONObject(text)
            if (json.getInt("lumen") != PROTOCOL_VERSION) return null
            Invite(
                json.getString("n"), json.getString("p"), json.getInt("o"),
                json.getString("c"), json.getString("t"), json.getString("d"), json.getBoolean("h"),
            )
        }.getOrNull()
    }
}

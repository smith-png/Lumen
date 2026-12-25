package com.example.share

import android.content.Context
import android.os.SystemClock
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/** One send or receive. [abort] unblocks any socket call so Cancel works at once. */
@RequiresApi(29)
internal class Transfer(private val context: Context) {
    private val open = CopyOnWriteArrayList<Closeable>()

    @Volatile
    private var aborted = false

    fun abort() {
        aborted = true
        // Closing a TLS socket writes to the network, so not on the main thread.
        thread { open.forEach { runCatching { it.close() } } }
    }

    private fun <T : Closeable> track(item: T): T {
        open.add(item)
        if (aborted) thread { runCatching { item.close() } }
        return item
    }

    private fun update(change: (Session) -> Session) {
        if (!aborted) ShareState.session = change(ShareState.session)
    }

    private var lastTime = 0L
    private var lastMoved = 0L
    private var moved = 0L

    private fun startMeter() {
        moved = 0
        lastMoved = 0
        lastTime = SystemClock.elapsedRealtime()
    }

    private fun meter(bytes: Int, force: Boolean = false) {
        moved += bytes
        val now = SystemClock.elapsedRealtime()
        val passed = now - lastTime
        if (passed < 500 && !force) return
        val speed = if (passed >= 200) (moved - lastMoved) * 1000 / passed else ShareState.session.speed
        lastTime = now
        lastMoved = moved
        update { it.copy(moved = moved, speed = speed) }
    }

    suspend fun receive() {
        val link = DirectLink(context)
        val server: SSLServerSocket
        try {
            val network = "DIRECT-${randomText(2)}-Lumen${randomText(4)}"
            val passphrase = randomText(16)
            val token = randomText(24)
            val (tls, print) = serverIdentity()
            val band = link.host(network, passphrase)
            server = track(tls.serverSocketFactory.createServerSocket() as SSLServerSocket)
            server.reuseAddress = true
            server.bind(InetSocketAddress(SHARE_PORT))
            val invite = Invite(network, passphrase, SHARE_PORT, print, token, ShareName.get(context))
            update { it.copy(phase = Phase.SHOWING_CODE, code = invite.encode(), band = band) }

            // Anyone without the token is dropped and the code stays up.
            var socket: Socket? = null
            var input: DataInputStream? = null
            var output: DataOutputStream? = null
            var sender = ""
            while (socket == null) {
                currentCoroutineContext().ensureActive()
                val candidate = track(server.accept() as SSLSocket)
                try {
                    candidate.soTimeout = 15_000
                    candidate.startHandshake()
                    val from = DataInputStream(BufferedInputStream(candidate.inputStream, BUFFER_SIZE))
                    val to = DataOutputStream(BufferedOutputStream(candidate.outputStream))
                    val hello = from.expect("HELLO")
                    if (hello.getInt("version") != PROTOCOL_VERSION || hello.getString("token") != token) {
                        candidate.close()
                        continue
                    }
                    sender = hello.getString("name").take(40)
                    to.send("WELCOME")
                    socket = candidate
                    input = from
                    output = to
                } catch (e: Exception) {
                    candidate.close()
                    if (aborted) throw e
                }
            }
            runCatching { server.close() }
            accept(socket!!, input!!, output!!, sender)
        } finally {
            abort()
            link.close()
        }
    }

    private suspend fun accept(socket: Socket, input: DataInputStream, output: DataOutputStream, sender: String) {
        update { it.copy(phase = Phase.CONNECTING, peer = sender, code = "") }
        socket.soTimeout = 120_000
        val files = input.expect("OFFER").getJSONArray("files")
        val offered = (0 until files.length()).map { files.getJSONObject(it) }
        val sizes = offered.map { it.getLong("size") }
        if (offered.isEmpty() || sizes.any { it < 0 }) throw IOException("Bad offer")
        val total = sizes.sum()
        if (total > freeBytes() - 100L * 1024 * 1024) {
            output.send("REJECT") { put("reason", "Not enough space on the other device") }
            delay(1_000)
            throw ShareException("Not enough free space for these files")
        }

        val answer = CompletableDeferred<Boolean>()
        ShareState.answer = answer
        update { it.copy(phase = Phase.ASKING, count = offered.size, total = total) }
        val yes = withTimeoutOrNull(90_000) { answer.await() } == true
        if (!yes) {
            output.send("REJECT") { put("reason", "The other device declined") }
            delay(1_000)
            throw ShareException("Declined")
        }
        output.send("ACCEPT")
        update { it.copy(phase = Phase.TRANSFER) }
        startMeter()

        val buffer = ByteArray(BUFFER_SIZE)
        val saved = mutableListOf<SharedFile>()
        offered.forEachIndexed { index, offer ->
            val name = safeName(offer.getString("name"))
            val size = sizes[index]
            update { it.copy(current = name) }
            var attempt = 0
            while (true) {
                if (input.expect("FILE").getInt("id") != index) throw IOException("Wrong file")
                val file = IncomingFile(context, name, offer.getString("mime"))
                var kept = false
                try {
                    val digest = MessageDigest.getInstance("SHA-256")
                    file.open().use { out ->
                        var left = size
                        while (left > 0) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                            if (read < 0) throw IOException("Connection closed")
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            left -= read
                            meter(read)
                        }
                    }
                    if (input.expect("FILE_END").getString("sha256") == digest.digest().hex()) {
                        file.publish()
                        kept = true
                        saved.add(SharedFile(file.uri, name, size, file.mime))
                        update { it.copy(received = saved.toList()) }
                    }
                } finally {
                    if (!kept) file.discard()
                }
                if (kept) {
                    output.send("ACK")
                    break
                }
                if (++attempt > 1) throw ShareException("$name arrived damaged")
                moved -= size
                output.send("RETRY")
            }
        }
        input.expect("DONE")
        output.send("BYE")
        meter(0, true)
        update { it.copy(phase = Phase.DONE) }
        // Give the sender time to read the last reply before the group goes away.
        runCatching {
            socket.soTimeout = 3_000
            input.read()
        }
    }

    suspend fun send(invite: Invite, files: List<SharedFile>) {
        val link = DirectLink(context)
        try {
            val (address, band) = link.join(invite.network, invite.passphrase)
            update { it.copy(band = band) }
            val tls = pinnedContext(invite.certificate)

            // The route to the group can lag a moment behind the connection.
            var plain: Socket? = null
            var tries = 0
            while (plain == null) {
                currentCoroutineContext().ensureActive()
                val candidate = track(Socket())
                try {
                    candidate.connect(InetSocketAddress(address, invite.port), 3_000)
                    plain = candidate
                } catch (e: IOException) {
                    candidate.close()
                    if (aborted || ++tries >= 8) throw ShareException("Connected, but couldn't reach the receiver")
                    delay(750)
                }
            }
            val socket = track(
                tls.socketFactory.createSocket(plain, address.hostAddress, invite.port, true) as SSLSocket,
            )
            socket.soTimeout = 30_000
            socket.startHandshake()
            val input = DataInputStream(BufferedInputStream(socket.inputStream))
            val output = DataOutputStream(BufferedOutputStream(socket.outputStream, BUFFER_SIZE))
            output.send("HELLO") {
                put("version", PROTOCOL_VERSION)
                put("token", invite.token)
                put("name", ShareName.get(context))
            }
            input.expect("WELCOME")

            val total = files.sumOf { it.size }
            output.send("OFFER") {
                put("files", JSONArray(files.map { JSONObject().put("name", it.name).put("size", it.size).put("mime", it.mime) }))
            }
            update { it.copy(phase = Phase.AWAITING, count = files.size, total = total) }
            socket.soTimeout = 120_000
            val reply = input.receive()
            if (reply.getString("type") != "ACCEPT") throw ShareException(reply.optString("reason", "Declined"))
            socket.soTimeout = 60_000
            update { it.copy(phase = Phase.TRANSFER) }
            startMeter()

            val buffer = ByteArray(BUFFER_SIZE)
            files.forEachIndexed { index, file ->
                update { it.copy(current = file.name) }
                var attempt = 0
                while (true) {
                    output.send("FILE") { put("id", index) }
                    val digest = MessageDigest.getInstance("SHA-256")
                    val source = context.contentResolver.openInputStream(file.uri)
                        ?: throw ShareException("Couldn't read ${file.name}")
                    source.use { from ->
                        var left = file.size
                        while (left > 0) {
                            currentCoroutineContext().ensureActive()
                            val read = from.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                            if (read < 0) throw ShareException("${file.name} changed or couldn't be read")
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            left -= read
                            meter(read)
                        }
                        // More left over means the reported size was wrong.
                        if (from.read() != -1) throw ShareException("${file.name} changed or couldn't be read")
                    }
                    output.send("FILE_END") { put("sha256", digest.digest().hex()) }
                    if (input.receive().getString("type") == "ACK") break
                    if (++attempt > 1) throw ShareException("${file.name} arrived damaged")
                    moved -= file.size
                }
            }
            output.send("DONE")
            input.expect("BYE")
            meter(0, true)
            update { it.copy(phase = Phase.DONE) }
        } finally {
            abort()
            link.close()
        }
    }
}

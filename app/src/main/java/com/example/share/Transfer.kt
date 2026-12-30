package com.example.share

import android.content.Context
import android.net.Network
import android.os.SystemClock
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/** Where a browser reaches this device, and the hotspot made for it if there is one. */
private class WebHost(
    val address: String,
    val spot: Hotspot? = null,
    val name: String = "",
    val password: String = "",
)

private class WebFile(val name: String, val size: Long, val type: String)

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
        val speed = if (passed >= 200) ((moved - lastMoved) * 1000 / passed).coerceAtLeast(0) else ShareState.session.speed
        lastTime = now
        lastMoved = moved
        update { it.copy(moved = moved, speed = speed) }
    }

    suspend fun receive(hotspot: Boolean) {
        val link = if (hotspot) null else DirectLink(context)
        val spot = if (hotspot) Hotspot(context) else null
        val server: SSLServerSocket
        try {
            var network = "DIRECT-${randomText(2)}-Lumen${randomText(4)}"
            var passphrase = randomText(16)
            val token = randomText(24)
            val (tls, print) = serverIdentity()
            val band = if (spot != null) {
                val made = spot.host()
                network = made.first
                passphrase = made.second
                "Hotspot"
            } else {
                link!!.host(network, passphrase)
            }
            server = track(tls.serverSocketFactory.createServerSocket() as SSLServerSocket)
            server.reuseAddress = true
            server.bind(InetSocketAddress(SHARE_PORT))
            val invite = Invite(network, passphrase, SHARE_PORT, print, token, ShareName.get(context), hotspot)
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
            link?.close()
            spot?.close()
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

        // How much of each file an earlier session already saved.
        val partials = Partials(context)
        partials.prune()
        val names = offered.map { safeName(it.getString("name")) }
        val keys = offered.indices.map { partials.key(names[it], sizes[it], offered[it].optLong("modified")) }
        val offsets = offered.indices.map { i ->
            if (keys.indexOf(keys[i]) != i) return@map 0L
            val have = partials.find(keys[i], names[i], offered[i].getString("mime"))?.length() ?: 0L
            if (have <= sizes[i]) have else 0L
        }
        if (total - offsets.sum() > freeBytes() - 100L * 1024 * 1024) {
            output.send("REJECT") { put("reason", "Not enough space on the other device") }
            delay(1_000)
            throw ShareException("Not enough free space for these files")
        }

        val answer = CompletableDeferred<Boolean>()
        ShareState.answer = answer
        update {
            it.copy(phase = Phase.ASKING, count = offered.size, total = total, offered = names.zip(sizes))
        }
        val yes = withTimeoutOrNull(90_000) { answer.await() } == true
        if (!yes) {
            output.send("REJECT") { put("reason", "The other device declined") }
            delay(1_000)
            throw ShareException("Declined")
        }
        output.send("ACCEPT") { put("offsets", JSONArray(offsets)) }
        update { it.copy(phase = Phase.TRANSFER) }
        startMeter()

        val buffer = ByteArray(BUFFER_SIZE)
        val saved = mutableListOf<SharedFile>()
        offered.forEachIndexed { index, offer ->
            val name = names[index]
            val size = sizes[index]
            val key = keys[index]
            val mime = offer.getString("mime")
            update { it.copy(current = name) }
            var attempt = 0
            while (true) {
                val header = input.expect("FILE")
                if (header.getInt("id") != index) throw IOException("Wrong file")
                val offset = header.getLong("offset")
                val old = if (offset > 0) partials.find(key, name, mime) else null
                if (offset > 0 && (offset > size || old?.length() != offset)) throw IOException("Can't resume")
                if (offset == 0L) partials.find(key, name, mime)?.discard()
                val file = old ?: IncomingFile.create(context, name, mime)
                partials.remember(key, file)
                var kept = false
                var damaged = false
                try {
                    val digest = MessageDigest.getInstance("SHA-256")
                    if (offset > 0) {
                        hashStart(file.read(), offset, digest, buffer)
                        skip(offset)
                    }
                    file.open(append = offset > 0).use { out ->
                        var left = size - offset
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
                        partials.forget(key)
                        kept = true
                        saved.add(SharedFile(file.uri, name, size, file.mime))
                        update { it.copy(received = saved.toList()) }
                    } else {
                        damaged = true
                    }
                } finally {
                    // An interrupted file stays for next time; a wrong one doesn't.
                    if (!kept && (damaged || file.length() == 0L)) {
                        file.discard()
                        partials.forget(key)
                    }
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

    /** Uses the current network, or opens a hotspot when asked or when there is none. */
    private suspend fun webHost(hotspot: Boolean): WebHost {
        val before = localAddresses()
        if (!hotspot) before.firstOrNull()?.let { return WebHost(it) }
        val spot = Hotspot(context)
        try {
            val (name, password) = spot.host()
            // The hotspot's address shows up a moment after it starts.
            val address = withTimeoutOrNull(8_000) {
                var found: String? = null
                while (found == null) {
                    found = localAddresses().firstOrNull { it !in before }
                    if (found == null) delay(250)
                }
                found
            } ?: throw ShareException("Couldn't find the hotspot's address")
            return WebHost(address, spot, name, password)
        } catch (e: Throwable) {
            spot.close()
            throw e
        }
    }

    /** Receives from a web browser on the same network, for devices without Lumen. */
    suspend fun receiveFromBrowser(hotspot: Boolean) {
        val token = randomText(12)
        val page = context.assets.open("share.html").use { it.readBytes() }
        val server = track(ServerSocket())
        val finished = CompletableDeferred<Unit>()
        val offer = AtomicReference<List<WebFile>?>(null)
        val busy = AtomicInteger(0)
        val saved = CopyOnWriteArrayList<SharedFile>()
        var next = 0
        val heard = AtomicLong(SystemClock.elapsedRealtime())

        fun serve(socket: Socket) {
            var owner = false // this connection carries the transfer, so its failure ends it
            try {
                socket.soTimeout = 30_000
                val input = BufferedInputStream(socket.getInputStream(), BUFFER_SIZE)
                val output = socket.getOutputStream()
                val request = readRequest(input) ?: return
                val parts = request.path.trim('/').split('/')
                // Without the link's token there is nothing to see.
                if (parts[0] != token) {
                    output.json("404 Not Found")
                    return
                }
                val route = parts.getOrElse(1) { "" }
                when {
                    request.method == "GET" && route == "" -> output.reply("200 OK", "text/html; charset=utf-8", page)

                    // Nothing to download while receiving.
                    request.method == "GET" && route == "list" ->
                        output.reply("200 OK", "application/json; charset=utf-8", "[]".toByteArray())

                    request.method == "POST" && route == "offer" -> {
                        if (request.length !in 1..1_000_000L) throw IOException("Bad offer")
                        val body = ByteArray(request.length.toInt())
                        DataInputStream(input).readFully(body)
                        val list = JSONArray(String(body, Charsets.UTF_8))
                        val files = (0 until list.length()).map {
                            val item = list.getJSONObject(it)
                            WebFile(
                                safeName(item.getString("name")), item.getLong("size"),
                                item.optString("type").ifEmpty { "application/octet-stream" },
                            )
                        }
                        if (files.isEmpty() || files.any { it.size < 0 }) throw IOException("Bad offer")
                        if (!offer.compareAndSet(null, files)) {
                            output.json("409 Conflict", "Another transfer is already running")
                            return
                        }
                        owner = true
                        val total = files.sumOf { it.size }
                        if (total > freeBytes() - 100L * 1024 * 1024) {
                            output.json("403 Forbidden", "Not enough space on the other device")
                            throw ShareException("Not enough free space for these files")
                        }
                        val answer = CompletableDeferred<Boolean>()
                        ShareState.answer = answer
                        update {
                            it.copy(
                                phase = Phase.ASKING, peer = WEB_PEER, code = "", count = files.size, total = total,
                                offered = files.map { file -> file.name to file.size },
                            )
                        }
                        val yes = runBlocking { withTimeoutOrNull(90_000) { answer.await() } } == true
                        if (!yes) {
                            output.json("403 Forbidden", "The other device declined")
                            throw ShareException("Declined")
                        }
                        startMeter()
                        update { it.copy(phase = Phase.TRANSFER) }
                        heard.set(SystemClock.elapsedRealtime())
                        output.json()
                    }

                    request.method == "PUT" && route == "file" -> {
                        val files = offer.get()
                        val index = parts.getOrNull(2)?.toIntOrNull()
                        val info = index?.let { files?.getOrNull(it) }
                        // Files arrive one at a time, in order, and only after Accept.
                        if (ShareState.session.phase != Phase.TRANSFER || info == null || index != next ||
                            request.length != info.size || !busy.compareAndSet(0, 1)
                        ) {
                            output.json("409 Conflict", "Not expected")
                            return
                        }
                        owner = true
                        update { it.copy(current = info.name) }
                        val file = IncomingFile.create(context, info.name, info.type)
                        var kept = false
                        try {
                            file.open(append = false).use { out ->
                                val buffer = ByteArray(BUFFER_SIZE)
                                var left = info.size
                                while (left > 0) {
                                    val read = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                                    if (read < 0) throw IOException("Connection closed")
                                    if (aborted) throw IOException("Cancelled")
                                    out.write(buffer, 0, read)
                                    left -= read
                                    heard.set(SystemClock.elapsedRealtime())
                                    meter(read)
                                }
                            }
                            file.publish()
                            kept = true
                        } finally {
                            if (!kept) file.discard()
                        }
                        saved.add(SharedFile(file.uri, info.name, info.size, file.mime))
                        update { it.copy(received = saved.toList()) }
                        next++
                        busy.set(0)
                        output.json()
                    }

                    request.method == "POST" && route == "done" -> {
                        if (next == 0 || next != offer.get()?.size) {
                            output.json("409 Conflict", "Files are missing")
                            return
                        }
                        output.json()
                        finished.complete(Unit)
                    }

                    else -> output.json("404 Not Found")
                }
            } catch (e: Exception) {
                if (owner) finished.completeExceptionally(e)
            } finally {
                runCatching { socket.close() }
            }
        }

        val host = webHost(hotspot)
        try {
            server.reuseAddress = true
            server.bind(InetSocketAddress(WEB_PORT))
            update {
                it.copy(phase = Phase.SHOWING_CODE, code = "http://${host.address}:$WEB_PORT/$token/", band = WEB_PEER,
                    wifiCode = if (host.spot == null) "" else wifiCode(host.name, host.password),
                    wifiName = host.name, wifiPassword = host.password)
            }
            thread {
                try {
                    while (!aborted) {
                        val socket = track(server.accept())
                        thread {
                            serve(socket)
                            open.remove(socket)
                        }
                    }
                } catch (e: Exception) {
                    // Closing the server is how this loop ends.
                    finished.completeExceptionally(e)
                }
            }
            while (withTimeoutOrNull(1_000) { finished.await() } == null) {
                // A locked or closed browser between files would otherwise wait for ever.
                if (ShareState.session.phase == Phase.TRANSFER && busy.get() == 0 &&
                    SystemClock.elapsedRealtime() - heard.get() > 60_000L
                ) {
                    throw SocketTimeoutException()
                }
            }
            meter(0, true)
            update { it.copy(phase = Phase.DONE) }
            // Lets the page hear the last reply before a hotspot goes away.
            delay(1_500)
        } finally {
            abort()
            host.spot?.close()
        }
    }

    /** Offers picked files as downloads to a web browser on the same network. */
    suspend fun sendToBrowser(files: List<SharedFile>, hotspot: Boolean) {
        val token = randomText(12)
        val page = context.assets.open("share.html").use { it.readBytes() }
        val server = track(ServerSocket())
        // Completed by the Done button, or by the server failing.
        val finished = CompletableDeferred<Boolean>()
        val lock = Any()
        val delivered = mutableSetOf<Int>()
        val moving = mutableSetOf<Int>()
        val heard = AtomicLong(SystemClock.elapsedRealtime())
        val list = JSONArray(files.map { JSONObject().put("name", it.name).put("size", it.size) })
            .toString().toByteArray(Charsets.UTF_8)

        fun deliver(index: Int, output: OutputStream) {
            val file = files[index]
            // A repeat or parallel download of the same file isn't counted twice.
            val counted = synchronized(lock) { index !in delivered && moving.add(index) }
            var sent = 0L
            var complete = false
            try {
                val source = context.contentResolver.openInputStream(file.uri)
                if (source == null) {
                    output.json("404 Not Found", "Couldn't read the file")
                    return
                }
                source.use { input ->
                    output.download(file.name, file.mime, file.size)
                    update { it.copy(phase = Phase.TRANSFER, current = file.name) }
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (sent < file.size) {
                        val read = input.read(buffer, 0, minOf(file.size - sent, buffer.size.toLong()).toInt())
                        if (read < 0) throw IOException("File changed")
                        output.write(buffer, 0, read)
                        sent += read
                        heard.set(SystemClock.elapsedRealtime())
                        if (counted) synchronized(lock) { meter(read) }
                    }
                    output.flush()
                    complete = true
                }
            } finally {
                synchronized(lock) {
                    if (counted) {
                        moving.remove(index)
                        // A broken download can be tapped again, so take its bytes back.
                        if (!complete) moved -= sent
                        meter(0, true)
                    }
                    if (complete) {
                        delivered.add(index)
                        update { it.copy(delivered = delivered.toSet()) }
                    }
                }
                heard.set(SystemClock.elapsedRealtime())
            }
        }

        fun serve(socket: Socket) {
            try {
                socket.soTimeout = 30_000
                val input = BufferedInputStream(socket.getInputStream())
                val output = socket.getOutputStream()
                val request = readRequest(input) ?: return
                val parts = request.path.trim('/').split('/')
                if (parts[0] != token || request.method != "GET") {
                    output.json("404 Not Found")
                    return
                }
                when (parts.getOrElse(1) { "" }) {
                    "" -> output.reply("200 OK", "text/html; charset=utf-8", page)
                    "list" -> output.reply("200 OK", "application/json; charset=utf-8", list)
                    "get" -> {
                        val index = parts.getOrNull(2)?.toIntOrNull()
                        if (index != null && index in files.indices) deliver(index, output)
                        else output.json("404 Not Found")
                    }
                    else -> output.json("404 Not Found")
                }
            } catch (e: Exception) {
                // One broken request doesn't end the session.
            } finally {
                runCatching { socket.close() }
            }
        }

        val host = webHost(hotspot)
        try {
            server.reuseAddress = true
            server.bind(InetSocketAddress(WEB_PORT))
            startMeter()
            ShareState.answer = finished
            update {
                it.copy(
                    phase = Phase.SHOWING_CODE, code = "http://${host.address}:$WEB_PORT/$token/", band = WEB_PEER,
                    wifiCode = if (host.spot == null) "" else wifiCode(host.name, host.password),
                    wifiName = host.name, wifiPassword = host.password,
                    peer = WEB_PEER, count = files.size, total = files.sumOf { file -> file.size },
                    offered = files.map { file -> file.name to file.size },
                )
            }
            thread {
                try {
                    while (!aborted) {
                        val socket = track(server.accept())
                        thread {
                            serve(socket)
                            open.remove(socket)
                        }
                    }
                } catch (e: Exception) {
                    finished.completeExceptionally(e)
                }
            }
            while (withTimeoutOrNull(1_000) { finished.await() } == null) {
                // Ends by itself a while after the last download.
                val idle = SystemClock.elapsedRealtime() - heard.get()
                val state = synchronized(lock) { delivered.size to moving.size }
                if (state.second == 0 && state.first == files.size && idle > 60_000L) break
                if (state.second == 0 && ShareState.session.phase == Phase.TRANSFER && idle > 300_000L) {
                    throw SocketTimeoutException()
                }
            }
            if (synchronized(lock) { delivered.size } < files.size) {
                throw ShareException("Stopped before every file was downloaded")
            }
            update { it.copy(phase = Phase.DONE) }
        } finally {
            abort()
            host.spot?.close()
        }
    }

    suspend fun send(invite: Invite, files: List<SharedFile>) {
        val link = if (invite.hotspot) null else DirectLink(context)
        val spot = if (invite.hotspot) Hotspot(context) else null
        try {
            var network: Network? = null
            val address: InetAddress
            val band: String
            if (spot != null) {
                val joined = spot.join(invite.network, invite.passphrase)
                network = joined.first
                address = joined.second
                band = "Hotspot"
            } else {
                val joined = link!!.join(invite.network, invite.passphrase)
                address = joined.first
                band = joined.second
            }
            update { it.copy(band = band) }
            val tls = pinnedContext(invite.certificate)

            // The route to the group can lag a moment behind the connection.
            var plain: Socket? = null
            var tries = 0
            while (plain == null) {
                currentCoroutineContext().ensureActive()
                val candidate = track(Socket())
                try {
                    network?.bindSocket(candidate)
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
                put(
                    "files",
                    JSONArray(
                        files.map {
                            JSONObject().put("name", it.name).put("size", it.size)
                                .put("mime", it.mime).put("modified", it.modified)
                        },
                    ),
                )
            }
            update { it.copy(phase = Phase.AWAITING, count = files.size, total = total, offered = files.map { f -> f.name to f.size }) }
            socket.soTimeout = 120_000
            val reply = input.receive()
            if (reply.getString("type") != "ACCEPT") throw ShareException(reply.optString("reason", "Declined"))
            socket.soTimeout = 60_000
            update { it.copy(phase = Phase.TRANSFER) }
            startMeter()

            val offsets = reply.getJSONArray("offsets")
            val buffer = ByteArray(BUFFER_SIZE)
            files.forEachIndexed { index, file ->
                update { it.copy(current = file.name) }
                var attempt = 0
                while (true) {
                    val offset = if (attempt == 0) offsets.getLong(index) else 0L
                    if (offset !in 0..file.size) throw IOException("Can't resume")
                    output.send("FILE") {
                        put("id", index)
                        put("offset", offset)
                    }
                    val digest = MessageDigest.getInstance("SHA-256")
                    val source = context.contentResolver.openInputStream(file.uri)
                        ?: throw ShareException("Couldn't read ${file.name}")
                    source.use { from ->
                        if (offset > 0) {
                            hashStart(from, offset, digest, buffer, close = false)
                            skip(offset)
                        }
                        var left = file.size - offset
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
            link?.close()
            spot?.close()
        }
    }

    /** Bytes saved earlier count as progress, not as speed. */
    private fun skip(bytes: Long) {
        moved += bytes
        lastMoved += bytes
        update { it.copy(moved = moved) }
    }

    private suspend fun hashStart(
        from: InputStream,
        length: Long,
        digest: MessageDigest,
        buffer: ByteArray,
        close: Boolean = true,
    ) {
        try {
            var left = length
            while (left > 0) {
                currentCoroutineContext().ensureActive()
                val read = from.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                if (read < 0) throw ShareException("A file changed or couldn't be read")
                digest.update(buffer, 0, read)
                left -= read
            }
        } finally {
            if (close) from.close()
        }
    }
}

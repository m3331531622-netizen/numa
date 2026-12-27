package com.numa.study.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import com.numa.study.data.AppDatabase
import com.numa.study.data.UsageStatsCollector
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.*
import java.net.*
import java.security.MessageDigest
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

private const val PORT = 41673
private const val LIMIT = 32_000_000
private val tokenPattern = Regex("[A-Za-z0-9_-]{43}")
private fun DataOutputStream.send(text: String) {
    val bytes = text.toByteArray()
    require(bytes.size in 1..LIMIT)
    writeInt(bytes.size)
    write(bytes)
    flush()
}
private fun DataInputStream.receive(): String {
    val size = readInt()
    require(size in 1..LIMIT)
    return ByteArray(size).also { readFully(it) }.toString(Charsets.UTF_8)
}

internal data class Endpoint(val ip: String, val pin: String, val key: String) {
    fun code() = "numa-3|$ip|$pin|$key"
    companion object {
        fun parse(raw: String): Endpoint {
            val p = raw.split('|')
            require(p.size == 4 && p[0] == "numa-3" && tokenPattern.matches(p[2]) && tokenPattern.matches(p[3]))
            require(p[1].matches(Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}")))
            val address = InetAddress.getByName(p[1])
            require(address.isSiteLocalAddress && address.hostAddress == p[1])
            return Endpoint(p[1], p[2], p[3])
        }
    }
}

internal class LanSync(
    private val context: Context,
    private val db: AppDatabase = AppDatabase.getInstance(context),
    private val device: String = UsageStatsCollector(context).deviceId,
    private val onFailure: (Exception) -> Unit = {},
    preferenceName: String = "local_pair",
) {
    companion object {
        @Volatile private var instance: LanSync? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: LanSync(context.applicationContext).also { instance = it }
        }
    }
    private val prefs = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    private val tls by lazy { PeerTls() }
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    val enabled = MutableStateFlow(prefs.getBoolean("enabled", false))
    val message = MutableStateFlow("等待连接")
    val qr = MutableStateFlow<String?>(null)
    val paired = MutableStateFlow(prefs.contains("peer") || prefs.contains("secret"))
    val last = MutableStateFlow(prefs.getLong("last", 0))
    private var scope: CoroutineScope? = null
    @Volatile private var listener: SSLServerSocket? = null
    @Volatile private var connection: Socket? = null
    @Volatile private var inviteUntil = 0L
    @Volatile private var pending: String? = null

    private fun wifi(): Pair<Network, Inet4Address>? {
        for (network in cm.allNetworks) {
            if (cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) continue
            val ip = cm.getLinkProperties(network)?.linkAddresses?.map { it.address }
                ?.filterIsInstance<Inet4Address>()?.firstOrNull { it.isSiteLocalAddress } ?: continue
            return network to ip
        }
        return null
    }

    fun enable(value: Boolean) {
        prefs.edit().putBoolean("enabled", value).apply()
        enabled.value = value
        if (value) start() else stop()
    }

    fun forget() {
        stop()
        prefs.edit().clear().commit()
        enabled.value = false
        paired.value = false
        last.value = 0
    }

    val isConnector get() = prefs.contains("peer")
    private var delayedStop: Job? = null
    private val discovery = PeerDiscovery(context)

    fun leave() {
        delayedStop?.cancel()
        delayedStop = scope?.launch(Dispatchers.Main) {
            delay(90000)
            stop()
        }
    }

    fun stop() {
        delayedStop?.cancel()
        delayedStop = null
        scope?.cancel()
        scope = null
        qr.value = null
        pending = null
        runCatching { listener?.close() }
        runCatching { connection?.close() }
    }

    fun invite() {
        if (!enabled.value || paired.value) return
        scope?.launch {
            val local = wifi()
            if (local == null) {
                message.value = "请连接局域网 Wi-Fi"
                return@launch
            }
            try {
                val code = Endpoint(local.second.hostAddress!!, tls.pin, randomToken()).code()
                ensureActive()
                inviteUntil = SystemClock.elapsedRealtime() + 120000
                qr.value = code
                trigger()
                delay(120000)
                if (qr.value == code) qr.value = null
            } catch (e: Exception) {
                ensureActive()
                message.value = "无法创建本机安全证书"
            }
        }
    }

    fun scan(raw: String) {
        if (!enabled.value || paired.value) return
        if (runCatching { Endpoint.parse(raw) }.isFailure) {
            message.value = "请扫描numa设置页中的配对码"
            return
        }
        qr.value = null
        pending = raw
        trigger()
    }

    private val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    fun trigger() { wake.trySend(Unit) }

    fun start() {
        delayedStop?.cancel()
        delayedStop = null
        if (!enabled.value) return
        if (scope != null) {
            trigger()
            return
        }
        val running = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = running
        running.launch {
            var failures = 0
            while (isActive) {
                try {
                    val local = wifi()
                    val peer = pending ?: prefs.getString("peer", null)
                    when {
                        local == null -> message.value = "等待 Wi-Fi 网络"
                        peer != null -> {
                            val endpoint = Endpoint.parse(peer)
                            if (pending != null) pairWithRetry(local.first, endpoint)
                            else reconnect(local.first, endpoint)
                            failures = 0
                        }
                        paired.value || qr.value != null -> listen(local.second)
                        else -> message.value = "请选择显示配对码或扫码"
                    }
                } catch (e: Exception) {
                    ensureActive()
                    onFailure(e)
                    failures++
                    message.value = if (paired.value) "已配对 · 暂未连接，将自动重试。请在同一 Wi-Fi 下打开两端 numa"
                        else "配对未完成，请检查两端 Wi-Fi 并重新扫码"
                    pending = null
                }
                val pause = when {
                    !isConnector -> 1500L
                    failures == 0 -> 15000L
                    else -> 1500L shl minOf(failures - 1, 3)
                }
                withTimeoutOrNull(pause) { wake.receive() }
            }
        }
    }

    private suspend fun pairWithRetry(network: Network, peer: Endpoint) {
        repeat(3) { attempt ->
            try {
                connect(network, peer, true)
                return
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                if (paired.value || attempt == 2 || e is javax.net.ssl.SSLException) throw e
                delay(1000)
                if (pending != peer.code()) return
            }
        }
    }

    private suspend fun reconnect(network: Network, peer: Endpoint) {
        try {
            connect(network, peer, false)
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            message.value = "已配对 · 正在查找设备"
            val ip = discovery.find(PORT, peer.ip, peer.pin) ?: throw e
            val updated = peer.copy(ip = ip)
            connect(network, updated, false)
            currentCoroutineContext().ensureActive()
            if (prefs.getString("peer", null) == peer.code())
                prefs.edit().putString("peer", updated.code()).apply()
        }
    }

    private suspend fun listen(ip: Inet4Address) = coroutineScope {
        val socket = tls.server.createServerSocket() as SSLServerSocket
        listener = socket
        socket.use {
            it.reuseAddress = true
            it.bind(InetSocketAddress(ip, PORT), 2)
            it.soTimeout = 3000
            message.value = if (paired.value) "已配对 · 另一台设备打开 numa 后会自动同步" else "等待扫码"
            val advertising = launch {
                paired.first { it }
                discovery.advertise(PORT, tls.pin)
            }
            try {
                while (currentCoroutineContext().isActive && wifi()?.second == ip && (paired.value || qr.value != null)) {
                    val incoming = try { it.accept() as SSLSocket } catch (_: SocketTimeoutException) { continue }
                    connection = incoming
                    incoming.use { client ->
                        require(client.inetAddress.isSiteLocalAddress)
                        client.soTimeout = 15000
                        client.startHandshake()
                        val input = DataInputStream(client.inputStream)
                        val output = DataOutputStream(client.outputStream)
                        val pair = input.readBoolean()
                        val expected = if (pair) {
                            require(!paired.value && SystemClock.elapsedRealtime() < inviteUntil)
                            Endpoint.parse(checkNotNull(qr.value)).key
                        } else checkNotNull(prefs.getString("secret", null))
                        require(MessageDigest.isEqual(input.readUTF().toByteArray(), expected.toByteArray()))
                        currentCoroutineContext().ensureActive()
                        if (pair) {
                            val secret = randomToken()
                            check(prefs.edit().putString("secret", secret).commit())
                            paired.value = true
                            qr.value = null
                            output.writeUTF(secret)
                            output.flush()
                        }
                        message.value = "已配对 · 正在同步"
                        receiveRows(input)
                        output.send(snapshot(context, db, true, device).toString())
                        require(input.readBoolean())
                        success()
                    }
                }
            } finally { advertising.cancel() }
        }
    }

    private suspend fun connect(network: Network, peer: Endpoint, pairing: Boolean) {
        message.value = if (pairing) "正在配对" else "已配对 · 正在同步"
        val sameHost = cm.getLinkProperties(network)?.linkAddresses?.any { it.address.hostAddress == peer.ip } == true
        val transport = if (sameHost) Socket() else network.socketFactory.createSocket()
        transport.use { raw ->
            connection = raw
            raw.connect(InetSocketAddress(peer.ip, PORT), 2500)
            raw.soTimeout = 15000
            (pinnedClient(peer.pin).createSocket(raw, peer.ip, PORT, true) as SSLSocket).use { socket ->
                socket.soTimeout = 15000
                socket.startHandshake()
                currentCoroutineContext().ensureActive()
                val input = DataInputStream(socket.inputStream)
                val output = DataOutputStream(socket.outputStream)
                output.writeBoolean(pairing)
                output.writeUTF(peer.key)
                output.flush()
                if (pairing) {
                    val secret = input.readUTF()
                    require(tokenPattern.matches(secret))
                    currentCoroutineContext().ensureActive()
                    check(prefs.edit().putString("peer", peer.copy(key = secret).code()).commit())
                    pending = null
                    paired.value = true
                }
                output.send(snapshot(context, db, true, device).toString())
                receiveRows(input)
                output.writeBoolean(true)
                output.flush()
                success()
            }
        }
    }

    private suspend fun receiveRows(input: DataInputStream) {
        val root = JSONObject(input.receive())
        currentCoroutineContext().ensureActive()
        mergeSnapshot(root, db, device)
    }

    private fun success() {
        last.value = System.currentTimeMillis()
        prefs.edit().putLong("last", last.value).apply()
        message.value = "已完成双向同步"
    }
}

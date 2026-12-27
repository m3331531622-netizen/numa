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

    fun stop() {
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
            message.value = "请扫描nuumma设置页中的配对码"
            return
        }
        qr.value = null
        pending = raw
        trigger()
    }

    private val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    fun trigger() { wake.trySend(Unit) }

    fun start() {
        if (!enabled.value || scope != null) return
        val running = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = running
        running.launch {
            while (isActive) {
                try {
                    val local = wifi()
                    val peer = pending ?: prefs.getString("peer", null)
                    when {
                        local == null -> message.value = "等待 Wi-Fi 网络"
                        peer != null -> connect(local.first, Endpoint.parse(peer), pending != null)
                        paired.value || qr.value != null -> listen(local.second)
                        else -> message.value = "请选择显示配对码或扫码"
                    }
                } catch (e: Exception) {
                    ensureActive()
                    onFailure(e)
                    message.value = "连接未完成，请检查同一 Wi-Fi、设备地址及配对状态"
                    pending = null
                }
                withTimeoutOrNull(if (paired.value && prefs.contains("peer")) 60000L else 1500L) { wake.receive() }
            }
        }
    }

    private suspend fun listen(ip: Inet4Address) {
        val socket = tls.server.createServerSocket() as SSLServerSocket
        listener = socket
        socket.use {
            it.reuseAddress = true
            it.bind(InetSocketAddress(ip, PORT), 2)
            it.soTimeout = 3000
            message.value = "正在等待另一台设备连接"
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
                    receiveRows(input)
                    output.send(snapshot(context, db, true, device).toString())
                    require(input.readBoolean())
                    success()
                }
            }
        }
    }

    private suspend fun connect(network: Network, peer: Endpoint, pairing: Boolean) {
        message.value = "正在连接配对设备"
        network.socketFactory.createSocket().use { raw ->
            connection = raw
            raw.connect(InetSocketAddress(peer.ip, PORT), 5000)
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

package com.numa.study.ui

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.*
import java.net.Inet4Address

// Discovery is a routing hint only. The TLS pin is checked before sending any credentials.
@Suppress("DEPRECATION")
internal class PeerDiscovery(context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val type = "_numasync._tcp."

    suspend fun advertise(port: Int, pin: String) {
        val registration = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) {}
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
        }
        val info = NsdServiceInfo().apply {
            serviceName = "numa-" + pin.take(12)
            serviceType = type
            setPort(port)
        }
        try {
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, registration)
            awaitCancellation()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
        } finally {
            runCatching { nsd.unregisterService(registration) }
        }
    }

    suspend fun find(port: Int, previous: String, pin: String): String? {
        val found = CompletableDeferred<String?>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, error: Int) { found.complete(null) }
            override fun onStopDiscoveryFailed(type: String, error: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                if (!found.isActive || !info.serviceName.startsWith("numa-" + pin.take(12))) return
                runCatching {
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(service: NsdServiceInfo, error: Int) {}
                        override fun onServiceResolved(service: NsdServiceInfo) {
                            val ip = service.host as? Inet4Address ?: return
                            if (service.port == port && ip.isSiteLocalAddress && ip.hostAddress != previous)
                                found.complete(ip.hostAddress)
                        }
                    })
                }
            }
        }
        return try {
            nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            withTimeoutOrNull(3000) { found.await() }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            null
        } finally {
            found.cancel()
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
    }
}

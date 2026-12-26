package com.voxel.root.core

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import androidx.compose.runtime.mutableStateListOf

/** Finds the headset's wireless debugging connect and pairing services on the LAN. */
class AdbDiscovery(context: Context) {

    data class Endpoint(val host: String, val port: Int, val pairing: Boolean) {
        override fun toString(): String = "$host:$port"
    }

    val endpoints = mutableStateListOf<Endpoint>()

    private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val listeners = ArrayList<NsdManager.DiscoveryListener>()
    private val lock = (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
        .createMulticastLock("voxel-root-mdns").apply {
            setReferenceCounted(false)
            acquire()
        }

    fun start() {
        discover("_adb-tls-connect._tcp.", false)
        discover("_adb-tls-pairing._tcp.", true)
    }

    private fun discover(type: String, pairing: Boolean) {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}

            override fun onServiceFound(service: NsdServiceInfo) {
                runCatching {
                    nsd.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = info.host?.hostAddress ?: return
                            endpoints.removeAll { it.pairing == pairing && it.host == host }
                            endpoints.add(Endpoint(host, info.port, pairing))
                        }
                    })
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                endpoints.removeAll { it.port == service.port }
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsd.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        runCatching {
            nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            listeners.add(listener)
        }
    }

    fun stop() {
        listeners.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
        listeners.clear()
        runCatching { if (lock.isHeld) lock.release() }
    }
}

// Made by dup3r

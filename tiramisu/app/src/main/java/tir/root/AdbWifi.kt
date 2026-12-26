package tir.am.root

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.provider.Settings
import tir.am.Tweaks
import java.util.concurrent.CopyOnWriteArrayList


object AdbWifi {

    const val PERM = "android.permission.WRITE_SECURE_SETTINGS"
    const val SERVICE_CONNECT = "_adb-tls-connect._tcp."
    const val SERVICE_PAIRING = "_adb-tls-pairing._tcp."

    data class Endpoint(val host: String, val port: Int, val pairing: Boolean) {
        override fun toString(): String = "$host:$port"
    }

    class Discovery(context: Context) {

        data class Update(val endpoints: List<Endpoint>, val done: Boolean)

        private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        private val endpoints = CopyOnWriteArrayList<Endpoint>()
        private val listeners = CopyOnWriteArrayList<(Update) -> Unit>()
        private var active = 0


        private val multicastLock = (context.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager)
            .createMulticastLock("tiramisu-mdns").apply {
                setReferenceCounted(false)
                acquire()
            }

        fun addListener(l: (Update) -> Unit) {
            listeners.add(l)
            l(Update(endpoints.toList(), active == 0))
        }

        fun removeListener(l: (Update) -> Unit) = listeners.remove(l)

        fun start() {
            discover(SERVICE_CONNECT)
            discover(SERVICE_PAIRING)
        }

        private fun push() = listeners.forEach { it(Update(endpoints.toList(), active == 0)) }

        private fun discover(type: String) {
            val pairing = type == SERVICE_PAIRING
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(t: String) {}
                override fun onStartDiscoveryFailed(t: String, e: Int) { finish() }
                override fun onDiscoveryStopped(t: String) {}
                override fun onStopDiscoveryFailed(t: String, e: Int) {}

                override fun onServiceFound(info: NsdServiceInfo) {
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, e: Int) {}
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = info.host?.hostAddress ?: return
                            val ep = Endpoint(host, info.port, pairing)
                            endpoints.removeAll { it.host == ep.host && it.pairing == ep.pairing }
                            endpoints.add(ep)
                            push()
                        }
                    })
                }

                override fun onServiceLost(info: NsdServiceInfo) {
                    endpoints.removeAll { it.port == info.port }
                    push()
                }

                fun finish() {
                    active--
                    push()
                }
            }


            try {
                nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
                active++
            } catch (_: Throwable) {

            }
        }

        fun stop() {

        }
    }

    fun hasWriteSecureSettings(context: Context): Boolean =
        context.checkSelfPermission(PERM) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED


    fun enableViaSettings(context: Context): Boolean = try {
        Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 1)
        true
    } catch (_: Throwable) {
        false
    }


    fun enableViaRoot(): Boolean =
        Tweaks.runAsRoot("settings put global adb_wifi_enabled 1")

    fun isEnabled(context: Context): Boolean = try {
        Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled") == 1
    } catch (_: Throwable) {
        false
    }
}

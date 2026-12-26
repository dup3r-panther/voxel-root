package com.voxel.root.core

import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Client for the q2 engine's root shell. After a successful exploit the engine
 * serves line-delimited root commands on 127.0.0.1:4444. The channel only
 * bootstraps the SukiSU stage; normal root calls go through plain `su`.
 */
object Q2Channel {
    private const val PORT = 4444
    private const val CONNECT_TIMEOUT_MS = 1200
    private const val QUIET_MS = 700

    fun alive(): Boolean {
        val out = exec("id", budgetMs = 4000) ?: return false
        return out.contains("uid=0")
    }

    fun exec(command: String, budgetMs: Int = 15000): String? {
        val socket = try {
            Socket().apply {
                tcpNoDelay = true
                connect(InetSocketAddress("127.0.0.1", PORT), CONNECT_TIMEOUT_MS)
                soTimeout = QUIET_MS
            }
        } catch (_: Exception) {
            return null
        }
        return socket.use { s ->
            try {
                val output = s.getOutputStream()
                output.write((command + "\n").toByteArray())
                output.flush()
                val input = s.getInputStream()
                val buffer = ByteArray(4096)
                val text = StringBuilder()
                val deadline = System.currentTimeMillis() + budgetMs
                while (System.currentTimeMillis() <= deadline) {
                    try {
                        val n = input.read(buffer)
                        if (n < 0) break
                        text.append(String(buffer, 0, n))
                    } catch (_: SocketTimeoutException) {
                        if (text.isNotEmpty()) break
                    }
                }
                text.toString()
            } catch (_: Exception) {
                null
            }
        }
    }
}

// Made by dup3r

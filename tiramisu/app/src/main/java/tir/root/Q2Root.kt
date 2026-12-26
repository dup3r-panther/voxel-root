package tir.am.root

import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Client for the q2 engine's root shell (upstream kugel): after a successful
 * exploit the engine serves line-delimited root commands on 127.0.0.1:4444.
 * Each connection forks an isolated uid=0 child, the command runs via
 * popen() and its stdout is streamed back; there is no framing, so a
 * response is read until the stream goes quiet.
 *
 * The channel is only used to bootstrap the SukiSU su stage; after that
 * every root call in the app goes through plain `su`. It stays as a fallback
 * for the window before the stage comes up (or if the kernel module path
 * failed and the stage fell back to its userspace su daemon).
 */
object Q2Root {

    const val PORT = 4444

    private const val CONNECT_TIMEOUT_MS = 1200
    private const val IDLE_MS = 700

    /** True when the root shell port answers with uid=0. */
    fun alive(): Boolean {
        val out = exec("id", budgetMs = 4000) ?: return false
        return out.contains("uid=0")
    }

    /**
     * Run one command as root through the shell port. Returns its stdout,
     * or null when the port is not answering (no root this boot).
     */
    fun exec(command: String, budgetMs: Int = 15000): String? {
        val socket = try {
            Socket().apply {
                tcpNoDelay = true
                connect(InetSocketAddress("127.0.0.1", PORT), CONNECT_TIMEOUT_MS)
                soTimeout = IDLE_MS
            }
        } catch (_: Exception) {
            return null
        }
        socket.use { s ->
            return try {
                val output = s.getOutputStream()
                output.write((command + "\n").toByteArray())
                output.flush()
                val input = s.getInputStream()
                val buffer = ByteArray(4096)
                val sb = StringBuilder()
                val deadline = System.currentTimeMillis() + budgetMs
                while (true) {
                    if (System.currentTimeMillis() > deadline) break
                    try {
                        val n = input.read(buffer)
                        if (n < 0) break
                        sb.append(String(buffer, 0, n))
                    } catch (_: SocketTimeoutException) {
                        if (sb.isNotEmpty()) break // stream went quiet: response done
                    }
                }
                sb.toString()
            } catch (_: Exception) {
                null
            }
        }
    }
}

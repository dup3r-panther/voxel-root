package tir.am.root

import android.content.Context
import android.util.Base64
import java.io.DataInputStream
import java.io.File
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec


object AdbClient {

    private const val A_CNXN = 0x434e584e.toInt()
    private const val A_AUTH = 0x41555448.toInt()
    private const val A_OPEN = 0x4f50454e.toInt()
    private const val A_OKAY = 0x4f4b4159.toInt()
    private const val A_CLSE = 0x434c5345.toInt()
    private const val A_WRTE = 0x57525445.toInt()

    private const val A_VERSION = 0x01000001
    private const val MAX_PAYLOAD = 256 * 1024
    private const val CONNECT_TIMEOUT_MS = 3000
    private const val IO_TIMEOUT_MS = 8000

    data class AuthException(val needKey: Boolean) : Exception()

    fun keyFile(context: Context): File = File(context.filesDir, "adbkey")
    fun pubFile(context: Context): File = File(context.filesDir, "adbkey.pub")

    fun ensureKey(context: Context): KeyPair {
        val kf = keyFile(context)
        val kfGen = KeyPairGenerator.getInstance("RSA")
        kfGen.initialize(2048)
        var pair = kfGen.generateKeyPair()
        if (kf.exists()) {
            try {
                val der = Base64.decode(kf.readText().trim(), Base64.DEFAULT)
                val priv = KeyFactory.getInstance("RSA")
                    .generatePrivate(PKCS8EncodedKeySpec(der)) as java.security.interfaces.RSAPrivateCrtKey
                val pub = KeyFactory.getInstance("RSA").generatePublic(
                    java.security.spec.RSAPublicKeySpec(priv.modulus, priv.publicExponent),
                )
                pair = KeyPair(pub, priv)
            } catch (_: Throwable) {

            }
        }
        pubFile(context).writeText(Base64.encodeToString(encodePub(pair), Base64.NO_WRAP))
        kf.writeText(Base64.encodeToString(pair.private.encoded, Base64.NO_WRAP))
        return pair
    }


    fun pubKeyLine(context: Context): String? {
        val f = pubFile(context)
        if (!f.exists()) return null
        return f.readText().trim() + " tiramisu\n"
    }


    private fun encodePub(pair: KeyPair): ByteArray {
        val pub = pair.public as RSAPublicKey
        val n = pub.modulus
        val bb = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(2048)
        val two32 = BigInteger.ONE.shiftLeft(32)
        val n0inv = n.negate().modInverse(two32).mod(two32).toInt()
        bb.putInt(n0inv)
        val nBytes = n.toByteArray()
        val nFixed = ByteArray(256)
        System.arraycopy(
            nBytes,
            if (nBytes.size > 256) nBytes.size - 256 else 0,
            nFixed,
            if (nBytes.size > 256) 0 else 256 - nBytes.size,
            if (nBytes.size > 256) 256 else nBytes.size,
        )
        bb.put(nFixed)
        val rr = BigInteger.ONE.shiftLeft(2 * 2048).mod(n)
        val rrBytes = rr.toByteArray()
        val rrFixed = ByteArray(256)
        System.arraycopy(
            rrBytes,
            if (rrBytes.size > 256) rrBytes.size - 256 else 0,
            rrFixed,
            if (rrBytes.size > 256) 0 else 256 - rrBytes.size,
            if (rrBytes.size > 256) 256 else rrBytes.size,
        )
        bb.put(rrFixed)
        bb.putInt(pub.publicExponent.toInt())
        return bb.array()
    }

    fun signToken(context: Context, token: ByteArray): ByteArray? {
        val kf = keyFile(context)
        if (!kf.exists()) return null
        return try {
            val der = Base64.decode(kf.readText().trim(), Base64.DEFAULT)
            val priv = KeyFactory.getInstance("RSA")
                .generatePrivate(PKCS8EncodedKeySpec(der))
            val sig = Signature.getInstance("SHA256withRSA")
            sig.initSign(priv)
            sig.update(token)
            sig.sign()
        } catch (_: Throwable) {
            null
        }
    }

    fun signTokenSha1(context: Context, token: ByteArray): ByteArray? {
        val kf = keyFile(context)
        if (!kf.exists()) return null
        return try {
            val der = Base64.decode(kf.readText().trim(), Base64.DEFAULT)
            val priv = KeyFactory.getInstance("RSA")
                .generatePrivate(PKCS8EncodedKeySpec(der))
            val sig = Signature.getInstance("SHA1withRSA")
            sig.initSign(priv)
            sig.update(token)
            sig.sign()
        } catch (_: Throwable) {
            null
        }
    }


    fun shell(
        context: Context,
        cmd: String,
        host: String = "127.0.0.1",
        port: Int = 5555,
        timeoutMs: Int = IO_TIMEOUT_MS,
    ): String {
        Socket().use { sock ->
            sock.tcpNoDelay = true
            sock.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            sock.soTimeout = timeoutMs
            val input = DataInputStream(sock.getInputStream().buffered())
            val out = sock.getOutputStream().buffered()

            writePacket(out, A_CNXN, A_VERSION, MAX_PAYLOAD, "host::\u0000".toByteArray())
            var localId = 1
            var remoteId = -1
            val response = StringBuilder()
            var closed = false

            while (!closed) {
                val (cmdId, arg0, arg1, data) = readPacket(input)
                when (cmdId) {
                    A_AUTH -> when (arg0) {
                        1 -> {
                            val sig = signToken(context, data)
                                ?: signTokenSha1(context, data)
                            if (sig != null) {
                                writePacket(out, A_AUTH, 2, 0, sig)
                            } else {
                                throw AuthException(true)
                            }
                        }
                        2 -> {

                            val line = pubKeyLine(context)
                                ?: throw AuthException(true)
                            writePacket(out, A_AUTH, 3, 0, (line).toByteArray())
                        }
                        else -> throw AuthException(true)
                    }
                    A_CNXN -> {

                        val open = "shell:$cmd\u0000".toByteArray()
                        writePacket(out, A_OPEN, localId, 0, open)
                    }
                    A_OKAY -> {
                        if (arg1 == localId) remoteId = arg0
                    }
                    A_WRTE -> {
                        if (arg1 == localId || remoteId == arg0) {
                            response.append(String(data))
                            writePacket(out, A_OKAY, localId, arg0, ByteArray(0))
                        }
                    }
                    A_CLSE -> {
                        closed = true
                    }
                    else -> {}
                }
            }
            return response.toString()
        }
    }

    private fun checksum(data: ByteArray): Int {
        var sum = 0L
        for (b in data) sum += (b.toInt() and 0xff)
        return (sum and 0xffffffffL).toInt()
    }

    private fun writePacket(out: java.io.OutputStream, cmd: Int, arg0: Int, arg1: Int, data: ByteArray) {
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(cmd)
        header.putInt(arg0)
        header.putInt(arg1)
        header.putInt(data.size)
        header.putInt(checksum(data))
        header.putInt(cmd.inv())
        out.write(header.array())
        out.write(data)
        out.flush()
    }

    private fun readPacket(input: DataInputStream): Packet {
        val header = ByteArray(24)
        input.readFully(header)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = bb.int
        val arg0 = bb.int
        val arg1 = bb.int
        val len = bb.int
        require(len in 0..MAX_PAYLOAD) { "bad adb packet length $len" }
        val data = ByteArray(len)
        if (len > 0) input.readFully(data)
        return Packet(cmd, arg0, arg1, data)
    }

    private data class Packet(val cmd: Int, val arg0: Int, val arg1: Int, val data: ByteArray)
}

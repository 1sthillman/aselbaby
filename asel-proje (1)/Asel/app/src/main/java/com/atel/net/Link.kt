package com.atel.net

import java.io.*
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class AuthException(m: String) : IOException(m)

sealed interface Msg {
    data class Beat(val level: Float, val crying: Boolean, val battery: Int, val charging: Boolean, val micSilent: Boolean) : Msg
    data class Cry(val prob: Float) : Msg
    data class Feedback(val cry: Boolean) : Msg
    data class LullabyCmd(val play: Boolean, val autoOnCry: Boolean, val volume: Float, val useCustom: Boolean) : Msg
    data class LullabyState(val playing: Boolean) : Msg
}

/** Karşılıklı doğrulanan, AES-256-GCM şifreli, sıra numaralı kanal. */
class SecureChannel private constructor(
    private val i: DataInputStream,
    private val o: DataOutputStream,
    session: ByteArray,
    private val dir: Int,
) {
    private val key = SecretKeySpec(session, "AES")
    private var sent = 0L
    private var got = 0L

    private fun crypt(mode: Int, d: Int, n: Long, data: ByteArray): ByteArray {
        val nonce = java.nio.ByteBuffer.allocate(12).put(d.toByte()).putLong(4, n).array()
        return Cipher.getInstance("AES/GCM/NoPadding").run { init(mode, key, GCMParameterSpec(128, nonce)); doFinal(data) }
    }

    @Synchronized
    fun send(m: Msg) {
        val plain = ByteArrayOutputStream()
        DataOutputStream(plain).run {
            when (m) {
                is Msg.Beat -> { writeByte(1); writeFloat(m.level); writeBoolean(m.crying); writeByte(m.battery); writeBoolean(m.charging); writeBoolean(m.micSilent) }
                is Msg.Cry -> { writeByte(2); writeFloat(m.prob) }
                is Msg.Feedback -> { writeByte(3); writeBoolean(m.cry) }
                is Msg.LullabyCmd -> { writeByte(4); writeBoolean(m.play); writeBoolean(m.autoOnCry); writeFloat(m.volume); writeBoolean(m.useCustom) }
                is Msg.LullabyState -> { writeByte(5); writeBoolean(m.playing) }
            }
        }
        val c = crypt(Cipher.ENCRYPT_MODE, dir, sent++, plain.toByteArray())
        o.writeShort(c.size); o.write(c); o.flush()
    }

    fun receive(): Msg {
        val len = i.readUnsignedShort()
        if (len !in 17..256) throw IOException("geçersiz çerçeve")
        val c = ByteArray(len).also { i.readFully(it) }
        val plain = try { crypt(Cipher.DECRYPT_MODE, 1 - dir, got++, c) }
        catch (e: java.security.GeneralSecurityException) { throw AuthException("doğrulanamadı") }
        return DataInputStream(plain.inputStream()).run {
            when (readByte().toInt()) {
                1 -> Msg.Beat(readFloat(), readBoolean(), readByte().toInt(), readBoolean(), readBoolean())
                2 -> Msg.Cry(readFloat())
                3 -> Msg.Feedback(readBoolean())
                4 -> Msg.LullabyCmd(readBoolean(), readBoolean(), readFloat(), readBoolean())
                5 -> Msg.LullabyState(readBoolean())
                else -> throw IOException("bilinmeyen mesaj")
            }
        }
    }

    @Synchronized
    fun sendBytes(data: ByteArray, offset: Int = 0, length: Int = data.size) {
        val slice = if (offset == 0 && length == data.size) data else data.copyOfRange(offset, offset + length)
        val c = crypt(Cipher.ENCRYPT_MODE, dir, sent++, slice)
        o.writeInt(c.size)
        o.write(c)
        o.flush()
    }

    fun receiveBytes(): ByteArray {
        val len = i.readInt()
        if (len !in 16..65536) throw IOException("geçersiz veri çerçevesi")
        val c = ByteArray(len).also { i.readFully(it) }
        return try {
            crypt(Cipher.DECRYPT_MODE, 1 - dir, got++, c)
        } catch (e: java.security.GeneralSecurityException) {
            throw AuthException("veri doğrulanamadı")
        }
    }

    companion object {
        const val PORT = 47474
        const val AUDIO_PORT = 47475
        const val SYNC_PORT = 47476
        const val SERVICE = "_atel._tcp."

        private fun mac(k: ByteArray, tag: Char, a: ByteArray, b: ByteArray) = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(k, "HmacSHA256")); update(tag.code.toByte()); update(a); doFinal(b)
        }
        private fun nonce() = ByteArray(16).also { SecureRandom().nextBytes(it) }
        private fun DataInputStream.take(n: Int) = ByteArray(n).also { readFully(it) }

        /** server = bebek telefonu. */
        fun open(input: InputStream, output: OutputStream, key: ByteArray, server: Boolean): SecureChannel {
            val i = DataInputStream(input)
            val o = DataOutputStream(output)
            val s: ByteArray
            val c: ByteArray
            if (server) {
                s = nonce(); o.write(s); o.flush()
                c = i.take(16)
                if (!MessageDigest.isEqual(i.take(32), mac(key, 'C', s, c))) throw AuthException("kod yanlış")
                o.write(mac(key, 'S', c, s)); o.flush()
            } else {
                s = i.take(16); c = nonce()
                o.write(c); o.write(mac(key, 'C', s, c)); o.flush()
                val proof = try { i.take(32) } catch (e: EOFException) { throw AuthException("kod yanlış") }
                if (!MessageDigest.isEqual(proof, mac(key, 'S', c, s))) throw AuthException("kod yanlış")
            }
            return SecureChannel(i, o, mac(key, 'K', s, c), if (server) 0 else 1)
        }
    }
}

/** Global connection & sync singleton */
object Link {
    @Volatile private var channel: SecureChannel? = null
    @Volatile var peerHost: String? = null
        private set
    @Volatile private var pairingKey: ByteArray? = null

    fun isConnected(): Boolean = channel != null

    fun setChannel(ch: SecureChannel?, host: String? = null, key: ByteArray? = null) {
        channel = ch
        if (ch != null) {
            peerHost = host
            pairingKey = key
        } else {
            peerHost = null
            pairingKey = null
        }
    }

    fun send(msg: Msg) {
        channel?.send(msg) ?: throw IOException("Not connected")
    }

    fun sendLullabyCommand(play: Boolean, autoOnCry: Boolean, volume: Float, useCustom: Boolean): Boolean {
        val ch = channel ?: return false
        return runCatching {
            ch.send(Msg.LullabyCmd(play, autoOnCry, volume, useCustom))
            true
        }.getOrDefault(false)
    }

    fun openAudioStream(): Pair<Socket, SecureChannel>? {
        val host = peerHost ?: return null
        val key = pairingKey ?: return null
        val socket = Socket()
        return try {
            socket.connect(InetSocketAddress(host, SecureChannel.AUDIO_PORT), 4000)
            socket.soTimeout = 5000
            val ch = SecureChannel.open(socket.getInputStream(), socket.getOutputStream(), key, server = false)
            socket to ch
        } catch (e: Exception) {
            runCatching { socket.close() }
            null
        }
    }

    /**
     * Özel ses / ninni dosyasını bebek telefonuna şifreli olarak senkronize eder.
     */
    fun pushLullabyFile(file: File, displayName: String): Boolean {
        val host = peerHost ?: return false
        val key = pairingKey ?: return false
        if (!file.exists() || file.length() <= 0L || file.length() > 15L * 1024L * 1024L) return false

        val socket = Socket()
        return try {
            socket.connect(InetSocketAddress(host, SecureChannel.SYNC_PORT), 5000)
            socket.soTimeout = 10_000
            val ch = SecureChannel.open(socket.getInputStream(), socket.getOutputStream(), key, server = false)

            // 1. Metadata packet: displayName + fileSize
            val metaOut = ByteArrayOutputStream()
            DataOutputStream(metaOut).use {
                it.writeUTF(displayName.take(120))
                it.writeLong(file.length())
            }
            ch.sendBytes(metaOut.toByteArray())

            // 2. File chunks (8 KB each)
            val buf = ByteArray(8192)
            FileInputStream(file).use { fis ->
                while (true) {
                    val read = fis.read(buf)
                    if (read <= 0) break
                    ch.sendBytes(buf, 0, read)
                }
            }
            // 3. EOF marker (empty byte array)
            ch.sendBytes(ByteArray(0))

            // 4. Ack
            val ack = String(ch.receiveBytes(), Charsets.UTF_8)
            ack == "OK"
        } catch (e: Exception) {
            false
        } finally {
            runCatching { socket.close() }
        }
    }
}

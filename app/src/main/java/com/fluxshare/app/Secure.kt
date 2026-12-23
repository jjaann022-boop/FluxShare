package com.fluxshare.app

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

const val CHUNK = 256 * 1024
private const val MAX_FRAME = CHUNK + 1024

private fun DataOutputStream.writeBlock(b: ByteArray) {
    writeInt(b.size)
    write(b)
    flush()
}

private fun DataInputStream.readBlock(): ByteArray {
    val n = readInt()
    if (n < 0 || n > MAX_FRAME) throw IOException("bad frame")
    return ByteArray(n).also { readFully(it) }
}

private fun sha256(vararg parts: ByteArray): ByteArray {
    val md = MessageDigest.getInstance("SHA-256")
    parts.forEach { md.update(it) }
    return md.digest()
}

/**
 * Encrypted channel: ephemeral ECDH (P-256) + AES-256-GCM.
 * The sender commits to its key before seeing the receiver's key, so the
 * 6-digit code both users compare cannot be forced to match by a middleman.
 */
class SecureChannel private constructor(
    private val input: DataInputStream,
    private val output: DataOutputStream,
    private val sendKey: SecretKeySpec,
    private val recvKey: SecretKeySpec,
    val code: String,
) {
    private var sendCount = 0L
    private var recvCount = 0L

    private fun crypt(mode: Int, key: SecretKeySpec, n: Long, data: ByteArray, len: Int): ByteArray {
        val iv = ByteBuffer.allocate(12).putInt(0).putLong(n).array()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(mode, key, GCMParameterSpec(128, iv))
        return c.doFinal(data, 0, len)
    }

    fun send(data: ByteArray, len: Int = data.size) {
        output.writeBlock(crypt(Cipher.ENCRYPT_MODE, sendKey, sendCount++, data, len))
    }

    fun receive(): ByteArray {
        val block = input.readBlock()
        return crypt(Cipher.DECRYPT_MODE, recvKey, recvCount++, block, block.size)
    }

    companion object {
        private fun newPair(): KeyPair = KeyPairGenerator.getInstance("EC")
            .apply { initialize(ECGenParameterSpec("secp256r1")) }
            .generateKeyPair()

        private fun parse(b: ByteArray): PublicKey =
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(b))

        fun asSender(input: DataInputStream, output: DataOutputStream): SecureChannel {
            val pair = newPair()
            val mine = pair.public.encoded
            output.writeBlock(sha256(mine))
            val theirs = input.readBlock()
            output.writeBlock(mine)
            return build(input, output, pair, theirs, mine, theirs, true)
        }

        fun asReceiver(input: DataInputStream, output: DataOutputStream): SecureChannel {
            val pair = newPair()
            val mine = pair.public.encoded
            val commitment = input.readBlock()
            output.writeBlock(mine)
            val theirs = input.readBlock()
            if (!MessageDigest.isEqual(commitment, sha256(theirs))) throw IOException("key mismatch")
            return build(input, output, pair, theirs, theirs, mine, false)
        }

        private fun build(
            input: DataInputStream, output: DataOutputStream, pair: KeyPair,
            theirs: ByteArray, senderPub: ByteArray, receiverPub: ByteArray, sender: Boolean,
        ): SecureChannel {
            val secret = KeyAgreement.getInstance("ECDH").run {
                init(pair.private)
                doPhase(parse(theirs), true)
                generateSecret()
            }
            val master = sha256(secret, senderPub, receiverPub)
            fun derive(label: String) = Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(master, "HmacSHA256"))
                doFinal(label.toByteArray())
            }
            val toReceiver = SecretKeySpec(derive("s2r"), "AES")
            val toSender = SecretKeySpec(derive("r2s"), "AES")
            val number = (ByteBuffer.wrap(derive("code")).int.toLong() and 0xffffffffL) % 1_000_000
            return SecureChannel(
                input, output,
                if (sender) toReceiver else toSender,
                if (sender) toSender else toReceiver,
                number.toString().padStart(6, '0'),
            )
        }
    }
}

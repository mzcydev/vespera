package com.vespera.control.auth

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.springframework.stereotype.Service
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.imageio.ImageIO

/** TOTP codes for authenticator apps (RFC 6238) plus recovery codes. */
@Service
class TotpService {
	private val random = SecureRandom()
	private val base32Chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

	fun generateSecret(): String {
		val bytes = ByteArray(20).also { random.nextBytes(it) }
		return base32Encode(bytes)
	}

	fun otpauthUrl(username: String, secret: String, issuer: String = "Vespera"): String {
		val label = URLEncoder.encode("$issuer:$username", "UTF-8").replace("+", "%20")
		return "otpauth://totp/$label?secret=$secret&issuer=$issuer&algorithm=SHA1&digits=6&period=30"
	}

	/** Checks a 6-digit code for the current time step, with one step of clock drift. */
	fun verify(secret: String, code: String, nowSeconds: Long = System.currentTimeMillis() / 1000): Boolean {
		val clean = code.trim().replace(" ", "")
		if (clean.length != 6 || clean.any { !it.isDigit() }) return false
		val step = nowSeconds / 30
		for (offset in -1L..1L) {
			if (constantEquals(codeAt(secret, step + offset), clean)) return true
		}
		return false
	}

	fun codeAt(secret: String, step: Long): String {
		val key = base32Decode(secret)
		val msg = ByteArray(8)
		var value = step
		for (i in 7 downTo 0) {
			msg[i] = (value and 0xff).toByte()
			value = value ushr 8
		}
		val mac = Mac.getInstance("HmacSHA1")
		mac.init(SecretKeySpec(key, "HmacSHA1"))
		val hash = mac.doFinal(msg)
		val offset = hash[hash.size - 1].toInt() and 0x0f
		val binary = ((hash[offset].toInt() and 0x7f) shl 24) or
			((hash[offset + 1].toInt() and 0xff) shl 16) or
			((hash[offset + 2].toInt() and 0xff) shl 8) or
			(hash[offset + 3].toInt() and 0xff)
		return (binary % 1_000_000).toString().padStart(6, '0')
	}

	/** Draws a QR code PNG for an otpauth:// link. */
	fun qrPng(text: String, size: Int = 512): ByteArray {
		val hints = mapOf(
			EncodeHintType.MARGIN to 1,
			EncodeHintType.CHARACTER_SET to "UTF-8",
		)
		val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
		val image = BufferedImage(matrix.width, matrix.height, BufferedImage.TYPE_INT_RGB)
		for (y in 0 until matrix.height) {
			for (x in 0 until matrix.width) {
				image.setRGB(x, y, if (matrix[x, y]) 0x000000 else 0xFFFFFF)
			}
		}
		val out = ByteArrayOutputStream()
		ImageIO.write(image, "png", out)
		return out.toByteArray()
	}

	fun generateRecoveryCodes(count: Int = 8): List<String> {
		val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
		return (0 until count).map {
			val raw = (0 until 8).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
			raw.substring(0, 4) + "-" + raw.substring(4)
		}
	}

	fun hashRecoveryCode(code: String): String {
		val normalized = code.uppercase().replace("-", "").replace(" ", "")
		val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
		return digest.joinToString("") { "%02x".format(it) }
	}

	private fun constantEquals(a: String, b: String): Boolean =
		MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

	private fun base32Encode(data: ByteArray): String {
		val out = StringBuilder()
		var buffer = 0
		var bitsLeft = 0
		for (b in data) {
			buffer = (buffer shl 8) or (b.toInt() and 0xff)
			bitsLeft += 8
			while (bitsLeft >= 5) {
				out.append(base32Chars[(buffer shr (bitsLeft - 5)) and 0x1f])
				bitsLeft -= 5
			}
		}
		if (bitsLeft > 0) out.append(base32Chars[(buffer shl (5 - bitsLeft)) and 0x1f])
		return out.toString()
	}

	private fun base32Decode(input: String): ByteArray {
		val clean = input.uppercase().replace(" ", "").replace("=", "")
		val out = java.io.ByteArrayOutputStream()
		var buffer = 0
		var bitsLeft = 0
		for (ch in clean) {
			val value = base32Chars.indexOf(ch)
			if (value < 0) continue
			buffer = (buffer shl 5) or value
			bitsLeft += 5
			if (bitsLeft >= 8) {
				out.write((buffer shr (bitsLeft - 8)) and 0xff)
				bitsLeft -= 8
			}
		}
		return out.toByteArray()
	}
}

package com.vespera.control.api

import com.vespera.control.auth.AUTH_COOKIE
import com.vespera.control.auth.JwtService
import com.vespera.control.auth.TotpService
import com.vespera.control.auth.User
import com.vespera.control.auth.UserRepository
import com.vespera.control.model.AuthSession
import com.vespera.control.repository.AuthSessionRepository
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.CacheControl
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseCookie
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.time.Duration
import java.time.Instant
import java.util.UUID

data class RegisterAuthRequest(
	@field:jakarta.validation.constraints.NotBlank val username: String,
	@field:jakarta.validation.constraints.Size(min = 8, message = "password must have at least 8 characters")
	val password: String,
)

data class LoginAuthRequest(
	@field:jakarta.validation.constraints.NotBlank val username: String,
	@field:jakarta.validation.constraints.NotBlank val password: String,
	/** 6-digit authenticator code or a recovery code, when 2FA is on. */
	val code: String? = null,
)

data class AuthResponse(
	val token: String? = null,
	val tokenType: String = "Bearer",
	val expiresAt: Instant? = null,
	val userId: String? = null,
	val username: String? = null,
	/** True when the password was right but a 2FA code is needed. */
	val twoFactorRequired: Boolean = false,
)

data class SessionDto(
	val id: String,
	val device: String,
	val ip: String?,
	val createdAt: Instant,
	val lastSeenAt: Instant,
	val current: Boolean,
)

data class TwoFactorStatusResponse(val enabled: Boolean)
data class TwoFactorSetupResponse(val secret: String, val otpauthUrl: String)
data class TwoFactorCodeRequest(@field:jakarta.validation.constraints.NotBlank val code: String)
data class TwoFactorEnableResponse(val recoveryCodes: List<String>)

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(
	private val users: UserRepository,
	private val passwordEncoder: PasswordEncoder,
	private val jwtService: JwtService,
	private val sessions: AuthSessionRepository,
	private val totp: TotpService,
	@Value("\${vespera.auth.cookie-secure:true}") private val cookieSecure: Boolean,
) {
	/** Vespera has one owner account. This only works while no user exists yet. */
	@PostMapping("/register")
	fun register(
		@Valid @RequestBody req: RegisterAuthRequest,
		request: HttpServletRequest,
	): ResponseEntity<AuthResponse> {
		if (users.count() > 0) {
			throw ResponseStatusException(HttpStatus.CONFLICT, "Owner account already exists")
		}
		val username = req.username.trim()
		val hash = passwordEncoder.encode(req.password)
			?: throw IllegalStateException("Password hashing failed")
		val saved = users.save(User(username = username, passwordHash = hash))
		val issued = startSession(saved, request)
		return ResponseEntity.status(HttpStatus.CREATED)
			.header(HttpHeaders.SET_COOKIE, issued.second.toString())
			.body(issued.first)
	}

	@PostMapping("/login")
	fun login(
		@Valid @RequestBody req: LoginAuthRequest,
		request: HttpServletRequest,
	): ResponseEntity<AuthResponse> {
		val user = users.findByUsername(req.username.trim())
		val hash = user?.passwordHash
		if (user == null || hash == null || !passwordEncoder.matches(req.password, hash)) {
			throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password")
		}
		var current = user
		if (user.totpEnabled) {
			val code = req.code?.trim().orEmpty()
			if (code.isEmpty()) {
				return ResponseEntity.ok(
					AuthResponse(
						userId = user.id,
						username = user.username,
						twoFactorRequired = true,
					)
				)
			}
			val checked = consumeSecondFactor(user, code)
			if (!checked.first) {
				throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid authentication code")
			}
			current = checked.second
		}
		val issued = startSession(current, request)
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, issued.second.toString())
			.body(issued.first)
	}

	/** Clears the login cookie and removes this device session. */
	@PostMapping("/logout")
	fun logout(request: HttpServletRequest): ResponseEntity<Void> {
		val sid = request.getAttribute("vespera.sessionId") as? String
		if (sid != null) sessions.deleteById(sid)
		return ResponseEntity.noContent()
			.header(HttpHeaders.SET_COOKIE, authCookie("", 0).toString())
			.build()
	}

	@GetMapping("/me")
	fun me(authentication: Authentication): Map<String, String?> {
		val user = users.findByUsername(authentication.name)
			?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found")
		return mapOf("id" to user.id, "username" to user.username)
	}

	/* ---------- connected devices ---------- */

	@GetMapping("/sessions")
	fun sessions(authentication: Authentication, request: HttpServletRequest): List<SessionDto> {
		val currentSid = request.getAttribute("vespera.sessionId") as? String
		return sessions.findByUsernameOrderByLastSeenAtDesc(authentication.name).map { s ->
			SessionDto(
				id = s.id,
				device = s.device,
				ip = s.ip,
				createdAt = s.createdAt,
				lastSeenAt = s.lastSeenAt,
				current = s.id == currentSid,
			)
		}
	}

	/** Logs out one device. If it is this device, the cookie is cleared too. */
	@DeleteMapping("/sessions/{id}")
	fun deleteSession(
		@PathVariable id: String,
		authentication: Authentication,
		request: HttpServletRequest,
	): ResponseEntity<Void> {
		val session = sessions.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Device session not found")
		}
		if (session.username != authentication.name) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Device session not found")
		}
		sessions.deleteById(id)
		val currentSid = request.getAttribute("vespera.sessionId") as? String
		val response = if (id == currentSid) {
			ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, authCookie("", 0).toString())
		} else {
			ResponseEntity.noContent()
		}
		return response.build()
	}

	/* ---------- two-factor authentication (authenticator app) ---------- */

	@GetMapping("/2fa/status")
	fun twoFactorStatus(authentication: Authentication): TwoFactorStatusResponse {
		val user = requireUser(authentication)
		return TwoFactorStatusResponse(enabled = user.totpEnabled)
	}

	@PostMapping("/2fa/setup")
	fun twoFactorSetup(authentication: Authentication): TwoFactorSetupResponse {
		val user = requireUser(authentication)
		if (user.totpEnabled) {
			throw ResponseStatusException(HttpStatus.CONFLICT, "2FA is already on")
		}
		val secret = totp.generateSecret()
		users.save(user.copy(totpPendingSecret = secret))
		return TwoFactorSetupResponse(
			secret = secret,
			otpauthUrl = totp.otpauthUrl(user.username, secret),
		)
	}

	/** QR code PNG for the pending 2FA setup link (scan with an authenticator app). */
	@GetMapping("/2fa/qr")
	fun twoFactorQr(authentication: Authentication): ResponseEntity<ByteArray> {
		val user = requireUser(authentication)
		if (user.totpEnabled) {
			throw ResponseStatusException(HttpStatus.CONFLICT, "2FA is already on")
		}
		val secret = user.totpPendingSecret
			?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Start 2FA setup first")
		val png = totp.qrPng(totp.otpauthUrl(user.username, secret))
		return ResponseEntity.ok()
			.contentType(MediaType.IMAGE_PNG)
			.cacheControl(CacheControl.noStore())
			.body(png)
	}

	@PostMapping("/2fa/enable")
	fun twoFactorEnable(
		@Valid @RequestBody req: TwoFactorCodeRequest,
		authentication: Authentication,
	): TwoFactorEnableResponse {
		val user = requireUser(authentication)
		if (user.totpEnabled) {
			throw ResponseStatusException(HttpStatus.CONFLICT, "2FA is already on")
		}
		val secret = user.totpPendingSecret
			?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Start 2FA setup first")
		if (!totp.verify(secret, req.code)) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid authentication code")
		}
		val codes = totp.generateRecoveryCodes()
		users.save(
			user.copy(
				totpSecret = secret,
				totpEnabled = true,
				totpPendingSecret = null,
				recoveryCodeHashes = codes.map { totp.hashRecoveryCode(it) },
			)
		)
		return TwoFactorEnableResponse(recoveryCodes = codes)
	}

	@PostMapping("/2fa/disable")
	fun twoFactorDisable(
		@Valid @RequestBody req: TwoFactorCodeRequest,
		authentication: Authentication,
	): ResponseEntity<Void> {
		val user = requireUser(authentication)
		if (!user.totpEnabled) {
			throw ResponseStatusException(HttpStatus.CONFLICT, "2FA is not on")
		}
		val secret = user.totpSecret
			?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "2FA is not set up")
		if (!totp.verify(secret, req.code)) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid authentication code")
		}
		users.save(
			user.copy(
				totpSecret = null,
				totpEnabled = false,
				totpPendingSecret = null,
				recoveryCodeHashes = emptyList(),
			)
		)
		return ResponseEntity.noContent().build()
	}

	/* ---------- helpers ---------- */

	private fun requireUser(authentication: Authentication): User =
		users.findByUsername(authentication.name)
			?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found")

	/** Checks a TOTP code or a recovery code. A used recovery code is removed. */
	private fun consumeSecondFactor(user: User, code: String): Pair<Boolean, User> {
		val secret = user.totpSecret
		if (secret != null && totp.verify(secret, code)) return true to user
		val hash = totp.hashRecoveryCode(code)
		if (user.recoveryCodeHashes.contains(hash)) {
			val updated = users.save(user.copy(recoveryCodeHashes = user.recoveryCodeHashes - hash))
			return true to updated
		}
		return false to user
	}

	private fun startSession(user: User, request: HttpServletRequest): Pair<AuthResponse, ResponseCookie> {
		val sid = UUID.randomUUID().toString()
		val userAgent = request.getHeader("User-Agent")
		val forwarded = request.getHeader("X-Forwarded-For")?.split(",")?.firstOrNull()?.trim()
		val ip = forwarded?.takeIf { it.isNotBlank() } ?: request.remoteAddr
		val now = Instant.now()
		sessions.save(
			AuthSession(
				id = sid,
				username = user.username,
				device = describeDevice(userAgent),
				userAgent = userAgent?.take(300),
				ip = ip,
				createdAt = now,
				lastSeenAt = now,
			)
		)
		val issued = jwtService.issue(user.username, sid)
		val maxAge = Duration.between(Instant.now(), issued.expiresAt).seconds.coerceAtLeast(0)
		val body = AuthResponse(
			token = issued.token,
			expiresAt = issued.expiresAt,
			userId = user.id,
			username = user.username,
		)
		return body to authCookie(issued.token, maxAge)
	}

	private fun describeDevice(userAgent: String?): String {
		if (userAgent.isNullOrBlank()) return "Unknown device"
		if (userAgent.contains("okhttp", ignoreCase = true)) return "Vespera Android app"
		val os = when {
			userAgent.contains("Android", ignoreCase = true) -> "Android"
			userAgent.contains("iPhone", ignoreCase = true) || userAgent.contains("iPad", ignoreCase = true) -> "iOS"
			userAgent.contains("Windows", ignoreCase = true) -> "Windows"
			userAgent.contains("Macintosh", ignoreCase = true) || userAgent.contains("Mac OS", ignoreCase = true) -> "macOS"
			userAgent.contains("Linux", ignoreCase = true) -> "Linux"
			else -> "Device"
		}
		val browser = when {
			userAgent.contains("Edg/", ignoreCase = true) -> "Edge"
			userAgent.contains("Chrome/", ignoreCase = true) -> "Chrome"
			userAgent.contains("Firefox/", ignoreCase = true) -> "Firefox"
			userAgent.contains("Safari/", ignoreCase = true) -> "Safari"
			else -> null
		}
		return if (browser != null) "$browser on $os" else os
	}

	private fun authCookie(token: String, maxAgeSeconds: Long): ResponseCookie =
		ResponseCookie.from(AUTH_COOKIE, token)
			.httpOnly(true)
			.secure(cookieSecure)
			.sameSite("Lax")
			.path("/")
			.maxAge(maxAgeSeconds)
			.build()
}

package com.vespera.control.auth

import com.vespera.control.repository.AuthSessionRepository
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.time.Duration
import java.time.Instant

@Component
class JwtAuthFilter(
	private val jwtService: JwtService,
	private val sessions: AuthSessionRepository,
) : OncePerRequestFilter() {
	override fun doFilterInternal(
		request: HttpServletRequest,
		response: HttpServletResponse,
		filterChain: FilterChain,
	) {
		val header = request.getHeader("Authorization")
		var token: String? = if (header != null && header.startsWith("Bearer ")) {
			header.removePrefix("Bearer ").trim()
		} else {
			null
		}
		// Also accept the login cookie set by /api/v1/auth/login.
		if (token.isNullOrBlank()) {
			token = request.cookies?.firstOrNull { it.name == AUTH_COOKIE }?.value
		}
		if (!token.isNullOrBlank() && SecurityContextHolder.getContext().authentication == null) {
			val claims = jwtService.verifyClaims(token)
			val sid = claims?.sessionId
			if (claims != null && sid != null) {
				val session = sessions.findById(sid).orElse(null)
				if (session != null && session.username == claims.username) {
					val now = Instant.now()
					if (Duration.between(session.lastSeenAt, now).seconds >= 60) {
						sessions.save(session.copy(lastSeenAt = now))
					}
					request.setAttribute("vespera.sessionId", sid)
					val auth = UsernamePasswordAuthenticationToken(
						claims.username,
						null,
						listOf(SimpleGrantedAuthority("ROLE_OWNER")),
					)
					SecurityContextHolder.getContext().authentication = auth
				}
			}
		}
		filterChain.doFilter(request, response)
	}
}

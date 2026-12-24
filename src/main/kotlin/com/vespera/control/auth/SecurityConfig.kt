package com.vespera.control.auth

import jakarta.servlet.DispatcherType
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
class SecurityConfig(private val jwtAuthFilter: JwtAuthFilter) {
	@Bean
	fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

	/** The web app runs on vespera.mzcy.dev and web-vespera.mzcy.dev and calls the API on api-vespera.mzcy.dev. */
	@Bean
	fun corsConfigurationSource(): CorsConfigurationSource {
		val config = CorsConfiguration()
		config.allowedOrigins = listOf("https://vespera.mzcy.dev", "https://web-vespera.mzcy.dev")
		config.allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
		config.allowedHeaders = listOf("Authorization", "Content-Type", "Accept")
		config.allowCredentials = true
		config.maxAge = 3600
		val source = UrlBasedCorsConfigurationSource()
		source.registerCorsConfiguration("/**", config)
		return source
	}

	@Bean
	fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
		http.csrf { it.disable() }
		http.cors { }
		http.httpBasic { it.disable() }
		http.formLogin { it.disable() }
		http.sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
		http.exceptionHandling {
			it.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
		}
		http.authorizeHttpRequests { auth ->
			auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
			auth.requestMatchers("/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/logout", "/actuator/health", "/error").permitAll()
			auth.requestMatchers(org.springframework.http.HttpMethod.GET, "/api/v1/share/**").permitAll()
			auth.anyRequest().authenticated()
		}
		http.addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter::class.java)
		return http.build()
	}
}

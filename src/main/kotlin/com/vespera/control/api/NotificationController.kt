package com.vespera.control.api

import com.vespera.control.model.DeviceToken
import com.vespera.control.model.Notification
import com.vespera.control.repository.DeviceTokenRepository
import com.vespera.control.repository.NotificationRepository
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController(
	private val notifications: NotificationRepository,
	private val devices: DeviceTokenRepository,
) {
	@GetMapping
	fun list(@RequestParam(required = false) unread: Boolean?): List<Notification> =
		if (unread == true) notifications.findByReadFalseOrderByCreatedAtDesc() else notifications.findAll()

	@PatchMapping("/{id}/read")
	fun markRead(@PathVariable id: String): Notification {
		val existing = notifications.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found")
		}
		return notifications.save(existing.copy(read = true))
	}

	/** Registers or refreshes a phone push token for check-in notifications. */
	@PostMapping("/devices")
	fun registerDevice(@Valid @RequestBody req: RegisterDeviceRequest): DeviceToken {
		val existing = devices.findByToken(req.token)
		if (existing != null) {
			if (existing.platform == req.platform) return existing
			return devices.save(existing.copy(platform = req.platform))
		}
		return devices.save(DeviceToken(token = req.token, platform = req.platform))
	}

	@DeleteMapping("/devices")
	fun unregisterDevice(@RequestParam token: String): ResponseEntity<Void> {
		devices.deleteByToken(token)
		return ResponseEntity.noContent().build()
	}
}

package com.vespera.control

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableScheduling
class VesperaApplication

fun main(args: Array<String>) {
	runApplication<VesperaApplication>(*args)
}

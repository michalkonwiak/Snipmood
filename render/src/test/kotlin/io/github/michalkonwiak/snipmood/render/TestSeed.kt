package io.github.michalkonwiak.snipmood.render

import kotlin.random.Random

object TestSeed {
	val value: Long = when (val property = System.getProperty("snipmood.seed")) {
		null, "" -> 20261121L
		"random" -> Random.nextLong()
		else -> property.toLong()
	}
}

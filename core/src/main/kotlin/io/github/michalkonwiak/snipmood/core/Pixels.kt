package io.github.michalkonwiak.snipmood.core

/** Helpers over ARGB pixel arrays, shared by the pixel locators. */
object Pixels {
	/** The most common color, bucketed by the top four bits of each channel and averaged within the bucket. */
	fun pageColor(argb: IntArray): Int {
		val counts = HashMap<Int, LongArray>()
		for (i in argb.indices step 7) {
			val p = argb[i]
			val key = (p shr 20 and 0xF shl 8) or (p shr 12 and 0xF shl 4) or (p shr 4 and 0xF)
			val sums = counts.getOrPut(key) { LongArray(4) }
			sums[0]++
			sums[1] += (p shr 16 and 0xFF).toLong()
			sums[2] += (p shr 8 and 0xFF).toLong()
			sums[3] += (p and 0xFF).toLong()
		}
		val s = counts.values.maxBy { it[0] }
		return (0xFF shl 24) or ((s[1] / s[0]).toInt() shl 16) or ((s[2] / s[0]).toInt() shl 8) or (s[3] / s[0]).toInt()
	}
}

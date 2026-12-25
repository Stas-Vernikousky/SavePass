package com.example.savepass.core.version

/**
 * Pure semantic-ish version utilities for the in-app updater.
 * Handles tags like "v1.2.0", "1.2", "1.2.3-beta" (pre-release suffix ignored).
 */
object VersionCompat {

    /** "v1.2.0" -> [1, 2, 0]; non-numeric segments become 0. */
    fun parse(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").takeWhile { it.isDigit() || it == '.' }
        val parts = cleaned.split('.').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return listOf(0)
        return parts.map { part -> part.toIntOrNull() ?: 0 }
    }

    /** True when [remote] is strictly newer than [current]. */
    fun isNewer(remote: String, current: String): Boolean {
        val remoteParts = parse(remote)
        val currentParts = parse(current)
        for (index in 0 until maxOf(remoteParts.size, currentParts.size)) {
            val remotePart = remoteParts.getOrElse(index) { 0 }
            val currentPart = currentParts.getOrElse(index) { 0 }
            if (remotePart != currentPart) return remotePart > currentPart
        }
        return false
    }
}

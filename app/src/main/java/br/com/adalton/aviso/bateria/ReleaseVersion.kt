package br.com.adalton.aviso.bateria

import java.io.IOException
import java.math.BigInteger

internal data class PublishedRelease(
    val tagName: String,
    val versionName: String,
    val downloadUrl: String,
    val sha256: String
)

internal object ReleaseVersion {
    private val versionPattern = Regex("^v?(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$")
    private val comparableVersionPattern =
        Regex("^v?(0|[1-9][0-9]*)(?:\\.(0|[1-9][0-9]*)){0,2}$")

    fun normalize(value: String): String {
        val match = versionPattern.matchEntire(value)
            ?: throw IOException("Versão inválida no GitHub Release: $value")
        return match.groupValues.drop(1).joinToString(".")
    }

    fun compare(left: String, right: String): Int {
        val leftParts = comparableParts(left)
        val rightParts = comparableParts(right)
        for (index in 0..2) {
            val comparison = leftParts[index].compareTo(rightParts[index])
            if (comparison != 0) return comparison
        }
        return 0
    }

    private fun comparableParts(value: String): List<BigInteger> {
        if (!comparableVersionPattern.matches(value)) {
            throw IOException("Versão inválida para comparação: $value")
        }
        val components = value.removePrefix("v")
            .split('.')
            .map(::BigInteger)
            .toMutableList()
        while (components.size < 3) components.add(BigInteger.ZERO)
        return components
    }
}

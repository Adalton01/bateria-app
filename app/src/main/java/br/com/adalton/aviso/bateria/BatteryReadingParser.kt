package br.com.adalton.aviso.bateria

object BatteryReadingParser {
    fun parse(
        level: Int,
        scale: Int,
        pluggedExtra: Int,
        temperatureTenthsCelsius: Int? = null,
        voltageMillivolts: Int? = null,
        technology: String? = null,
        status: Int? = null
    ): BatterySnapshot? {
        if (level < 0 || scale <= 0) return null
        val percentage = level.toLong() * 100 / scale
        if (percentage !in 0L..100L) return null
        return BatterySnapshot(
            percentage = percentage.toInt(),
            plugged = pluggedExtra != 0,
            temperatureTenthsCelsius = temperatureTenthsCelsius,
            voltageMillivolts = voltageMillivolts,
            technology = technology,
            status = status
        )
    }
}

package br.com.adalton.aviso.bateria

object BatteryGaugeColors {
    const val GREEN = 0xFF4CAF50.toInt()
    const val ORANGE = 0xFFFF9800.toInt()
    const val RED = 0xFFD32F2F.toInt()
    const val CRITICAL_RED = 0xFFB71C1C.toInt()

    fun colorForPercentage(percentage: Int): Int = when {
        percentage == 0 -> CRITICAL_RED
        percentage in 1..29 -> RED
        percentage in 30..59 -> ORANGE
        percentage in 60..100 -> GREEN
        else -> CRITICAL_RED
    }
}

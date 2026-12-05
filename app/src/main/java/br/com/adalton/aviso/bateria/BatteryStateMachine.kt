package br.com.adalton.aviso.bateria

data class BatterySnapshot(
    val percentage: Int,
    val plugged: Boolean,
    val temperatureTenthsCelsius: Int? = null,
    val voltageMillivolts: Int? = null,
    val technology: String? = null,
    val status: Int? = null
) {
    val temperatureCelsius: Float?
        get() = temperatureTenthsCelsius
            ?.takeIf { it in -500..1500 }
            ?.div(10f)

    val voltageVolts: Float?
        get() = voltageMillivolts?.takeIf { it > 0 }?.div(1000f)

    val batteryTechnology: String?
        get() = technology?.trim()?.takeIf(String::isNotEmpty)
}

data class BatteryState(
    val initialized: Boolean = false,
    val lastPlugged: Boolean = false,
    val lowArmed: Boolean = true,
    val fullArmed: Boolean = false
)

object BatteryStateMachine {
    fun process(
        state: BatteryState,
        snapshot: BatterySnapshot,
        settings: AppSettings
    ): Pair<BatteryState, List<AlertType>> {
        if (snapshot.percentage !in 0..100) return state to emptyList()

        if (!state.initialized) {
            val initialAlerts = buildList {
                if (settings.lowBatteryEnabled &&
                    snapshot.percentage <= settings.lowBatteryThreshold &&
                    state.lowArmed
                ) {
                    add(AlertType.LOW_BATTERY)
                }
                if (settings.fullBatteryEnabled &&
                    snapshot.percentage == 100 &&
                    snapshot.plugged &&
                    state.fullArmed
                ) {
                    add(AlertType.FULL_BATTERY)
                }
            }
            val initialized = BatteryState(
                initialized = true,
                lastPlugged = snapshot.plugged,
                lowArmed = when {
                    initialAlerts.contains(AlertType.LOW_BATTERY) -> false
                    snapshot.percentage > settings.lowBatteryThreshold -> true
                    else -> state.lowArmed
                },
                fullArmed = when {
                    initialAlerts.contains(AlertType.FULL_BATTERY) -> false
                    snapshot.percentage < 100 -> true
                    else -> state.fullArmed
                }
            )
            return initialized to initialAlerts
        }

        val alerts = mutableListOf<AlertType>()

        if (snapshot.plugged != state.lastPlugged) {
            if (snapshot.plugged) {
                if (settings.connectedEnabled) alerts += AlertType.CONNECTED
            } else {
                if (settings.disconnectedEnabled) alerts += AlertType.DISCONNECTED
            }
        }

        val lowArmed = if (snapshot.percentage > settings.lowBatteryThreshold) {
            true
        } else {
            state.lowArmed
        }
        if (settings.lowBatteryEnabled &&
            snapshot.percentage <= settings.lowBatteryThreshold &&
            state.lowArmed
        ) {
            alerts += AlertType.LOW_BATTERY
        }

        val fullArmed = if (snapshot.percentage < 100) {
            true
        } else {
            state.fullArmed
        }
        if (settings.fullBatteryEnabled &&
            snapshot.percentage == 100 &&
            snapshot.plugged &&
            state.fullArmed
        ) {
            alerts += AlertType.FULL_BATTERY
        }

        val nextState = state.copy(
            lastPlugged = snapshot.plugged,
            lowArmed = when {
                snapshot.percentage > settings.lowBatteryThreshold -> true
                snapshot.percentage <= settings.lowBatteryThreshold && alerts.contains(AlertType.LOW_BATTERY) -> false
                else -> lowArmed
            },
            fullArmed = when {
                snapshot.percentage < 100 -> true
                snapshot.percentage == 100 && alerts.contains(AlertType.FULL_BATTERY) -> false
                else -> fullArmed
            }
        )

        return nextState to alerts
    }
}

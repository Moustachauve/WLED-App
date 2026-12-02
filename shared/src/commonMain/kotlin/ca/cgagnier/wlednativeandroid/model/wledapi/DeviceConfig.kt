package ca.cgagnier.wlednativeandroid.model.wledapi

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Subset of WLED's `/json/cfg` payload used to inspect AudioReactive Sound Sync settings.
 */
@Serializable
data class DeviceConfig(@SerialName("um") val userMods: UserModConfig? = null)

@Serializable
data class UserModConfig(@SerialName("AudioReactive") val audioReactive: AudioReactiveConfig? = null)

@Serializable
data class AudioReactiveConfig(
    @SerialName("enabled") val enabled: Boolean? = null,
    @SerialName("sync") val sync: AudioReactiveSyncConfig? = null,
)

@Serializable
data class AudioReactiveSyncConfig(
    @SerialName("port") val port: Int? = null,
    @SerialName("mode") val mode: Int? = null,
)

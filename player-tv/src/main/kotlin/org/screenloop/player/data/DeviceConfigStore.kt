package org.screenloop.player.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.screenloop.shared.CryptoManager
import org.screenloop.shared.ScreenLoopJson
import org.screenloop.shared.ScreenLoopProtocol
import java.io.File
import java.io.InputStream
import java.security.SecureRandom
import java.util.UUID

private const val MIN_SIDE_IMAGE_SCALE = 0.4f
private const val MAX_SIDE_IMAGE_SCALE = 1.6f

@Serializable
data class PairedClient(
    val id: String,
    val deviceName: String,
    val token: String,
    val pairedAtEpochMs: Long,
)

@Serializable
data class DeviceConfigData(
    val deviceId: String,
    val deviceName: String,
    val clients: List<PairedClient> = emptyList(),
    val displayMode: String = VideoDisplayMode.ADJUST.storageKey,
    val sideImageLeft: String = "",
    val sideImageRight: String = "",
    val sideImageScale: Float = 1f,
    val sideImageFit: String = SideImageFit.FIT.storageKey,
)

data class PinState(
    val pin: String,
    val expiresAtEpochMs: Long,
    val lockedUntilEpochMs: Long = 0L,
    val remainingAttempts: Int = ScreenLoopProtocol.MAX_PIN_ATTEMPTS,
)

sealed interface PairAttemptResult {
    data class Success(val client: PairedClient) : PairAttemptResult
    data class InvalidPin(val remainingAttempts: Int) : PairAttemptResult
    data class LockedOut(val retryAfterSeconds: Long) : PairAttemptResult
}

/**
 * Manages device identity, editable display name, temporary 6-digit pairing PIN,
 * and revocable Bearer tokens persisted on local storage.
 */
class DeviceConfigStore(
    private val configDir: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val crypto: CryptoManager = CryptoManager(configDir),
) {
    private val lock = Any()
    private val configFile = File(configDir, "device_config.json")
    private val random = SecureRandom()

    private var config: DeviceConfigData

    private val _deviceName = MutableStateFlow("ScreenLoop TV")
    val deviceName: StateFlow<String> = _deviceName.asStateFlow()

    private val _pairedClients = MutableStateFlow<List<PairedClient>>(emptyList())
    val pairedClients: StateFlow<List<PairedClient>> = _pairedClients.asStateFlow()

    private val _pinState = MutableStateFlow(createNewPinState())
    val pinState: StateFlow<PinState> = _pinState.asStateFlow()

    private val _pairingMode = MutableStateFlow(false)
    val pairingMode: StateFlow<Boolean> = _pairingMode.asStateFlow()

    private val _displayMode = MutableStateFlow(VideoDisplayMode.ADJUST)
    val displayMode: StateFlow<VideoDisplayMode> = _displayMode.asStateFlow()

    private val _sideImages = MutableStateFlow<Map<SideImageSlot, String>>(emptyMap())
    val sideImages: StateFlow<Map<SideImageSlot, String>> = _sideImages.asStateFlow()

    private val _sideImageScale = MutableStateFlow(1f)
    val sideImageScale: StateFlow<Float> = _sideImageScale.asStateFlow()

    private val _sideImageFit = MutableStateFlow(SideImageFit.FIT)
    val sideImageFit: StateFlow<SideImageFit> = _sideImageFit.asStateFlow()

    init {
        configDir.mkdirs()
        config = loadOrCreateConfig()
        _deviceName.value = config.deviceName
        _pairedClients.value = config.clients
        _displayMode.value = VideoDisplayMode.fromKey(config.displayMode)
        _sideImageScale.value = config.sideImageScale.coerceIn(MIN_SIDE_IMAGE_SCALE, MAX_SIDE_IMAGE_SCALE)
        _sideImageFit.value = SideImageFit.fromKey(config.sideImageFit)
        publishSideImagesLocked()
    }

    val deviceId: String
        get() = synchronized(lock) { config.deviceId }

    fun setDeviceName(name: String) {
        val cleaned = name.trim().take(48)
        if (cleaned.isEmpty()) return
        synchronized(lock) {
            config = config.copy(deviceName = cleaned)
            saveConfigLocked()
            _deviceName.value = cleaned
        }
    }

    /**
     * Cambia y persiste el modo de encaje del video en esta pantalla.
     *
     * @param mode modo seleccionado en Ajustes.
     */
    fun setDisplayMode(mode: VideoDisplayMode) {
        synchronized(lock) {
            config = config.copy(displayMode = mode.storageKey)
            saveConfigLocked()
            _displayMode.value = mode
        }
    }

    /**
     * Copia una imagen elegida por el usuario a la carpeta privada y la asigna
     * a una ranura lateral.
     *
     * @param slot lado izquierdo o derecho.
     * @param input flujo de la imagen seleccionada.
     */
    fun saveSideImage(slot: SideImageSlot, input: InputStream) {
        synchronized(lock) {
            val fileName = "side_image_${slot.index}"
            val target = File(configDir, fileName)
            val tmp = File(configDir, "$fileName.tmp")
            input.use { source ->
                tmp.outputStream().use { destination -> source.copyTo(destination) }
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            config = when (slot) {
                SideImageSlot.LEFT -> config.copy(sideImageLeft = fileName)
                SideImageSlot.RIGHT -> config.copy(sideImageRight = fileName)
            }
            saveConfigLocked()
            publishSideImagesLocked()
        }
    }

    /** Quita la imagen lateral de una ranura y borra su archivo. */
    fun clearSideImage(slot: SideImageSlot) {
        synchronized(lock) {
            val currentName = when (slot) {
                SideImageSlot.LEFT -> config.sideImageLeft
                SideImageSlot.RIGHT -> config.sideImageRight
            }
            if (currentName.isNotBlank()) File(configDir, currentName).delete()
            config = when (slot) {
                SideImageSlot.LEFT -> config.copy(sideImageLeft = "")
                SideImageSlot.RIGHT -> config.copy(sideImageRight = "")
            }
            saveConfigLocked()
            publishSideImagesLocked()
        }
    }

    /**
     * Ajusta el tamaño de las imágenes laterales.
     *
     * @param scale factor entre [MIN_SIDE_IMAGE_SCALE] y [MAX_SIDE_IMAGE_SCALE].
     */
    fun setSideImageScale(scale: Float) {
        val clamped = scale.coerceIn(MIN_SIDE_IMAGE_SCALE, MAX_SIDE_IMAGE_SCALE)
        synchronized(lock) {
            config = config.copy(sideImageScale = clamped)
            saveConfigLocked()
            _sideImageScale.value = clamped
        }
    }

    /** Cambia la forma de encaje de las imágenes laterales. */
    fun setSideImageFit(fit: SideImageFit) {
        synchronized(lock) {
            config = config.copy(sideImageFit = fit.storageKey)
            saveConfigLocked()
            _sideImageFit.value = fit
        }
    }

    private fun publishSideImagesLocked() {
        val paths = buildMap {
            config.sideImageLeft.takeIf { it.isNotBlank() }?.let { name ->
                val file = File(configDir, name)
                if (file.exists()) put(SideImageSlot.LEFT, file.absolutePath)
            }
            config.sideImageRight.takeIf { it.isNotBlank() }?.let { name ->
                val file = File(configDir, name)
                if (file.exists()) put(SideImageSlot.RIGHT, file.absolutePath)
            }
        }
        _sideImages.value = paths
    }

    fun getOrRefreshActivePin(): PinState {
        synchronized(lock) {
            val now = clock()
            val current = _pinState.value
            if (now >= current.expiresAtEpochMs) {
                val refreshed = createNewPinState()
                _pinState.value = refreshed
                return refreshed
            }
            return current
        }
    }

    /**
     * Pairing QR/PIN are only visible after the user enables this mode from
     * the TV settings. A successful pairing disables it automatically.
     */
    fun setPairingMode(active: Boolean) {
        if (active) {
            getOrRefreshActivePin()
        }
        _pairingMode.value = active
    }

    fun regeneratePin(): PinState {
        synchronized(lock) {
            val next = createNewPinState()
            _pinState.value = next
            return next
        }
    }

    fun attemptPair(submittedPin: String, clientDeviceName: String): PairAttemptResult {
        synchronized(lock) {
            val now = clock()
            var current = _pinState.value

            if (now < current.lockedUntilEpochMs) {
                val seconds = ((current.lockedUntilEpochMs - now) / 1000L).coerceAtLeast(1L)
                return PairAttemptResult.LockedOut(seconds)
            }

            if (now >= current.expiresAtEpochMs) {
                current = createNewPinState()
                _pinState.value = current
            }

            if (submittedPin.trim() != current.pin) {
                val remaining = (current.remainingAttempts - 1).coerceAtLeast(0)
                if (remaining == 0) {
                    val lockedUntil = now + ScreenLoopProtocol.PIN_LOCKOUT_MS
                    val nextPin = createNewPinState().copy(
                        lockedUntilEpochMs = lockedUntil,
                        remainingAttempts = ScreenLoopProtocol.MAX_PIN_ATTEMPTS,
                    )
                    _pinState.value = nextPin
                    return PairAttemptResult.LockedOut(ScreenLoopProtocol.PIN_LOCKOUT_MS / 1000L)
                } else {
                    _pinState.value = current.copy(remainingAttempts = remaining)
                    return PairAttemptResult.InvalidPin(remaining)
                }
            }

            val tokenBytes = ByteArray(32)
            random.nextBytes(tokenBytes)
            val token = tokenBytes.joinToString("") { "%02x".format(it) }
            val client = PairedClient(
                id = UUID.randomUUID().toString().take(8),
                deviceName = clientDeviceName.trim().ifEmpty { "Android Controller" }.take(64),
                token = token,
                pairedAtEpochMs = now,
            )
            config = config.copy(clients = config.clients + client)
            saveConfigLocked()
            _pairedClients.value = config.clients
            // Rotate PIN immediately after successful pairing and hide it again.
            _pinState.value = createNewPinState()
            _pairingMode.value = false
            return PairAttemptResult.Success(client)
        }
    }

    fun isValidToken(token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        synchronized(lock) {
            return config.clients.any { constantTimeEquals(it.token, token) }
        }
    }

    fun revokeClient(clientId: String) {
        synchronized(lock) {
            config = config.copy(clients = config.clients.filterNot { it.id == clientId })
            saveConfigLocked()
            _pairedClients.value = config.clients
        }
    }

    /**
     * Revoca el teléfono dueño de [token]. Lo usa el propio controlador al
     * olvidar la TV para que la pantalla deje de listarlo como vinculado.
     */
    fun revokeClientByToken(token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        synchronized(lock) {
            val target = config.clients.firstOrNull { constantTimeEquals(it.token, token) }
                ?: return false
            config = config.copy(clients = config.clients.filterNot { it.id == target.id })
            saveConfigLocked()
            _pairedClients.value = config.clients
            return true
        }
    }

    private fun createNewPinState(): PinState {
        val number = random.nextInt(1_000_000)
        val pin = "%06d".format(number)
        return PinState(
            pin = pin,
            expiresAtEpochMs = clock() + ScreenLoopProtocol.PIN_TTL_MS,
            remainingAttempts = ScreenLoopProtocol.MAX_PIN_ATTEMPTS,
        )
    }

    private fun loadOrCreateConfig(): DeviceConfigData {
        if (configFile.exists()) {
            val raw = configFile.readBytes()
            val decrypted = runCatching { crypto.decrypt(raw).decodeToString() }.getOrNull()
            if (decrypted != null) {
                val loaded = decodeConfig(decrypted)
                if (loaded != null) return loaded
            } else {
                // Archivo legado en texto plano: se lee una vez y se regraba cifrado.
                val legacy = decodeConfig(raw.decodeToString())
                if (legacy != null) {
                    config = legacy
                    saveConfigLocked()
                    return legacy
                }
            }
        }
        val initial = DeviceConfigData(
            deviceId = UUID.randomUUID().toString(),
            deviceName = "ScreenLoop TV",
        )
        config = initial
        saveConfigLocked()
        return initial
    }

    private fun decodeConfig(json: String): DeviceConfigData? = runCatching {
        ScreenLoopJson.instance.decodeFromString(DeviceConfigData.serializer(), json)
    }.getOrNull()

    private fun saveConfigLocked() {
        val tmp = File(configFile.parentFile, "${configFile.name}.tmp")
        val plaintext = ScreenLoopJson.instance.encodeToString(DeviceConfigData.serializer(), config)
        tmp.writeBytes(crypto.encrypt(plaintext.encodeToByteArray()))
        if (!tmp.renameTo(configFile)) {
            tmp.copyTo(configFile, overwrite = true)
            tmp.delete()
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}

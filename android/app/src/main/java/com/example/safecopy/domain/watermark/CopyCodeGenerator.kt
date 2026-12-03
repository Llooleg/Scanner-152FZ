package com.example.safecopy.domain.watermark

import java.security.SecureRandom
import javax.inject.Inject

/**
 * Код копии вида SC-7F3A.
 * TODO(этап 7): кодов всего 65 536 — перед выдачей сверять с журналом отправок, чтобы код не повторился.
 */
class CopyCodeGenerator @Inject constructor() {

    private val random = SecureRandom()

    fun next(): String = PREFIX + random.nextInt(CODE_COUNT).toString(16).uppercase().padStart(CODE_LENGTH, '0')

    private companion object {
        const val PREFIX = "SC-"
        const val CODE_LENGTH = 4
        const val CODE_COUNT = 0x10000
    }
}

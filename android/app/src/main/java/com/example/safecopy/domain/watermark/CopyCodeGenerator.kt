package com.example.safecopy.domain.watermark

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/** Код копии вида SC-7F3A. Перед выдачей проверяется на совпадение с журналом. */
@Singleton
class CopyCodeGenerator @Inject constructor() {

    private val random = SecureRandom()
    private val mutex = Mutex()
    private val reservedCodes = mutableSetOf<String>()

    fun next(): String = PREFIX + random.nextInt(CODE_COUNT).toString(16).uppercase().padStart(CODE_LENGTH, '0')

    suspend fun nextUnique(isUsed: suspend (String) -> Boolean): String = mutex.withLock {
        repeat(MAX_UNIQUE_ATTEMPTS) {
            val candidate = next()
            if (candidate !in reservedCodes && !isUsed(candidate)) {
                reservedCodes += candidate
                return@withLock candidate
            }
        }
        throw IllegalStateException("Не удалось создать уникальный код копии")
    }

    private companion object {
        const val PREFIX = "SC-"
        const val CODE_LENGTH = 4
        const val CODE_COUNT = 0x10000
        const val MAX_UNIQUE_ATTEMPTS = 100
    }
}

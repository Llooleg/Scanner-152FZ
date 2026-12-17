package com.example.safecopy.data.settings

import android.app.ActivityManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Android останавливает приложение и очищает его данные и ключи Keystore. */
class AppDataReset @Inject constructor(@ApplicationContext private val context: Context) {
    fun request(): Boolean =
        context.getSystemService(ActivityManager::class.java)?.clearApplicationUserData() == true
}

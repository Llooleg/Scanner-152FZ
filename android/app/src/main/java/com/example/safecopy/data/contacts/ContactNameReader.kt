package com.example.safecopy.data.contacts

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Имя контакта, выбранного в системном экране (ACTION_PICK). Доступ выдаётся только к этому контакту,
 * разрешение READ_CONTACTS не нужно.
 */
class ContactNameReader @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun read(contact: Uri): String? = withContext(Dispatchers.IO) {
        context.contentResolver
            .query(contact, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?.takeIf { it.isNotBlank() }
    }
}

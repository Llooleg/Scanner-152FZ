package com.example.safecopy.ui.export

import android.content.ClipData
import android.content.Context
import android.content.Intent

/**
 * Системное меню «Поделиться»: ACTION_SEND для одного файла, ACTION_SEND_MULTIPLE для нескольких JPEG.
 * Получатель может только прочитать именно эти файлы.
 */
internal fun ShareRequest.toChooserIntent(context: Context): Intent {
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    send.type = mimeType
    // Разрешение на чтение распространяется на файлы из ClipData.
    send.clipData = ClipData.newUri(context.contentResolver, null, uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, null, reminderCallback)
}

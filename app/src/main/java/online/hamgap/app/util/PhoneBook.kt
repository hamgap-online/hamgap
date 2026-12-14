package online.hamgap.app.util

import android.content.ContentProviderOperation
import android.content.Context
import android.provider.ContactsContract

/**
 * نوشتن یک مخاطب در دفترچه‌ی تلفن گوشی.
 *
 * همان کاری که تیک «همگام‌سازی مخاطب با تلفن همراه» قول می‌دهد: نام و شماره در حساب
 * محلی گوشی ساخته می‌شود تا بعد از این، در خودِ گوشی هم پیدا شود. اجازه‌ی WRITE_CONTACTS
 * لازم است و اگر کاربر نداده باشد، فراخوانی با خطا برمی‌گردد و چیزی نوشته نمی‌شود.
 */
object PhoneBook {

    fun save(context: Context, displayName: String, phone: String): Result<Unit> = runCatching {
        require(displayName.isNotBlank()) { "نام خالی است" }
        require(phone.isNotBlank()) { "شماره خالی است" }
        val resolver = context.contentResolver
        val ops = ArrayList<ContentProviderOperation>(3)

        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .build()
        )
        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                )
                .withValue(
                    ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                    displayName
                )
                .build()
        )
        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                .withValue(
                    ContactsContract.CommonDataKinds.Phone.TYPE,
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                )
                .build()
        )

        resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        Unit
    }
}

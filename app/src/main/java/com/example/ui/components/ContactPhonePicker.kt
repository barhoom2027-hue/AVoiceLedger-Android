package com.example.ui.components

import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
fun ContactPhonePickerButton(onContactSelected: (name: String, phone: String) -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) {
            runCatching {
                val contactUri = ContactsContract.Contacts.lookupContact(context.contentResolver, uri) ?: uri
                var name = ""
                var phone = ""
                context.contentResolver.query(
                    contactUri,
                    arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(cursor.getColumnIndexOrThrow(ContactsContract.Contacts._ID))
                        name = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME)).orEmpty()
                        context.contentResolver.query(
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                            arrayOf(id.toString()),
                            ContactsContract.CommonDataKinds.Phone.IS_PRIMARY + " DESC"
                        )?.use { phones ->
                            if (phones.moveToFirst()) phone = phones.getString(0).orEmpty()
                        }
                    }
                }
                if (name.isNotBlank() || phone.isNotBlank()) onContactSelected(name, phone)
            }
        }
    }
    OutlinedButton(onClick = { launcher.launch(null) }) {
        Text("اختيار من جهات الاتصال")
    }
}

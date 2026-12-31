package com.sns.phone

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import android.net.Uri
import android.provider.ContactsContract
import android.view.LayoutInflater
import android.widget.*
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayOutputStream

object ContactSaveHelper {

    data class SaveTarget(val label: String, val accountName: String?, val accountType: String?)

    var pendingPhotoUri: Uri? = null
    var pendingRingtoneUri: Uri? = null
    private var activePreviewImageView: ImageView? = null
    private var activeRingtoneButton: Button? = null

    fun onPhotoPicked(uri: Uri?) {
        if (uri == null) return
        pendingPhotoUri = uri
        activePreviewImageView?.setImageURI(uri)
    }

    fun onRingtonePicked(context: Context, uri: Uri?) {
        pendingRingtoneUri = uri
        val title = if (uri != null) {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: "Custom Ringtone"
        } else {
            "Default"
        }
        activeRingtoneButton?.text = "Ringtone: $title"
    }

    fun showAddContactDialog(
        activity: AppCompatActivity,
        initialNumber: String,
        photoPickerLauncher: ActivityResultLauncher<String>,
        ringtonePickerLauncher: ActivityResultLauncher<android.content.Intent>
    ) {
        pendingPhotoUri = null
        pendingRingtoneUri = null
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_add_contact, null)

        val ivPhoto = view.findViewById<ImageView>(R.id.ivContactPhoto)
        val btnPickPhoto = view.findViewById<Button>(R.id.btnPickPhoto)
        val etName = view.findViewById<EditText>(R.id.etContactName)
        val etPhone = view.findViewById<EditText>(R.id.etContactPhone)
        val etEmail = view.findViewById<EditText>(R.id.etContactEmail)
        val btnPickRingtone = view.findViewById<Button>(R.id.btnPickRingtone)
        val spLocation = view.findViewById<Spinner>(R.id.spSaveLocation)
        val btnCancel = view.findViewById<Button>(R.id.btnCancelContact)
        val btnSave = view.findViewById<Button>(R.id.btnSaveContact)

        activePreviewImageView = ivPhoto
        activeRingtoneButton = btnPickRingtone
        etPhone.setText(initialNumber)

        val targets = mutableListOf(
            SaveTarget("Phone Storage", null, null),
            SaveTarget("SIM 1", "SIM1", "com.android.sim"),
            SaveTarget("SIM 2", "SIM2", "com.android.sim")
        )
        try {
            val accounts = AccountManager.get(activity).getAccountsByType("com.google")
            accounts.forEach { acc ->
                targets.add(SaveTarget("Google: ${acc.name}", acc.name, acc.type))
            }
        } catch (_: SecurityException) {
        }

        val labels = targets.map { it.label }
        spLocation.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, labels)

        val dialog = AlertDialog.Builder(activity)
            .setView(view)
            .create()

        btnPickPhoto.setOnClickListener {
            photoPickerLauncher.launch("image/*")
        }

        btnPickRingtone.setOnClickListener {
            val intent = android.content.Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Contact Ringtone")
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, pendingRingtoneUri)
            }
            ringtonePickerLauncher.launch(intent)
        }

        btnCancel.setOnClickListener {
            activePreviewImageView = null
            activeRingtoneButton = null
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            val phone = etPhone.text.toString().trim()
            val email = etEmail.text.toString().trim()
            val target = targets[spLocation.selectedItemPosition]

            if (phone.isEmpty()) {
                Toast.makeText(activity, "Please enter a phone number", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val saved = saveContactComplete(
                activity,
                name.ifEmpty { phone },
                phone,
                email,
                pendingPhotoUri,
                pendingRingtoneUri,
                target
            )
            Toast.makeText(
                activity,
                if (saved) "Contact saved to ${target.label}" else "Failed to save contact",
                Toast.LENGTH_SHORT
            ).show()
            activePreviewImageView = null
            activeRingtoneButton = null
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun saveContactComplete(
        context: Context,
        name: String,
        phone: String,
        email: String,
        photoUri: Uri?,
        ringtoneUri: Uri?,
        target: SaveTarget
    ): Boolean {
        return try {
            val ops = ArrayList<ContentProviderOperation>()

            // 1. Account / RawContact
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, target.accountType)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, target.accountName)
                    .build()
            )

            // 2. Name
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                    .build()
            )

            // 3. Phone Number
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                    .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                    .build()
            )

            // 4. Email ID (if provided)
            if (email.isNotEmpty()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                        .withValue(ContactsContract.CommonDataKinds.Email.TYPE, ContactsContract.CommonDataKinds.Email.TYPE_HOME)
                        .build()
                )
            }

            // 5. Photo (if selected)
            if (photoUri != null) {
                val inputStream = context.contentResolver.openInputStream(photoUri)
                val bitmap = BitmapFactory.decodeStream(inputStream)
                inputStream?.close()
                if (bitmap != null) {
                    val scaled = Bitmap.createScaledBitmap(bitmap, 256, 256, true)
                    val stream = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                            .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, stream.toByteArray())
                            .build()
                    )
                }
            }

            val results = context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)

            // 6. Custom Ringtone (Contact level)
            if (ringtoneUri != null && results.isNotEmpty()) {
                val rawContactUri = results[0].uri
                if (rawContactUri != null) {
                    val contactUri = ContactsContract.RawContacts.getContactLookupUri(context.contentResolver, rawContactUri)
                    if (contactUri != null) {
                        val values = ContentValues().apply {
                            put(ContactsContract.Contacts.CUSTOM_RINGTONE, ringtoneUri.toString())
                        }
                        context.contentResolver.update(contactUri, values, null, null)
                    }
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}





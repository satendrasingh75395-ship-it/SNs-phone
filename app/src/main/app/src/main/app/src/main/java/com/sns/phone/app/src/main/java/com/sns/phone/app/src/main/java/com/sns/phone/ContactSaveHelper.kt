package com.sns.phone

import android.accounts.AccountManager
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import androidx.appcompat.app.AlertDialog

object ContactSaveHelper {

    data class SaveTarget(val label: String, val accountName: String?, val accountType: String?)

    fun showSaveLocationDialog(context: Context, number: String) {
        val targets = mutableListOf(
            SaveTarget("Phone Storage", null, null),
            SaveTarget("SIM 1", "SIM1", "com.android.sim"),
            SaveTarget("SIM 2", "SIM2", "com.android.sim")
        )

        try {
            val accounts = AccountManager.get(context).getAccountsByType("com.google")
            accounts.forEach { acc ->
                targets.add(SaveTarget("Google: ${acc.name}", acc.name, acc.type))
            }
        } catch (_: SecurityException) {
        }

        val labels = targets.map { it.label }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Save number to")
            .setItems(labels) { _, which ->
                val chosen = targets[which]
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    type = ContactsContract.RawContacts.CONTENT_TYPE
                    putExtra(ContactsContract.Intents.Insert.PHONE, number)
                    if (chosen.accountName != null && chosen.accountType != null) {
                        putExtra(ContactsContract.Intents.Insert.EXTRA_ACCOUNT_NAME, chosen.accountName)
                        putExtra(ContactsContract.Intents.Insert.EXTRA_ACCOUNT_TYPE, chosen.accountType)
                    }
                }
                context.startActivity(intent)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}



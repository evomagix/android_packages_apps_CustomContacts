/*
 * SPDX-FileCopyrightText: 2026 CustomOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.customos.contacts

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import java.io.ByteArrayOutputStream
import java.io.File

data class ContactSummary(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val starred: Boolean,
    val photoUri: String?,
    val primaryPhone: String?,
    val phones: List<String>,
    val accountName: String? = null,
    val accountType: String? = null,
)

data class ContactDetail(
    val id: Long,
    val rawContactId: Long?,
    val lookupKey: String,
    val displayName: String,
    val starred: Boolean,
    val photoUri: String?,
    val accountName: String?,
    val accountType: String?,
    val phones: List<Pair<String, Int>>,
    val emails: List<Pair<String, Int>>,
    val company: String,
    val jobTitle: String,
    val note: String,
)

data class ContactEditPayload(
    val existingContactId: Long? = null,
    val existingRawContactId: Long? = null,
    val accountName: String? = null,
    val accountType: String? = null,
    val displayName: String = "",
    val phones: List<String> = listOf(""),
    val emails: List<String> = emptyList(),
    val company: String = "",
    val jobTitle: String = "",
    val note: String = "",
    val photoBytes: ByteArray? = null,
)

data class AccountChoice(
    val name: String?,
    val type: String?,
    val label: String,
)

object ContactsRepository {

    fun listWritableAccounts(context: Context, localLabel: String): List<AccountChoice> {
        val list = mutableListOf<AccountChoice>()
        runCatching {
            val am = AccountManager.get(context)
            am.getAccountsByType("com.google").forEach { acc ->
                list.add(AccountChoice(acc.name, acc.type, "Google · ${acc.name}"))
            }
        }
        list.add(AccountChoice(null, null, localLabel))
        return list
    }

    fun triggerGoogleSync(context: Context): Int {
        var count = 0
        runCatching {
            val accounts = AccountManager.get(context).getAccountsByType("com.google")
            for (acc in accounts) {
                val extras = Bundle().apply {
                    putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
                    putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
                }
                ContentResolver.requestSync(acc, ContactsContract.AUTHORITY, extras)
                count++
            }
        }
        return count
    }

    fun loadContacts(context: Context): List<ContactSummary> {
        val cr = context.contentResolver
        val phoneMap = HashMap<Long, MutableList<String>>()
        val accountMap = HashMap<Long, Pair<String?, String?>>()

        cr.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(
                ContactsContract.RawContacts.CONTACT_ID,
                ContactsContract.RawContacts.ACCOUNT_NAME,
                ContactsContract.RawContacts.ACCOUNT_TYPE,
            ),
            "${ContactsContract.RawContacts.DELETED} = 0",
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val cid = c.getLong(0)
                val aName = c.getString(1)
                val aType = c.getString(2)
                val existing = accountMap[cid]
                if (existing == null || (existing.second != "com.google" && aType == "com.google")) {
                    accountMap[cid] = aName to aType
                }
            }
        }

        cr.query(
            CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(CommonDataKinds.Phone.CONTACT_ID, CommonDataKinds.Phone.NUMBER),
            null,
            null,
            null,
        )?.use { c ->
            val idIdx = c.getColumnIndex(CommonDataKinds.Phone.CONTACT_ID)
            val numIdx = c.getColumnIndex(CommonDataKinds.Phone.NUMBER)
            while (c.moveToNext()) {
                val cid = c.getLong(idIdx)
                val num = c.getString(numIdx)?.trim().orEmpty()
                if (num.isNotEmpty()) {
                    val list = phoneMap.getOrPut(cid) { mutableListOf() }
                    if (list.none { it == num }) list.add(num)
                }
            }
        }

        val out = mutableListOf<ContactSummary>()
        cr.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(
                ContactsContract.Contacts._ID,
                ContactsContract.Contacts.LOOKUP_KEY,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.STARRED,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
            ),
            null,
            null,
            "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC",
        )?.use { c ->
            val idIdx = c.getColumnIndex(ContactsContract.Contacts._ID)
            val lkIdx = c.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)
            val nameIdx = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            val starIdx = c.getColumnIndex(ContactsContract.Contacts.STARRED)
            val photoIdx = c.getColumnIndex(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)
            while (c.moveToNext()) {
                val id = c.getLong(idIdx)
                val phones = phoneMap[id] ?: emptyList()
                val name = c.getString(nameIdx)?.trim().orEmpty()
                if (name.isEmpty() && phones.isEmpty()) continue
                val accPair = accountMap[id]
                out.add(
                    ContactSummary(
                        id = id,
                        lookupKey = c.getString(lkIdx).orEmpty(),
                        displayName = name,
                        starred = c.getInt(starIdx) == 1,
                        photoUri = c.getString(photoIdx),
                        primaryPhone = phones.firstOrNull(),
                        phones = phones,
                        accountName = accPair?.first,
                        accountType = accPair?.second,
                    ),
                )
            }
        }
        return out
    }

    fun loadDetail(context: Context, contactId: Long): ContactDetail? {
        val cr = context.contentResolver
        var lookupKey = ""
        var displayName = ""
        var starred = false
        var photoUri: String? = null

        cr.query(
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
            arrayOf(
                ContactsContract.Contacts.LOOKUP_KEY,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.STARRED,
                ContactsContract.Contacts.PHOTO_URI,
            ),
            null,
            null,
            null,
        )?.use { c ->
            if (!c.moveToFirst()) return null
            lookupKey = c.getString(0).orEmpty()
            displayName = c.getString(1).orEmpty()
            starred = c.getInt(2) == 1
            photoUri = c.getString(3)
        } ?: return null

        var rawId: Long? = null
        var accName: String? = null
        var accType: String? = null
        cr.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(
                ContactsContract.RawContacts._ID,
                ContactsContract.RawContacts.ACCOUNT_NAME,
                ContactsContract.RawContacts.ACCOUNT_TYPE,
            ),
            "${ContactsContract.RawContacts.CONTACT_ID} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
            arrayOf(contactId.toString()),
            null,
        )?.use { c ->
            if (c.moveToFirst()) {
                rawId = c.getLong(0)
                accName = c.getString(1)
                accType = c.getString(2)
            }
        }

        val phones = mutableListOf<Pair<String, Int>>()
        val emails = mutableListOf<Pair<String, Int>>()
        var company = ""
        var jobTitle = ""
        var note = ""

        cr.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.Data.DATA1,
                ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA4,
            ),
            "${ContactsContract.Data.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val mime = c.getString(0).orEmpty()
                val d1 = c.getString(1)?.trim().orEmpty()
                val d2 = c.getInt(2)
                val d4 = c.getString(3)?.trim().orEmpty()
                when (mime) {
                    CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                        if (d1.isNotEmpty() && phones.none { it.first == d1 }) phones.add(d1 to d2)
                    }
                    CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                        if (d1.isNotEmpty() && emails.none { it.first == d1 }) emails.add(d1 to d2)
                    }
                    CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                        if (d1.isNotEmpty()) company = d1
                        if (d4.isNotEmpty()) jobTitle = d4
                    }
                    CommonDataKinds.Note.CONTENT_ITEM_TYPE -> {
                        if (d1.isNotEmpty()) note = d1
                    }
                }
            }
        }

        return ContactDetail(
            id = contactId,
            rawContactId = rawId,
            lookupKey = lookupKey,
            displayName = displayName,
            starred = starred,
            photoUri = photoUri,
            accountName = accName,
            accountType = accType,
            phones = phones,
            emails = emails,
            company = company,
            jobTitle = jobTitle,
            note = note,
        )
    }

    fun toggleStarred(context: Context, contactId: Long, starred: Boolean) {
        val values = ContentValues().apply {
            put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
        }
        context.contentResolver.update(
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
            values,
            null,
            null,
        )
    }

    fun deleteContact(context: Context, contactId: Long) {
        context.contentResolver.delete(
            ContactsContract.RawContacts.CONTENT_URI,
            "${ContactsContract.RawContacts.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
        )
    }

    fun saveContact(context: Context, payload: ContactEditPayload): Long? {
        val ops = ArrayList<ContentProviderOperation>()
        val rawId = payload.existingRawContactId

        if (rawId != null) {
            // Update existing raw contact by replacing editable data rows cleanly
            val editableMimes = arrayOf(
                CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
                CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
                CommonDataKinds.Note.CONTENT_ITEM_TYPE,
            )
            editableMimes.forEach { mime ->
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                            arrayOf(rawId.toString(), mime),
                        )
                        .build(),
                )
            }
            if (payload.photoBytes != null) {
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                            arrayOf(rawId.toString(), CommonDataKinds.Photo.CONTENT_ITEM_TYPE),
                        )
                        .build(),
                )
            }

            fun addRow(mime: String, block: ContentProviderOperation.Builder.() -> Unit) {
                val b = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                    .withValue(ContactsContract.Data.MIMETYPE, mime)
                b.block()
                ops.add(b.build())
            }

            appendPayloadRows(payload, ::addRow)
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            return payload.existingContactId
        } else {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, payload.accountType)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, payload.accountName)
                    .build(),
            )
            fun addRow(mime: String, block: ContentProviderOperation.Builder.() -> Unit) {
                val b = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, mime)
                b.block()
                ops.add(b.build())
            }
            appendPayloadRows(payload, ::addRow)
            val results = context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            val insertedRaw = results.firstOrNull()?.uri?.let { ContentUris.parseId(it) } ?: return null
            context.contentResolver.query(
                ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, insertedRaw),
                arrayOf(ContactsContract.RawContacts.CONTACT_ID),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) return c.getLong(0)
            }
            return null
        }
    }

    private fun appendPayloadRows(
        payload: ContactEditPayload,
        addRow: (String, ContentProviderOperation.Builder.() -> Unit) -> Unit,
    ) {
        if (payload.displayName.isNotBlank()) {
            addRow(CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.StructuredName.DISPLAY_NAME, payload.displayName.trim())
            }
        }
        payload.phones.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { phone ->
            addRow(CommonDataKinds.Phone.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.Phone.NUMBER, phone)
                withValue(CommonDataKinds.Phone.TYPE, CommonDataKinds.Phone.TYPE_MOBILE)
            }
        }
        payload.emails.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { email ->
            addRow(CommonDataKinds.Email.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.Email.ADDRESS, email)
                withValue(CommonDataKinds.Email.TYPE, CommonDataKinds.Email.TYPE_HOME)
            }
        }
        if (payload.company.isNotBlank() || payload.jobTitle.isNotBlank()) {
            addRow(CommonDataKinds.Organization.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.Organization.COMPANY, payload.company.trim())
                withValue(CommonDataKinds.Organization.TITLE, payload.jobTitle.trim())
                withValue(CommonDataKinds.Organization.TYPE, CommonDataKinds.Organization.TYPE_WORK)
            }
        }
        if (payload.note.isNotBlank()) {
            addRow(CommonDataKinds.Note.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.Note.NOTE, payload.note.trim())
            }
        }
        if (payload.photoBytes != null) {
            addRow(CommonDataKinds.Photo.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.Photo.PHOTO, payload.photoBytes)
            }
        }
    }

    fun compressPhotoUri(context: Context, uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val bmp = BitmapFactory.decodeStream(stream) ?: return null
            val maxDim = 512
            val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height, 1f)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
            } else {
                bmp
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            baos.toByteArray()
        }
    }.getOrNull()

    fun exportVcf(context: Context, details: List<ContactDetail>, fileName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        val sb = StringBuilder()
        details.forEach { d ->
            sb.append("BEGIN:VCARD\r\n")
            sb.append("VERSION:3.0\r\n")
            sb.append("FN:").append(d.displayName).append("\r\n")
            d.phones.forEach { (num, _) -> sb.append("TEL;TYPE=CELL:").append(num).append("\r\n") }
            d.emails.forEach { (em, _) -> sb.append("EMAIL:").append(em).append("\r\n") }
            if (d.company.isNotBlank()) sb.append("ORG:").append(d.company).append("\r\n")
            if (d.jobTitle.isNotBlank()) sb.append("TITLE:").append(d.jobTitle).append("\r\n")
            if (d.note.isNotBlank()) sb.append("NOTE:").append(d.note.replace("\n", "\\n")).append("\r\n")
            sb.append("END:VCARD\r\n")
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun importVcf(context: Context, uri: Uri): Int {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return 0
        val defaultAcc = listWritableAccounts(context, "").firstOrNull()
        var imported = 0
        var inCard = false
        var name = ""
        val phones = mutableListOf<String>()
        val emails = mutableListOf<String>()
        var org = ""
        var title = ""
        var note = ""

        text.lines().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.equals("BEGIN:VCARD", true) -> {
                    inCard = true
                    name = ""; phones.clear(); emails.clear(); org = ""; title = ""; note = ""
                }
                line.equals("END:VCARD", true) && inCard -> {
                    inCard = false
                    if (name.isNotBlank() || phones.isNotEmpty()) {
                        runCatching {
                            saveContact(
                                context,
                                ContactEditPayload(
                                    accountName = defaultAcc?.name,
                                    accountType = defaultAcc?.type,
                                    displayName = name,
                                    phones = phones.toList(),
                                    emails = emails.toList(),
                                    company = org,
                                    jobTitle = title,
                                    note = note,
                                ),
                            )
                            imported++
                        }
                    }
                }
                inCard -> {
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        val key = line.substring(0, idx).uppercase()
                        val value = line.substring(idx + 1).trim()
                        when {
                            key == "FN" || key.startsWith("FN;") -> name = value
                            key == "TEL" || key.startsWith("TEL;") -> if (value.isNotEmpty()) phones.add(value)
                            key == "EMAIL" || key.startsWith("EMAIL;") -> if (value.isNotEmpty()) emails.add(value)
                            key == "ORG" || key.startsWith("ORG;") -> org = value.replace(";", " ").trim()
                            key == "TITLE" || key.startsWith("TITLE;") -> title = value
                            key == "NOTE" || key.startsWith("NOTE;") -> note = value.replace("\\n", "\n")
                        }
                    }
                }
            }
        }
        return imported
    }

    fun getFirstPhoneUri(context: Context, contactId: Long): Uri? {
        context.contentResolver.query(
            CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(CommonDataKinds.Phone._ID),
            "${CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { c ->
            if (c.moveToFirst()) {
                return ContentUris.withAppendedId(CommonDataKinds.Phone.CONTENT_URI, c.getLong(0))
            }
        }
        return null
    }
}

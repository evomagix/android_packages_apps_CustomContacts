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
import java.nio.charset.Charset

data class LabeledValue(
    val value: String,
    val type: Int,
    val label: String? = null,
)

data class ContactSummary(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val starred: Boolean,
    val photoUri: String?,
    val primaryPhone: String?,
    val phones: List<String>,
    val emails: List<String> = emptyList(),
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
    val phones: List<LabeledValue>,
    val emails: List<LabeledValue>,
    val company: String,
    val jobTitle: String,
    val address: String,
    val birthday: String,
    val note: String,
)

data class ContactEditPayload(
    val existingContactId: Long? = null,
    val existingRawContactId: Long? = null,
    val accountName: String? = null,
    val accountType: String? = null,
    val displayName: String = "",
    val phones: List<LabeledValue> = listOf(LabeledValue("", CommonDataKinds.Phone.TYPE_MOBILE)),
    val emails: List<LabeledValue> = emptyList(),
    val company: String = "",
    val jobTitle: String = "",
    val address: String = "",
    val birthday: String = "",
    val note: String = "",
    val photoBytes: ByteArray? = null,
    val photoChanged: Boolean = false,
)

data class AccountChoice(
    val name: String?,
    val type: String?,
    val label: String,
)

enum class DuplicateReason {
    PHONE,
    NAME,
}

data class DuplicateGroup(
    val key: String,
    val reason: DuplicateReason,
    val contacts: List<ContactSummary>,
)

object ContactsRepository {

    fun accountPriority(accountType: String?): Int = when {
        accountType == "com.google" -> 3
        accountType.isNullOrBlank() ||
            accountType == "com.android.localphone" ||
            accountType == "vnd.sec.contact.phone" -> 2
        accountType.startsWith("com.whatsapp") ||
            accountType.startsWith("org.telegram") ||
            accountType.startsWith("org.thoughtcrime.securesms") ||
            accountType.startsWith("com.viber") ||
            accountType.startsWith("com.facebook") ||
            accountType.startsWith("com.instagram") ||
            accountType.startsWith("com.skype") ||
            accountType.startsWith("com.discord") ||
            accountType.startsWith("com.linkedin") -> 0
        else -> 1
    }

    fun resolveContactId(context: Context, uri: Uri): Long? {
        val cr = context.contentResolver
        runCatching {
            ContactsContract.Contacts.lookupContact(cr, uri)?.let { resolved ->
                return ContentUris.parseId(resolved)
            }
        }
        if (uri.toString().contains("/raw_contacts")) {
            runCatching {
                val rawId = ContentUris.parseId(uri)
                cr.query(
                    ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawId),
                    arrayOf(ContactsContract.RawContacts.CONTACT_ID),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) return c.getLong(0)
                }
            }
        }
        return runCatching { ContentUris.parseId(uri) }.getOrNull()
    }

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
        val emailMap = HashMap<Long, MutableList<String>>()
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
                if (existing == null || accountPriority(aType) > accountPriority(existing.second)) {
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

        cr.query(
            CommonDataKinds.Email.CONTENT_URI,
            arrayOf(CommonDataKinds.Email.CONTACT_ID, CommonDataKinds.Email.ADDRESS),
            null,
            null,
            null,
        )?.use { c ->
            val idIdx = c.getColumnIndex(CommonDataKinds.Email.CONTACT_ID)
            val addrIdx = c.getColumnIndex(CommonDataKinds.Email.ADDRESS)
            while (c.moveToNext()) {
                val cid = c.getLong(idIdx)
                val addr = c.getString(addrIdx)?.trim().orEmpty()
                if (addr.isNotEmpty()) {
                    val list = emailMap.getOrPut(cid) { mutableListOf() }
                    if (list.none { it.equals(addr, ignoreCase = true) }) list.add(addr)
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
                val emails = emailMap[id] ?: emptyList()
                val name = c.getString(nameIdx)?.trim().orEmpty()
                if (name.isEmpty() && phones.isEmpty() && emails.isEmpty()) continue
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
                        emails = emails,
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
        var bestPriority = Int.MIN_VALUE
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
            while (c.moveToNext()) {
                val candidateId = c.getLong(0)
                val candidateName = c.getString(1)
                val candidateType = c.getString(2)
                val priority = accountPriority(candidateType)
                if (rawId == null || priority > bestPriority) {
                    rawId = candidateId
                    accName = candidateName
                    accType = candidateType
                    bestPriority = priority
                }
            }
        }

        val phones = mutableListOf<LabeledValue>()
        val emails = mutableListOf<LabeledValue>()
        var company = ""
        var jobTitle = ""
        var address = ""
        var birthday = ""
        var note = ""

        cr.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.Data.DATA1,
                ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA3,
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
                val d3 = c.getString(3)?.trim().orEmpty()
                val d4 = c.getString(4)?.trim().orEmpty()
                when (mime) {
                    CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                        if (d1.isNotEmpty() && phones.none { it.value == d1 }) {
                            val type = if (c.isNull(2)) CommonDataKinds.Phone.TYPE_MOBILE else d2
                            phones.add(LabeledValue(d1, type, d3.ifEmpty { null }))
                        }
                    }
                    CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                        if (d1.isNotEmpty() && emails.none { it.value.equals(d1, ignoreCase = true) }) {
                            val type = if (c.isNull(2)) CommonDataKinds.Email.TYPE_HOME else d2
                            emails.add(LabeledValue(d1, type, d3.ifEmpty { null }))
                        }
                    }
                    CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                        if (d1.isNotEmpty() && company.isEmpty()) company = d1
                        if (d4.isNotEmpty() && jobTitle.isEmpty()) jobTitle = d4
                    }
                    CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> {
                        if (d1.isNotEmpty() && address.isEmpty()) address = d1
                    }
                    CommonDataKinds.Event.CONTENT_ITEM_TYPE -> {
                        if (d2 == CommonDataKinds.Event.TYPE_BIRTHDAY && d1.isNotEmpty() && birthday.isEmpty()) {
                            birthday = d1
                        }
                    }
                    CommonDataKinds.Note.CONTENT_ITEM_TYPE -> {
                        if (d1.isNotEmpty() && note.isEmpty()) note = d1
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
            address = address,
            birthday = birthday,
            note = note,
        )
    }

    fun readPhotoBytes(context: Context, photoUri: String?): ByteArray? {
        if (photoUri.isNullOrBlank()) return null
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(photoUri))?.use { it.readBytes() }
        }.getOrNull()
    }

    fun buildEditPayload(context: Context, detail: ContactDetail): ContactEditPayload =
        ContactEditPayload(
            existingContactId = detail.id,
            existingRawContactId = detail.rawContactId,
            accountName = detail.accountName,
            accountType = detail.accountType,
            displayName = detail.displayName,
            phones = detail.phones.ifEmpty { listOf(LabeledValue("", CommonDataKinds.Phone.TYPE_MOBILE)) },
            emails = detail.emails,
            company = detail.company,
            jobTitle = detail.jobTitle,
            address = detail.address,
            birthday = detail.birthday,
            note = detail.note,
            photoBytes = readPhotoBytes(context, detail.photoUri),
            photoChanged = false,
        )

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
            val editableMimes = arrayOf(
                CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
                CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
                CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE,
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
            // Only replace birthday events so other events (e.g. anniversaries) are preserved
            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND ${CommonDataKinds.Event.TYPE} = ?",
                        arrayOf(
                            rawId.toString(),
                            CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                            CommonDataKinds.Event.TYPE_BIRTHDAY.toString(),
                        ),
                    )
                    .build(),
            )
            if (payload.photoChanged) {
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

            appendPayloadRows(payload, includePhoto = payload.photoChanged, ::addRow)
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
            appendPayloadRows(payload, includePhoto = payload.photoBytes != null, ::addRow)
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
        includePhoto: Boolean,
        addRow: (String, ContentProviderOperation.Builder.() -> Unit) -> Unit,
    ) {
        if (payload.displayName.isNotBlank()) {
            addRow(CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.StructuredName.DISPLAY_NAME, payload.displayName.trim())
            }
        }
        payload.phones
            .map { it.copy(value = it.value.trim()) }
            .filter { it.value.isNotEmpty() }
            .distinctBy { it.value }
            .forEach { phone ->
                addRow(CommonDataKinds.Phone.CONTENT_ITEM_TYPE) {
                    withValue(CommonDataKinds.Phone.NUMBER, phone.value)
                    withValue(CommonDataKinds.Phone.TYPE, phone.type)
                    if (phone.type == CommonDataKinds.Phone.TYPE_CUSTOM && !phone.label.isNullOrBlank()) {
                        withValue(CommonDataKinds.Phone.LABEL, phone.label)
                    }
                }
            }
        payload.emails
            .map { it.copy(value = it.value.trim()) }
            .filter { it.value.isNotEmpty() }
            .distinctBy { it.value.lowercase() }
            .forEach { email ->
                addRow(CommonDataKinds.Email.CONTENT_ITEM_TYPE) {
                    withValue(CommonDataKinds.Email.ADDRESS, email.value)
                    withValue(CommonDataKinds.Email.TYPE, email.type)
                    if (email.type == CommonDataKinds.Email.TYPE_CUSTOM && !email.label.isNullOrBlank()) {
                        withValue(CommonDataKinds.Email.LABEL, email.label)
                    }
                }
            }
        if (payload.company.isNotBlank() || payload.jobTitle.isNotBlank()) {
            addRow(CommonDataKinds.Organization.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.Organization.COMPANY, payload.company.trim())
                withValue(CommonDataKinds.Organization.TITLE, payload.jobTitle.trim())
                withValue(CommonDataKinds.Organization.TYPE, CommonDataKinds.Organization.TYPE_WORK)
            }
        }
        if (payload.address.isNotBlank()) {
            addRow(CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, payload.address.trim())
                withValue(CommonDataKinds.StructuredPostal.TYPE, CommonDataKinds.StructuredPostal.TYPE_HOME)
            }
        }
        if (payload.birthday.isNotBlank()) {
            addRow(CommonDataKinds.Event.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.Event.START_DATE, payload.birthday.trim())
                withValue(CommonDataKinds.Event.TYPE, CommonDataKinds.Event.TYPE_BIRTHDAY)
            }
        }
        if (payload.note.isNotBlank()) {
            addRow(CommonDataKinds.Note.CONTENT_ITEM_TYPE) {
                withValue(CommonDataKinds.Note.NOTE, payload.note.trim())
            }
        }
        if (includePhoto && payload.photoBytes != null) {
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
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bmp
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            baos.toByteArray()
        }
    }.getOrNull()

    fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 6) return ""
        return if (digits.length >= 9) digits.takeLast(9) else digits
    }

    fun normalizeName(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    fun findDuplicates(contacts: List<ContactSummary>): List<DuplicateGroup> {
        val n = contacts.size
        if (n < 2) return emptyList()

        val parent = IntArray(n) { it }
        fun find(x: Int): Int {
            var r = x
            while (parent[r] != r) r = parent[r]
            var cur = x
            while (parent[cur] != r) {
                val next = parent[cur]
                parent[cur] = r
                cur = next
            }
            return r
        }

        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        val phoneGroups = HashMap<String, MutableList<Int>>()
        val nameGroups = HashMap<String, MutableList<Int>>()
        val phoneMatchedIndices = HashSet<Int>()

        contacts.forEachIndexed { idx, c ->
            c.phones.map { normalizePhone(it) }.filter { it.isNotEmpty() }.distinct().forEach { norm ->
                phoneGroups.getOrPut(norm) { mutableListOf() }.add(idx)
            }
            val normName = normalizeName(c.displayName)
            if (normName.isNotEmpty()) {
                nameGroups.getOrPut(normName) { mutableListOf() }.add(idx)
            }
        }

        phoneGroups.values.forEach { list ->
            if (list.size >= 2) {
                phoneMatchedIndices.addAll(list)
                for (i in 1 until list.size) union(list[0], list[i])
            }
        }
        nameGroups.values.forEach { list ->
            if (list.size >= 2) {
                for (i in 1 until list.size) union(list[0], list[i])
            }
        }

        val clusters = LinkedHashMap<Int, MutableList<Int>>()
        for (i in 0 until n) {
            clusters.getOrPut(find(i)) { mutableListOf() }.add(i)
        }

        return clusters.values
            .filter { it.size >= 2 }
            .map { indices ->
                val members = indices.map { contacts[it] }
                val reason = if (indices.any { it in phoneMatchedIndices }) {
                    DuplicateReason.PHONE
                } else {
                    DuplicateReason.NAME
                }
                val key = members.map { it.id }.sorted().joinToString("_")
                DuplicateGroup(key = key, reason = reason, contacts = members)
            }
            .sortedBy { it.contacts.first().displayName.lowercase() }
    }

    fun mergeContacts(context: Context, contactIds: List<Long>): Long? {
        val details = contactIds.distinct().mapNotNull { loadDetail(context, it) }
        if (details.size < 2) return details.firstOrNull()?.id

        val primary = details.maxWith(
            compareBy<ContactDetail>(
                { accountPriority(it.accountType) },
                { if (it.starred) 1 else 0 },
                { if (!it.photoUri.isNullOrBlank()) 1 else 0 },
                { it.displayName.length },
            ),
        )

        val mergedName = primary.displayName.ifBlank {
            details.firstOrNull { it.displayName.isNotBlank() }?.displayName.orEmpty()
        }

        val seenPhones = HashSet<String>()
        val mergedPhones = mutableListOf<LabeledValue>()
        details.flatMap { it.phones }.forEach { lv ->
            val key = normalizePhone(lv.value).ifEmpty { lv.value.trim() }
            if (key.isNotEmpty() && seenPhones.add(key)) {
                mergedPhones.add(lv)
            }
        }

        val seenEmails = HashSet<String>()
        val mergedEmails = mutableListOf<LabeledValue>()
        details.flatMap { it.emails }.forEach { lv ->
            val key = lv.value.trim().lowercase()
            if (key.isNotEmpty() && seenEmails.add(key)) {
                mergedEmails.add(lv)
            }
        }

        val mergedCompany = primary.company.ifBlank {
            details.firstOrNull { it.company.isNotBlank() }?.company.orEmpty()
        }
        val mergedJobTitle = primary.jobTitle.ifBlank {
            details.firstOrNull { it.jobTitle.isNotBlank() }?.jobTitle.orEmpty()
        }
        val mergedAddress = primary.address.ifBlank {
            details.firstOrNull { it.address.isNotBlank() }?.address.orEmpty()
        }
        val mergedBirthday = primary.birthday.ifBlank {
            details.firstOrNull { it.birthday.isNotBlank() }?.birthday.orEmpty()
        }
        val mergedNote = details
            .map { it.note.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n\n")

        val shouldCopyPhoto = primary.photoUri.isNullOrBlank()
        val copiedPhotoBytes = if (shouldCopyPhoto) {
            details.firstNotNullOfOrNull { readPhotoBytes(context, it.photoUri) }
        } else {
            null
        }

        saveContact(
            context,
            ContactEditPayload(
                existingContactId = primary.id,
                existingRawContactId = primary.rawContactId,
                accountName = primary.accountName,
                accountType = primary.accountType,
                displayName = mergedName,
                phones = mergedPhones,
                emails = mergedEmails,
                company = mergedCompany,
                jobTitle = mergedJobTitle,
                address = mergedAddress,
                birthday = mergedBirthday,
                note = mergedNote,
                photoBytes = copiedPhotoBytes,
                photoChanged = copiedPhotoBytes != null,
            ),
        )

        if (!primary.starred && details.any { it.starred }) {
            toggleStarred(context, primary.id, true)
        }

        details.filter { it.id != primary.id }.forEach { secondary ->
            deleteContact(context, secondary.id)
        }
        return primary.id
    }

    fun exportVcf(context: Context, details: List<ContactDetail>, fileName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        val sb = StringBuilder()
        details.forEach { d ->
            sb.append("BEGIN:VCARD\r\n")
            sb.append("VERSION:3.0\r\n")
            sb.append("FN:").append(escapeVcf(d.displayName)).append("\r\n")
            d.phones.forEach { lv ->
                val typeTag = when (lv.type) {
                    CommonDataKinds.Phone.TYPE_HOME -> "HOME"
                    CommonDataKinds.Phone.TYPE_WORK -> "WORK"
                    CommonDataKinds.Phone.TYPE_MOBILE -> "CELL"
                    else -> "VOICE"
                }
                sb.append("TEL;TYPE=").append(typeTag).append(":").append(lv.value).append("\r\n")
            }
            d.emails.forEach { lv ->
                val typeTag = when (lv.type) {
                    CommonDataKinds.Email.TYPE_WORK -> "WORK"
                    CommonDataKinds.Email.TYPE_HOME -> "HOME"
                    else -> "INTERNET"
                }
                sb.append("EMAIL;TYPE=").append(typeTag).append(":").append(lv.value).append("\r\n")
            }
            if (d.company.isNotBlank()) sb.append("ORG:").append(escapeVcf(d.company)).append("\r\n")
            if (d.jobTitle.isNotBlank()) sb.append("TITLE:").append(escapeVcf(d.jobTitle)).append("\r\n")
            if (d.address.isNotBlank()) sb.append("ADR;TYPE=HOME:;;").append(escapeVcf(d.address)).append(";;;;\r\n")
            if (d.birthday.isNotBlank()) sb.append("BDAY:").append(d.birthday).append("\r\n")
            if (d.note.isNotBlank()) sb.append("NOTE:").append(escapeVcf(d.note)).append("\r\n")
            sb.append("END:VCARD\r\n")
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    private fun escapeVcf(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n")
            .replace(";", "\\;")
            .replace(",", "\\,")

    private fun unescapeVcf(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    '\\' -> sb.append('\\')
                    ',' -> sb.append(',')
                    ';' -> sb.append(';')
                    else -> sb.append(value[i + 1])
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    private fun unfoldVcfLines(text: String): List<String> {
        val rawLines = text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val unfolded = mutableListOf<String>()
        var inQuotedPrintable = false

        for (raw in rawLines) {
            when {
                unfolded.isNotEmpty() && (raw.startsWith(" ") || raw.startsWith("\t")) -> {
                    val prev = unfolded.last()
                    unfolded[unfolded.lastIndex] = if (inQuotedPrintable && prev.endsWith("=")) {
                        prev.dropLast(1) + raw.substring(1)
                    } else {
                        prev + raw.substring(1)
                    }
                }
                inQuotedPrintable && unfolded.isNotEmpty() && unfolded.last().endsWith("=") -> {
                    unfolded[unfolded.lastIndex] = unfolded.last().dropLast(1) + raw
                }
                else -> {
                    unfolded.add(raw)
                    val colon = raw.indexOf(':')
                    val header = if (colon > 0) raw.substring(0, colon).uppercase() else ""
                    inQuotedPrintable = header.contains("QUOTED-PRINTABLE")
                }
            }
            if (inQuotedPrintable && unfolded.isNotEmpty() && !unfolded.last().endsWith("=")) {
                inQuotedPrintable = false
            }
        }
        return unfolded
    }

    private fun decodeQuotedPrintable(input: String, charsetName: String?): String {
        val charset = runCatching {
            if (!charsetName.isNullOrBlank()) Charset.forName(charsetName) else Charsets.UTF_8
        }.getOrDefault(Charsets.UTF_8)

        val baos = ByteArrayOutputStream(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '=' && i + 2 < input.length) {
                val hi = Character.digit(input[i + 1], 16)
                val lo = Character.digit(input[i + 2], 16)
                if (hi >= 0 && lo >= 0) {
                    baos.write((hi shl 4) or lo)
                    i += 3
                    continue
                }
            }
            if (ch.code < 128) {
                baos.write(ch.code)
            } else {
                baos.write(ch.toString().toByteArray(charset))
            }
            i++
        }
        return String(baos.toByteArray(), charset)
    }

    fun importVcf(context: Context, uri: Uri): Int {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return 0
        val defaultAcc = listWritableAccounts(context, "").firstOrNull()
        var imported = 0
        var inCard = false
        var name = ""
        var structuredNameFallback = ""
        val phones = mutableListOf<LabeledValue>()
        val emails = mutableListOf<LabeledValue>()
        var org = ""
        var title = ""
        var address = ""
        var birthday = ""
        var note = ""

        unfoldVcfLines(text.removePrefix("\uFEFF")).forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.equals("BEGIN:VCARD", true) -> {
                    inCard = true
                    name = ""
                    structuredNameFallback = ""
                    phones.clear()
                    emails.clear()
                    org = ""
                    title = ""
                    address = ""
                    birthday = ""
                    note = ""
                }
                line.equals("END:VCARD", true) && inCard -> {
                    inCard = false
                    val finalName = name.ifBlank { structuredNameFallback }
                    if (finalName.isNotBlank() || phones.isNotEmpty()) {
                        runCatching {
                            saveContact(
                                context,
                                ContactEditPayload(
                                    accountName = defaultAcc?.name,
                                    accountType = defaultAcc?.type,
                                    displayName = finalName,
                                    phones = phones.toList(),
                                    emails = emails.toList(),
                                    company = org,
                                    jobTitle = title,
                                    address = address,
                                    birthday = birthday,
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
                        val header = line.substring(0, idx)
                        val rawValue = line.substring(idx + 1)
                        val parts = header.split(';')
                        val propName = parts.first().substringAfterLast('.').uppercase()
                        val paramsUpper = parts.drop(1).map { it.trim().uppercase() }
                        val isQp = paramsUpper.any {
                            it == "QUOTED-PRINTABLE" || it == "ENCODING=QUOTED-PRINTABLE"
                        }
                        val charset = paramsUpper
                            .firstOrNull { it.startsWith("CHARSET=") }
                            ?.substringAfter("CHARSET=")
                            ?.trim('"')

                        val decoded = if (isQp) {
                            decodeQuotedPrintable(rawValue, charset).trim()
                        } else {
                            unescapeVcf(rawValue).trim()
                        }

                        when (propName) {
                            "FN" -> if (decoded.isNotEmpty()) name = decoded
                            "N" -> {
                                val comps = decoded.split(';').map { it.trim() }
                                val family = comps.getOrNull(0).orEmpty()
                                val given = comps.getOrNull(1).orEmpty()
                                val middle = comps.getOrNull(2).orEmpty()
                                val built = listOf(given, middle, family).filter { it.isNotEmpty() }.joinToString(" ")
                                if (built.isNotEmpty()) structuredNameFallback = built
                            }
                            "TEL" -> {
                                if (decoded.isNotEmpty()) {
                                    val phoneType = when {
                                        paramsUpper.any { it.contains("WORK") } -> CommonDataKinds.Phone.TYPE_WORK
                                        paramsUpper.any { it.contains("HOME") } -> CommonDataKinds.Phone.TYPE_HOME
                                        paramsUpper.any { it.contains("CELL") || it.contains("MOBILE") } -> CommonDataKinds.Phone.TYPE_MOBILE
                                        else -> CommonDataKinds.Phone.TYPE_MOBILE
                                    }
                                    phones.add(LabeledValue(decoded, phoneType))
                                }
                            }
                            "EMAIL" -> {
                                if (decoded.isNotEmpty()) {
                                    val emailType = when {
                                        paramsUpper.any { it.contains("WORK") } -> CommonDataKinds.Email.TYPE_WORK
                                        paramsUpper.any { it.contains("HOME") } -> CommonDataKinds.Email.TYPE_HOME
                                        else -> CommonDataKinds.Email.TYPE_OTHER
                                    }
                                    emails.add(LabeledValue(decoded, emailType))
                                }
                            }
                            "ORG" -> org = decoded.split(';').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
                            "TITLE" -> title = decoded
                            "ADR" -> {
                                val formatted = decoded.split(';').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                                if (formatted.isNotEmpty() && address.isEmpty()) address = formatted
                            }
                            "BDAY" -> if (decoded.isNotEmpty() && birthday.isEmpty()) birthday = decoded
                            "NOTE" -> note = decoded
                        }
                    }
                }
            }
        }
        return imported
    }

    private fun getRawContactIdsForContacts(context: Context, contactIds: List<Long>): List<Long> {
        val distinctIds = contactIds.distinct()
        if (distinctIds.isEmpty()) return emptyList()
        val rawIds = LinkedHashSet<Long>()
        distinctIds.chunked(100).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
                "${ContactsContract.RawContacts.CONTACT_ID} IN ($placeholders) AND ${ContactsContract.RawContacts.DELETED} = 0",
                args,
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    rawIds.add(c.getLong(0))
                }
            }
        }
        return rawIds.toList()
    }

    fun getRawContactCount(context: Context, contactId: Long): Int {
        context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.CONTACT_ID} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
            arrayOf(contactId.toString()),
            null,
        )?.use { c ->
            return c.count
        }
        return 0
    }

    fun linkContacts(context: Context, contactIds: List<Long>): Boolean {
        val rawIds = getRawContactIdsForContacts(context, contactIds)
        if (rawIds.size < 2) return false
        val firstRawId = rawIds.first()
        val ops = ArrayList<ContentProviderOperation>(rawIds.size - 1)
        for (i in 1 until rawIds.size) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                    .withValue(
                        ContactsContract.AggregationExceptions.TYPE,
                        ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER,
                    )
                    .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, firstRawId)
                    .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, rawIds[i])
                    .build(),
            )
        }
        return runCatching {
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        }.getOrDefault(false)
    }

    fun unlinkContact(context: Context, contactId: Long): Boolean {
        val rawIds = getRawContactIdsForContacts(context, listOf(contactId))
        if (rawIds.size < 2) return false
        val ops = ArrayList<ContentProviderOperation>()
        for (i in 0 until rawIds.size) {
            for (j in i + 1 until rawIds.size) {
                ops.add(
                    ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                        .withValue(
                            ContactsContract.AggregationExceptions.TYPE,
                            ContactsContract.AggregationExceptions.TYPE_KEEP_SEPARATE,
                        )
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, rawIds[i])
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, rawIds[j])
                        .build(),
                )
            }
        }
        if (ops.isEmpty()) return false
        return runCatching {
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        }.getOrDefault(false)
    }

    fun findAutoGroupCandidates(context: Context): List<List<ContactSummary>> {
        val contacts = loadContacts(context)
        val n = contacts.size
        if (n < 2) return emptyList()

        val parent = IntArray(n) { it }
        fun find(x: Int): Int {
            var r = x
            while (parent[r] != r) r = parent[r]
            var cur = x
            while (parent[cur] != r) {
                val next = parent[cur]
                parent[cur] = r
                cur = next
            }
            return r
        }

        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        val phoneGroups = HashMap<String, MutableList<Int>>()
        val emailGroups = HashMap<String, MutableList<Int>>()
        val nameGroups = HashMap<String, MutableList<Int>>()

        contacts.forEachIndexed { idx, c ->
            c.phones.map { normalizePhone(it) }.filter { it.isNotEmpty() }.distinct().forEach { norm ->
                phoneGroups.getOrPut(norm) { mutableListOf() }.add(idx)
            }
            c.emails.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().forEach { norm ->
                emailGroups.getOrPut(norm) { mutableListOf() }.add(idx)
            }
            val normName = normalizeName(c.displayName)
            if (normName.isNotEmpty()) {
                nameGroups.getOrPut(normName) { mutableListOf() }.add(idx)
            }
        }

        phoneGroups.values.forEach { list ->
            for (i in 1 until list.size) union(list[0], list[i])
        }
        emailGroups.values.forEach { list ->
            for (i in 1 until list.size) union(list[0], list[i])
        }
        nameGroups.values.forEach { list ->
            for (i in 1 until list.size) union(list[0], list[i])
        }

        val clusters = LinkedHashMap<Int, MutableList<Int>>()
        for (i in 0 until n) {
            clusters.getOrPut(find(i)) { mutableListOf() }.add(i)
        }

        return clusters.values
            .filter { it.size >= 2 }
            .map { indices ->
                indices.map { contacts[it] }
                    .sortedWith(
                        compareByDescending<ContactSummary> { accountPriority(it.accountType) }
                            .thenBy { it.displayName.lowercase() },
                    )
            }
            .sortedBy { it.first().displayName.lowercase() }
    }

    fun autoGroupAll(context: Context, groups: List<List<ContactSummary>>): Int {
        var groupedCount = 0
        for (group in groups) {
            if (group.size >= 2 && linkContacts(context, group.map { it.id })) {
                groupedCount++
            }
        }
        return groupedCount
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

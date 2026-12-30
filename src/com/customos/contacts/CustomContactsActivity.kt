/*
 * SPDX-FileCopyrightText: 2026 CustomOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.customos.contacts

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CustomContactsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val action = intent?.action
        val pickMode = action == Intent.ACTION_PICK || action == Intent.ACTION_GET_CONTENT
        val pickPhone = intent?.type == ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
        val insertMode = action == Intent.ACTION_INSERT || action == Intent.ACTION_INSERT_OR_EDIT
        val viewContactId = if (action == Intent.ACTION_VIEW && intent?.data != null) {
            runCatching { ContentUris.parseId(intent.data!!) }.getOrNull()
        } else {
            null
        }
        val initialEditPayload = if (insertMode) {
            ContactEditPayload(
                displayName = intent.getStringExtra(ContactsContract.Intents.Insert.NAME).orEmpty(),
                phones = listOfNotNull(intent.getStringExtra(ContactsContract.Intents.Insert.PHONE)).ifEmpty { listOf("") },
                emails = listOfNotNull(intent.getStringExtra(ContactsContract.Intents.Insert.EMAIL)),
                company = intent.getStringExtra(ContactsContract.Intents.Insert.COMPANY).orEmpty(),
                jobTitle = intent.getStringExtra(ContactsContract.Intents.Insert.JOB_TITLE).orEmpty(),
                note = intent.getStringExtra(ContactsContract.Intents.Insert.NOTES).orEmpty(),
            )
        } else {
            null
        }

        setContent {
            CustomContactsTheme {
                CustomContactsApp(
                    pickMode = pickMode,
                    pickPhone = pickPhone,
                    initialViewId = viewContactId,
                    initialEditor = initialEditPayload,
                    onPickResult = { uri ->
                        setResult(Activity.RESULT_OK, Intent().setData(uri))
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun CustomContactsTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val amoled = remember(context) {
        Settings.Secure.getInt(context.contentResolver, "custom_monet_amoled_black", 0) == 1
    }
    val baseScheme = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    val scheme = if (darkTheme && amoled) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF121212),
        )
    } else {
        baseScheme
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomContactsApp(
    pickMode: Boolean,
    pickPhone: Boolean,
    initialViewId: Long?,
    initialEditor: ContactEditPayload?,
    onPickResult: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var hasPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { res ->
        hasPerm = res[Manifest.permission.READ_CONTACTS] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
    }

    var contacts by remember { mutableStateOf<List<ContactSummary>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Favorites
    var selectedContactId by remember { mutableStateOf(initialViewId) }
    var editorPayload by remember { mutableStateOf(initialEditor) }
    var menuExpanded by remember { mutableStateOf(false) }

    fun reload() {
        if (!hasPerm) return
        scope.launch {
            contacts = withContext(Dispatchers.IO) { ContactsRepository.loadContacts(context) }
        }
    }

    LaunchedEffect(hasPerm) { reload() }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val count = withContext(Dispatchers.IO) { ContactsRepository.importVcf(context, uri) }
                reload()
                snackbar.showSnackbar(context.getString(R.string.imported_count, count))
            }
        }
    }

    editorPayload?.let { payload ->
        ContactEditorScreen(
            initial = payload,
            onCancel = { editorPayload = null },
            onSaved = { savedId ->
                editorPayload = null
                reload()
                if (savedId != null) selectedContactId = savedId
            },
        )
        return
    }

    selectedContactId?.let { cid ->
        ContactDetailScreen(
            contactId = cid,
            onBack = {
                selectedContactId = null
                reload()
            },
            onEdit = { detail ->
                editorPayload = ContactEditPayload(
                    existingContactId = detail.id,
                    existingRawContactId = detail.rawContactId,
                    accountName = detail.accountName,
                    accountType = detail.accountType,
                    displayName = detail.displayName,
                    phones = detail.phones.map { it.first }.ifEmpty { listOf("") },
                    emails = detail.emails.map { it.first },
                    company = detail.company,
                    jobTitle = detail.jobTitle,
                    note = detail.note,
                )
            },
            onDeleted = {
                selectedContactId = null
                reload()
            },
        )
        return
    }

    val filtered = remember(contacts, searchQuery, filterTab) {
        contacts.filter { c ->
            val tabOk = when (filterTab) {
                1 -> c.starred
                2 -> c.accountType == "com.google"
                3 -> c.accountType != "com.google"
                else -> true
            }
            val qOk = searchQuery.isBlank() ||
                c.displayName.contains(searchQuery, true) ||
                c.phones.any { it.contains(searchQuery, true) }
            tabOk && qOk
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { c ->
            val ch = c.displayName.firstOrNull()?.uppercaseChar()
            if (ch != null && ch.isLetter()) ch.toString() else "#"
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        stringResource(if (pickMode) R.string.pick_contact else R.string.app_name),
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    if (!pickMode && hasPerm) {
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sync_now)) },
                                    leadingIcon = { Icon(Icons.Rounded.Sync, null) },
                                    onClick = {
                                        menuExpanded = false
                                        scope.launch {
                                            val synced = withContext(Dispatchers.IO) {
                                                ContactsRepository.triggerGoogleSync(context)
                                            }
                                            if (synced > 0) {
                                                snackbar.showSnackbar(context.getString(R.string.sync_started, synced))
                                                delay(1800)
                                                reload()
                                            } else {
                                                snackbar.showSnackbar(context.getString(R.string.sync_no_google))
                                            }
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.import_vcf)) },
                                    leadingIcon = { Icon(Icons.Rounded.FileDownload, null) },
                                    onClick = {
                                        menuExpanded = false
                                        importLauncher.launch(arrayOf("text/x-vcard", "text/vcard", "*/*"))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_vcf)) },
                                    leadingIcon = { Icon(Icons.Rounded.FileUpload, null) },
                                    onClick = {
                                        menuExpanded = false
                                        scope.launch {
                                            val file = withContext(Dispatchers.IO) {
                                                val details = contacts.mapNotNull { ContactsRepository.loadDetail(context, it.id) }
                                                ContactsRepository.exportVcf(context, details, "CustomOS_Contacts.vcf")
                                            }
                                            val uri = FileProvider.getUriForFile(
                                                context,
                                                "com.customos.contacts.fileprovider",
                                                file,
                                            )
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/x-vcard"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(share, file.name))
                                        }
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            if (!pickMode && hasPerm) {
                ExtendedFloatingActionButton(
                    onClick = { editorPayload = ContactEditPayload() },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.new_contact)) },
                )
            }
        },
    ) { innerPadding ->
        if (!hasPerm) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Person, null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.permission_needed), fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            permLauncher.launch(
                                arrayOf(
                                    Manifest.permission.READ_CONTACTS,
                                    Manifest.permission.WRITE_CONTACTS,
                                    Manifest.permission.CALL_PHONE,
                                ),
                            )
                        },
                    ) { Text(stringResource(R.string.grant_permission)) }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search_contacts)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp),
                ) {
                    item {
                        FilterChip(
                            selected = filterTab == 0,
                            onClick = { filterTab = 0 },
                            label = { Text("${stringResource(R.string.filter_all)} (${contacts.size})") },
                        )
                    }
                    item {
                        FilterChip(
                            selected = filterTab == 1,
                            onClick = { filterTab = 1 },
                            label = { Text(stringResource(R.string.filter_favorites)) },
                            leadingIcon = { Icon(Icons.Rounded.Star, null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                    item {
                        FilterChip(
                            selected = filterTab == 2,
                            onClick = { filterTab = 2 },
                            label = { Text(stringResource(R.string.filter_google)) },
                            leadingIcon = { Icon(Icons.Rounded.CloudDone, null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                    item {
                        FilterChip(
                            selected = filterTab == 3,
                            onClick = { filterTab = 3 },
                            label = { Text(stringResource(R.string.filter_device)) },
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Person, null, modifier = Modifier.size(54.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.empty_contacts), fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.empty_contacts_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        grouped.forEach { (letter, list) ->
                            item(key = "hdr_$letter") {
                                Text(
                                    text = letter,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp),
                                )
                            }
                            items(list, key = { it.id }) { item ->
                                Card(
                                    onClick = {
                                        if (pickMode) {
                                            val uri = if (pickPhone) {
                                                ContactsRepository.getFirstPhoneUri(context, item.id)
                                                    ?: ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, item.id)
                                            } else {
                                                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, item.id)
                                            }
                                            onPickResult(uri)
                                        } else {
                                            selectedContactId = item.id
                                        }
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ContactAvatar(
                                            name = item.displayName,
                                            photoUri = item.photoUri,
                                            size = 44.dp,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.displayName.ifBlank { item.primaryPhone ?: stringResource(R.string.unnamed) },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            item.primaryPhone?.let { ph ->
                                                Text(
                                                    text = ph,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        if (item.starred) {
                                            Icon(
                                                Icons.Rounded.Star,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactAvatar(
    name: String,
    photoUri: String?,
    size: Dp,
) {
    val context = LocalContext.current
    val bitmap by remember(photoUri) {
        mutableStateOf<Bitmap?>(
            photoUri?.let { uriStr ->
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }.getOrNull()
            },
        )
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
        )
    } else {
        val letter = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = letter,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = if (size >= 80.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactDetailScreen(
    contactId: Long,
    onBack: () -> Unit,
    onEdit: (ContactDetail) -> Unit,
    onDeleted: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var detail by remember { mutableStateOf<ContactDetail?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(contactId) {
        detail = withContext(Dispatchers.IO) { ContactsRepository.loadDetail(context, contactId) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                title = {},
                actions = {
                    detail?.let { d ->
                        IconButton(
                            onClick = {
                                val nextStar = !d.starred
                                detail = d.copy(starred = nextStar)
                                scope.launch(Dispatchers.IO) {
                                    ContactsRepository.toggleStarred(context, d.id, nextStar)
                                }
                            },
                        ) {
                            Icon(
                                if (d.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = null,
                                tint = if (d.starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onEdit(d) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit))
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        val d = detail ?: return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ContactAvatar(name = d.displayName, photoUri = d.photoUri, size = 96.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = d.displayName.ifBlank { stringResource(R.string.unnamed) },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            if (d.company.isNotBlank() || d.jobTitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = listOf(d.jobTitle, d.company).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (d.accountType == "com.google") {
                        Icon(
                            Icons.Rounded.CloudDone,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = if (d.accountType == "com.google" && !d.accountName.isNullOrBlank()) {
                            "Google · ${d.accountName}"
                        } else {
                            stringResource(R.string.account_device)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // Quick action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val primaryPhone = d.phones.firstOrNull()?.first
                val primaryEmail = d.emails.firstOrNull()?.first

                QuickActionPill(
                    icon = Icons.Rounded.Call,
                    label = stringResource(R.string.call),
                    enabled = primaryPhone != null,
                    onClick = {
                        primaryPhone?.let {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$it")))
                        }
                    },
                )
                QuickActionPill(
                    icon = Icons.Rounded.Message,
                    label = stringResource(R.string.message),
                    enabled = primaryPhone != null,
                    onClick = {
                        primaryPhone?.let {
                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$it")))
                        }
                    },
                )
                QuickActionPill(
                    icon = Icons.Rounded.Email,
                    label = stringResource(R.string.email),
                    enabled = primaryEmail != null,
                    onClick = {
                        primaryEmail?.let {
                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$it")))
                        }
                    },
                )
                QuickActionPill(
                    icon = Icons.Rounded.Share,
                    label = stringResource(R.string.share_vcard),
                    enabled = true,
                    onClick = {
                        scope.launch {
                            val file = withContext(Dispatchers.IO) {
                                val safe = d.displayName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "contact" }
                                ContactsRepository.exportVcf(context, listOf(d), "$safe.vcf")
                            }
                            val uri = FileProvider.getUriForFile(context, "com.customos.contacts.fileprovider", file)
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/x-vcard"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, d.displayName))
                        }
                    },
                )
            }

            Spacer(Modifier.height(22.dp))

            if (d.phones.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            stringResource(R.string.phones),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        d.phones.forEach { (num, _) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")))
                                    },
                            ) {
                                Icon(Icons.Rounded.Call, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text(num, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("Phone", num))
                                        scope.launch { snackbar.showSnackbar(context.getString(R.string.copied)) }
                                    },
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (d.emails.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.emails),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        d.emails.forEach { (em, _) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$em")))
                                    },
                            ) {
                                Icon(Icons.Rounded.Email, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text(em, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (d.note.isNotBlank()) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.notes),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(d.note, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        scope.launch {
                            withContext(Dispatchers.IO) { ContactsRepository.deleteContact(context, contactId) }
                            onDeleted()
                        }
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun QuickActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(54.dp),
        ) {
            Icon(icon, contentDescription = label)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactEditorScreen(
    initial: ContactEditPayload,
    onCancel: () -> Unit,
    onSaved: (Long?) -> Unit,
) {
    BackHandler(onBack = onCancel)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localLabel = stringResource(R.string.account_device)
    val accounts = remember { ContactsRepository.listWritableAccounts(context, localLabel) }

    var selectedAccount by remember {
        mutableStateOf(
            accounts.firstOrNull { it.name == initial.accountName && it.type == initial.accountType }
                ?: accounts.first(),
        )
    }
    var name by remember { mutableStateOf(initial.displayName) }
    var phones by remember { mutableStateOf(initial.phones.ifEmpty { listOf("") }) }
    var emails by remember { mutableStateOf(initial.emails.ifEmpty { listOf("") }) }
    var company by remember { mutableStateOf(initial.company) }
    var jobTitle by remember { mutableStateOf(initial.jobTitle) }
    var note by remember { mutableStateOf(initial.note) }
    var photoBytes by remember { mutableStateOf(initial.photoBytes) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                photoBytes = withContext(Dispatchers.IO) { ContactsRepository.compressPhotoUri(context, uri) }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = null)
                    }
                },
                title = {
                    Text(
                        stringResource(
                            if (initial.existingContactId == null) R.string.new_contact else R.string.edit_contact,
                        ),
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    Button(
                        enabled = name.isNotBlank() || phones.any { it.isNotBlank() },
                        onClick = {
                            scope.launch {
                                val id = withContext(Dispatchers.IO) {
                                    ContactsRepository.saveContact(
                                        context,
                                        ContactEditPayload(
                                            existingContactId = initial.existingContactId,
                                            existingRawContactId = initial.existingRawContactId,
                                            accountName = selectedAccount.name,
                                            accountType = selectedAccount.type,
                                            displayName = name,
                                            phones = phones,
                                            emails = emails,
                                            company = company,
                                            jobTitle = jobTitle,
                                            note = note,
                                            photoBytes = photoBytes,
                                        ),
                                    )
                                }
                                onSaved(id)
                            }
                        },
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(R.string.save)) }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Photo picker
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Surface(
                    onClick = { photoPicker.launch("image/*") },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(88.dp),
                ) {
                    val bmp = remember(photoBytes) {
                        photoBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.PhotoCamera,
                                contentDescription = stringResource(R.string.change_photo),
                                modifier = Modifier.size(34.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            // Account chooser (for new contacts)
            if (initial.existingRawContactId == null && accounts.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = selectedAccount == acc,
                            onClick = { selectedAccount = acc },
                            label = { Text(acc.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.name_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Person, null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            phones.forEachIndexed { idx, ph ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = ph,
                        onValueChange = { v -> phones = phones.toMutableList().also { it[idx] = v } },
                        label = { Text(stringResource(R.string.phone_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Call, null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f),
                    )
                    if (phones.size > 1) {
                        IconButton(onClick = { phones = phones.toMutableList().also { it.removeAt(idx) } }) {
                            Icon(Icons.Rounded.Close, null)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { phones = phones + "" }) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_phone))
            }

            emails.forEachIndexed { idx, em ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = em,
                        onValueChange = { v -> emails = emails.toMutableList().also { it[idx] = v } },
                        label = { Text(stringResource(R.string.email_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Email, null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f),
                    )
                    if (emails.size > 1) {
                        IconButton(onClick = { emails = emails.toMutableList().also { it.removeAt(idx) } }) {
                            Icon(Icons.Rounded.Close, null)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { emails = emails + "" }) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_email))
            }

            OutlinedTextField(
                value = company,
                onValueChange = { company = it },
                label = { Text(stringResource(R.string.company_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Business, null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = jobTitle,
                onValueChange = { jobTitle = it },
                label = { Text(stringResource(R.string.title_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.note_hint)) },
                minLines = 3,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

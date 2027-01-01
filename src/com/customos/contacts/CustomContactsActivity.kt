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
import android.provider.ContactsContract.CommonDataKinds
import android.provider.Settings
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object AvatarCache {
    private val maxKb = minOf(
        (Runtime.getRuntime().maxMemory() / 1024L / 16L).toInt(),
        16 * 1024,
    ).coerceAtLeast(2048)

    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String?): Bitmap? = if (key.isNullOrBlank()) null else cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }

    fun evictAll() {
        cache.evictAll()
    }
}

class CustomContactsActivity : ComponentActivity() {
    private val intentState = mutableStateOf<Pair<Intent?, Int>>(null to 0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        intentState.value = intent to 1

        setContent {
            val (currentIntent, intentRevision) = intentState.value
            CustomContactsTheme {
                CustomContactsApp(
                    incomingIntent = currentIntent,
                    intentRevision = intentRevision,
                    onPickResult = { uri ->
                        setResult(Activity.RESULT_OK, Intent().setData(uri))
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intentState.value = intent to (intentState.value.second + 1)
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun CustomContactsApp(
    incomingIntent: Intent?,
    intentRevision: Int,
    onPickResult: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val action = incomingIntent?.action
    val pickMode = action == Intent.ACTION_PICK || action == Intent.ACTION_GET_CONTENT
    val pickPhone = incomingIntent?.type == CommonDataKinds.Phone.CONTENT_TYPE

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
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Favorites, 2=Google, 3=Device
    var selectedContactId by remember { mutableStateOf<Long?>(null) }
    var editorPayload by remember { mutableStateOf<ContactEditPayload?>(null) }
    var showDuplicates by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var groupingBusy by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var lastHandledRevision by remember { mutableIntStateOf(0) }

    fun toggleSelection(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedIds = emptySet()
    }

    fun reload() {
        if (!hasPerm) return
        scope.launch {
            contacts = withContext(Dispatchers.IO) { ContactsRepository.loadContacts(context) }
        }
    }

    LaunchedEffect(hasPerm) { reload() }

    LaunchedEffect(intentRevision, hasPerm) {
        if (intentRevision == 0 || intentRevision == lastHandledRevision) return@LaunchedEffect
        val intent = incomingIntent ?: return@LaunchedEffect
        when (intent.action) {
            Intent.ACTION_INSERT, Intent.ACTION_INSERT_OR_EDIT -> {
                lastHandledRevision = intentRevision
                val phoneExtra = intent.getStringExtra(ContactsContract.Intents.Insert.PHONE)
                val emailExtra = intent.getStringExtra(ContactsContract.Intents.Insert.EMAIL)
                editorPayload = ContactEditPayload(
                    displayName = intent.getStringExtra(ContactsContract.Intents.Insert.NAME).orEmpty(),
                    phones = listOfNotNull(phoneExtra?.let { LabeledValue(it, CommonDataKinds.Phone.TYPE_MOBILE) })
                        .ifEmpty { listOf(LabeledValue("", CommonDataKinds.Phone.TYPE_MOBILE)) },
                    emails = listOfNotNull(emailExtra?.let { LabeledValue(it, CommonDataKinds.Email.TYPE_HOME) }),
                    company = intent.getStringExtra(ContactsContract.Intents.Insert.COMPANY).orEmpty(),
                    jobTitle = intent.getStringExtra(ContactsContract.Intents.Insert.JOB_TITLE).orEmpty(),
                    address = intent.getStringExtra(ContactsContract.Intents.Insert.POSTAL).orEmpty(),
                    note = intent.getStringExtra(ContactsContract.Intents.Insert.NOTES).orEmpty(),
                )
                showDuplicates = false
            }
            Intent.ACTION_VIEW -> {
                if (!hasPerm) return@LaunchedEffect
                lastHandledRevision = intentRevision
                val dataUri = intent.data
                if (dataUri != null) {
                    val cid = withContext(Dispatchers.IO) { ContactsRepository.resolveContactId(context, dataUri) }
                    if (cid != null) {
                        selectedContactId = cid
                        editorPayload = null
                        showDuplicates = false
                    }
                }
            }
            Intent.ACTION_EDIT -> {
                if (!hasPerm) return@LaunchedEffect
                lastHandledRevision = intentRevision
                val dataUri = intent.data
                if (dataUri != null) {
                    val payload = withContext(Dispatchers.IO) {
                        val cid = ContactsRepository.resolveContactId(context, dataUri) ?: return@withContext null
                        val detail = ContactsRepository.loadDetail(context, cid) ?: return@withContext null
                        ContactsRepository.buildEditPayload(context, detail)
                    }
                    if (payload != null) {
                        editorPayload = payload
                        showDuplicates = false
                    }
                }
            }
            else -> {
                lastHandledRevision = intentRevision
            }
        }
    }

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
            onSaved = { savedId, photoUpdated ->
                if (photoUpdated) AvatarCache.evictAll()
                editorPayload = null
                reload()
                if (savedId != null) selectedContactId = savedId
            },
        )
        return
    }

    if (showDuplicates) {
        DuplicatesScreen(
            contacts = contacts,
            onBack = { showDuplicates = false },
            onMerged = {
                AvatarCache.evictAll()
                reload()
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
                scope.launch {
                    editorPayload = withContext(Dispatchers.IO) {
                        ContactsRepository.buildEditPayload(context, detail)
                    }
                }
            },
            onDeleted = {
                selectedContactId = null
                reload()
            },
            onUnlinked = {
                selectedContactId = null
                AvatarCache.evictAll()
                reload()
                scope.launch {
                    snackbar.showSnackbar(context.getString(R.string.contact_separated))
                }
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

    val sectionIndices = remember(grouped) {
        val map = LinkedHashMap<String, Int>()
        var idx = 0
        grouped.forEach { (letter, list) ->
            map[letter] = idx
            idx += 1 + list.size
        }
        map
    }
    val listState = rememberLazyListState()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                selectionMode = false
                                selectedIds = emptySet()
                            },
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.selected_count, selectedIds.size),
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    actions = {
                        Button(
                            enabled = selectedIds.size >= 2 && !groupingBusy,
                            onClick = {
                                val idsToLink = selectedIds.toList()
                                groupingBusy = true
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) {
                                        ContactsRepository.linkContacts(context, idsToLink)
                                    }
                                    groupingBusy = false
                                    selectionMode = false
                                    selectedIds = emptySet()
                                    if (ok) {
                                        AvatarCache.evictAll()
                                        reload()
                                        snackbar.showSnackbar(
                                            context.getString(R.string.contacts_grouped, idsToLink.size),
                                        )
                                    } else {
                                        snackbar.showSnackbar(context.getString(R.string.group_failed))
                                    }
                                }
                            },
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.group_selected_count, selectedIds.size))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            } else {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            stringResource(if (pickMode) R.string.pick_contact else R.string.app_name),
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    actions = {
                        if (!pickMode && hasPerm) {
                            IconButton(onClick = { showGroupDialog = true }) {
                                Icon(
                                    Icons.Rounded.Link,
                                    contentDescription = stringResource(R.string.group_duplicates),
                                )
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = null)
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.group_contacts)) },
                                        leadingIcon = { Icon(Icons.Rounded.SelectAll, null) },
                                        onClick = {
                                            menuExpanded = false
                                            selectionMode = true
                                            selectedIds = emptySet()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.group_duplicates)) },
                                        leadingIcon = { Icon(Icons.Rounded.Link, null) },
                                        onClick = {
                                            menuExpanded = false
                                            showGroupDialog = true
                                        },
                                    )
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
                                        text = { Text(stringResource(R.string.find_duplicates)) },
                                        leadingIcon = { Icon(Icons.Rounded.MergeType, null) },
                                        onClick = {
                                            menuExpanded = false
                                            showDuplicates = true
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
            }
        },
        floatingActionButton = {
            if (!pickMode && hasPerm && !selectionMode) {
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
                    val showIndex = sectionIndices.size > 1
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                end = if (showIndex) 24.dp else 0.dp,
                                bottom = 96.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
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
                                    val isSelected = item.id in selectedIds
                                    Card(
                                        shape = RoundedCornerShape(20.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (selectionMode && isSelected) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLow
                                            },
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(20.dp))
                                            .combinedClickable(
                                                onClick = {
                                                    if (selectionMode) {
                                                        toggleSelection(item.id)
                                                    } else if (pickMode) {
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
                                                onLongClick = {
                                                    if (!pickMode && !selectionMode) {
                                                        selectionMode = true
                                                        selectedIds = setOf(item.id)
                                                    }
                                                },
                                            ),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (selectionMode) {
                                                Checkbox(
                                                    checked = isSelected,
                                                    onCheckedChange = { toggleSelection(item.id) },
                                                )
                                                Spacer(Modifier.width(4.dp))
                                            }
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

                        if (showIndex) {
                            AlphabetFastScroller(
                                letters = sectionIndices.keys.toList(),
                                onLetterSelected = { letter ->
                                    sectionIndices[letter]?.let { targetIdx ->
                                        scope.launch { listState.scrollToItem(targetIdx) }
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGroupDialog) {
        GroupContactsDialog(
            onDismiss = { showGroupDialog = false },
            onStartManualGrouping = {
                showGroupDialog = false
                selectionMode = true
                selectedIds = emptySet()
            },
            onGrouped = { message ->
                AvatarCache.evictAll()
                reload()
                scope.launch { snackbar.showSnackbar(message) }
            },
        )
    }
}

@Composable
private fun GroupContactsDialog(
    onDismiss: () -> Unit,
    onStartManualGrouping: () -> Unit,
    onGrouped: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var candidateGroups by remember { mutableStateOf<List<List<ContactSummary>>>(emptyList()) }

    fun refreshCandidates() {
        scope.launch {
            loading = true
            candidateGroups = withContext(Dispatchers.IO) {
                ContactsRepository.findAutoGroupCandidates(context)
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { refreshCandidates() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.group_duplicates), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Manual grouping shortcut
                Card(
                    onClick = onStartManualGrouping,
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.SelectAll,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.group_manual_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.group_manual_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                            )
                        }
                    }
                }

                HorizontalDivider()

                // Automatic grouping section
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.group_auto_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = stringResource(R.string.group_auto_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                when {
                    loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                    candidateGroups.isEmpty() -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.no_auto_groups),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    else -> {
                        Button(
                            enabled = !busy,
                            onClick = {
                                val snapshot = candidateGroups
                                busy = true
                                scope.launch {
                                    val count = withContext(Dispatchers.IO) {
                                        ContactsRepository.autoGroupAll(context, snapshot)
                                    }
                                    busy = false
                                    refreshCandidates()
                                    if (count > 0) {
                                        onGrouped(context.getString(R.string.groups_auto_grouped, count))
                                    } else {
                                        onGrouped(context.getString(R.string.group_failed))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.group_all, candidateGroups.size))
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(
                                items = candidateGroups,
                                key = { grp -> grp.map { it.id }.sorted().joinToString("_") },
                            ) { group ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        group.forEach { member ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                ContactAvatar(
                                                    name = member.displayName,
                                                    photoUri = member.photoUri,
                                                    size = 32.dp,
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = member.displayName.ifBlank {
                                                            member.primaryPhone
                                                                ?: member.emails.firstOrNull()
                                                                ?: stringResource(R.string.unnamed)
                                                        },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val subtitle = member.primaryPhone ?: member.emails.firstOrNull()
                                                    if (!subtitle.isNullOrBlank()) {
                                                        Text(
                                                            text = subtitle,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (member.accountType == "com.google") {
                                                        "Google"
                                                    } else {
                                                        stringResource(R.string.filter_device)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                        ) {
                                            FilledTonalButton(
                                                enabled = !busy,
                                                onClick = {
                                                    val ids = group.map { it.id }
                                                    busy = true
                                                    scope.launch {
                                                        val ok = withContext(Dispatchers.IO) {
                                                            ContactsRepository.linkContacts(context, ids)
                                                        }
                                                        busy = false
                                                        refreshCandidates()
                                                        if (ok) {
                                                            onGrouped(
                                                                context.getString(R.string.contacts_grouped, ids.size),
                                                            )
                                                        } else {
                                                            onGrouped(context.getString(R.string.group_failed))
                                                        }
                                                    }
                                                },
                                            ) {
                                                Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(R.string.group_action))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
    )
}

@Composable
private fun AlphabetFastScroller(
    letters: List<String>,
    onLetterSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var railHeightPx by remember { mutableIntStateOf(0) }
    var activeLetter by remember { mutableStateOf<String?>(null) }

    fun letterForY(y: Float): String? {
        if (letters.isEmpty() || railHeightPx <= 0) return null
        val fraction = (y / railHeightPx.toFloat()).coerceIn(0f, 0.9999f)
        val idx = (fraction * letters.size).toInt().coerceIn(0, letters.lastIndex)
        return letters[idx]
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        activeLetter?.let { letter ->
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = letter,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .width(20.dp)
                    .padding(vertical = 6.dp)
                    .onSizeChanged { railHeightPx = it.height }
                    .pointerInput(letters) {
                        detectTapGestures { offset ->
                            letterForY(offset.y)?.let { letter ->
                                onLetterSelected(letter)
                            }
                        }
                    }
                    .pointerInput(letters) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                letterForY(offset.y)?.let { letter ->
                                    activeLetter = letter
                                    onLetterSelected(letter)
                                }
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                letterForY(change.position.y)?.let { letter ->
                                    if (letter != activeLetter) {
                                        activeLetter = letter
                                        onLetterSelected(letter)
                                    }
                                }
                            },
                            onDragEnd = { activeLetter = null },
                            onDragCancel = { activeLetter = null },
                        )
                    },
            ) {
                letters.forEach { letter ->
                    val isSelected = letter == activeLetter
                    Text(
                        text = letter,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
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
    var bitmap by remember(photoUri) { mutableStateOf(AvatarCache.get(photoUri)) }

    LaunchedEffect(photoUri) {
        if (photoUri.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        val cached = AvatarCache.get(photoUri)
        if (cached != null) {
            bitmap = cached
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(photoUri))?.use {
                    BitmapFactory.decodeStream(it)
                }
            }.getOrNull()
        }
        if (decoded != null) {
            AvatarCache.put(photoUri, decoded)
            bitmap = decoded
        }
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

@Composable
private fun phoneTypeLabel(type: Int, customLabel: String?): String = when (type) {
    CommonDataKinds.Phone.TYPE_CUSTOM -> customLabel?.takeIf { it.isNotBlank() } ?: stringResource(R.string.type_other)
    CommonDataKinds.Phone.TYPE_HOME -> stringResource(R.string.type_home)
    CommonDataKinds.Phone.TYPE_WORK -> stringResource(R.string.type_work)
    CommonDataKinds.Phone.TYPE_MOBILE -> stringResource(R.string.type_mobile)
    else -> stringResource(R.string.type_other)
}

@Composable
private fun emailTypeLabel(type: Int, customLabel: String?): String = when (type) {
    CommonDataKinds.Email.TYPE_CUSTOM -> customLabel?.takeIf { it.isNotBlank() } ?: stringResource(R.string.type_other)
    CommonDataKinds.Email.TYPE_HOME -> stringResource(R.string.type_home)
    CommonDataKinds.Email.TYPE_WORK -> stringResource(R.string.type_work)
    else -> stringResource(R.string.type_other)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DuplicatesScreen(
    contacts: List<ContactSummary>,
    onBack: () -> Unit,
    onMerged: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var groups by remember { mutableStateOf<List<DuplicateGroup>>(emptyList()) }
    var merging by remember { mutableStateOf(false) }

    LaunchedEffect(contacts) {
        groups = withContext(Dispatchers.Default) {
            ContactsRepository.findDuplicates(contacts)
        }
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
                title = {
                    Text(stringResource(R.string.duplicates_title), fontWeight = FontWeight.Bold)
                },
                actions = {
                    if (groups.isNotEmpty()) {
                        TextButton(
                            enabled = !merging,
                            onClick = {
                                val currentGroups = groups
                                merging = true
                                scope.launch {
                                    val totalMerged = withContext(Dispatchers.IO) {
                                        var count = 0
                                        currentGroups.forEach { g ->
                                            if (ContactsRepository.mergeContacts(context, g.contacts.map { it.id }) != null) {
                                                count += g.contacts.size
                                            }
                                        }
                                        count
                                    }
                                    merging = false
                                    onMerged()
                                    snackbar.showSnackbar(context.getString(R.string.merged_count, totalMerged))
                                }
                            },
                        ) {
                            Text(stringResource(R.string.merge_all), fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (groups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.no_duplicates), fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.no_duplicates_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                items(groups, key = { it.key }) { group ->
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (group.reason == DuplicateReason.PHONE) {
                                                R.string.duplicate_reason_phone
                                            } else {
                                                R.string.duplicate_reason_name
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                FilledTonalButton(
                                    enabled = !merging,
                                    onClick = {
                                        merging = true
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                ContactsRepository.mergeContacts(context, group.contacts.map { it.id })
                                            }
                                            merging = false
                                            onMerged()
                                            snackbar.showSnackbar(
                                                context.getString(R.string.merged_count, group.contacts.size),
                                            )
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.MergeType, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.merge))
                                }
                            }

                            group.contacts.forEach { member ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    ContactAvatar(
                                        name = member.displayName,
                                        photoUri = member.photoUri,
                                        size = 38.dp,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = member.displayName.ifBlank {
                                                member.primaryPhone ?: stringResource(R.string.unnamed)
                                            },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        member.primaryPhone?.let { ph ->
                                            Text(
                                                text = ph,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (member.accountType == "com.google") {
                                            "Google"
                                        } else {
                                            stringResource(R.string.filter_device)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactDetailScreen(
    contactId: Long,
    onBack: () -> Unit,
    onEdit: (ContactDetail) -> Unit,
    onDeleted: () -> Unit,
    onUnlinked: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var detail by remember { mutableStateOf<ContactDetail?>(null) }
    var rawContactCount by remember { mutableIntStateOf(1) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmUnlink by remember { mutableStateOf(false) }

    LaunchedEffect(contactId) {
        val (loadedDetail, count) = withContext(Dispatchers.IO) {
            ContactsRepository.loadDetail(context, contactId) to
                ContactsRepository.getRawContactCount(context, contactId)
        }
        detail = loadedDetail
        rawContactCount = count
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

            if (rawContactCount > 1) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Link,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.linked_contacts_badge, rawContactCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                    TextButton(
                        onClick = { confirmUnlink = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    ) {
                        Icon(
                            Icons.Rounded.LinkOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.separate),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Quick action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val primaryPhone = d.phones.firstOrNull()?.value
                val primaryEmail = d.emails.firstOrNull()?.value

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
                        d.phones.forEach { phone ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.value}")))
                                    },
                            ) {
                                Icon(Icons.Rounded.Call, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(phone.value, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = phoneTypeLabel(phone.type, phone.label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("Phone", phone.value))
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
                        d.emails.forEach { em ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${em.value}")))
                                    },
                            ) {
                                Icon(Icons.Rounded.Email, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(em.value, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = emailTypeLabel(em.type, em.label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (d.address.isNotBlank()) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.address),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching {
                                        val geo = Uri.parse("geo:0,0?q=${Uri.encode(d.address)}")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, geo))
                                    }
                                },
                        ) {
                            Icon(Icons.Rounded.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(d.address, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm?.setPrimaryClip(ClipData.newPlainText("Address", d.address))
                                    scope.launch { snackbar.showSnackbar(context.getString(R.string.copied)) }
                                },
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (d.birthday.isNotBlank()) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.birthday),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Cake, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(d.birthday, style = MaterialTheme.typography.bodyLarge)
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

    if (confirmUnlink) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text(stringResource(R.string.separate_confirm_title)) },
            text = { Text(stringResource(R.string.separate_confirm_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmUnlink = false
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                ContactsRepository.unlinkContact(context, contactId)
                            }
                            if (ok) {
                                onUnlinked()
                            } else {
                                snackbar.showSnackbar(context.getString(R.string.separate_failed))
                            }
                        }
                    },
                ) { Text(stringResource(R.string.separate)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnlink = false }) { Text(stringResource(R.string.cancel)) }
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
    onSaved: (Long?, Boolean) -> Unit,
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
    var phones by remember {
        mutableStateOf(initial.phones.ifEmpty { listOf(LabeledValue("", CommonDataKinds.Phone.TYPE_MOBILE)) })
    }
    var emails by remember {
        mutableStateOf(initial.emails.ifEmpty { listOf(LabeledValue("", CommonDataKinds.Email.TYPE_HOME)) })
    }
    var company by remember { mutableStateOf(initial.company) }
    var jobTitle by remember { mutableStateOf(initial.jobTitle) }
    var address by remember { mutableStateOf(initial.address) }
    var birthday by remember { mutableStateOf(initial.birthday) }
    var note by remember { mutableStateOf(initial.note) }
    var photoBytes by remember { mutableStateOf(initial.photoBytes) }
    var photoChanged by remember { mutableStateOf(initial.photoChanged) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(photoBytes) {
        val bytes = photoBytes
        previewBitmap = if (bytes != null) {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
            }
        } else {
            null
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = withContext(Dispatchers.IO) { ContactsRepository.compressPhotoUri(context, uri) }
                if (compressed != null) {
                    photoBytes = compressed
                    photoChanged = true
                }
            }
        }
    }

    val phoneTypeChoices = listOf(
        CommonDataKinds.Phone.TYPE_MOBILE to stringResource(R.string.type_mobile),
        CommonDataKinds.Phone.TYPE_HOME to stringResource(R.string.type_home),
        CommonDataKinds.Phone.TYPE_WORK to stringResource(R.string.type_work),
        CommonDataKinds.Phone.TYPE_OTHER to stringResource(R.string.type_other),
    )
    val emailTypeChoices = listOf(
        CommonDataKinds.Email.TYPE_HOME to stringResource(R.string.type_home),
        CommonDataKinds.Email.TYPE_WORK to stringResource(R.string.type_work),
        CommonDataKinds.Email.TYPE_OTHER to stringResource(R.string.type_other),
    )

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
                        enabled = name.isNotBlank() || phones.any { it.value.isNotBlank() },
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
                                            address = address,
                                            birthday = birthday,
                                            note = note,
                                            photoBytes = photoBytes,
                                            photoChanged = photoChanged,
                                        ),
                                    )
                                }
                                onSaved(id, photoChanged)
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
                    val bmp = previewBitmap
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
                var typeMenuOpen by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = ph.value,
                        onValueChange = { v ->
                            phones = phones.toMutableList().also { it[idx] = ph.copy(value = v) }
                        },
                        label = { Text(stringResource(R.string.phone_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Call, null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { typeMenuOpen = true },
                            label = {
                                Text(
                                    phoneTypeLabel(ph.type, ph.label),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                        DropdownMenu(
                            expanded = typeMenuOpen,
                            onDismissRequest = { typeMenuOpen = false },
                        ) {
                            phoneTypeChoices.forEach { (typeId, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        typeMenuOpen = false
                                        phones = phones.toMutableList().also {
                                            it[idx] = ph.copy(type = typeId, label = null)
                                        }
                                    },
                                )
                            }
                        }
                    }
                    if (phones.size > 1) {
                        IconButton(onClick = { phones = phones.toMutableList().also { it.removeAt(idx) } }) {
                            Icon(Icons.Rounded.Close, null)
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { phones = phones + LabeledValue("", CommonDataKinds.Phone.TYPE_MOBILE) },
            ) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_phone))
            }

            emails.forEachIndexed { idx, em ->
                var typeMenuOpen by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = em.value,
                        onValueChange = { v ->
                            emails = emails.toMutableList().also { it[idx] = em.copy(value = v) }
                        },
                        label = { Text(stringResource(R.string.email_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Email, null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { typeMenuOpen = true },
                            label = {
                                Text(
                                    emailTypeLabel(em.type, em.label),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                        DropdownMenu(
                            expanded = typeMenuOpen,
                            onDismissRequest = { typeMenuOpen = false },
                        ) {
                            emailTypeChoices.forEach { (typeId, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        typeMenuOpen = false
                                        emails = emails.toMutableList().also {
                                            it[idx] = em.copy(type = typeId, label = null)
                                        }
                                    },
                                )
                            }
                        }
                    }
                    if (emails.size > 1) {
                        IconButton(onClick = { emails = emails.toMutableList().also { it.removeAt(idx) } }) {
                            Icon(Icons.Rounded.Close, null)
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { emails = emails + LabeledValue("", CommonDataKinds.Email.TYPE_HOME) },
            ) {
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
                value = address,
                onValueChange = { address = it },
                label = { Text(stringResource(R.string.address_hint)) },
                leadingIcon = { Icon(Icons.Rounded.LocationOn, null) },
                minLines = 2,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = birthday,
                onValueChange = { birthday = it },
                label = { Text(stringResource(R.string.birthday_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Cake, null) },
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

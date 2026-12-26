package com.example.simbasapp.ui.announcement

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.remote.response.AnnouncementItem
import com.example.simbasapp.data.remote.response.announcementCategoryLabel
import com.example.simbasapp.ui.components.EmptyStateCard
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.RoleBadge
import com.example.simbasapp.ui.theme.HrAdminPurpleAccent
import com.example.simbasapp.ui.theme.HrAdminPurpleContainer
import com.example.simbasapp.utils.toFormattedDateTime

private val announcementCategories = listOf(
    "PENTING",
    "HR_KEBIJAKAN",
    "ACARA",
    "UMUM"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnouncementListScreen(
    canManageAnnouncements: Boolean,
    viewModel: AnnouncementViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val announcementsState by viewModel.announcementsState.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val actionState by viewModel.actionState.collectAsState()

    var showAddDialog by remember { mutableStateOf(false) }
    var selectedAnnouncement by remember { mutableStateOf<AnnouncementItem?>(null) }
    var deleteCandidate by remember { mutableStateOf<AnnouncementItem?>(null) }

    LaunchedEffect(actionState) {
        when (val state = actionState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                showAddDialog = false
                deleteCandidate = null
                viewModel.resetActionState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetActionState()
            }
            else -> Unit
        }
    }

    if (showAddDialog) {
        AddAnnouncementDialog(
            isSubmitting = actionState is Result.Loading,
            onDismiss = { showAddDialog = false },
            onSubmit = { title, content, category, isPinned ->
                viewModel.createAnnouncement(title, content, category, isPinned)
            }
        )
    }

    selectedAnnouncement?.let { item ->
        AnnouncementDetailDialog(
            announcement = item,
            onDismiss = { selectedAnnouncement = null }
        )
    }

    deleteCandidate?.let { item ->
        AlertDialog(
            onDismissRequest = { if (actionState !is Result.Loading) deleteCandidate = null },
            title = { Text("Hapus Pengumuman?") },
            text = {
                Text("Pengumuman \"${item.title}\" akan dihapus permanen dari sistem.")
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteAnnouncement(item.id) },
                    enabled = actionState !is Result.Loading,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (actionState is Result.Loading) "Menghapus..." else "Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteCandidate = null },
                    enabled = actionState !is Result.Loading
                ) {
                    Text("Batal")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Pengumuman Perusahaan", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (canManageAnnouncements) {
                                "Kelola info resmi & pengingat perusahaan"
                            } else {
                                "Informasi resmi dari HR & Manajemen"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadAnnouncements(manual = true) },
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat Ulang")
                    }
                }
            )
        },
        floatingActionButton = {
            if (canManageAnnouncements) {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Buat Pengumuman") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { viewModel.selectCategory(null) },
                        label = { Text("Semua") }
                    )
                }
                items(announcementCategories) { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { viewModel.selectCategory(category) },
                        label = { Text(announcementCategoryLabel(category)) }
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.loadAnnouncements(manual = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                when (val state = announcementsState) {
                    is Result.Loading -> LoadingIndicator()
                    is Result.Error -> ErrorView(
                        message = state.error,
                        onRetry = { viewModel.loadAnnouncements(manual = false) }
                    )
                    is Result.Success -> {
                        if (state.data.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp)
                            ) {
                                EmptyStateCard(
                                    icon = Icons.Default.Campaign,
                                    title = "Belum Ada Pengumuman",
                                    description = if (canManageAnnouncements) {
                                        "Tekan tombol 'Buat Pengumuman' untuk membagikan informasi kepada karyawan."
                                    } else {
                                        "Belum ada pengumuman perusahaan untuk kategori ini."
                                    }
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 4.dp,
                                    bottom = 88.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(state.data, key = { it.id }) { item ->
                                    AnnouncementManagementCard(
                                        item = item,
                                        canManage = canManageAnnouncements,
                                        isActionLoading = actionState is Result.Loading,
                                        onClick = { selectedAnnouncement = item },
                                        onTogglePin = {
                                            viewModel.updateAnnouncementStatus(
                                                announcementId = item.id,
                                                isPinned = !item.isPinned,
                                                isActive = item.isActive
                                            )
                                        },
                                        onToggleActive = {
                                            viewModel.updateAnnouncementStatus(
                                                announcementId = item.id,
                                                isPinned = item.isPinned,
                                                isActive = !item.isActive
                                            )
                                        },
                                        onDelete = { deleteCandidate = item }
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

@Composable
private fun AnnouncementManagementCard(
    item: AnnouncementItem,
    canManage: Boolean,
    isActionLoading: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnnouncementCategoryChip(category = item.category)
                    if (item.isPinned) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = HrAdminPurpleContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = null,
                                    tint = HrAdminPurpleAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Disematkan",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = HrAdminPurpleAccent
                                )
                            }
                        }
                    }
                    if (!item.isActive) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "Diarsipkan",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (item.authorRole.isNotBlank()) {
                    RoleBadge(role = item.authorRole)
                }
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = item.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        if (item.authorName.isNotBlank()) append(item.authorName) else append("Manajemen")
                        if (item.createdAt.isNotBlank()) {
                            append(" • ")
                            append(item.createdAt.toFormattedDateTime())
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (canManage) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onTogglePin,
                        enabled = !isActionLoading
                    ) {
                        Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (item.isPinned) "Lepas Pin" else "Sematkan")
                    }
                    TextButton(
                        onClick = onToggleActive,
                        enabled = !isActionLoading
                    ) {
                        Icon(
                            imageVector = if (item.isActive) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (item.isActive) "Arsipkan" else "Aktifkan")
                    }
                    IconButton(
                        onClick = onDelete,
                        enabled = !isActionLoading
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Hapus Pengumuman",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnnouncementCategoryChip(category: String) {
    val isImportant = category.equals("PENTING", ignoreCase = true)
    val isPolicy = category.equals("HR_KEBIJAKAN", ignoreCase = true)
    val containerColor = when {
        isImportant -> MaterialTheme.colorScheme.errorContainer
        isPolicy -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when {
        isImportant -> MaterialTheme.colorScheme.onErrorContainer
        isPolicy -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor
    ) {
        Text(
            text = announcementCategoryLabel(category),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun AnnouncementDetailDialog(
    announcement: AnnouncementItem,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnnouncementCategoryChip(category = announcement.category)
                    if (announcement.authorRole.isNotBlank()) {
                        RoleBadge(role = announcement.authorRole)
                    }
                }
                Text(
                    text = announcement.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = announcement.content,
                    style = MaterialTheme.typography.bodyMedium
                )
                HorizontalDivider()
                Text(
                    text = buildString {
                        append("Dipublikasikan oleh ")
                        append(announcement.authorName.ifBlank { "HR / Manajemen" })
                        if (announcement.createdAt.isNotBlank()) {
                            append(" pada ")
                            append(announcement.createdAt.toFormattedDateTime())
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAnnouncementDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("UMUM") }
    var isPinned by remember { mutableStateOf(false) }

    val isTitleValid = title.trim().length in 3..140
    val isContentValid = content.trim().length >= 5

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = { Text("Buat Pengumuman Perusahaan", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 140) title = it },
                    label = { Text("Judul Pengumuman") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    isError = title.isNotEmpty() && !isTitleValid,
                    supportingText = { Text("Minimal 3 karakter (${title.trim().length}/140)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Kategori",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    announcementCategories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(announcementCategoryLabel(cat)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Isi Pengumuman") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(12.dp),
                    isError = content.isNotEmpty() && !isContentValid,
                    supportingText = { Text("Minimal 5 karakter") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sematkan di Beranda", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Tampilkan paling atas di beranda seluruh karyawan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isPinned,
                        onCheckedChange = { isPinned = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(title.trim(), content.trim(), category, isPinned) },
                enabled = !isSubmitting && isTitleValid && isContentValid
            ) {
                Text(if (isSubmitting) "Menerbitkan..." else "Publikasikan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Batal")
            }
        }
    )
}

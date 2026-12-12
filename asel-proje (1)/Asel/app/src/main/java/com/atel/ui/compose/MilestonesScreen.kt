package com.atel.ui.compose

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.atel.data.AselDatabase
import com.atel.data.Milestone
import com.atel.data.PhotoManager
import com.atel.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MilestonesScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { AselDatabase.getInstance(context) }
    
    var milestones by remember { mutableStateOf<List<Milestone>>(emptyList()) }
    var selectedFilter by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf<Milestone?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }

    // Load milestones
    LaunchedEffect(Unit) {
        isLoading = true
        milestones = withContext(Dispatchers.IO) {
            database.milestoneDao().getAllMilestones()
        }
        isLoading = false
    }

    // Filter milestones
    val filteredMilestones = remember(milestones, selectedFilter) {
        if (selectedFilter == null) milestones
        else milestones.filter { it.type == selectedFilter }
    }

    GradientBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "İlk Anlar",
                            style = MaterialTheme.typography.headlineMedium
                        )
                    },
                    actions = {
                        // Export button
                        IconButton(onClick = { showExportDialog = true }) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = "Dışa Aktar",
                                tint = Primary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    )
                )
            },
            floatingActionButton = {
                PulsingFab(
                    onClick = { showAddDialog = true },
                    icon = { Icon(Icons.Default.Add, "Ekle") },
                    modifier = Modifier.padding(bottom = 70.dp) // Navigation bar için space
                )
            },
            floatingActionButtonPosition = FabPosition.End
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // Filter Chips
                LazyRow(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        SoftChip(
                            label = "Hepsi",
                            selected = selectedFilter == null,
                            onClick = { selectedFilter = null },
                            icon = { Icon(Icons.Default.Star, null, Modifier.size(18.dp)) }
                        )
                    }
                    items(getMilestoneCategories()) { category ->
                        SoftChip(
                            label = category.label,
                            selected = selectedFilter == category.type,
                            onClick = { selectedFilter = category.type },
                            icon = {
                                Icon(
                                    category.icon,
                                    null,
                                    Modifier.size(18.dp)
                                )
                            }
                        )
                    }
                }

                // Content
                when {
                    isLoading -> LoadingState()
                    filteredMilestones.isEmpty() -> EmptyState(selectedFilter != null)
                    else -> MilestoneList(
                        milestones = filteredMilestones,
                        onEdit = { milestone -> showEditDialog = milestone },
                        onShare = { milestone -> shareMilestone(context, milestone) }
                    )
                }
            }
        }

        // Add Dialog
        if (showAddDialog) {
            AddMilestoneDialog(
                onDismiss = { showAddDialog = false },
                onSave = { milestone ->
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            database.milestoneDao().insertMilestone(milestone)
                        }
                        // Reload
                        milestones = withContext(Dispatchers.IO) {
                            database.milestoneDao().getAllMilestones()
                        }
                        showAddDialog = false
                    }
                }
            )
        }

        // Edit Dialog
        showEditDialog?.let { milestone ->
            EditMilestoneDialog(
                milestone = milestone,
                onDismiss = { showEditDialog = null },
                onSave = { updated ->
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            database.milestoneDao().updateMilestone(updated)
                        }
                        // Reload
                        milestones = withContext(Dispatchers.IO) {
                            database.milestoneDao().getAllMilestones()
                        }
                        showEditDialog = null
                    }
                },
                onDelete = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            database.milestoneDao().deleteMilestone(milestone)
                        }
                        // Reload
                        milestones = withContext(Dispatchers.IO) {
                            database.milestoneDao().getAllMilestones()
                        }
                        showEditDialog = null
                    }
                }
            )
        }

        // Export Dialog
        if (showExportDialog) {
            ExportDialog(
                milestones = milestones,
                onDismiss = { showExportDialog = false }
            )
        }
    }
}

@Composable
fun MilestoneList(
    milestones: List<Milestone>,
    onEdit: (Milestone) -> Unit,
    onShare: (Milestone) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(milestones) { milestone ->
            MilestoneCard(
                milestone = milestone,
                isLast = milestone == milestones.last(),
                onEdit = { onEdit(milestone) },
                onShare = { onShare(milestone) }
            )
        }
    }
}

@Composable
fun MilestoneCard(
    milestone: Milestone,
    isLast: Boolean,
    onEdit: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale("tr")) }
    
    // Parse photos
    val photoFileNames = remember(milestone.photos) {
        try {
            val jsonArray = JSONArray(milestone.photos)
            (0 until jsonArray.length()).map { jsonArray.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth()
    ) {
        // Timeline indicator
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(end = 16.dp)
        ) {
            Surface(
                modifier = Modifier.size(16.dp),
                shape = CircleShape,
                color = Primary,
                shadowElevation = 4.dp
            ) {}
            
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(100.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(Primary, Primary.copy(alpha = 0.3f))
                            )
                        )
                )
            }
        }

        // Card content
        GlassCard(
            modifier = Modifier
                .weight(1f)
                .animateContentSize()
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    getMilestoneIcon(milestone.type),
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(PrimaryLight)
                        .padding(8.dp),
                    tint = Primary
                )
                
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                ) {
                    Text(
                        text = milestone.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = OnSurface
                    )
                    
                    val ageStr = getAgeString(milestone.ageInDays)
                    Text(
                        text = "${dateFormat.format(Date(milestone.date))} • $ageStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnSurfaceVariant
                    )
                }

                if (milestone.celebrated) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = "Kutlandı",
                        modifier = Modifier.size(24.dp),
                        tint = Accent
                    )
                }
            }

            // Description
            if (milestone.description.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = milestone.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurfaceVariant,
                    lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                )
            }

            // Photos
            if (photoFileNames.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                PhotoGrid(photoFileNames)
            }

            // Actions
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onShare) {
                    Icon(Icons.Default.Share, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paylaş")
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Düzenle")
                }
            }
        }
    }
}

@Composable
fun PhotoGrid(photoFileNames: List<String>) {
    val context = LocalContext.current
    
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier.height(((photoFileNames.size / 4 + 1) * 90).dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        userScrollEnabled = false
    ) {
        items(photoFileNames) { fileName ->
            val photoFile = File(context.filesDir, "milestones/$fileName")
            
            AsyncImage(
                model = photoFile,
                contentDescription = null,
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceVariant),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
fun LoadingState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Primary)
            Spacer(Modifier.height(16.dp))
            Text("Yükleniyor...", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun EmptyState(isFiltered: Boolean) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                Icons.Default.Star,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = SurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (isFiltered) "Bu kategoride an yok" else "Henüz ilk an eklenmemiş",
                style = MaterialTheme.typography.titleMedium,
                color = OnSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isFiltered) "Farklı bir kategori seçin" else "Özel anları kaydetmeye başlayın",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )
        }
    }
}

// Helper functions
data class MilestoneCategory(val type: String, val label: String, val icon: ImageVector)

fun getMilestoneCategories() = listOf(
    MilestoneCategory("smile", "Gülümseme", Icons.Default.Face),
    MilestoneCategory("roll", "Dönme", Icons.Default.Refresh),
    MilestoneCategory("sit", "Oturma", Icons.Default.Chair),
    MilestoneCategory("crawl", "Emekleme", Icons.Default.BabyChangingStation),
    MilestoneCategory("stand", "Ayakta", Icons.Default.Accessibility),
    MilestoneCategory("walk", "Adım", Icons.Default.DirectionsWalk),
    MilestoneCategory("word", "Kelime", Icons.Default.Chat),
    MilestoneCategory("tooth", "Diş", Icons.Default.Cake)
)

fun getMilestoneIcon(type: String): ImageVector {
    return getMilestoneCategories().find { it.type == type }?.icon ?: Icons.Default.Star
}

fun getAgeString(ageInDays: Int): String {
    return when {
        ageInDays < 30 -> "$ageInDays günlük"
        ageInDays < 365 -> "${ageInDays / 30} aylık"
        else -> {
            val years = ageInDays / 365
            val months = (ageInDays % 365) / 30
            "$years yaş $months ay"
        }
    }
}

fun shareMilestone(context: android.content.Context, milestone: Milestone) {
    val dateFormat = SimpleDateFormat("dd MMMM yyyy", Locale("tr"))
    val shareText = """
        ${milestone.title}
        
        ${milestone.description}
        
        Tarih: ${dateFormat.format(Date(milestone.date))}
        Yaş: ${getAgeString(milestone.ageInDays)}
        
        #ASEL #BabyMonitor #İlkAnlar
    """.trimIndent()

    val shareIntent = android.content.Intent().apply {
        action = android.content.Intent.ACTION_SEND
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, shareText)
    }
    context.startActivity(android.content.Intent.createChooser(shareIntent, "Paylaş"))
}

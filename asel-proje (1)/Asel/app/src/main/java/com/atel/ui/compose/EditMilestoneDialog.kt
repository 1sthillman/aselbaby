package com.atel.ui.compose

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.atel.data.Milestone
import com.atel.data.PhotoManager
import com.atel.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditMilestoneDialog(
    milestone: Milestone,
    onDismiss: () -> Unit,
    onSave: (Milestone) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    var selectedCategory by remember { mutableStateOf(milestone.type) }
    var title by remember { mutableStateOf(milestone.title) }
    var description by remember { mutableStateOf(milestone.description) }
    var selectedDate by remember { mutableStateOf(milestone.date) }
    
    // Parse existing photos
    val existingPhotos = remember {
        try {
            val jsonArray = JSONArray(milestone.photos)
            (0 until jsonArray.length()).map { jsonArray.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }
    var photoFileNames by remember { mutableStateOf(existingPhotos) }
    
    var showDeleteConfirm by remember { mutableStateOf(false) }
    
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale("tr")) }
    
    // Camera
    var photoFileForCamera by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && photoFileForCamera != null) {
            scope.launch(Dispatchers.IO) {
                val uri = Uri.fromFile(photoFileForCamera)
                val fileName = PhotoManager.savePhotoFromUri(context, uri)
                if (fileName != null) {
                    photoFileNames = photoFileNames + fileName
                }
                photoFileForCamera?.delete()
                photoFileForCamera = null
            }
        }
    }
    
    // Gallery
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                val fileName = PhotoManager.savePhotoFromUri(context, it)
                if (fileName != null) {
                    photoFileNames = photoFileNames + fileName
                }
            }
        }
    }
    
    // Permissions
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera(context) { file ->
                photoFileForCamera = file
                val uri = FileProvider.getUriForFile(context, "com.atel.fileprovider", file)
                cameraLauncher.launch(uri)
            }
        }
    }
    
    val galleryPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            galleryLauncher.launch("image/*")
        }
    }
    
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.9f),
            shape = RoundedCornerShape(28.dp),
            color = Surface,
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                colors = listOf(Primary, Secondary)
                            )
                        )
                        .padding(24.dp)
                ) {
                    Text(
                        "İlk Anı Düzenle",
                        style = MaterialTheme.typography.headlineSmall,
                        color = OnPrimary
                    )
                    
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Delete button
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, "Sil", tint = Error)
                        }
                        
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, "Kapat", tint = OnPrimary)
                        }
                    }
                }
                
                Column(modifier = Modifier.padding(24.dp)) {
                    // Category Selection
                    Text(
                        "Kategori",
                        style = MaterialTheme.typography.titleMedium,
                        color = OnSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.height(200.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(getMilestoneCategories()) { category ->
                            CategoryCard(
                                category = category,
                                selected = selectedCategory == category.type,
                                onClick = { selectedCategory = category.type }
                            )
                        }
                    }
                    
                    Spacer(Modifier.height(24.dp))
                    
                    // Date
                    OutlinedButton(
                        onClick = { /* Date picker would go here */ },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SurfaceVariant
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.DateRange, null)
                        Spacer(Modifier.width(8.dp))
                        Text(dateFormat.format(Date(selectedDate)))
                    }
                    
                    Spacer(Modifier.height(16.dp))
                    
                    // Title
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Başlık") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Primary,
                            unfocusedBorderColor = SurfaceVariant
                        )
                    )
                    
                    Spacer(Modifier.height(16.dp))
                    
                    // Description
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Açıklama (İsteğe bağlı)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        shape = RoundedCornerShape(16.dp),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Primary,
                            unfocusedBorderColor = SurfaceVariant
                        )
                    )
                    
                    Spacer(Modifier.height(24.dp))
                    
                    // Photos
                    Text(
                        "Fotoğraflar",
                        style = MaterialTheme.typography.titleMedium,
                        color = OnSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PhotoActionCard(
                            icon = Icons.Default.CameraAlt,
                            label = "Kamera",
                            onClick = {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        
                        PhotoActionCard(
                            icon = Icons.Default.PhotoLibrary,
                            label = "Galeri",
                            onClick = {
                                val permission = if (android.os.Build.VERSION.SDK_INT >= 33) {
                                    Manifest.permission.READ_MEDIA_IMAGES
                                } else {
                                    Manifest.permission.READ_EXTERNAL_STORAGE
                                }
                                galleryPermissionLauncher.launch(permission)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    
                    // Photo grid
                    if (photoFileNames.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.height(((photoFileNames.size / 4 + 1) * 90).dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            userScrollEnabled = false
                        ) {
                            items(photoFileNames) { fileName ->
                                PhotoThumbnail(
                                    fileName = fileName,
                                    onDelete = {
                                        PhotoManager.deletePhoto(context, fileName)
                                        photoFileNames = photoFileNames - fileName
                                    }
                                )
                            }
                        }
                    }
                    
                    Spacer(Modifier.height(32.dp))
                    
                    // Save button
                    SpringButton(
                        text = "Kaydet",
                        onClick = {
                            if (title.isNotBlank()) {
                                val photosJson = JSONArray(photoFileNames).toString()
                                val updated = milestone.copy(
                                    type = selectedCategory,
                                    title = title,
                                    description = description,
                                    date = selectedDate,
                                    photos = photosJson
                                )
                                onSave(updated)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = title.isNotBlank()
                    )
                }
            }
        }
    }

    // Delete confirmation dialog
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            icon = { Icon(Icons.Default.Warning, null, tint = Error) },
            title = { Text("İlk Anı Sil") },
            text = { Text("Bu ilk anı silmek istediğinize emin misiniz? Bu işlem geri alınamaz.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Error)
                ) {
                    Text("Sil")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("İptal")
                }
            }
        )
    }
}

private fun launchCamera(context: android.content.Context, onFileReady: (File) -> Unit) {
    val photosDir = File(context.filesDir, "milestones")
    if (!photosDir.exists()) {
        photosDir.mkdirs()
    }
    val tempFile = File(photosDir, "temp_${System.currentTimeMillis()}.jpg")
    onFileReady(tempFile)
}

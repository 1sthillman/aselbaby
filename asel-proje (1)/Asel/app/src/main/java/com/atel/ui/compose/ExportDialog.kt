package com.atel.ui.compose

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.atel.data.Milestone
import com.atel.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@Composable
fun ExportDialog(
    milestones: List<Milestone>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }
    var exportType by remember { mutableStateOf<String?>(null) }
    
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(28.dp),
            color = Surface,
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = Primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "İlk Anları Dışa Aktar",
                        style = MaterialTheme.typography.headlineSmall,
                        color = OnSurface
                    )
                }
                
                Spacer(Modifier.height(16.dp))
                
                Text(
                    "${milestones.size} ilk an dışa aktarılacak",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurfaceVariant
                )
                
                Spacer(Modifier.height(24.dp))
                
                if (isExporting) {
                    // Loading state
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Primary)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Dışa aktarılıyor...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    // Export options
                    ExportOptionCard(
                        icon = Icons.Default.PictureAsPdf,
                        title = "PDF Olarak Aktar",
                        description = "Fotoğraflı PDF dökümanı oluştur",
                        onClick = {
                            isExporting = true
                            exportType = "PDF"
                            scope.launch {
                                val file = exportToPDF(context, milestones)
                                isExporting = false
                                if (file != null) {
                                    shareFile(context, file, "application/pdf")
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, "PDF oluşturulamadı", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                    
                    Spacer(Modifier.height(12.dp))
                    
                    ExportOptionCard(
                        icon = Icons.Default.FolderZip,
                        title = "ZIP Olarak Aktar",
                        description = "Tüm fotoğrafları ve bilgileri arşivle",
                        onClick = {
                            isExporting = true
                            exportType = "ZIP"
                            scope.launch {
                                val file = exportToZIP(context, milestones)
                                isExporting = false
                                if (file != null) {
                                    shareFile(context, file, "application/zip")
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, "ZIP oluşturulamadı", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
                
                Spacer(Modifier.height(24.dp))
                
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("İptal")
                }
            }
        }
    }
}

@Composable
fun ExportOptionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .bounceClick { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = SurfaceVariant,
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(12.dp),
                color = Primary.copy(alpha = 0.2f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = Primary
                    )
                }
            }
            
            Spacer(Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = OnSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant
                )
            }
            
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = OnSurfaceVariant
            )
        }
    }
}

suspend fun exportToPDF(context: android.content.Context, milestones: List<Milestone>): File? {
    return withContext(Dispatchers.IO) {
        try {
            val pdfDocument = PdfDocument()
            val dateFormat = SimpleDateFormat("dd MMMM yyyy", Locale("tr"))
            
            milestones.forEachIndexed { index, milestone ->
                // Create page
                val pageInfo = PdfDocument.PageInfo.Builder(595, 842, index + 1).create() // A4 size
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                val paint = Paint()
                
                // Draw title
                paint.textSize = 24f
                paint.isFakeBoldText = true
                canvas.drawText(milestone.title, 50f, 100f, paint)
                
                // Draw date
                paint.textSize = 14f
                paint.isFakeBoldText = false
                canvas.drawText(dateFormat.format(Date(milestone.date)), 50f, 130f, paint)
                
                // Draw description
                paint.textSize = 12f
                var yPosition = 170f
                val maxWidth = 495f
                val words = milestone.description.split(" ")
                var line = ""
                
                words.forEach { word ->
                    val testLine = if (line.isEmpty()) word else "$line $word"
                    if (paint.measureText(testLine) > maxWidth) {
                        canvas.drawText(line, 50f, yPosition, paint)
                        line = word
                        yPosition += 20f
                    } else {
                        line = testLine
                    }
                }
                if (line.isNotEmpty()) {
                    canvas.drawText(line, 50f, yPosition, paint)
                    yPosition += 30f
                }
                
                // Draw photos
                val photoFileNames = try {
                    val jsonArray = JSONArray(milestone.photos)
                    (0 until jsonArray.length()).map { jsonArray.getString(it) }
                } catch (e: Exception) {
                    emptyList()
                }
                
                var xPhoto = 50f
                var yPhoto = yPosition + 20f
                photoFileNames.take(4).forEach { fileName ->
                    val photoFile = File(context.filesDir, "milestones/$fileName")
                    if (photoFile.exists()) {
                        val bitmap = BitmapFactory.decodeFile(photoFile.absolutePath)
                        val scaledBitmap = Bitmap.createScaledBitmap(bitmap, 120, 120, true)
                        canvas.drawBitmap(scaledBitmap, xPhoto, yPhoto, paint)
                        xPhoto += 130f
                        if (xPhoto > 500f) {
                            xPhoto = 50f
                            yPhoto += 130f
                        }
                        scaledBitmap.recycle()
                        bitmap.recycle()
                    }
                }
                
                pdfDocument.finishPage(page)
            }
            
            // Save PDF
            val exportsDir = File(context.getExternalFilesDir(null), "exports")
            if (!exportsDir.exists()) exportsDir.mkdirs()
            
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val pdfFile = File(exportsDir, "ilk_anlar_$timestamp.pdf")
            
            FileOutputStream(pdfFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
            pdfDocument.close()
            
            pdfFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

suspend fun exportToZIP(context: android.content.Context, milestones: List<Milestone>): File? {
    return withContext(Dispatchers.IO) {
        try {
            val exportsDir = File(context.getExternalFilesDir(null), "exports")
            if (!exportsDir.exists()) exportsDir.mkdirs()
            
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val zipFile = File(exportsDir, "ilk_anlar_$timestamp.zip")
            
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                val dateFormat = SimpleDateFormat("dd-MM-yyyy", Locale("tr"))
                
                milestones.forEachIndexed { index, milestone ->
                    // Create text file for each milestone
                    val info = """
                        Başlık: ${milestone.title}
                        Tarih: ${dateFormat.format(Date(milestone.date))}
                        Kategori: ${getMilestoneCategories().find { it.type == milestone.type }?.label ?: milestone.type}
                        Yaş: ${getAgeString(milestone.ageInDays)}
                        
                        Açıklama:
                        ${milestone.description}
                    """.trimIndent()
                    
                    val infoEntry = ZipEntry("${index + 1}_${milestone.title.replace(" ", "_")}.txt")
                    zos.putNextEntry(infoEntry)
                    zos.write(info.toByteArray())
                    zos.closeEntry()
                    
                    // Add photos
                    val photoFileNames = try {
                        val jsonArray = JSONArray(milestone.photos)
                        (0 until jsonArray.length()).map { jsonArray.getString(it) }
                    } catch (e: Exception) {
                        emptyList()
                    }
                    
                    photoFileNames.forEachIndexed { photoIndex, fileName ->
                        val photoFile = File(context.filesDir, "milestones/$fileName")
                        if (photoFile.exists()) {
                            val photoEntry = ZipEntry("${index + 1}_${milestone.title.replace(" ", "_")}_foto_${photoIndex + 1}.jpg")
                            zos.putNextEntry(photoEntry)
                            photoFile.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
            }
            
            zipFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

fun shareFile(context: android.content.Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(context, "com.atel.fileprovider", file)
    val shareIntent = Intent().apply {
        action = Intent.ACTION_SEND
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Dışa Aktar"))
}

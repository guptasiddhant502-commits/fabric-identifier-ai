package com.example

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.FabricAnalysis
import com.example.ui.FabricViewModel
import com.example.ui.ScanUiState
import com.example.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                FabricIdentifierApp()
            }
        }
    }
}

// Utility to extract name and mimeType from a URI
fun getFileInfo(context: Context, uri: Uri): Pair<String, String> {
    var name = "unknown_file"
    var mimeType = "image/jpeg"
    
    val contentResolver = context.contentResolver
    val type = contentResolver.getType(uri)
    if (type != null) {
        mimeType = type
    } else {
        val extension = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
        val mappedType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase())
        if (mappedType != null) {
            mimeType = mappedType
        }
    }

    if (uri.scheme == "content") {
        val cursor = contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    name = it.getString(index)
                }
            }
        }
    } else if (uri.scheme == "file") {
        name = uri.lastPathSegment ?: "file"
    }

    return Pair(name, mimeType)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FabricIdentifierApp(viewModel: FabricViewModel = viewModel()) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    
    val currentScanState by viewModel.currentScanState.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val history by viewModel.historyState.collectAsStateWithLifecycle()

    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var activeDetailToShow by remember { mutableStateOf<FabricAnalysis?>(null) }
    var showLanguageDropdown by remember { mutableStateOf(false) }

    val languages = listOf("English", "Español", "Français", "Deutsch", "中文", "日本語", "हिन्दी", "Italiano", "Português")

    // Camera launcher setup
    var tempPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var tempPhotoFile by remember { mutableStateOf<File?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            tempPhotoUri?.let { uri ->
                viewModel.analyzeFabric(uri, "image/jpeg", tempPhotoFile?.name ?: "camera_photo.jpg")
            }
        }
    }

    // File picker launcher setup
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val (name, mime) = getFileInfo(context, it)
            if (mime.startsWith("image/") || mime.contains("pdf", ignoreCase = true)) {
                viewModel.analyzeFabric(it, mime, name)
            } else {
                viewModel.currentScanState.value = ScanUiState.Error(
                    "Unsupported file format. Please upload a fabric image or a PDF document."
                )
            }
        }
    }

    val triggerCamera = {
        try {
            val photoFile = File(context.cacheDir, "fabric_capture_${System.currentTimeMillis()}.jpg")
            tempPhotoFile = photoFile
            val providerUri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "com.aistudio.fabricidentifier.qfzlxw.fileprovider",
                photoFile
            )
            tempPhotoUri = providerUri
            takePictureLauncher.launch(providerUri)
        } catch (e: Exception) {
            viewModel.currentScanState.value = ScanUiState.Error("Failed to trigger camera: ${e.message}")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Styled icon box matching Professional Polish
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ProfPolishPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Fabric Icon",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "Fabric AI",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = ProfPolishOnSurface
                        )
                    }
                },
                actions = {
                    Box {
                        TextButton(
                            onClick = { showLanguageDropdown = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = ProfPolishPrimary)
                        ) {
                            Icon(Icons.Default.Info, contentDescription = "Language", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(selectedLanguage, fontWeight = FontWeight.SemiBold)
                        }
                        DropdownMenu(
                            expanded = showLanguageDropdown,
                            onDismissRequest = { showLanguageDropdown = false }
                        ) {
                            languages.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang) },
                                    onClick = {
                                        viewModel.setLanguage(lang)
                                        showLanguageDropdown = false
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        bottomBar = {
            ProfessionalPolishBottomBar(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
                onCameraClick = { triggerCamera() },
                onGalleryClick = { filePickerLauncher.launch("image/*") },
                onFileClick = { filePickerLauncher.launch("*/*") }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(ProfPolishBackground)
        ) {
            when (selectedTab) {
                0 -> ScannerScreen(
                    currentScanState = currentScanState,
                    onReset = { viewModel.resetState() }
                )
                1 -> HistoryScreen(
                    history = history,
                    onItemClick = { activeDetailToShow = it },
                    onDeleteItem = { viewModel.deleteAnalysis(it) },
                    onClearAll = { showClearHistoryDialog = true }
                )
                2 -> TextileGuideScreen()
            }

            // Modal dialogs and details view overlays
            activeDetailToShow?.let { analysis ->
                DetailViewDialog(
                    analysis = analysis,
                    onDismiss = { activeDetailToShow = null }
                )
            }

            if (showClearHistoryDialog) {
                AlertDialog(
                    onDismissRequest = { showClearHistoryDialog = false },
                    title = { Text("Clear History") },
                    text = { Text("Are you sure you want to permanently delete all fabric scan history? This action cannot be undone.") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.clearAllHistory()
                                showClearHistoryDialog = false
                            }
                        ) {
                            Text("Delete All", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showClearHistoryDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun ProfessionalPolishBottomBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onFileClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .background(Color.Transparent)
    ) {
        // Bottom bar background container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(ProfPolishNavBar)
                .border(
                    width = 1.dp,
                    color = ProfPolishOutline.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left Items: Home & Guide
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable(
                                onClick = { onTabSelected(0) },
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            )
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = "Home",
                            tint = if (selectedTab == 0) ProfPolishPrimary else Color(0xFF49454F).copy(alpha = 0.7f),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Home",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedTab == 0) ProfPolishPrimary else Color(0xFF49454F).copy(alpha = 0.7f)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable(
                                onClick = { onTabSelected(2) },
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            )
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Guide",
                            tint = if (selectedTab == 2) ProfPolishPrimary else Color(0xFF49454F).copy(alpha = 0.7f),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Guide",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedTab == 2) ProfPolishPrimary else Color(0xFF49454F).copy(alpha = 0.7f)
                        )
                    }
                }

                // Placeholder space for the middle cluster
                Spacer(modifier = Modifier.width(130.dp))

                // Right Items: History
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable(
                            onClick = { onTabSelected(1) },
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        )
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "History",
                        tint = if (selectedTab == 1) ProfPolishPrimary else Color(0xFF49454F).copy(alpha = 0.7f),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "History",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedTab == 1) ProfPolishPrimary else Color(0xFF49454F).copy(alpha = 0.7f)
                    )
                }
            }
        }

        // Floating Action Area in the center
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Gallery FAB (Left)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ProfPolishSecondary)
                    .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .clickable { onGalleryClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "Gallery",
                    tint = ProfPolishOnSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Camera FAB (Center, larger)
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(ProfPolishPrimary)
                    .clickable { onCameraClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Camera Scan",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }

            // File Upload FAB (Right)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ProfPolishSecondary)
                    .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .clickable { onFileClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Upload Document",
                    tint = ProfPolishOnSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
fun TextileArtPlaceholder() {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(24.dp))
    ) {
        // Background gradient
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFEADDFF), Color(0xFFF7F2FA)),
                radius = size.width
            )
        )
        // Draw diagonal weaving lines representing textiles
        val step = 25f
        for (i in 0..(size.width / step).toInt()) {
            val startX = i * step
            drawLine(
                color = Color(0xFF6750A4).copy(alpha = 0.08f),
                start = androidx.compose.ui.geometry.Offset(startX, 0f),
                end = androidx.compose.ui.geometry.Offset(startX, size.height),
                strokeWidth = 2f
            )
        }
        for (j in 0..(size.height / step).toInt()) {
            val startY = j * step
            drawLine(
                color = Color(0xFF6750A4).copy(alpha = 0.08f),
                start = androidx.compose.ui.geometry.Offset(0f, startY),
                end = androidx.compose.ui.geometry.Offset(size.width, startY),
                strokeWidth = 2f
            )
        }
        
        // Draw elegant intersecting waves representing soft yarn or thread curves
        val path = androidx.compose.ui.graphics.Path()
        path.moveTo(0f, size.height / 2)
        path.cubicTo(
            size.width / 4, size.height / 3,
            size.width * 3 / 4, size.height * 2 / 3,
            size.width, size.height / 2
        )
        drawPath(
            path = path,
            color = Color(0xFF6750A4).copy(alpha = 0.15f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f)
        )
        
        val path2 = androidx.compose.ui.graphics.Path()
        path2.moveTo(0f, size.height * 2 / 3)
        path2.cubicTo(
            size.width / 3, size.height / 2,
            size.width * 2 / 3, size.height * 4 / 5,
            size.width, size.height / 3
        )
        drawPath(
            path = path2,
            color = Color(0xFF6750A4).copy(alpha = 0.1f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)
        )
    }
}

@Composable
fun ScannerScreen(
    currentScanState: ScanUiState,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Welcome and Hero Gradient Banner
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Column(
                modifier = Modifier
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ProfPolishSecondary.copy(alpha = 0.5f),
                                ProfPolishBackground
                            )
                        )
                    )
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "AI Fabric Analysis",
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = ProfPolishOnSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Determine fiber composition, care instructions, weave structures, and GSM density with high-precision AI.",
                    fontSize = 13.sp,
                    color = Color(0xFF49454F),
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }

        AnimatedContent(
            targetState = currentScanState,
            transitionSpec = {
                fadeIn() togetherWith fadeOut()
            },
            label = "ScanStateAnimation"
        ) { state ->
            when (state) {
                is ScanUiState.Idle -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // Styled Visual Textile Canvas
                        TextileArtPlaceholder()

                        // Scan Instruction Card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White, RoundedCornerShape(20.dp))
                                .border(1.dp, ProfPolishOutline.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
                                .padding(20.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Help",
                                    tint = ProfPolishPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Ready to Identify?",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = ProfPolishOnSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Use the buttons on the navigation bar to scan a fabric with your camera, browse your gallery, or upload structural documents and PDFs.",
                                    fontSize = 12.sp,
                                    color = Color(0xFF49454F),
                                    textAlign = TextAlign.Center,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }

                is ScanUiState.Loading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp)
                    ) {
                        CircularProgressIndicator(
                            color = ProfPolishPrimary,
                            modifier = Modifier.size(64.dp),
                            strokeWidth = 6.dp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "Analyzing Fabric Fibers...",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = ProfPolishPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Calculating composition, GSM estimate, weave patterns, and care tips. Please wait...",
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            color = Color(0xFF49454F),
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }

                is ScanUiState.Success -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FabricDetailCard(analysis = state.result)
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = onReset,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ProfPolishPrimary)
                        ) {
                            Text("Scan Another Fabric", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                is ScanUiState.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                            .background(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(16.dp))
                            .padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Analysis Failed",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.message,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            color = Color(0xFF49454F)
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = onReset,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Try Again", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FabricDetailCard(analysis: FabricAnalysis) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Image Preview / Hero Result Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color(0xFFE2E8F0))
        ) {
            // Async Image of fabric or PDF symbol
            analysis.imagePath?.let { path ->
                val file = File(path)
                if (file.exists()) {
                    if (analysis.fileType.contains("pdf", ignoreCase = true)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(listOf(Color(0xFFEF4444).copy(alpha = 0.2f), Color(0xFFEF4444).copy(alpha = 0.05f)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "PDF File",
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(56.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = analysis.fileName,
                                    color = ProfPolishOnSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )
                            }
                        }
                    } else {
                        AsyncImage(
                            model = file,
                            contentDescription = "Fabric Scan Hero",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Overlay dark gradient at the bottom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.7f)
                            ),
                            startY = 100f
                        )
                    )
            )

            // Text on bottom left
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Text(
                    text = "IDENTIFICATION RESULT",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(bottom = 2.dp)
                )
                Text(
                    text = analysis.fabricName,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            // Confidence Indicator at top right
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(color = Color(0xFFE8DEF8), shape = CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(color = Color(0xFF10B981), shape = CircleShape)
                    )
                    Text(
                        text = "${(analysis.confidenceScore * 100).toInt()}% Match",
                        color = Color(0xFF21005D),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // 2. Stats Grid Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Stats Card 1: Fiber Profile
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(Color.White, RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFFCAC4D0).copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Text(
                        text = "FIBER PROFILE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ProfPolishPrimary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Text(
                        text = analysis.fiberComposition,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ProfPolishOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "AI Composition Scan",
                        fontSize = 10.sp,
                        color = Color(0xFF49454F)
                    )
                }
            }

            // Stats Card 2: Physical Specs
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(Color.White, RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFFCAC4D0).copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Text(
                        text = "PHYSICAL SPECS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ProfPolishPrimary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Text(
                        text = "${analysis.gsmEstimate.substringBefore(" ").trim()} • ${analysis.weaveKnitType.substringBefore(" ").trim()}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ProfPolishOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Structure & Weight",
                        fontSize = 10.sp,
                        color = Color(0xFF49454F)
                    )
                }
            }
        }

        // 3. Secondary Info Card (Texture, Care, Similar)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White, RoundedCornerShape(24.dp))
                .border(1.dp, Color(0xFFCAC4D0).copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Texture & Application Section
                Column {
                    Text(
                        text = "TEXTURE & APPLICATION",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF49454F),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Text(
                        text = "${analysis.texture}. Ideal for ${analysis.commonUses}.",
                        fontSize = 13.sp,
                        color = ProfPolishOnSurface,
                        lineHeight = 18.sp
                    )
                }

                HorizontalDivider(color = Color(0xFFCAC4D0).copy(alpha = 0.4f))

                // Care Instructions Section
                Column {
                    Text(
                        text = "CARE INSTRUCTIONS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF49454F),
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    // 3 visual buttons/icon circles representing Care
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Wash/Care Circle 1
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(color = Color(0xFFFEF7FF), shape = CircleShape)
                                    .border(1.dp, ProfPolishPrimary.copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Done,
                                    contentDescription = "Care 1",
                                    tint = ProfPolishPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (analysis.careInstructions.contains("Dry", ignoreCase = true)) "Dry Clean" else "Machine Wash",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = ProfPolishOnSurface
                            )
                        }

                        // Wash/Care Circle 2
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(color = Color(0xFFFEF7FF), shape = CircleShape)
                                    .border(1.dp, ProfPolishPrimary.copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Care 2",
                                    tint = ProfPolishPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (analysis.careInstructions.contains("Iron", ignoreCase = true)) "Iron Safe" else "Low Temp",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = ProfPolishOnSurface
                            )
                        }

                        // Wash/Care Circle 3
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(color = Color(0xFFFEF7FF), shape = CircleShape)
                                    .border(1.dp, ProfPolishPrimary.copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Care 3",
                                    tint = ProfPolishPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Handle Gentle",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = ProfPolishOnSurface
                            )
                        }
                    }
                }

                if (analysis.similarFabrics.isNotEmpty()) {
                    HorizontalDivider(color = Color(0xFFCAC4D0).copy(alpha = 0.4f))

                    // Similar Fabrics tags
                    Column {
                        Text(
                            text = "SIMILAR FABRICS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF49454F),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            analysis.similarFabrics.split(",").forEach { name ->
                                Box(
                                    modifier = Modifier
                                        .background(
                                            color = Color(0xFFF3EDF7),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = name.trim(),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ProfPolishPrimary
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
fun FabricSpecRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ProfPolishPrimary,
            modifier = Modifier
                .size(20.dp)
                .padding(top = 2.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color(0xFF49454F)
            )
            Text(
                text = value,
                fontSize = 15.sp,
                color = ProfPolishOnSurface
            )
        }
    }
}

@Composable
fun HistoryScreen(
    history: List<FabricAnalysis>,
    onItemClick: (FabricAnalysis) -> Unit,
    onDeleteItem: (FabricAnalysis) -> Unit,
    onClearAll: () -> Unit
) {
    var isCompareMode by remember { mutableStateOf(false) }
    val selectedFabrics = remember { mutableStateListOf<FabricAnalysis>() }
    var showComparisonDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isCompareMode) "Compare Fabrics" else "Scan History",
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = ProfPolishOnSurface
            )
            
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (history.isNotEmpty()) {
                    if (isCompareMode) {
                        TextButton(onClick = {
                            isCompareMode = false
                            selectedFabrics.clear()
                        }) {
                            Text("Cancel", color = ProfPolishPrimary, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        TextButton(onClick = { isCompareMode = true }) {
                            Icon(Icons.Default.Menu, contentDescription = "Compare Mode", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Compare", color = ProfPolishPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                
                if (!isCompareMode && history.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Icon(Icons.Default.Delete, contentDescription = "Clear All")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear All", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (history.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 80.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Empty History",
                    tint = Color(0xFF49454F).copy(alpha = 0.5f),
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No fabric scans yet",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = Color(0xFF49454F)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Your scanned fabrics will appear here for offline use.",
                    fontSize = 13.sp,
                    color = Color(0xFF49454F).copy(alpha = 0.8f),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = if (isCompareMode) 76.dp else 0.dp)
                ) {
                    items(history) { item ->
                        val isSelected = selectedFabrics.contains(item)
                        HistoryItemRow(
                            item = item,
                            isCompareMode = isCompareMode,
                            isSelected = isSelected,
                            onSelectedChange = { checked ->
                                if (checked) {
                                    if (!selectedFabrics.contains(item)) selectedFabrics.add(item)
                                } else {
                                    selectedFabrics.remove(item)
                                }
                            },
                            onClick = {
                                if (isCompareMode) {
                                    if (isSelected) {
                                        selectedFabrics.remove(item)
                                    } else {
                                        selectedFabrics.add(item)
                                    }
                                } else {
                                    onItemClick(item)
                                }
                            },
                            onDelete = { onDeleteItem(item) }
                        )
                    }
                }

                if (isCompareMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                            .fillMaxWidth()
                            .background(Color.Transparent)
                    ) {
                        Button(
                            onClick = { showComparisonDialog = true },
                            enabled = selectedFabrics.size >= 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ProfPolishPrimary,
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFFCAC4D0).copy(alpha = 0.4f),
                                disabledContentColor = Color(0xFF49454F).copy(alpha = 0.5f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Compare Now"
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (selectedFabrics.size < 2) {
                                    "Select 2+ fabrics to compare"
                                } else {
                                    "Compare Selected (${selectedFabrics.size})"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }

        if (showComparisonDialog) {
            ComparisonDialog(
                selectedFabrics = selectedFabrics.toList(),
                onDismiss = { showComparisonDialog = false }
            )
        }
    }
}

@Composable
fun HistoryItemRow(
    item: FabricAnalysis,
    isCompareMode: Boolean = false,
    isSelected: Boolean = false,
    onSelectedChange: (Boolean) -> Unit = {},
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("MMM dd, yyyy - hh:mm a", Locale.getDefault()) }
    val dateString = formatter.format(Date(item.timestamp))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .background(Color.White, RoundedCornerShape(16.dp))
            .border(1.dp, Color(0xFFCAC4D0).copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Media thumbnail
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFE2E8F0)),
                contentAlignment = Alignment.Center
            ) {
                val file = item.imagePath?.let { File(it) }
                if (file != null && file.exists()) {
                    if (item.fileType.contains("pdf", ignoreCase = true)) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "PDF Thumbnail",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(32.dp)
                        )
                    } else {
                        AsyncImage(
                            model = file,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = "Fallback icon",
                        tint = ProfPolishPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fabricName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = ProfPolishOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.fiberComposition,
                    fontSize = 13.sp,
                    color = Color(0xFF49454F),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = dateString,
                    fontSize = 11.sp,
                    color = Color(0xFF49454F).copy(alpha = 0.7f)
                )
            }

            if (isCompareMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = onSelectedChange,
                    colors = CheckboxDefaults.colors(checkedColor = ProfPolishPrimary),
                    modifier = Modifier.padding(start = 8.dp)
                )
            } else {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete scan",
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComparisonDialog(
    selectedFabrics: List<FabricAnalysis>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Compare Icon",
                            tint = ProfPolishPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Fabric Comparison",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = ProfPolishOnSurface
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close dialog")
                    }
                }

                HorizontalDivider(color = Color(0xFFCAC4D0).copy(alpha = 0.4f))

                // Scrollable content area
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // 1. Comparison Table with Horizontal Scroll
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Column {
                            // Table Headers (Fabric Names & Images)
                            Row(
                                modifier = Modifier.padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Label Column (fixed width)
                                Box(
                                    modifier = Modifier
                                        .width(100.dp)
                                        .padding(top = 40.dp)
                                ) {
                                    Text(
                                        text = "Attribute",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Color(0xFF49454F)
                                    )
                                }

                                // Fabric Columns
                                selectedFabrics.forEach { fabric ->
                                    Column(
                                        modifier = Modifier
                                            .width(160.dp)
                                            .background(
                                                color = ProfPolishSecondary.copy(alpha = 0.2f),
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = ProfPolishPrimary.copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        // Fabric Image Thumbnail
                                        Box(
                                            modifier = Modifier
                                                .size(80.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFFE2E8F0))
                                        ) {
                                            val file = fabric.imagePath?.let { File(it) }
                                            if (file != null && file.exists()) {
                                                if (fabric.fileType.contains("pdf", ignoreCase = true)) {
                                                    Icon(
                                                        imageVector = Icons.Default.Info,
                                                        contentDescription = "PDF File",
                                                        tint = Color(0xFFEF4444),
                                                        modifier = Modifier.size(40.dp).align(Alignment.Center)
                                                    )
                                                } else {
                                                    AsyncImage(
                                                        model = file,
                                                        contentDescription = fabric.fabricName,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.Home,
                                                    contentDescription = "No image",
                                                    tint = ProfPolishPrimary,
                                                    modifier = Modifier.align(Alignment.Center)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Text(
                                            text = fabric.fabricName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = ProfPolishOnSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Table Rows
                            ComparisonTableRow(
                                label = "Fiber Composition",
                                values = selectedFabrics.map { it.fiberComposition }
                            )
                            ComparisonTableRow(
                                label = "Weave / Knit Type",
                                values = selectedFabrics.map { it.weaveKnitType }
                            )
                            ComparisonTableRow(
                                label = "GSM Estimate",
                                values = selectedFabrics.map { it.gsmEstimate }
                            )
                            ComparisonTableRow(
                                label = "Texture",
                                values = selectedFabrics.map { it.texture }
                            )
                            ComparisonTableRow(
                                label = "Common Uses",
                                values = selectedFabrics.map { it.commonUses }
                            )
                            ComparisonTableRow(
                                label = "Care Instructions",
                                values = selectedFabrics.map { it.careInstructions }
                            )
                        }
                    }

                    // 2. AI Comparison Insights (Similarities & Differences)
                    val (similarities, differences) = remember(selectedFabrics) {
                        analyzeComparison(selectedFabrics)
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Smart Comparison Insights",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = ProfPolishPrimary
                        )

                        // Similarities Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF3EDF7)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(bottom = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Similarities",
                                        tint = Color(0xFF10B981)
                                    )
                                    Text(
                                        text = "Similarities",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = ProfPolishOnSurface
                                    )
                                }

                                if (similarities.isEmpty()) {
                                    Text(
                                        text = "• No significant overlapping structural properties detected.",
                                        fontSize = 13.sp,
                                        color = Color(0xFF49454F)
                                    )
                                } else {
                                    similarities.forEach { sim ->
                                        Text(
                                            text = "• $sim",
                                            fontSize = 13.sp,
                                            color = ProfPolishOnSurface,
                                            lineHeight = 18.sp,
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Differences Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBFE)),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFFCAC4D0).copy(alpha = 0.3f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(bottom = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Differences",
                                        tint = ProfPolishPrimary
                                    )
                                    Text(
                                        text = "Differences & Contrasts",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = ProfPolishOnSurface
                                    )
                                }

                                if (differences.isEmpty()) {
                                    Text(
                                        text = "• No distinct physical discrepancies found.",
                                        fontSize = 13.sp,
                                        color = Color(0xFF49454F)
                                    )
                                } else {
                                    differences.forEach { diff ->
                                        Text(
                                            text = "• $diff",
                                            fontSize = 13.sp,
                                            color = ProfPolishOnSurface,
                                            lineHeight = 18.sp,
                                            modifier = Modifier.padding(vertical = 2.dp)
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

@Composable
fun ComparisonTableRow(
    label: String,
    values: List<String>
) {
    Column {
        HorizontalDivider(color = Color(0xFFCAC4D0).copy(alpha = 0.3f))
        Row(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Label Column
            Box(
                modifier = Modifier
                    .width(100.dp)
            ) {
                Text(
                    text = label,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = ProfPolishPrimary
                )
            }

            // Value Columns
            values.forEach { valStr ->
                Box(
                    modifier = Modifier
                        .width(160.dp)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = valStr,
                        fontSize = 13.sp,
                        color = ProfPolishOnSurface,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

fun analyzeComparison(selectedList: List<FabricAnalysis>): Pair<List<String>, List<String>> {
    val similarities = mutableListOf<String>()
    val differences = mutableListOf<String>()
    
    if (selectedList.size < 2) return Pair(similarities, differences)
    
    // 1. Fiber composition overlap
    val fiberWords = listOf("cotton", "silk", "wool", "linen", "polyester", "nylon", "acrylic", "spandex", "rayon", "viscose", "hemp", "bamboo")
    val commonFibers = fiberWords.filter { fiber ->
        selectedList.all { it.fiberComposition.contains(fiber, ignoreCase = true) }
    }
    if (commonFibers.isNotEmpty()) {
        similarities.add("All selected fabrics contain: ${commonFibers.joinToString(", ") { it.replaceFirstChar { c -> c.uppercase() } }}")
    } else {
        differences.add("Different fiber profiles: " + selectedList.joinToString(" vs ") { "${it.fabricName} (${it.fiberComposition})" })
    }
    
    // 2. Weave/Knit type
    val isAllWoven = selectedList.all { it.weaveKnitType.contains("weave", ignoreCase = true) || it.weaveKnitType.contains("woven", ignoreCase = true) }
    val isAllKnit = selectedList.all { it.weaveKnitType.contains("knit", ignoreCase = true) }
    if (isAllWoven) {
        similarities.add("All selected fabrics are structured woven textiles.")
    } else if (isAllKnit) {
        similarities.add("All selected fabrics are stretchable knitted textiles.")
    } else {
        differences.add("Structural contrast: Some fabrics are woven, while others are knitted structures.")
    }
    
    // Weave details
    val firstWeave = selectedList.firstOrNull()?.weaveKnitType?.lowercase() ?: ""
    val allSameWeave = selectedList.all { it.weaveKnitType.lowercase().trim() == firstWeave.trim() }
    if (allSameWeave && firstWeave.isNotEmpty()) {
        similarities.add("Shared structure: Identical construction type (${selectedList.first().weaveKnitType})")
    }
    
    // 3. GSM Weight Class
    val weightClasses = selectedList.map { item ->
        val text = item.gsmEstimate.lowercase()
        when {
            text.contains("light") -> "Lightweight"
            text.contains("heavy") -> "Heavyweight"
            text.contains("medium") -> "Mediumweight"
            else -> "Standard"
        }
    }
    if (weightClasses.distinct().size == 1 && weightClasses.first() != "Standard") {
        similarities.add("Shared weight class: All fabrics are classified as ${weightClasses.first()}.")
    } else {
        differences.add("Weight variation: Fabrics range from " + selectedList.joinToString(", ") { "${it.fabricName} (${it.gsmEstimate.substringBefore(" GSM") + " GSM"})" })
    }
    
    // 4. Care Contrast
    val isDryCleanOnly = selectedList.map { it.careInstructions.contains("dry clean", ignoreCase = true) }
    if (isDryCleanOnly.all { it }) {
        similarities.add("Special Care: All selected fabrics require professional dry cleaning.")
    } else if (isDryCleanOnly.any { it } && isDryCleanOnly.any { !it }) {
        val delicate = selectedList.filter { it.careInstructions.contains("dry clean", ignoreCase = true) }.joinToString(", ") { it.fabricName }
        val machine = selectedList.filter { !it.careInstructions.contains("dry clean", ignoreCase = true) }.joinToString(", ") { it.fabricName }
        differences.add("Care variation: $delicate is/are highly delicate (Dry Clean), while $machine is/are more durable or washable.")
    }
    
    return Pair(similarities, differences)
}

@Composable
fun TextileGuideScreen() {
    val guides = listOf(
        GuideItem(
            "Natural Fibers",
            "Derived directly from plants or animals. Includes cotton (soft and breathable flax), linen (crisp and lightweight), silk (luxurious and insulating), and wool (warm and durable). Best cared for with gentle washing or dry cleaning.",
            "Cotton, Linen, Silk, Wool, Hemp, Bamboo"
        ),
        GuideItem(
            "Synthetic Fibers",
            "Man-made fibers synthesized from chemical processes. Highly durable, wrinkling-resistant, and quick-drying. Includes polyester, nylon, acrylic, and spandex. Ideal for activewear, outerwear, and high-tensile technical uses.",
            "Polyester, Nylon, Acrylic, Spandex"
        ),
        GuideItem(
            "Blended Fabrics",
            "Engineered by weaving or knitting two or more different fibers together to combine their properties. Common blends include poly-cotton (breathable yet wrinkle-resistant) and wool-acrylic (warm yet lightweight).",
            "Poly-Cotton, Silk-Wool, Linen-Rayon"
        ),
        GuideItem(
            "Weave vs. Knit Structures",
            "Woven fabrics are made by interlacing two sets of yarns perpendicular to each other (warp and weft). They are generally rigid and structured. Knitted fabrics are made by looping yarns together, providing stretch and softness.",
            "Plain, Twill, Satin Weaves, Jersey, Rib, Interlock Knits"
        ),
        GuideItem(
            "Technical & Non-Woven Fabrics",
            "Technical textiles are engineered for high-performance features (e.g., Gore-Tex waterproof barriers, Kevlar protective wear). Non-woven fabrics are bonded together mechanically, thermally, or chemically (like felt, surgical masks).",
            "Felt, Tyvek, Waterproof Laminates, Gore-Tex"
        ),
        GuideItem(
            "Fabric Weights & GSM Explained",
            "GSM stands for Grams per Square Meter. It defines fabric thickness and density: Lightweight (under 150 GSM like organza or lawn), Mediumweight (150-250 GSM like cotton t-shirts), and Heavyweight (above 250 GSM like denim or wool coating).",
            "GSM ranges: 50 - 500+"
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = "Fabric Education & Guide",
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = ProfPolishPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "An offline fabric dictionary to learn about different fiber groups, weights, and weave compositions.",
            fontSize = 13.sp,
            color = Color(0xFF49454F)
        )

        Spacer(modifier = Modifier.height(16.dp))

        guides.forEach { guide ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .background(Color.White, RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFFCAC4D0).copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Text(
                        text = guide.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = ProfPolishPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = guide.description,
                        fontSize = 13.sp,
                        color = ProfPolishOnSurface,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Examples: ${guide.examples}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ProfPolishPrimary
                    )
                }
            }
        }
    }
}

data class GuideItem(val title: String, val description: String, val examples: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailViewDialog(
    analysis: FabricAnalysis,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header with Close Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Analysis Report",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = ProfPolishPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close dialog")
                    }
                }

                HorizontalDivider()

                // Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    FabricDetailCard(analysis = analysis)
                }
            }
        }
    }
}

package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.*
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

sealed interface ScanUiState {
    object Idle : ScanUiState
    object Loading : ScanUiState
    data class Success(val result: FabricAnalysis) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

class FabricViewModel(application: Application) : AndroidViewModel(application) {
    private val db by lazy {
        androidx.room.Room.databaseBuilder(
            application,
            FabricDatabase::class.java, "fabric_identifier_db"
        ).fallbackToDestructiveMigration().build()
    }
    
    private val dao by lazy { db.fabricDao() }

    val historyState: StateFlow<List<FabricAnalysis>> = dao.getAllAnalyses()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val currentScanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val selectedLanguage = MutableStateFlow("English")

    fun setLanguage(lang: String) {
        selectedLanguage.value = lang
    }

    fun resetState() {
        currentScanState.value = ScanUiState.Idle
    }

    fun deleteAnalysis(analysis: FabricAnalysis) {
        viewModelScope.launch {
            dao.deleteAnalysisById(analysis.id)
            analysis.imagePath?.let { path ->
                try {
                    val file = File(path)
                    if (file.exists()) {
                        file.delete()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            val list = historyState.value
            dao.clearAll()
            list.forEach { analysis ->
                analysis.imagePath?.let { path ->
                    try {
                        val file = File(path)
                        if (file.exists()) {
                            file.delete()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    fun analyzeFabric(uri: Uri, mimeType: String, fileName: String) {
        viewModelScope.launch {
            currentScanState.value = ScanUiState.Loading
            
            val context = getApplication<Application>().applicationContext
            val apiKey = BuildConfig.GEMINI_API_KEY

            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                currentScanState.value = ScanUiState.Error(
                    "API Key is missing or invalid. Please configure your GEMINI_API_KEY in the AI Studio Secrets panel."
                )
                return@launch
            }

            try {
                // 1. Get Base64 data of the file
                val fileBytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } ?: throw Exception("Failed to read the selected file.")

                val base64Data = Base64.encodeToString(fileBytes, Base64.NO_WRAP)

                // 2. Cache the file locally for offline access
                val cachedPath = withContext(Dispatchers.IO) {
                    val extension = when {
                        mimeType.contains("pdf", ignoreCase = true) -> "pdf"
                        mimeType.contains("png", ignoreCase = true) -> "png"
                        mimeType.contains("webp", ignoreCase = true) -> "webp"
                        else -> "jpg"
                    }
                    val cachedFile = File(context.cacheDir, "fabric_scan_${System.currentTimeMillis()}.$extension")
                    FileOutputStream(cachedFile).use { out ->
                        out.write(fileBytes)
                    }
                    cachedFile.absolutePath
                }

                // 3. Call the Gemini API
                val lang = selectedLanguage.value
                val prompt = """
                    Identify the fabric present in this image or document with the highest possible accuracy.
                    You must analyze natural, synthetic, blended, woven, knitted, non-woven, coated, technical, and luxury fabrics.
                    
                    Please respond in the following language: $lang. All descriptive text fields in the JSON must be in the language: $lang.
                    
                    If the fabric cannot be fully identified, make your best professional estimate based on the visual properties, texture, weave, and density, and set the confidenceScore accordingly.
                    
                    You MUST respond with a single JSON object containing exactly these keys:
                    - fabricName: Name of the fabric (e.g., "Cotton Denim", "Silk Satin", "Polyester Fleece", "Linen")
                    - fiberComposition: Detailed percentage/composition (e.g., "100% Linen", "98% Cotton, 2% Spandex", "100% Polyester")
                    - weaveKnitType: The specific weave or knit structure (e.g., "Twill Weave", "Plain Weave", "Single Jersey Knit", "Satin Weave")
                    - gsmEstimate: Estimated weight in Grams per Square Meter (GSM) with a brief range (e.g., "120-150 GSM (Lightweight)")
                    - texture: Description of the tactile hand-feel and visual texture (e.g., "Slightly slubby, breathable, crisp, cool touch")
                    - commonUses: Typical applications (e.g., "Summer clothing, suits, kitchen towels, curtains")
                    - careInstructions: How to wash, dry, iron, and store (e.g., "Wash cold, hang to dry, iron while damp")
                    - confidenceScore: A numeric rating of your identification confidence between 0.0 and 1.0
                    - similarFabrics: A list of 2-3 similar fabrics with similar properties or look.
                """.trimIndent()

                val request = GenerateContentRequest(
                    contents = listOf(
                        Content(
                            parts = listOf(
                                Part(text = prompt),
                                Part(inlineData = InlineData(mimeType = mimeType, data = base64Data))
                            )
                        )
                    ),
                    generationConfig = GenerationConfig(
                        responseMimeType = "application/json",
                        temperature = 0.2f
                    )
                )

                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.service.generateContent(apiKey, request)
                }

                val rawResponseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    ?: throw Exception("The AI model did not return any text analysis.")

                // Parse the response
                val moshi = Moshi.Builder().build()
                val adapter = moshi.adapter(FabricDetailsResponse::class.java)
                val details = adapter.fromJson(rawResponseText)
                    ?: throw Exception("Failed to parse fabric analysis from AI response.")

                // 4. Save to Room database
                val analysis = FabricAnalysis(
                    timestamp = System.currentTimeMillis(),
                    imagePath = cachedPath,
                    fileName = fileName,
                    fileType = mimeType,
                    language = lang,
                    fabricName = details.fabricName,
                    fiberComposition = details.fiberComposition,
                    weaveKnitType = details.weaveKnitType,
                    gsmEstimate = details.gsmEstimate,
                    texture = details.texture,
                    commonUses = details.commonUses,
                    careInstructions = details.careInstructions,
                    confidenceScore = details.confidenceScore,
                    similarFabrics = details.similarFabrics.joinToString(", ")
                )

                val savedId = withContext(Dispatchers.IO) {
                    dao.insertAnalysis(analysis)
                }

                val finalAnalysis = analysis.copy(id = savedId)
                currentScanState.value = ScanUiState.Success(finalAnalysis)

            } catch (e: Exception) {
                e.printStackTrace()
                currentScanState.value = ScanUiState.Error(
                    e.message ?: "An unknown error occurred during analysis."
                )
            }
        }
    }
}

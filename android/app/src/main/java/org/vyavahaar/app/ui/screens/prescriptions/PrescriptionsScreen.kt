package org.vyavahaar.app.ui.screens.prescriptions

import android.graphics.Bitmap
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.vyavahaar.app.R
import org.vyavahaar.app.data.local.PreferencesDataStore
import org.vyavahaar.app.data.remote.ApiClient
import org.vyavahaar.app.data.remote.MedicineSearchDto
import org.vyavahaar.app.data.remote.PrescriptionResponseDto
import org.vyavahaar.app.data.repository.PrescriptionRepository
import org.vyavahaar.app.theme.*
import org.vyavahaar.app.ui.components.VyavahaarTopBar
import java.io.ByteArrayOutputStream

@Composable
fun PrescriptionsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val prescriptionRepo = remember { PrescriptionRepository(ApiClient.apiService, PreferencesDataStore(context)) }

    var searchQuery by remember { mutableStateOf("Metformin") }
    var searchResult by remember { mutableStateOf<MedicineSearchDto?>(null) }
    var scanResult by remember { mutableStateOf<PrescriptionResponseDto?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            isLoading = true
            coroutineScope.launch {
                try {
                    val outputStream = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, outputStream)
                    val base64Image = Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)
                    val res = prescriptionRepo.scanPrescription(base64Image)
                    isLoading = false
                    res.onSuccess { scanResult = it }
                        .onFailure {
                            Toast.makeText(context, "Prescription scan failed. Please try again.", Toast.LENGTH_SHORT).show()
                        }
                } catch (e: Exception) {
                    isLoading = false
                    Toast.makeText(context, "Error processing photo: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun runSampleOcrDemo() {
        isLoading = true
        coroutineScope.launch {
            val sampleRx = (
                "Rx: Dr. A. K. Sharma (MD Internal Med)\n" +
                    "Patient: Aadarniya Sadasya, Age 68\n" +
                    "1. Tab Metformin 500mg SR - twice daily after meals\n" +
                    "2. Tab Amlodipine 5mg - once daily morning\n" +
                    "3. Tab Pan 40 - before breakfast\n" +
                    "Follow up in 2 weeks."
                )
            val b64 = Base64.encodeToString(sampleRx.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val res = prescriptionRepo.scanPrescription(b64)
            isLoading = false
            res.onSuccess {
                scanResult = it
                Toast.makeText(context, "Sample prescription scanned.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Scan failed: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = { VyavahaarTopBar(title = stringResource(R.string.prescriptions_title), onBackClick = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 28.dp)
        ) {
            // Camera Scan Card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            tint = TerracottaPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.prescriptions_scan_ocr),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.prescriptions_take_photo),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    try {
                                        cameraLauncher.launch(null)
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "Camera unavailable. Running sample demo.", Toast.LENGTH_SHORT).show()
                                        runSampleOcrDemo()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TerracottaPrimary,
                                    contentColor = WarmWhite
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp),
                                enabled = !isLoading
                            ) {
                                Text(
                                    text = if (isLoading) stringResource(R.string.common_loading) else stringResource(R.string.prescriptions_camera_scan),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            OutlinedButton(
                                onClick = { runSampleOcrDemo() },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MutedTerracotta),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = TerracottaPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp),
                                enabled = !isLoading
                            ) {
                                Text(
                                    text = stringResource(R.string.prescriptions_sample_demo),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Medicine Search Field
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text(stringResource(R.string.prescriptions_search_hint)) },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                coroutineScope.launch {
                                    val res = prescriptionRepo.searchMedicine(searchQuery)
                                    res.onSuccess { searchResult = it }
                                        .onFailure {
                                            Toast.makeText(context, "Medicine not found: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Search medicine",
                                tint = TerracottaPrimary
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            // OCR Scan Results
            if (scanResult != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.prescriptions_ocr_results),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TerracottaPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "${(scanResult!!.confidenceScore * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = scanResult!!.extractedRawText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            scanResult!!.extractedMedicines.forEach { med ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = med.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${med.formulation} • ${med.strength ?: ""} • ${med.instructions ?: ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                val queryWord = med.name.split(" ").firstOrNull() ?: med.name
                                                searchQuery = queryWord
                                                coroutineScope.launch {
                                                    val res = prescriptionRepo.searchMedicine(queryWord)
                                                    res.onSuccess { searchResult = it }
                                                }
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.prescriptions_find_cheaper),
                                                color = EarthySage,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = scanResult!!.medicalSafetyWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmergencyTerracotta,
                                    modifier = Modifier.padding(12.dp),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Medicine Info & Generic Alternatives
            if (searchResult != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EarthySageSoft,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "${stringResource(R.string.prescriptions_verified_salt)}: ${searchResult!!.matchedSalt}",
                                style = MaterialTheme.typography.titleMedium,
                                color = EarthySage
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = searchResult!!.safetyDisclaimer,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(searchResult!!.verifiedEquivalents) { alt ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = alt.brandName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "₹${alt.approximatePriceInr}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EarthySage,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${stringResource(R.string.prescriptions_salt_label)}: ${alt.activeIngredient} (${alt.strength})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${alt.manufacturer} • ${alt.dosageForm}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = alt.clinicalNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

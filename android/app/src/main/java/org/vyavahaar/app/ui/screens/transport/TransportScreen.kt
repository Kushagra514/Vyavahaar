package org.vyavahaar.app.ui.screens.transport

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.vyavahaar.app.R
import org.vyavahaar.app.data.local.PreferencesDataStore
import org.vyavahaar.app.data.remote.ApiClient
import org.vyavahaar.app.data.remote.TransportDto
import org.vyavahaar.app.data.repository.TransportRepository
import org.vyavahaar.app.theme.*
import org.vyavahaar.app.ui.components.VyavahaarButton
import org.vyavahaar.app.ui.components.VyavahaarOutlinedButton
import org.vyavahaar.app.ui.components.VyavahaarTopBar

@Composable
fun TransportScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val transportRepo = remember { TransportRepository(ApiClient.apiService, PreferencesDataStore(context)) }

    var selectedMode by remember { mutableStateOf("CAB") }
    var pickupAddress by remember { mutableStateOf("Home (Indiranagar 12th Main)") }
    var destinationAddress by remember { mutableStateOf("Sri Ram Mandir / Manipal Hospital") }
    var currentTransport by remember { mutableStateOf<TransportDto?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    val transportModeCab = stringResource(R.string.transport_mode_cab)
    val transportModeAmbulance = stringResource(R.string.transport_mode_ambulance)
    val transportBookRide = stringResource(R.string.transport_book_ride)
    val transportCallingAmbulance = stringResource(R.string.transport_calling_ambulance)
    val transportSelectPickup = stringResource(R.string.transport_select_pickup)
    val transportSelectDrop = stringResource(R.string.transport_select_drop)
    val transportConfirmBooking = stringResource(R.string.transport_confirm_booking)
    val transportCancel = stringResource(R.string.common_cancel)
    val transportCall112 = stringResource(R.string.sos_calling_112)

    Scaffold(
        topBar = { VyavahaarTopBar(title = stringResource(R.string.transport_title), onBackClick = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Mode selector: Cab vs Ambulance
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val cabSelected = selectedMode == "CAB"
                Button(
                    onClick = { selectedMode = "CAB" },
                    shape = RoundedCornerShape(14.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    border = if (cabSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (cabSelected) TerracottaPrimary else MaterialTheme.colorScheme.surface,
                        contentColor = if (cabSelected) WarmWhite else MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(0.85f)
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Outlined.DirectionsCar, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = transportModeCab,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val ambSelected = selectedMode == "AMBULANCE"
                Button(
                    onClick = { selectedMode = "AMBULANCE" },
                    shape = RoundedCornerShape(14.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    border = if (ambSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (ambSelected) EmergencyTerracotta else MaterialTheme.colorScheme.surface,
                        contentColor = if (ambSelected) WarmWhite else EmergencyTerracotta
                    ),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Outlined.LocalHospital, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = transportModeAmbulance,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Pickup & Destination Fields
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = transportSelectPickup,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pickupAddress,
                        onValueChange = { pickupAddress = it },
                        shape = RoundedCornerShape(12.dp),
                        textStyle = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = transportSelectDrop,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = destinationAddress,
                        onValueChange = { destinationAddress = it },
                        shape = RoundedCornerShape(12.dp),
                        textStyle = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Action / Booking Status Card
            if (currentTransport == null) {
                VyavahaarButton(
                    text = if (selectedMode == "AMBULANCE") transportCallingAmbulance else transportBookRide,
                    containerColor = if (selectedMode == "AMBULANCE") EmergencyTerracotta else TerracottaPrimary,
                    enabled = !isLoading,
                    onClick = {
                        isLoading = true
                        coroutineScope.launch {
                            val res = if (selectedMode == "AMBULANCE") {
                                transportRepo.requestAmbulance(pickupAddress, destinationAddress)
                            } else {
                                transportRepo.requestCab(pickupAddress, destinationAddress)
                            }
                            isLoading = false
                            res.onSuccess { currentTransport = it }
                        }
                    }
                )

                if (selectedMode == "AMBULANCE") {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_DIAL).apply { data = Uri.parse("tel:112") }
                            context.startActivity(intent)
                        },
                        shape = RoundedCornerShape(14.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmergencyTerracotta,
                            contentColor = WarmWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(transportCall112, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Status: ${currentTransport!!.status}",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (currentTransport!!.status == "CONFIRMED") EarthySage else TerracottaPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (currentTransport!!.fareEstimate != null && currentTransport!!.fareEstimate!! > 0) {
                            Text(
                                text = "Estimated fare: ₹${currentTransport!!.fareEstimate}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (currentTransport!!.driverName != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Driver: ${currentTransport!!.driverName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${currentTransport!!.vehicleModel} (${currentTransport!!.vehicleNumber})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Phone: ${currentTransport!!.driverPhone}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (currentTransport!!.status == "QUOTED") {
                            VyavahaarButton(
                                text = transportConfirmBooking,
                                onClick = {
                                    coroutineScope.launch {
                                        val res = transportRepo.confirmBooking(currentTransport!!.id)
                                        res.onSuccess { currentTransport = it }
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        VyavahaarOutlinedButton(
                            text = transportCancel,
                            borderColor = MutedTerracotta,
                            contentColor = EmergencyTerracotta,
                            onClick = {
                                coroutineScope.launch {
                                    val res = transportRepo.cancelBooking(currentTransport!!.id)
                                    res.onSuccess { currentTransport = null }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

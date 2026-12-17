package org.vyavahaar.app.ui.screens.events

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Verified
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
import org.vyavahaar.app.data.remote.EventDto
import org.vyavahaar.app.data.repository.EventsRepository
import org.vyavahaar.app.theme.*
import org.vyavahaar.app.ui.components.VyavahaarButton
import org.vyavahaar.app.ui.components.VyavahaarOutlinedButton
import org.vyavahaar.app.ui.components.VyavahaarTopBar

@Composable
fun EventsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val eventsRepo = remember { EventsRepository(ApiClient.apiService, PreferencesDataStore(context)) }

    var events by remember { mutableStateOf<List<EventDto>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var isLoading by remember { mutableStateOf(true) }
    var actionStatusMessage by remember { mutableStateOf<String?>(null) }

    val categories = listOf("ALL", "Satsang", "Walking", "Yoga", "HealthCamp")

    val categoryAll = stringResource(R.string.events_category_all)
    val categorySatsang = stringResource(R.string.events_category_spiritual)
    val categoryWalking = stringResource(R.string.events_category_health)
    val categoryYoga = stringResource(R.string.events_category_learning)
    val categoryHealthCamp = stringResource(R.string.events_category_social)

    fun loadEvents() {
        coroutineScope.launch {
            isLoading = true
            val res = eventsRepo.getEvents(if (selectedCategory == "ALL") null else selectedCategory)
            isLoading = false
            res.onSuccess { events = it }
        }
    }

    LaunchedEffect(selectedCategory) {
        loadEvents()
    }

    Scaffold(
        topBar = { VyavahaarTopBar(title = stringResource(R.string.events_title), onBackClick = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            modifier = Modifier.heightIn(min = 44.dp),
                            label = {
                                Text(
                                    text = when (cat) {
                                        "ALL" -> categoryAll
                                        "Satsang" -> "Satsang"
                                        "Walking" -> "Walking"
                                        "Yoga" -> "Yoga"
                                        "HealthCamp" -> "Health Camp"
                                        else -> cat
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        )
                    }
                }
            }

            if (actionStatusMessage != null) {
                item {
                    Surface(
                        color = EarthySageSoft,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = actionStatusMessage!!,
                            color = EarthySage,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = TerracottaPrimary)
                    }
                }
            } else if (events.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.events_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(events) { ev ->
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
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = ev.category,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Verified,
                                        contentDescription = stringResource(R.string.events_verified),
                                        tint = EarthySage,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.events_verified),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EarthySage,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = ev.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = ev.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = TerracottaPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${ev.venueName}${if (!ev.address.isNullOrBlank()) " • ${ev.address}" else ""}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            if (ev.isRegistered) {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = EarthySage,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.events_registered_text),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = EarthySage,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    VyavahaarOutlinedButton(
                                        text = "${stringResource(R.string.common_cancel)} RSVP",
                                        borderColor = MutedTerracotta,
                                        contentColor = EmergencyTerracotta,
                                        onClick = {
                                            coroutineScope.launch {
                                                val res = eventsRepo.unregisterFromEvent(ev.id)
                                                res.onSuccess {
                                                    actionStatusMessage = "Registration cancelled"
                                                    loadEvents()
                                                }.onFailure {
                                                    actionStatusMessage = "Error: ${it.localizedMessage}"
                                                }
                                            }
                                        }
                                    )
                                }
                            } else {
                                VyavahaarButton(
                                    text = stringResource(R.string.events_register),
                                    onClick = {
                                        coroutineScope.launch {
                                            val res = eventsRepo.registerForEvent(ev.id)
                                            res.onSuccess {
                                                actionStatusMessage = it.message
                                                loadEvents()
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

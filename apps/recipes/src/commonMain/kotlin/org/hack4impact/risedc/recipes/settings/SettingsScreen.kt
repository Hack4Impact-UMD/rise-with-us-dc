package org.hack4impact.risedc.recipes.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.locations.SavedLocationStore
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.SavedLocation
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.resources.Res
import org.hack4impact.risedc.core.ui.resources.ic_image_placeholder
import org.hack4impact.risedc.core.ui.resources.ic_settings
import org.jetbrains.compose.resources.painterResource
import kotlin.random.Random

private val PhotoPlaceholder = Color(0xFFE8F1FF)
private val CardBackground = Color(0xFFF7F8FC)
private val MealTypes = listOf("Breakfast", "Lunch", "Dinner", "Snack")

@Composable
fun SettingsScreen(
    savedLocations: List<SavedLocation>,
    onBack: () -> Unit,
    onAddLocation: () -> Unit,
    onEditLocation: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SettingsHeader(onBack = onBack)
            Text("Pinned Locations", style = MaterialTheme.typography.titleMedium)
            savedLocations.forEach { location ->
                PinnedLocationTile(
                    location = location,
                    onClick = { onEditLocation(location.id) },
                )
            }
            Card(
                onClick = onAddLocation,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = CardBackground),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", color = Color(0xFF8A8D98), style = MaterialTheme.typography.headlineSmall)
                }
            }
        }
    }
}

@Composable
fun AddLocationScreen(
    locationStore: SavedLocationStore,
    locationId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember(locationId) { mutableStateOf("") }
    var mealType by remember(locationId) { mutableStateOf("") }
    var address by remember(locationId) { mutableStateOf("") }
    var photo by remember(locationId) { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var loading by remember(locationId) { mutableStateOf(locationId != null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val canSave = listOf(name, mealType, address, photo).all { it.isNotBlank() } && !saving && !loading

    LaunchedEffect(locationId) {
        if (locationId == null) return@LaunchedEffect
        try {
            val savedLocation = locationStore.get(locationId)
            if (savedLocation == null) {
                error = "Saved location not found."
            } else {
                name = savedLocation.name
                mealType = savedLocation.mealType
                address = savedLocation.address
                photo = savedLocation.photo.path
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            error = exception.message ?: "Could not load this location."
        } finally {
            loading = false
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsHeader(onBack = onBack)
            Text(
                if (locationId == null) "Add Location" else "Edit Location",
                style = MaterialTheme.typography.titleLarge,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Location Title *") },
                placeholder = { Text("Location Title") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Box {
                OutlinedTextField(
                    value = mealType,
                    onValueChange = {},
                    label = { Text("Meal Type *") },
                    placeholder = { Text("Meal Type") },
                    modifier = Modifier.fillMaxWidth().clickable { expanded = true },
                    readOnly = true,
                    singleLine = true,
                    trailingIcon = { Text("⌄") },
                )
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    MealTypes.forEach { type ->
                        DropdownMenuItem(
                            text = { Text(type) },
                            onClick = {
                                mealType = type
                                expanded = false
                            },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Address *") },
                placeholder = { Text("Address") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Text("Upload Photo or Icon *", style = MaterialTheme.typography.labelLarge)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = CardBackground,
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_image_placeholder),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    OutlinedTextField(
                        value = photo,
                        onValueChange = { photo = it },
                        label = { Text("Photo path or URL") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Text(
                        "A photo path or URL is saved with this location.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (error != null) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
            androidx.compose.material3.Button(
                onClick = {
                    scope.launch {
                        saving = true
                        error = null
                        try {
                            locationStore.save(
                                SavedLocation(
                                    id = locationId ?: Random.nextLong().toString(),
                                    name = name.trim(),
                                    mealType = mealType.trim(),
                                    address = address.trim(),
                                    photo = PhotoRef(photo.trim()),
                                ),
                            )
                            onSaved()
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            error = exception.message ?: "Could not save this location."
                        } finally {
                            saving = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                enabled = canSave,
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(
                    if (saving) {
                        "Saving..."
                    } else if (locationId == null) {
                        "Add Location"
                    } else {
                        "Save Changes"
                    },
                )
            }
        }
    }
}

@Composable
private fun SettingsHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onClick = onBack)
        Icon(
            painter = painterResource(Res.drawable.ic_settings),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            "Settings",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

@Composable
private fun PinnedLocationTile(location: SavedLocation, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.width(62.dp).fillMaxHeight().background(PhotoPlaceholder),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_image_placeholder),
                    contentDescription = null,
                    tint = Color(0xFF9BCBFF),
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(location.name, style = MaterialTheme.typography.titleSmall)
                Text(location.address, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onClick) {
                Text("✎", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

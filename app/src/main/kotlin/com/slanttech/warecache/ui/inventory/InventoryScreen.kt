package com.slanttech.warecache.ui.inventory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slanttech.warecache.data.model.ContainerWithSensors
import com.slanttech.warecache.data.model.WcPart
import com.slanttech.warecache.data.model.WcSensor
import com.slanttech.warecache.scanner.BarcodeAnalyzer
import com.slanttech.warecache.ui.components.BarcodeScannerDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    modifier: Modifier = Modifier,
    onNavigateToDetail: (partType: String, ipn: Long) -> Unit,
    viewModel: InventoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmResetSerial by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    LaunchedEffect(uiState.successMessage) {
        uiState.successMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearSuccess()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Inventory",
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(onClick = viewModel::refresh) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh"
                    )
                }
            }

            if (uiState.isLoading) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Loading inventory...")
                }
            } else if (uiState.containers.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No containers found",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = uiState.containers,
                        key = { it.container.ipn }
                    ) { containerWithSensors ->
                        ContainerCard(
                            containerWithSensors = containerWithSensors,
                            isExpanded = uiState.expandedContainerIpn == containerWithSensors.container.ipn,
                            onToggle = { viewModel.toggleContainer(containerWithSensors.container.ipn) },
                            onAssignPart = { sensor -> viewModel.openAssignDialog(sensor) },
                            onResetSensor = { serial -> confirmResetSerial = serial },
                            onNavigateToDetail = onNavigateToDetail
                        )
                    }

                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    // Reset confirmation dialog
    confirmResetSerial?.let { serial ->
        AlertDialog(
            onDismissRequest = { confirmResetSerial = null },
            title = { Text("Reset Sensor") },
            text = { Text("Reset sensor $serial? This will unassign the current part.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmResetSerial = null
                        viewModel.resetSensor(serial)
                    }
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetSerial = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Assignment bottom sheet
    if (uiState.assignDialogSensor != null) {
        AssignPartBottomSheet(
            uiState = uiState,
            barcodeAnalyzer = viewModel.barcodeAnalyzer,
            onDismiss = viewModel::dismissAssignDialog,
            onSetMode = viewModel::setAssignMode,
            onUpdateSearch = viewModel::updateAssignSearch,
            onSearch = viewModel::searchPartsForAssign,
            onBarcodeScan = viewModel::onBarcodeScanResult,
            onSelectPartType = viewModel::selectBrowsePartType,
            onSelectPart = viewModel::selectPartForAssign,
            onUpdateQuantity = viewModel::updateAssignQuantity,
            onConfirm = viewModel::confirmAssignment
        )
    }
}

@Composable
private fun ContainerCard(
    containerWithSensors: ContainerWithSensors,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onAssignPart: (WcSensor) -> Unit,
    onResetSensor: (String) -> Unit,
    onNavigateToDetail: (partType: String, ipn: Long) -> Unit
) {
    val container = containerWithSensors.container

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Container header — always visible, clickable to expand
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = container.serial.ifEmpty { "Container #${container.ipn}" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (container.location.isNotEmpty()) {
                            Text(
                                text = container.location,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (container.containerType.isNotEmpty()) {
                            Text(
                                text = container.containerType,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (container.dimensionX > 0 || container.dimensionY > 0) {
                        Text(
                            text = "${container.dimensionX} x ${container.dimensionY}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${containerWithSensors.sensors.size} sensor(s)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse" else "Expand"
                    )
                }
            }

            // Expanded sensor list
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column {
                    HorizontalDivider()
                    if (containerWithSensors.sensors.isEmpty()) {
                        Text(
                            text = "No sensors in this container",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        containerWithSensors.sensors.forEachIndexed { index, sensor ->
                            SensorRow(
                                sensor = sensor,
                                onAssignPart = { onAssignPart(sensor) },
                                onResetSensor = { onResetSensor(sensor.serial) },
                                onNavigateToDetail = onNavigateToDetail
                            )
                            if (index < containerWithSensors.sensors.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SensorRow(
    sensor: WcSensor,
    onAssignPart: () -> Unit,
    onResetSensor: () -> Unit,
    onNavigateToDetail: (partType: String, ipn: Long) -> Unit
) {
    val hasAssignedPart = sensor.partIpn > 0 && sensor.partType.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sensor.serial,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = sensor.sensorType.ifEmpty { "Sensor" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Qty: ${sensor.quantity}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        if (hasAssignedPart) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToDetail(sensor.partType, sensor.partIpn) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Text(
                        text = sensor.partType,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "IPN: ${sensor.partIpn}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Text(
                text = "No part assigned",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onAssignPart,
                modifier = Modifier.weight(1f)
            ) {
                Text("Assign Part")
            }
            if (hasAssignedPart) {
                OutlinedButton(
                    onClick = onResetSensor,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignPartBottomSheet(
    uiState: InventoryUiState,
    barcodeAnalyzer: BarcodeAnalyzer,
    onDismiss: () -> Unit,
    onSetMode: (AssignMode) -> Unit,
    onUpdateSearch: (String) -> Unit,
    onSearch: () -> Unit,
    onBarcodeScan: (String) -> Unit,
    onSelectPartType: (String) -> Unit,
    onSelectPart: (WcPart) -> Unit,
    onUpdateQuantity: (String) -> Unit,
    onConfirm: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current
    var browseDropdownExpanded by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }

    // Scanner dialog
    if (showScanner) {
        BarcodeScannerDialog(
            analyzer = barcodeAnalyzer,
            onBarcodeScanned = { rawValue ->
                showScanner = false
                onBarcodeScan(rawValue)
            },
            onDismiss = { showScanner = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Assign Part to ${uiState.assignDialogSensor?.serial ?: "Sensor"}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Mode toggle
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                AssignMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = uiState.assignMode == mode,
                        onClick = { onSetMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = AssignMode.entries.size
                        )
                    ) {
                        Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                    }
                }
            }

            when (uiState.assignMode) {
                AssignMode.SEARCH -> {
                    // MPN search field with scan button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = uiState.assignSearchQuery,
                            onValueChange = onUpdateSearch,
                            label = { Text("Search MPN") },
                            placeholder = { Text("Enter MPN or scan") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Search"
                                )
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    onSearch()
                                }
                            )
                        )
                        IconButton(onClick = { showScanner = true }) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = "Scan barcode",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    if (uiState.isSearchingParts) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Searching...")
                        }
                    }

                    // Search results
                    uiState.assignSearchResults.forEach { result ->
                        PartSelectRow(
                            part = result.part,
                            isSelected = uiState.selectedPart?.ipn == result.part.ipn,
                            onClick = { onSelectPart(result.part) }
                        )
                    }
                }

                AssignMode.BROWSE -> {
                    // Part type dropdown
                    ExposedDropdownMenuBox(
                        expanded = browseDropdownExpanded,
                        onExpandedChange = { browseDropdownExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = uiState.assignBrowsePartType ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Part Type") },
                            placeholder = { Text("Select a part type") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = browseDropdownExpanded)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )

                        ExposedDropdownMenu(
                            expanded = browseDropdownExpanded,
                            onDismissRequest = { browseDropdownExpanded = false }
                        ) {
                            uiState.availablePartTypes.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(type) },
                                    onClick = {
                                        onSelectPartType(type)
                                        browseDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (uiState.isLoadingBrowse) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Loading parts...")
                        }
                    }

                    // Browse results
                    uiState.assignBrowseParts.forEach { part ->
                        PartSelectRow(
                            part = part,
                            isSelected = uiState.selectedPart?.ipn == part.ipn,
                            onClick = { onSelectPart(part) }
                        )
                    }
                }
            }

            // Selected part + quantity
            if (uiState.selectedPart != null) {
                HorizontalDivider()

                Text(
                    text = "Selected: ${uiState.selectedPart.mpn}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )

                OutlinedTextField(
                    value = uiState.assignQuantity,
                    onValueChange = onUpdateQuantity,
                    label = { Text("Quantity") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

                Button(
                    onClick = onConfirm,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !uiState.isAssigning && uiState.assignQuantity.toLongOrNull() != null
                ) {
                    if (uiState.isAssigning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Confirm Assignment")
                }
            }
        }
    }
}

@Composable
private fun PartSelectRow(
    part: WcPart,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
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
                    text = part.mpn,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = part.manufacturer,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Text(
                    text = part.partType,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

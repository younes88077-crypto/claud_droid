package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DeviceTelemetryReader
import com.example.data.DeviceTelemetrySnapshot
import com.example.data.model.SyncedDevice
import com.example.data.model.VaultItem
import com.example.data.model.VaultKind
import com.example.ui.UiState
import com.example.ui.components.CloudEmptyState
import com.example.ui.components.CloudErrorCard
import com.example.ui.components.CloudLoadingView
import com.example.ui.components.MonoMetricChip
import com.example.ui.components.formatCloudTimestamp
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultDevicesScreen(
    vaultState: UiState<List<VaultItem>>,
    devicesState: UiState<List<SyncedDevice>>,
    isSyncingDevice: Boolean,
    onCreateVaultItem: () -> Unit,
    onEditVaultItem: (VaultItem) -> Unit,
    onDeleteVaultItem: (VaultItem) -> Unit,
    onSyncCurrentDevice: (DeviceTelemetrySnapshot) -> Unit,
    onRemoveDevice: (SyncedDevice) -> Unit,
    onCopiedMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val currentDeviceId = remember { DeviceTelemetryReader.getOrCreateDeviceId(context) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                SegmentedButton(
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("segment_vault")
                ) {
                    Text("الخزنة السحابية")
                }
                SegmentedButton(
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("segment_devices")
                ) {
                    Text("الأجهزة المتصلة")
                }
            }

            if (selectedSection == 0) {
                VaultListSection(
                    vaultState = vaultState,
                    onCreateVaultItem = onCreateVaultItem,
                    onEditVaultItem = onEditVaultItem,
                    onDeleteVaultItem = onDeleteVaultItem,
                    onCopiedMessage = onCopiedMessage
                )
            } else {
                DevicesListSection(
                    devicesState = devicesState,
                    currentDeviceId = currentDeviceId,
                    isSyncingDevice = isSyncingDevice,
                    onSyncNow = { onSyncCurrentDevice(DeviceTelemetryReader.readSnapshot(context)) },
                    onRemoveDevice = onRemoveDevice
                )
            }
        }
    }
}

@Composable
private fun VaultListSection(
    vaultState: UiState<List<VaultItem>>,
    onCreateVaultItem: () -> Unit,
    onEditVaultItem: (VaultItem) -> Unit,
    onDeleteVaultItem: (VaultItem) -> Unit,
    onCopiedMessage: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current

    when (vaultState) {
        UiState.Loading -> CloudLoadingView()
        is UiState.Error -> CloudErrorCard(message = vaultState.message)
        is UiState.Success -> {
            if (vaultState.data.isEmpty()) {
                CloudEmptyState(
                    title = "الخزنة السحابية فارغة",
                    subtitle = "احفظ الروابط المهمة، المقتطفات البرمجية، والنصوص السريعة للوصول إليها من أي مكان.",
                    actionLabel = "إضافة للخزنة",
                    onAction = onCreateVaultItem
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(vaultState.data, key = { it.id }) { item ->
                        val kindIcon = when (item.kindEnum) {
                            VaultKind.LINK -> Icons.Rounded.Link
                            VaultKind.SNIPPET -> Icons.Rounded.Code
                            VaultKind.NOTE -> Icons.Rounded.Description
                        }
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditVaultItem(item) }
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = kindIcon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row {
                                        IconButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(item.value))
                                                onCopiedMessage("تم نسخ المحتوى إلى الحافظة")
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = "نسخ",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteVaultItem(item) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "حذف",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = item.value,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = if (item.kindEnum == VaultKind.NOTE) {
                                                MaterialTheme.typography.bodySmall.fontFamily
                                            } else {
                                                JetBrainsMonoFontFamily
                                            }
                                        ),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = item.kindEnum.labelAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = formatCloudTimestamp(item.updatedAt ?: item.createdAt),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }
}

@Composable
private fun DevicesListSection(
    devicesState: UiState<List<SyncedDevice>>,
    currentDeviceId: String,
    isSyncingDevice: Boolean,
    onSyncNow: () -> Unit,
    onRemoveDevice: (SyncedDevice) -> Unit
) {
    when (devicesState) {
        UiState.Loading -> CloudLoadingView()
        is UiState.Error -> CloudErrorCard(message = devicesState.message)
        is UiState.Success -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Button(
                        onClick = onSyncNow,
                        enabled = !isSyncingDevice,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("sync_device_tab_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = if (isSyncingDevice) "جاري مزامنة الجهاز..." else stringResource(R.string.sync_device_now)
                        )
                    }
                }

                if (devicesState.data.isEmpty()) {
                    item {
                        CloudEmptyState(
                            title = "لم يتم تسجيل أجهزة بعد",
                            subtitle = "اضغط على زر المزامنة أعلاه لربط هاتف أندرويد الحالي بحسابك السحابي.",
                            actionLabel = "مزامنة هذا الجهاز",
                            onAction = onSyncNow
                        )
                    }
                } else {
                    items(devicesState.data, key = { it.id }) { device ->
                        val isCurrent = device.id == currentDeviceId
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Smartphone,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = device.deviceName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (isCurrent) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer
                                                    ) {
                                                        Text(
                                                            text = "هذا الجهاز",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = device.androidVersion,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { onRemoveDevice(device) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "إزالة الجهاز",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MonoMetricChip(
                                        label = "البطارية",
                                        value = "${device.batteryPercent}%",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MonoMetricChip(
                                        label = "RAM",
                                        value = "${device.freeRamMb} MB",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MonoMetricChip(
                                        label = "التخزين",
                                        value = "${device.freeStorageMb / 1024} GB",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MonoMetricChip(
                                        label = "الشبكة",
                                        value = device.networkType,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Text(
                                    text = "آخر نبض سحابي: ${formatCloudTimestamp(device.updatedAt ?: device.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }
}

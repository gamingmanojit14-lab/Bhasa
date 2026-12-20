package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.data.diagnostics.SystemDiagnosticsMonitor
import com.example.domain.model.DiagnosticsSnapshot
import com.example.ui.theme.BhashaThemeTokens
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

@Composable
fun DiagnosticsStrip(
    modifier: Modifier = Modifier,
    sampleIntervalMs: Long = 1_500L
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extended = BhashaThemeTokens.colors

    val monitor = remember(context) { SystemDiagnosticsMonitor(context) }
    var snapshot by remember { mutableStateOf(DiagnosticsSnapshot()) }
    var expanded by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, monitor) {
        onDispose { monitor.stopFrameTracking() }
    }

    LaunchedEffect(lifecycleOwner, monitor) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            monitor.startFrameTracking()
            try {
                // Immediate initial sample followed by steady polling only while resumed.
                snapshot = monitor.sample()
                while (true) {
                    delay(sampleIntervalMs)
                    snapshot = monitor.sample()
                }
            } finally {
                monitor.stopFrameTracking()
            }
        }
    }

    val cpuColor = when {
        snapshot.cpuUsagePercent >= 65f -> MaterialTheme.colorScheme.error
        snapshot.cpuUsagePercent >= 35f -> extended.warningAccent
        else -> extended.offlineAccent
    }
    val ramColor = when {
        snapshot.deviceRamUsedPercent >= 88 -> MaterialTheme.colorScheme.error
        snapshot.deviceRamUsedPercent >= 75 -> extended.warningAccent
        else -> MaterialTheme.colorScheme.primary
    }
    val gpuColor = when {
        snapshot.renderLoadPercent >= 65 -> MaterialTheme.colorScheme.error
        snapshot.renderLoadPercent >= 35 -> extended.warningAccent
        else -> MaterialTheme.colorScheme.primary
    }
    val batteryColor = when {
        snapshot.isCharging -> extended.offlineAccent
        (snapshot.batteryLevelPercent ?: 100) <= 20 -> MaterialTheme.colorScheme.error
        else -> extended.offlineAccent
    }

    val batteryShortValue = when {
        snapshot.batteryPowerMw != null -> "${snapshot.batteryPowerMw}mW"
        snapshot.batteryCurrentMa != null -> "${abs(snapshot.batteryCurrentMa!!)}mA"
        snapshot.batteryLevelPercent != null -> "${snapshot.batteryLevelPercent}%"
        else -> "—"
    }

    val cpuShortValue = String.format(Locale.US, "%.1f%%", snapshot.cpuUsagePercent)
    val gpuShortValue = if (snapshot.renderFps > 0) {
        "${snapshot.renderLoadPercent}%"
    } else {
        "0%"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = { expanded = !expanded },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(vertical = 4.dp)
                .testTag("diagnostics_strip")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DiagnosticMiniMetric(
                    icon = Icons.Rounded.Memory,
                    label = stringResource(R.string.diag_ram_label),
                    value = "${snapshot.appRamMb}M",
                    accentColor = ramColor
                )
                DiagnosticMiniMetric(
                    icon = Icons.Rounded.Speed,
                    label = stringResource(R.string.diag_cpu_label),
                    value = cpuShortValue,
                    accentColor = cpuColor
                )
                DiagnosticMiniMetric(
                    icon = Icons.Rounded.GraphicEq,
                    label = stringResource(R.string.diag_gpu_label),
                    value = gpuShortValue,
                    accentColor = gpuColor
                )
                DiagnosticMiniMetric(
                    icon = if (snapshot.isCharging) {
                        Icons.Rounded.BatteryChargingFull
                    } else {
                        Icons.Rounded.BatteryStd
                    },
                    label = stringResource(R.string.diag_bat_label),
                    value = batteryShortValue,
                    accentColor = batteryColor
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(
                        if (expanded) R.string.diag_collapse_cd else R.string.diag_expand_cd
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diagnostics_detail_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.diag_panel_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )

                    DiagnosticDetailRow(
                        label = stringResource(R.string.diag_detail_ram),
                        value = stringResource(
                            R.string.diag_detail_ram_fmt,
                            snapshot.appRamMb,
                            snapshot.nativeHeapMb,
                            snapshot.javaHeapMb,
                            snapshot.deviceRamUsedPercent
                        )
                    )
                    DiagnosticDetailRow(
                        label = stringResource(R.string.diag_detail_cpu),
                        value = stringResource(
                            R.string.diag_detail_cpu_fmt,
                            cpuShortValue,
                            snapshot.cpuCores
                        )
                    )
                    DiagnosticDetailRow(
                        label = stringResource(R.string.diag_detail_gpu),
                        value = if (snapshot.renderFps > 0) {
                            stringResource(
                                R.string.diag_detail_gpu_fmt,
                                snapshot.renderLoadPercent,
                                snapshot.renderFps,
                                String.format(Locale.US, "%.1f", snapshot.avgFrameTimeMs)
                            )
                        } else {
                            stringResource(R.string.diag_detail_gpu_idle)
                        }
                    )
                    DiagnosticDetailRow(
                        label = stringResource(R.string.diag_detail_battery),
                        value = buildString {
                            snapshot.batteryLevelPercent?.let { append("$it%") } ?: append("—")
                            snapshot.batteryPowerMw?.let { append(" · ${it} mW") }
                            snapshot.batteryCurrentMa?.let { append(" (${it} mA)") }
                            snapshot.batteryTempCelsius?.let {
                                append(String.format(Locale.US, " · %.1f°C", it))
                            }
                            if (snapshot.isCharging) {
                                append(" · ")
                                append(stringResource(R.string.diag_charging))
                            }
                        }
                    )

                    HorizontalDivider(color = extended.cardBorder)

                    Text(
                        text = stringResource(R.string.diag_gpu_disclaimer),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticMiniMetric(
    icon: ImageVector,
    label: String,
    value: String,
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun DiagnosticDetailRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

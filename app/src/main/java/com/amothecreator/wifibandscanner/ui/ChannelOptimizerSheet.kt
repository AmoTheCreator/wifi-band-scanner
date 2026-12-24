package com.amothecreator.wifibandscanner.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amothecreator.wifibandscanner.ui.theme.SignalExcellent
import com.amothecreator.wifibandscanner.ui.theme.SignalFair
import com.amothecreator.wifibandscanner.ui.theme.SignalGood
import com.amothecreator.wifibandscanner.ui.theme.SignalWeak
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.ChannelOptimizationPlan
import com.amothecreator.wifibandscanner.wifi.ConnectedWifi
import com.amothecreator.wifibandscanner.wifi.OptimizationVerification
import com.amothecreator.wifibandscanner.wifi.OuiLookup
import com.amothecreator.wifibandscanner.wifi.RouterAdminStore
import com.amothecreator.wifibandscanner.wifi.RouterOptimizer
import com.amothecreator.wifibandscanner.wifi.VerificationStatus
import com.amothecreator.wifibandscanner.wifi.WifiBand
import com.amothecreator.wifibandscanner.wifi.WifiChannels

/**
 * Guided Router Channel Optimizer sheet:
 * compares your active router's channel against the least-interfered channel (excluding your own AP),
 * launches your router's admin page directly via gateway IP, provides brand-specific setup steps,
 * and verifies after you apply the change.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelOptimizerSheet(
    accessPoints: List<AccessPoint>,
    connectedWifi: ConnectedWifi?,
    initialBand: WifiBand,
    includeDfs: Boolean,
    verificationSnapshot: OptimizationVerification?,
    onToggleDfs: (Boolean) -> Unit,
    onStartVerify: (OptimizationVerification) -> Unit,
    onClearVerify: () -> Unit,
    onRescan: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val adminStore = remember(context) { RouterAdminStore(context) }

    var activeBand by remember { mutableStateOf(connectedWifi?.band ?: initialBand) }
    var selectedBrand by remember { mutableStateOf("Auto") }

    val detectedVendor = remember(connectedWifi?.bssid) {
        connectedWifi?.bssid?.takeIf { it.isNotBlank() }?.let { OuiLookup.vendorOf(it) }
    }
    val effectiveVendor = if (selectedBrand == "Auto") detectedVendor else selectedBrand
    val gatewayIp = connectedWifi?.gatewayIp
    val guide = remember(effectiveVendor, gatewayIp) {
        RouterOptimizer.guideForVendor(effectiveVendor, gatewayIp)
    }

    val ssidKey = connectedWifi?.ssid
    var savedCustom by remember(ssidKey) { mutableStateOf(adminStore.get(ssidKey)) }
    val autoDisplay = gatewayIp ?: guide.defaultAdminUrl?.removePrefix("http://")?.removePrefix("https://").orEmpty()
    var adminInput by remember(ssidKey, autoDisplay) {
        mutableStateOf(savedCustom ?: autoDisplay)
    }
    val hasCustomOverride = !savedCustom.isNullOrBlank()
    val resolvedAdminUrl = RouterOptimizer.normalizeAdminUrl(adminInput) ?: guide.defaultAdminUrl
    val resolvedHostLabel = resolvedAdminUrl
        ?.removePrefix("http://")
        ?.removePrefix("https://")
        ?.trimEnd('/')

    val plan = remember(accessPoints, activeBand, connectedWifi, includeDfs) {
        RouterOptimizer.buildPlan(
            accessPoints = accessPoints,
            band = activeBand,
            connectedWifi = connectedWifi,
            includeDfs = includeDfs,
        )
    }
    val allBandPlans = remember(accessPoints, connectedWifi, includeDfs) {
        WifiBand.entries.mapNotNull { band ->
            if (accessPoints.any { it.band == band } || connectedWifi?.band == band) {
                RouterOptimizer.buildPlan(accessPoints, band, connectedWifi, includeDfs)
            } else {
                null
            }
        }
    }
    val verificationResult = remember(verificationSnapshot, connectedWifi, accessPoints) {
        verificationSnapshot?.let { snap ->
            RouterOptimizer.evaluateVerification(snap, connectedWifi, accessPoints)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Title
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Optimize Router Channel",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                val subtitle = listOfNotNull(
                    connectedWifi?.ssid,
                    detectedVendor?.takeUnless { it == "Virtual / Randomized MAC" },
                    gatewayIp?.let { "Gateway $it" },
                ).joinToString(" · ").ifEmpty { "Connect to your router to auto-detect settings" }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Honest Android platform limitation note
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Android blocks apps from rewriting router settings directly. " +
                        "Apply the recommended channel in your router's admin page, then tap Verify to confirm the drop in interference.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }

            // Band Picker
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                WifiBand.entries.forEachIndexed { index, band ->
                    val isConnectedBand = connectedWifi?.band == band
                    SegmentedButton(
                        selected = activeBand == band,
                        onClick = { activeBand = band },
                        shape = SegmentedButtonDefaults.itemShape(index, WifiBand.entries.size),
                    ) {
                        Text(
                            if (isConnectedBand) "${band.label} •" else band.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (activeBand == WifiBand.GHZ_5) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = includeDfs,
                        onClick = { onToggleDfs(!includeDfs) },
                        label = { Text("Include DFS channels (52–144)") },
                    )
                }
            }

            // Verification Banner (if active)
            if (verificationResult != null) {
                VerificationCard(
                    result = verificationResult,
                    onRescan = onRescan,
                    onDismiss = onClearVerify,
                )
            }

            // Optimization Plan Comparison
            if (plan != null) {
                PlanComparisonCard(plan)
            }

            // Router Admin Address (auto-detected with manual override saved per network)
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val (sourceLabel, sourceColor) = when {
                        hasCustomOverride -> "Custom (saved)" to MaterialTheme.colorScheme.primary
                        gatewayIp != null -> "Auto-detected" to SignalExcellent
                        else -> "Default fallback" to SignalFair
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Router Admin IP / URL",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            color = sourceColor.copy(alpha = 0.16f),
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = sourceColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = adminInput,
                        onValueChange = { typed ->
                            adminInput = typed
                            val cleaned = typed.trim()
                            if (cleaned.isEmpty() || cleaned == gatewayIp) {
                                adminStore.clear(ssidKey)
                                savedCustom = null
                            } else {
                                adminStore.save(ssidKey, cleaned)
                                savedCustom = cleaned
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("e.g. 10.0.0.3 or https://192.168.1.1") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        trailingIcon = {
                            if (hasCustomOverride && gatewayIp != null) {
                                TextButton(
                                    onClick = {
                                        adminStore.clear(ssidKey)
                                        savedCustom = null
                                        adminInput = gatewayIp
                                    },
                                ) {
                                    Text("Auto")
                                }
                            }
                        },
                    )

                    if (gatewayIp != null && hasCustomOverride && adminInput.trim() != gatewayIp) {
                        Text(
                            "Auto-detected gateway: $gatewayIp · Using custom address for this network.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (gatewayIp == null && !hasCustomOverride) {
                        Text(
                            "Couldn't auto-detect gateway IP — type your router's IP above (e.g. 10.0.0.3).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Primary Open Admin CTA
                    Button(
                        onClick = {
                            if (resolvedAdminUrl != null) openAdminUrl(context, resolvedAdminUrl)
                        },
                        enabled = resolvedAdminUrl != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (!resolvedHostLabel.isNullOrBlank()) {
                                "Open Admin ($resolvedHostLabel)"
                            } else {
                                "Open Router Admin"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Secondary Action Buttons
            val adminUrl = resolvedAdminUrl
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val text = RouterOptimizer.formatCopyableSettings(
                            plans = allBandPlans.ifEmpty { listOfNotNull(plan) },
                            ssid = connectedWifi?.ssid,
                            gatewayIp = gatewayIp,
                            adminUrl = adminUrl,
                        )
                        copyToClipboard(context, "Router Channel Settings", text)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Copy Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (!resolvedHostLabel.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { copyToClipboard(context, "Router Admin IP", resolvedHostLabel) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Copy IP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (plan?.currentChannel != null && plan.currentRating != null) {
                    OutlinedButton(
                        onClick = {
                            onStartVerify(
                                OptimizationVerification(
                                    snapshotTimestampMillis = System.currentTimeMillis(),
                                    band = plan.band,
                                    previousChannel = plan.currentChannel,
                                    previousWidthMhz = plan.currentWidthMhz,
                                    previousCongestionPercent = plan.currentRating.congestionPercent,
                                    targetChannel = plan.recommendedChannel,
                                    targetCongestionPercent = plan.recommendedRating.congestionPercent,
                                ),
                            )
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Verify", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            HorizontalDivider()

            // Brand Selector + Step-by-Step Guide
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Step-by-step instructions (${guide.vendorName})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RouterOptimizer.GUIDE_BRANDS.forEach { brand ->
                        val chipLabel = if (brand == "Auto" && detectedVendor != null && detectedVendor != "Virtual / Randomized MAC") {
                            "Auto ($detectedVendor)"
                        } else {
                            brand
                        }
                        FilterChip(
                            selected = selectedBrand == brand,
                            onClick = { selectedBrand = brand },
                            label = { Text(chipLabel, maxLines = 1) },
                        )
                    }
                }

                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    border = if (!guide.allowsManualChannel) {
                        BorderStroke(1.5.dp, SignalFair)
                    } else {
                        CardDefaults.outlinedCardBorder()
                    },
                ) {
                    Column(
                        Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!guide.allowsManualChannel) {
                            Surface(
                                color = SignalFair.copy(alpha = 0.16f),
                                shape = MaterialTheme.shapes.extraSmall,
                            ) {
                                Text(
                                    "Auto-managed firmware",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SignalFair,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        guide.steps.forEachIndexed { idx, step ->
                            Text(
                                "${idx + 1}. $step",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        guide.note?.let { note ->
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Note: $note",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (adminUrl != null) {
                            Text(
                                "Admin address: $adminUrl",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun PlanComparisonCard(plan: ChannelOptimizationPlan) {
    val badgeText = when {
        plan.alreadyOptimal -> "Already optimal"
        plan.congestionReductionPoints > 0 -> "−${plan.congestionReductionPoints}% interference"
        else -> "Cleaner spacing"
    }
    val badgeColor = if (plan.alreadyOptimal || plan.congestionReductionPoints > 0) {
        SignalExcellent
    } else {
        SignalGood
    }

    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${plan.band.label} Recommendation",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = MaterialTheme.shapes.extraSmall,
                ) {
                    Text(
                        badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (plan.currentChannel != null && plan.currentRating != null) {
                    PlanMetricBox(
                        title = "Current",
                        channel = "Ch ${plan.currentChannel}",
                        width = plan.currentWidthMhz?.let { "$it MHz" } ?: "${plan.currentRating.frequencyMhz} MHz",
                        congestion = "${plan.currentRating.congestionPercent}% load",
                        stars = plan.currentRating.stars,
                        accent = ratingTone(plan.currentRating.stars),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "→",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val isDfs = WifiChannels.isDfsChannel(plan.recommendedChannel, plan.band)
                PlanMetricBox(
                    title = if (isDfs) "Recommended (DFS)" else "Recommended",
                    channel = "Ch ${plan.recommendedChannel}",
                    width = "${plan.recommendedWidthMhz} MHz",
                    congestion = "${plan.recommendedRating.congestionPercent}% load",
                    stars = plan.recommendedRating.stars,
                    accent = ratingTone(plan.recommendedRating.stars),
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                plan.summary,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                if (plan.excludedOwnBssid) {
                    "Measured against ${plan.neighborCount} neighboring router(s) — your own connected AP is excluded."
                } else {
                    "Measured across ${plan.neighborCount} scanned router(s) on ${plan.band.label}."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlanMetricBox(
    title: String,
    channel: String,
    width: String,
    congestion: String,
    stars: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val starsText = buildString {
        repeat(stars) { append('★') }
        repeat(5 - stars) { append('☆') }
    }
    OutlinedCard(
        modifier = modifier,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f)),
    ) {
        Column(
            Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                channel,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Text(
                width,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
            Text(
                "$congestion · $starsText",
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VerificationCard(
    result: com.amothecreator.wifibandscanner.wifi.VerificationResult,
    onRescan: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = when (result.status) {
        VerificationStatus.SWITCHED_TO_TARGET -> SignalExcellent
        VerificationStatus.SWITCHED_OTHER -> SignalGood
        VerificationStatus.UNCHANGED -> SignalFair
        VerificationStatus.DISCONNECTED -> SignalWeak
    }
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.5.dp, accent),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    result.headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRescan) { Text("Rescan") }
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
            Text(result.detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun ratingTone(stars: Int): Color = when {
    stars >= 5 -> SignalExcellent
    stars == 4 -> SignalGood
    stars == 3 -> SignalFair
    else -> SignalWeak
}

private fun openAdminUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No browser found to open $url", Toast.LENGTH_SHORT).show()
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
}

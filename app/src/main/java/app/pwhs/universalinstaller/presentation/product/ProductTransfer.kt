package app.pwhs.universalinstaller.presentation.product

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import app.pwhs.universalinstaller.transfer.TV_PORT
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.LinearProgressIndicator
import app.pwhs.universalinstaller.transfer.TransferPhase
import app.pwhs.universalinstaller.transfer.TvPeer
import app.pwhs.universalinstaller.transfer.localAddress
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R
import java.net.InetAddress

@Composable
internal fun ProductSendToTv(page: ProductPage.Transfer, onAction: (ProductAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val wifi = page.wifi
    val idle = wifi.phase == TransferPhase.Ready || wifi.phase == TransferPhase.Starting
    val scroll = rememberScrollState()
    var manual by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val sendRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(manual) {
        if (manual) {
            withFrameNanos { }
            sendRequester.bringIntoView()
        }
    }
    LaunchedEffect(refreshing) {
        if (refreshing) {
            delay(750)
            refreshing = false
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll)
            .padding(start = 16.dp, end = 16.dp, top = if (idle) 16.dp else 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!idle) {
                val busy = wifi.phase in listOf(TransferPhase.Moving, TransferPhase.Pending, TransferPhase.Connecting)
                ProductHeading(stringResource(wifi.phase.statusText(false)))
                Text(wifi.name, style = MaterialTheme.typography.titleMedium)
                if (wifi.code.isNotBlank()) ProductSupportingText(wifi.code.uppercase().chunked(4).joinToString(" "))
                if (wifi.phase == TransferPhase.Moving) TransferProgress(wifi.percent)
                else if (busy) ProductAnimatedSpinner()
                if (busy) ProductSupportingText(stringResource(R.string.wifi_keep_open))
                ProductButton(if (busy) R.string.product_cancel else if (wifi.phase == TransferPhase.Complete)
                    R.string.wifi_send_again else R.string.product_retry) { onAction(ProductAction.ResetTransfer) }
                return@Column
            }
            Surface(shape = MaterialTheme.shapes.medium, color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .4f))) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val file = page.file
                    Icon(painterResource(packageFileGlyph(file?.format ?: "APK")), null, Modifier.size(40.dp), tint = colors.primary)
                    Column(Modifier.weight(1f)) {
                        Text(file?.name ?: stringResource(R.string.product_transfer_no_file),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = if (file != null) 1 else 2,
                            overflow = if (file != null) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis)
                        if (file != null) ProductSupportingText(fileSize(file.sizeBytes))
                    }
                    ProductTextButton(onClick = { onAction(ProductAction.ChooseTransferFile) }, enabled = !page.reading) {
                        Text(stringResource(if (file == null) R.string.product_choose_file else R.string.product_transfer_change))
                    }
                }
            }
            if (page.reading) ProductAnimatedSpinner()
            if (page.invalidFile) Text(stringResource(R.string.wifi_invalid_file), color = colors.error)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ProductHeading(stringResource(R.string.product_transfer_sharing), style = MaterialTheme.typography.titleLarge)
                ProductHeaderIconButton(onClick = {
                    refreshing = true
                    onAction(ProductAction.ResetTransfer)
                }, enabled = !refreshing) {
                    Icon(Icons.Outlined.Refresh, stringResource(R.string.wifi_refresh), tint = colors.primary)
                }
            }
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TransferInstruction(1, stringResource(R.string.product_transfer_same_wifi_detail))
                TransferInstruction(2, stringResource(R.string.product_transfer_sharing_detail))
            }
            var address by remember { mutableStateOf("") }
            var verifyManual by remember { mutableStateOf(false) }
            val selected = wifi.peer
            val peers = (wifi.peers + listOfNotNull(selected?.takeIf { it.pin.length == 12 })).distinct()
            if (peers.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(96.dp).background(colors.surfaceContainer, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.product_tv_device), null, Modifier.size(54.dp),
                            tint = colors.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!wifi.discoveryFailed && !refreshing) ProductAnimatedSpinner(size = 20.dp)
                        Text(stringResource(if (wifi.discoveryFailed) R.string.wifi_unavailable else R.string.wifi_searching),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    peers.chunked(2).forEach { group ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.Top) {
                            group.forEach { tv ->
                                TransferPeerChoice(tv, !manual && selected == tv,
                                    Modifier.weight(1f)) {
                                    onAction(ProductAction.SelectTv(tv))
                                    manual = false
                                }
                            }
                            if (group.size == 1 && peers.size > 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (!manual && selected != null) {
                ProductSupportingText(stringResource(R.string.wifi_verify_code,
                    selected.pin.take(12).uppercase().chunked(4).joinToString(" ")))
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ProductTextButton(onClick = { manual = !manual }) { Text(stringResource(R.string.wifi_manual)) }
            }
            if (manual) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(address, { address = it.take(15) }, Modifier.weight(1f), singleLine = true,
                        label = { Text(stringResource(R.string.wifi_address)) })
                    OutlinedTextField(TV_PORT.toString(), {}, Modifier.weight(.48f), singleLine = true,
                        readOnly = true, label = { Text(stringResource(R.string.wifi_port)) })
                }
            }
            val manualAddress = localAddress(address)
            if (manual) {
                ProductButton(R.string.wifi_connect, modifier = Modifier.bringIntoViewRequester(sendRequester),
                    enabled = !refreshing && manualAddress != null && wifi.phase == TransferPhase.Ready) {
                    verifyManual = true
                }
                if (verifyManual && manualAddress != null) {
                    ManualTvVerificationDialog(
                        address = manualAddress,
                        discoveredPeer = wifi.peers.singleOrNull { it.address == manualAddress },
                        onDismiss = { verifyManual = false },
                        onVerified = { tv ->
                            onAction(ProductAction.SelectTv(tv))
                            verifyManual = false
                            manual = false
                        },
                    )
                }
            } else {
                ProductButton(R.string.product_transfer_send_file,
                    modifier = Modifier.bringIntoViewRequester(sendRequester),
                    enabled = !refreshing && page.file != null && !page.reading &&
                        !page.invalidFile && selected != null && wifi.phase == TransferPhase.Ready) {
                    onAction(ProductAction.SendTransferFile)
                }
            }
        }
        if (refreshing && idle) {
            Surface(Modifier.align(Alignment.Center), shape = MaterialTheme.shapes.large,
                color = colors.surface, shadowElevation = 6.dp, border = BorderStroke(1.dp, colors.outlineVariant)) {
                Box(Modifier.padding(20.dp), contentAlignment = Alignment.Center) {
                    ProductAnimatedSpinner(size = 32.dp)
                }
            }
        }
    }
}

@Composable
private fun ManualTvVerificationDialog(
    address: InetAddress,
    discoveredPeer: TvPeer?,
    onDismiss: () -> Unit,
    onVerified: (TvPeer) -> Unit,
) {
    val peer = remember(address) { discoveredPeer }
    var code by remember(address) { mutableStateOf("") }
    val validCode = code.matches(Regex("[a-f0-9]{12}"))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wifi_verify_tv)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (peer != null) {
                    Text(peer.label, style = MaterialTheme.typography.titleMedium)
                    ProductSupportingText(stringResource(R.string.wifi_verify_code,
                        peer.pin.take(12).uppercase().chunked(4).joinToString(" ")))
                    ProductSupportingText(stringResource(R.string.product_transfer_confirm))
                } else {
                    ProductSupportingText(stringResource(R.string.wifi_enter_verification))
                    OutlinedTextField(code, { code = it.filterNot(Char::isWhitespace).lowercase().take(12) },
                        Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.wifi_code)) })
                }
            }
        },
        dismissButton = {
            ProductTextButton(onClick = onDismiss) { Text(stringResource(R.string.product_cancel)) }
        },
        confirmButton = {
            ProductTextButton(enabled = peer != null || validCode, onClick = {
                if (peer != null) onVerified(peer)
                else if (validCode) onVerified(TvPeer(address.hostAddress.orEmpty(), address, code))
            }) { Text(stringResource(R.string.wifi_confirm_tv)) }
        },
    )
}

@Composable
private fun TransferInstruction(number: Int, instruction: String) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.alignByBaseline().size(19.dp).background(colors.primary, CircleShape),
            contentAlignment = Alignment.Center) {
            Text(number.toString(), fontSize = 11.sp, lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold, color = colors.onPrimary)
        }
        Text(instruction, Modifier.weight(1f).alignByBaseline(),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun ProductTransferHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.product_transfer_how)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TransferInstruction(1, stringResource(R.string.product_transfer_same_wifi_detail))
                TransferInstruction(2, stringResource(R.string.product_transfer_sharing_detail))
                TransferInstruction(3, stringResource(R.string.wifi_help_choose))
                TransferInstruction(4, stringResource(R.string.wifi_help_accept))
            }
        },
        confirmButton = {
            ProductTextButton(onClick = onDismiss) { Text(stringResource(R.string.product_done)) }
        },
    )
}

@Composable
private fun TransferPeerChoice(tv: TvPeer, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.padding(4.dp).clip(MaterialTheme.shapes.medium)
        .selectable(selected, role = Role.RadioButton, onClick = onClick)
        .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(112.dp).background(
            if (selected) colors.primaryContainer.copy(alpha = .28f) else colors.surface,
            CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(94.dp).background(
                if (selected) colors.primaryContainer else colors.surfaceContainerHighest, CircleShape)
                .then(if (selected) Modifier.border(1.5.dp, colors.primary, CircleShape) else Modifier),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.product_tv_device), null, Modifier.size(44.dp),
                    tint = if (selected) colors.primary else colors.onSurfaceVariant)
            }
            if (selected) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp)
                .size(28.dp).background(colors.primary, CircleShape)
                .border(2.dp, colors.surface, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = colors.onPrimary)
            }
        }
        Text(tv.label, style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun TransferTvAvatar(size: Int) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(size.dp).background(colors.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.product_tv_device), null, Modifier.size((size * .55f).dp),
            tint = colors.onPrimaryContainer)
    }
}

@Composable
internal fun TransferProgress(percent: Int) {
    LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
    Text("$percent%")
}

internal fun TransferPhase.statusText(tv: Boolean): Int = when (this) {
    TransferPhase.Starting, TransferPhase.Connecting -> R.string.wifi_connecting
    TransferPhase.Ready -> R.string.product_receive_files
    TransferPhase.Pending -> if (tv) R.string.wifi_incoming else R.string.wifi_wait_approval
    TransferPhase.Moving -> if (tv) R.string.wifi_receiving else R.string.wifi_sending
    TransferPhase.Complete -> if (tv) R.string.wifi_received else R.string.wifi_sent
    TransferPhase.Declined -> R.string.wifi_declined
    TransferPhase.NoSpace -> R.string.wifi_no_space
    TransferPhase.Failed -> R.string.wifi_failed
}

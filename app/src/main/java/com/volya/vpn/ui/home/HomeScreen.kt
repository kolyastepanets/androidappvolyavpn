package com.volya.vpn.ui.home

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Power
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.volya.vpn.R
import com.volya.vpn.tunnel.VpnState
import com.volya.vpn.ui.components.BrandWordmark
import com.volya.vpn.ui.components.formatGigabytes
import com.volya.vpn.ui.components.label
import com.volya.vpn.ui.components.localizedName
import com.volya.vpn.ui.theme.VolyaConnected
import com.volya.vpn.ui.theme.VolyaDisconnected
import com.volya.vpn.ui.theme.VolyaPrimary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onLoggedOut: () -> Unit,
    onNavigateToPaywall: () -> Unit,
    onNavigateToProfile: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val vpnState by viewModel.vpnState.collectAsState()
    val connectedServer by viewModel.connectedServer.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showServerError by remember { mutableStateOf(false) }
    val serverRequiredMessage = stringResource(R.string.select_server_required)

    // System VPN consent dialog; connect proceeds once the user approves.
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.connect()
        else viewModel.cancelConnecting()
    }

    LaunchedEffect(uiState.isLoggedOut) {
        if (uiState.isLoggedOut) onLoggedOut()
    }

    // Route to the paywall when a connect attempt (or an explicit tap) requests it.
    LaunchedEffect(uiState.navigateToPaywall) {
        if (uiState.navigateToPaywall) {
            onNavigateToPaywall()
            viewModel.onPaywallShown()
        }
    }

    // Covers the initial load too — ON_RESUME fires when the screen first appears.
    // Re-checks entitlement on resume so returning from the paywall clears the banner.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshServers()
        viewModel.checkEntitlement()
        onPauseOrDispose { }
    }

    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { BrandWordmark() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                actions = {
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(
                            Icons.Default.AccountCircle,
                            contentDescription = stringResource(R.string.account)
                        )
                    }
                    IconButton(onClick = { showLogoutConfirm = true }) {
                        Icon(
                            Icons.AutoMirrored.Filled.Logout,
                            contentDescription = stringResource(R.string.logout)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 32.dp)
                .padding(bottom = 80.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Connection status
            Text(
                text = when (vpnState) {
                    VpnState.CONNECTED -> stringResource(R.string.connected)
                    VpnState.CONNECTING -> stringResource(R.string.connecting)
                    VpnState.DISCONNECTED -> stringResource(R.string.disconnected)
                },
                style = MaterialTheme.typography.headlineMedium,
                color = when (vpnState) {
                    VpnState.CONNECTED -> VolyaConnected
                    VpnState.CONNECTING -> VolyaPrimary
                    VpnState.DISCONNECTED -> VolyaDisconnected
                }
            )

            connectedServer?.let { server ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = server,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            Spacer(modifier = Modifier.height(48.dp))

            // Connect button. Treat the pre-tunnel window (consent + create-session request)
            // as "in progress" too, so the spinner shows immediately and repeat taps are ignored.
            ConnectButton(
                vpnState = vpnState,
                inProgress = uiState.isConnecting,
                onClick = {
                    when (vpnState) {
                        VpnState.DISCONNECTED -> {
                            if (uiState.selectedServer == null) {
                                showServerError = true
                                scope.launch { snackbarHostState.showSnackbar(serverRequiredMessage) }
                            } else {
                                viewModel.startConnecting()
                                val consentIntent = VpnService.prepare(context)
                                if (consentIntent != null) {
                                    vpnPermissionLauncher.launch(consentIntent)
                                } else {
                                    viewModel.connect()
                                }
                            }
                        }
                        VpnState.CONNECTED -> viewModel.disconnect()
                        VpnState.CONNECTING -> {}
                    }
                }
            )

            val freeUsage = uiState.freeUsage
            if (freeUsage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(
                        R.string.free_plan_usage,
                        formatGigabytes(freeUsage.usedBytes),
                        formatGigabytes(freeUsage.capBytes)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )
            }
            // Proactive paywall hook: once /me reports no subscription, offer to subscribe
            // up front instead of waiting for a connect attempt to 402.
            if (uiState.isSubscribed == false && vpnState == VpnState.DISCONNECTED) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { viewModel.openPaywall() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VolyaPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = stringResource(if (freeUsage != null) R.string.go_premium else R.string.subscribe_cta),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(48.dp))

            // Server selector
            ServerSelector(
                servers = uiState.servers,
                selectedServer = uiState.selectedServer,
                isLoading = uiState.isLoadingServers,
                enabled = vpnState == VpnState.DISCONNECTED,
                isError = showServerError,
                onServerSelected = {
                    viewModel.selectServer(it)
                    showServerError = false
                },
                onExpand = { viewModel.refreshServers() }
            )
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text(stringResource(R.string.logout_confirm_title)) },
            text = { Text(stringResource(R.string.logout_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    viewModel.logout()
                }) {
                    Text(stringResource(R.string.logout))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Throttled-exit prompt: the picked location handshaked but couldn't carry traffic
    // from this network. Offer a one-tap switch to a working location (reusing the same
    // consent → connect path as the main Connect button).
    uiState.connectionSuggestion?.let { suggestion ->
        val alternative = suggestion.alternative
        AlertDialog(
            onDismissRequest = { viewModel.dismissSuggestion() },
            title = { Text(stringResource(R.string.exit_unreachable_title)) },
            text = {
                Text(
                    if (alternative != null) {
                        stringResource(
                            R.string.exit_unreachable_message_alt,
                            suggestion.failedServer.label(context),
                            alternative.label(context)
                        )
                    } else {
                        stringResource(
                            R.string.exit_unreachable_message,
                            suggestion.failedServer.label(context)
                        )
                    }
                )
            },
            confirmButton = {
                if (alternative != null) {
                    TextButton(onClick = {
                        viewModel.dismissSuggestion()
                        viewModel.selectServer(alternative)
                        viewModel.startConnecting()
                        // Consent was granted when the first tunnel came up this session,
                        // so prepare() returns null and we connect straight away; the
                        // null-guard keeps this correct if that ever isn't the case.
                        val consentIntent = VpnService.prepare(context)
                        if (consentIntent != null) {
                            vpnPermissionLauncher.launch(consentIntent)
                        } else {
                            viewModel.connect()
                        }
                    }) {
                        Text(stringResource(R.string.exit_unreachable_switch, alternative.localizedName(context)))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissSuggestion() }) {
                    Text(stringResource(R.string.not_now))
                }
            }
        )
    }
}

@Composable
private fun ConnectButton(
    vpnState: VpnState,
    inProgress: Boolean,
    onClick: () -> Unit
) {
    // "Working" covers both the tunnel's CONNECTING state and the pre-tunnel window
    // (consent + create-session request) that [inProgress] tracks.
    val isWorking = inProgress || vpnState == VpnState.CONNECTING

    val buttonColor by animateColorAsState(
        targetValue = when {
            isWorking -> VolyaPrimary
            vpnState == VpnState.CONNECTED -> VolyaConnected
            else -> VolyaDisconnected
        },
        label = "buttonColor"
    )

    Box(
        modifier = Modifier
            .size(140.dp)
            .clip(CircleShape)
            .background(buttonColor.copy(alpha = 0.15f))
            .clickable(enabled = !isWorking) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (isWorking) {
            CircularProgressIndicator(
                color = VolyaPrimary,
                modifier = Modifier.size(48.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Default.Power,
                contentDescription = if (vpnState == VpnState.CONNECTED) {
                    stringResource(R.string.disconnect)
                } else {
                    stringResource(R.string.connect)
                },
                tint = buttonColor,
                modifier = Modifier.size(64.dp)
            )
        }
    }
}

@Composable
private fun ServerSelector(
    servers: List<com.volya.vpn.data.api.dto.ServerDto>,
    selectedServer: com.volya.vpn.data.api.dto.ServerDto?,
    isLoading: Boolean,
    enabled: Boolean,
    isError: Boolean,
    onServerSelected: (com.volya.vpn.data.api.dto.ServerDto) -> Unit,
    onExpand: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var fieldWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val context = LocalContext.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            // Dim the selector while the tunnel is up/connecting: it's not tappable then
            // (server can't change mid-connection), so it should read as disabled.
            .alpha(if (enabled) 1f else 0.5f)
            .onSizeChanged { fieldWidthPx = it.width },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = if (isError) BorderStroke(2.dp, MaterialTheme.colorScheme.error) else null
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled && !isLoading) {
                        onExpand()
                        expanded = true
                    }
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLoading) {
                    Text(
                        text = stringResource(R.string.select_server),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    // Once a server is selected, show only its name — the "Select server"
                    // placeholder is shown only while nothing is chosen.
                    Text(
                        text = selectedServer?.label(context)
                            ?: stringResource(R.string.select_server),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selectedServer == null) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Start
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.width(with(density) { fieldWidthPx.toDp() })
            ) {
                servers.forEach { server ->
                    DropdownMenuItem(
                        text = { Text(server.label(context)) },
                        onClick = {
                            onServerSelected(server)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

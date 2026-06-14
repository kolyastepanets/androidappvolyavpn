package com.volya.vpn.ui.home

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.volya.vpn.R
import com.volya.vpn.tunnel.VpnState
import com.volya.vpn.ui.theme.VolyaConnected
import com.volya.vpn.ui.theme.VolyaDisconnected
import com.volya.vpn.ui.theme.VolyaPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onLoggedOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val vpnState by viewModel.vpnState.collectAsState()
    val connectedServer by viewModel.connectedServer.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showLogoutConfirm by remember { mutableStateOf(false) }

    // System VPN consent dialog; connect proceeds once the user approves.
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.connect()
    }

    LaunchedEffect(uiState.isLoggedOut) {
        if (uiState.isLoggedOut) onLoggedOut()
    }

    // Covers the initial load too — ON_RESUME fires when the screen first appears.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshServers()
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
                title = { Text("Volya VPN") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                actions = {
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
                .padding(horizontal = 32.dp),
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

            // Connect button
            ConnectButton(
                vpnState = vpnState,
                onClick = {
                    when (vpnState) {
                        VpnState.DISCONNECTED -> {
                            val consentIntent = VpnService.prepare(context)
                            if (consentIntent != null) {
                                vpnPermissionLauncher.launch(consentIntent)
                            } else {
                                viewModel.connect()
                            }
                        }
                        VpnState.CONNECTED -> viewModel.disconnect()
                        VpnState.CONNECTING -> {}
                    }
                }
            )

            Spacer(modifier = Modifier.height(48.dp))

            // Server selector
            ServerSelector(
                servers = uiState.servers,
                selectedServer = uiState.selectedServer,
                isLoading = uiState.isLoadingServers,
                enabled = vpnState == VpnState.DISCONNECTED,
                onServerSelected = { viewModel.selectServer(it) },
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
}

@Composable
private fun ConnectButton(
    vpnState: VpnState,
    onClick: () -> Unit
) {
    val buttonColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> VolyaConnected
            VpnState.CONNECTING -> VolyaPrimary
            VpnState.DISCONNECTED -> VolyaDisconnected
        },
        label = "buttonColor"
    )

    Box(
        modifier = Modifier
            .size(140.dp)
            .clip(CircleShape)
            .background(buttonColor.copy(alpha = 0.15f))
            .clickable(enabled = vpnState != VpnState.CONNECTING) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (vpnState == VpnState.CONNECTING) {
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
    onServerSelected: (com.volya.vpn.data.api.dto.ServerDto) -> Unit,
    onExpand: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled && !isLoading) {
                        onExpand()
                        expanded = true
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.select_server),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = selectedServer?.displayName ?: "—",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                servers.forEach { server ->
                    DropdownMenuItem(
                        text = { Text(server.displayName) },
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

package com.volya.vpn.ui.profile

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.volya.vpn.BuildConfig
import com.volya.vpn.R
import com.volya.vpn.data.api.dto.FreeUsageDto
import com.volya.vpn.data.api.dto.SubscriptionDto
import com.volya.vpn.ui.components.formatGigabytes
import com.volya.vpn.ui.theme.VolyaConnected
import com.volya.vpn.ui.theme.VolyaDisconnected
import com.volya.vpn.ui.theme.VolyaPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val loadErrorMessage = stringResource(R.string.profile_load_error)
    val context = LocalContext.current
    val manageErrorMessage = stringResource(R.string.subscription_manage_error)

    // Refresh account details from /me whenever the screen appears.
    LaunchedEffect(Unit) { viewModel.load() }

    LaunchedEffect(uiState.error) {
        if (uiState.error != null) {
            snackbarHostState.showSnackbar(loadErrorMessage)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.profile)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(32.dp))

            // Avatar
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(VolyaPrimary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Person,
                    contentDescription = null,
                    tint = VolyaPrimary,
                    modifier = Modifier.size(48.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            AccountCard(email = uiState.email)

            Spacer(modifier = Modifier.height(16.dp))

            SubscriptionCard(
                subscribed = uiState.subscribed,
                subscription = uiState.subscription,
                freeUsage = uiState.freeUsage,
                isLoading = uiState.isLoading && uiState.subscribed == null,
                onManageSubscription = { openPlaySubscriptions(context, manageErrorMessage) }
            )
        }
    }
}

@Composable
private fun AccountCard(email: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.email),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = email ?: "—",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SubscriptionCard(
    subscribed: Boolean?,
    subscription: SubscriptionDto?,
    freeUsage: FreeUsageDto?,
    isLoading: Boolean,
    onManageSubscription: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.subscription),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(8.dp))

            when {
                isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
                subscribed == true -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(VolyaConnected)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.subscription_active),
                            style = MaterialTheme.typography.titleMedium,
                            color = VolyaConnected
                        )
                    }

                    subscription?.planKey?.let { plan ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.subscription_plan, planName(plan)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                    }

                    subscription?.currentPeriodEnd?.let { end ->
                        Spacer(modifier = Modifier.height(4.dp))
                        val date = end.substringBefore('T')
                        Text(
                            text = if (subscription.cancelAtPeriodEnd) {
                                stringResource(R.string.subscription_cancels, date)
                            } else {
                                stringResource(R.string.subscription_renews, date)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                    }

                    // Google Play subscriptions are cancelled from the Play subscription
                    // centre — deep-link there rather than cancelling server-side (Play
                    // policy). Already-cancelling subs still get "Manage" to resubscribe.
                    if (subscription?.provider == "play") {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = onManageSubscription,
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = if (subscription.cancelAtPeriodEnd) {
                                    VolyaPrimary
                                } else {
                                    VolyaDisconnected
                                }
                            )
                        ) {
                            Text(
                                text = if (subscription.cancelAtPeriodEnd) {
                                    stringResource(R.string.subscription_manage)
                                } else {
                                    stringResource(R.string.subscription_cancel)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                freeUsage != null -> {
                    Text(
                        text = stringResource(R.string.subscription_free),
                        style = MaterialTheme.typography.titleMedium,
                        color = VolyaPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.free_usage,
                            formatGigabytes(freeUsage.usedBytes),
                            formatGigabytes(freeUsage.capBytes)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                }
                else -> {
                    // subscribed == false, or still null after a failed refresh.
                    Text(
                        text = stringResource(R.string.subscription_none),
                        style = MaterialTheme.typography.titleMedium,
                        color = VolyaDisconnected
                    )
                }
            }
        }
    }
}

/**
 * Opens Google Play's subscription centre for this app's product, where the user can
 * cancel or change their plan. This is the Play-mandated cancellation path — there is
 * no server-side user-cancel endpoint. Shows a toast if no browser/Play app can handle
 * the deep link.
 */
private fun openPlaySubscriptions(context: Context, errorMessage: String) {
    val uri = Uri.parse(
        "https://play.google.com/store/account/subscriptions" +
            "?sku=${BuildConfig.PLAY_PRODUCT_ID}&package=${context.packageName}"
    )
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun planName(key: String): String = when (key) {
    "monthly" -> stringResource(R.string.plan_monthly)
    "annual" -> stringResource(R.string.plan_annual)
    "two_year" -> stringResource(R.string.plan_two_year)
    "day_pass" -> stringResource(R.string.plan_day_pass)
    "trial" -> stringResource(R.string.plan_trial)
    else -> key.replaceFirstChar { it.uppercase() }
}

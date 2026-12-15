package com.postpole.dartlane.ui.pro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.dartlane.R
import com.postpole.dartlane.billing.BillingMessage
import com.postpole.dartlane.ui.theme.Sizes

@Composable
fun ProScreen(onBack: () -> Unit, viewModel: ProViewModel = hiltViewModel()) {
    val isPro by viewModel.isPro.collectAsStateWithLifecycle()
    val price by viewModel.price.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val unavailable by viewModel.productUnavailable.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()
    val snackbarHostState = remember { SnackbarHostState() }
    val purchaseError = stringResource(R.string.pro_error_purchase)
    val launchError = stringResource(R.string.pro_error_launch)
    LaunchedEffect(viewModel) {
        viewModel.messages.collect {
            snackbarHostState.showSnackbar(
                when (it) {
                    BillingMessage.PURCHASE_ERROR -> purchaseError
                    BillingMessage.LAUNCH_FAILED -> launchError
                },
            )
        }
    }
    ProContent(
        isPro = isPro,
        price = price,
        pending = pending,
        unavailable = unavailable,
        canLaunch = activity != null,
        onBack = onBack,
        onBuy = { activity?.let(viewModel::buy) },
        onRestore = viewModel::restore,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * The stateless Pro screen. [price] is a Play `formattedPrice` and the only price ever shown;
 * null while it loads (or when the product is [unavailable]), which shows a disabled "Get Pro".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProContent(
    isPro: Boolean,
    price: String?,
    pending: Boolean,
    unavailable: Boolean,
    canLaunch: Boolean,
    onBack: () -> Unit,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.pro_title, stringResource(R.string.app_name)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(Sizes.touchTargetMin)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(Sizes.screenMargin),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BenefitRow(painterIcon = R.drawable.ic_palette, text = R.string.pro_benefit_themes)
            BenefitRow(icon = Icons.Filled.Star, text = R.string.pro_benefit_expert)
            BenefitRow(icon = Icons.Filled.Check, text = R.string.pro_benefit_ads)
            Text(
                stringResource(R.string.pro_one_time),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
                isPro -> Text(stringResource(R.string.pro_active), style = MaterialTheme.typography.titleMedium)
                pending -> Text(stringResource(R.string.pro_pending), style = MaterialTheme.typography.bodyMedium)
                else -> {
                    Button(
                        onClick = onBuy,
                        enabled = price != null && !unavailable && canLaunch,
                        modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.buttonHeight),
                    ) {
                        Text(
                            if (price != null) stringResource(R.string.pro_buy, price) else stringResource(R.string.pro_cta_no_price),
                        )
                    }
                    if (unavailable && price == null) {
                        Text(
                            stringResource(R.string.pro_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            TextButton(
                onClick = onRestore,
                modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.touchTargetMin),
            ) {
                Text(stringResource(R.string.pro_restore))
            }
        }
    }
}

@Composable
internal fun BenefitRow(text: Int, icon: ImageVector? = null, painterIcon: Int? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            val tint = MaterialTheme.colorScheme.onSecondaryContainer
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            }
            if (painterIcon != null) {
                Icon(painterResource(painterIcon), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            }
        }
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

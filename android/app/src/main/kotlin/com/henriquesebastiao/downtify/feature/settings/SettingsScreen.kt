package com.henriquesebastiao.downtify.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.henriquesebastiao.downtify.BuildConfig
import com.henriquesebastiao.downtify.R
import com.henriquesebastiao.downtify.core.data.session.ConnectionState
import com.henriquesebastiao.downtify.core.data.settings.ThemeMode
import com.henriquesebastiao.downtify.core.data.settings.UserSettings
import com.henriquesebastiao.downtify.core.designsystem.component.Artwork
import com.henriquesebastiao.downtify.core.designsystem.component.ChoiceGroup
import com.henriquesebastiao.downtify.core.designsystem.component.DowntifyIcons
import com.henriquesebastiao.downtify.core.designsystem.component.DowntifyLogo
import com.henriquesebastiao.downtify.core.designsystem.component.PageHeader
import com.henriquesebastiao.downtify.core.designsystem.component.PhonePreviews
import com.henriquesebastiao.downtify.core.designsystem.component.SectionCard
import com.henriquesebastiao.downtify.core.designsystem.component.Tag
import com.henriquesebastiao.downtify.core.designsystem.component.TagTone
import com.henriquesebastiao.downtify.core.designsystem.theme.DmSans
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyTheme
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyType
import com.henriquesebastiao.downtify.core.designsystem.theme.GoogleSansFlex
import com.henriquesebastiao.downtify.core.designsystem.theme.Spacing
import com.henriquesebastiao.downtify.core.designsystem.theme.withDataValues
import com.henriquesebastiao.downtify.core.model.AppFont
import com.henriquesebastiao.downtify.core.model.NormalizationLevel
import com.henriquesebastiao.downtify.core.model.OfflinePlanner
import com.henriquesebastiao.downtify.core.model.StreamFormat
import com.henriquesebastiao.downtify.core.model.StreamQuality
import com.henriquesebastiao.downtify.core.model.Transcoding
import com.henriquesebastiao.downtify.core.model.formatBytes
import com.henriquesebastiao.downtify.core.network.dto.ListeningStatsWindowDto
import com.henriquesebastiao.downtify.ui.common.GroupTitle
import com.henriquesebastiao.downtify.ui.common.LocalCoverUrls
import com.henriquesebastiao.downtify.ui.common.GroupedList
import com.henriquesebastiao.downtify.ui.common.GroupedRow
import com.henriquesebastiao.downtify.ui.common.ProfileSwitcherHost
import com.henriquesebastiao.downtify.ui.common.RowAction
import kotlin.math.roundToInt

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenTrash: (() -> Unit)? = null,
    onOpenInvites: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val baseState by viewModel.uiState.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val statsLoading by viewModel.statsLoading.collectAsStateWithLifecycle()
    val upgradeStatus by viewModel.upgradeStatus.collectAsStateWithLifecycle()
    val updateCheck by viewModel.updateCheck.collectAsStateWithLifecycle()
    val role by viewModel.role.collectAsStateWithLifecycle()
    val displayName by viewModel.displayName.collectAsStateWithLifecycle()
    val email by viewModel.email.collectAsStateWithLifecycle()
    val hidePublic by viewModel.hidePublic.collectAsStateWithLifecycle()
    val state = baseState.copy(
        role = role,
        displayName = displayName,
        email = email,
        hidePublicPlaylistsByDefault = hidePublic,
        stats = stats,
        statsLoading = statsLoading,
        upgradeStatus = upgradeStatus,
        updateCheck = updateCheck,
    )
    var showProfileSwitcher by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    SettingsScreen(
        state = state,
        actions = SettingsActions(
            onBack = onBack,
            onSwitchProfile = { showProfileSwitcher = true },
            onWifiQuality = viewModel::setWifiQuality,
            onMobileQuality = viewModel::setMobileQuality,
            onNormalizeVolume = viewModel::setNormalizeVolume,
            onNormalizationLevel = viewModel::setNormalizationLevel,
            onTheme = viewModel::setTheme,
            onDynamicColor = viewModel::setDynamicColor,
            onAmoled = viewModel::setAmoled,
            onFont = viewModel::setFont,
            onFloatingNavBar = viewModel::setFloatingNavBar,
            onOpenAbout = onOpenAbout,
            onOpenDownloads = onOpenDownloads,
            onOpenTrash = onOpenTrash,
            onOpenInvites = onOpenInvites,
            onOpenLanguage = { openAppLanguageSettings(context) },
            onDownloadWifiOnly = viewModel::setDownloadWifiOnly,
            onOfflineLimit = viewModel::setOfflineLimit,
            onReadAhead = viewModel::setReadAhead,
            onStreamCacheMb = viewModel::setStreamCacheMb,
            onReadAheadMobile = viewModel::setReadAheadMobile,
            onUnpair = viewModel::unpair,
            onOpenWeb = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, state.baseUrl.toUri())) }
            },
            onLoadStats = viewModel::loadStats,
            onClearStats = viewModel::clearStats,
            onUpdateProfile = viewModel::updateProfile,
            onLoadUpgrade = viewModel::loadUpgradeStatus,
            onScanUpgrade = viewModel::scanUpgrade,
            onStartUpgrade = viewModel::startUpgrade,
            onDownloadApk = {
                val apkUrl = "${state.baseUrl.trimEnd('/')}/api/apk"
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, apkUrl.toUri())) }
            },
        ),
        modifier = modifier,
    )
    ProfileSwitcherHost(
        open = showProfileSwitcher,
        onDismiss = { showProfileSwitcher = false },
        onOpenInvites = onOpenInvites,
    )
}

data class SettingsActions(
    val onBack: () -> Unit = {},
    val onSwitchProfile: () -> Unit = {},
    val onWifiQuality: (StreamQuality) -> Unit = {},
    val onMobileQuality: (StreamQuality) -> Unit = {},
    val onNormalizeVolume: (Boolean) -> Unit = {},
    val onNormalizationLevel: (NormalizationLevel) -> Unit = {},
    val onTheme: (ThemeMode) -> Unit = {},
    val onDynamicColor: (Boolean) -> Unit = {},
    val onAmoled: (Boolean) -> Unit = {},
    val onFont: (AppFont) -> Unit = {},
    val onFloatingNavBar: (Boolean) -> Unit = {},
    val onOpenAbout: () -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    val onOpenTrash: (() -> Unit)? = null,
    val onOpenInvites: () -> Unit = {},
    val onOpenLanguage: () -> Unit = {},
    val onDownloadWifiOnly: (Boolean) -> Unit = {},
    val onOfflineLimit: (Long) -> Unit = {},
    val onReadAhead: (Int) -> Unit = {},
    val onStreamCacheMb: (Int) -> Unit = {},
    val onReadAheadMobile: (Boolean) -> Unit = {},
    val onUnpair: () -> Unit = {},
    val onOpenWeb: () -> Unit = {},
    val onLoadStats: () -> Unit = {},
    val onClearStats: () -> Unit = {},
    val onUpdateProfile: (displayName: String, email: String, hidePublicByDefault: Boolean) -> Unit = { _, _, _ -> },
    val onLoadUpgrade: () -> Unit = {},
    val onScanUpgrade: () -> Unit = {},
    val onStartUpgrade: () -> Unit = {},
    val onDownloadApk: () -> Unit = {},
)

private enum class SettingsDialog {
    WifiQuality,
    MobileQuality,
    Font,
    OfflineLimit,
    ReadAhead,
    StreamCache,
    Unpair,
    Stats,
    Account,
    Upgrade,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(state: SettingsUiState, actions: SettingsActions, modifier: Modifier = Modifier) {
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            PageHeader(
                title = stringResource(R.string.settings_title),
                onBack = actions.onBack,
                backLabel = stringResource(R.string.action_back),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            ServerCard(state, onChangeServer = { dialog = SettingsDialog.Unpair }, onOpenWeb = actions.onOpenWeb)

            GroupTitle(stringResource(R.string.settings_playback))
            GroupedList(playbackRows(state, actions) { dialog = it })
            Spacer(Modifier.height(Spacing.lg))
            GroupedList(bufferRows(state, actions) { dialog = it })

            GroupTitle(stringResource(R.string.settings_downloads))
            GroupedList(downloadRows(state, actions) { dialog = it })

            GroupTitle(stringResource(R.string.settings_appearance))
            GroupedList(appearanceRows(state, actions) { dialog = it })

            GroupTitle(stringResource(R.string.settings_about))
            GroupedList(
                listOfNotNull(
                    GroupedRow(
                        title = stringResource(R.string.settings_about_entry),
                        summary = stringResource(R.string.settings_app_version, BuildConfig.VERSION_NAME),
                        summaryValues = listOf(BuildConfig.VERSION_NAME),
                        icon = DowntifyIcons.Info,
                        action = RowAction.Click(actions.onOpenAbout, DowntifyIcons.ChevronRight),
                    ),
                    if (state.baseUrl.isNotBlank()) {
                        GroupedRow(
                            title = "Download latest APK",
                            summary = if (state.updateCheck?.updateAvailable == true) {
                                "Update ${state.updateCheck.latest} available on server"
                            } else {
                                "Install or update APK from server (/api/apk)"
                            },
                            icon = DowntifyIcons.Downloads,
                            action = RowAction.Click(actions.onDownloadApk, DowntifyIcons.OpenInNew),
                        )
                    } else {
                        null
                    },
                ),
            )

            GroupTitle(stringResource(R.string.settings_server))
            GroupedList(
                listOfNotNull(
                    GroupedRow(
                        title = stringResource(R.string.profile_switch_action),
                        summary = stringResource(R.string.profile_switch_hint),
                        icon = DowntifyIcons.Repeat,
                        action = RowAction.Click(actions.onSwitchProfile, DowntifyIcons.ChevronRight),
                    ),
                    GroupedRow(
                        title = stringResource(R.string.invites_title),
                        summary = stringResource(R.string.invites_settings_summary),
                        icon = DowntifyIcons.Notifications,
                        action = RowAction.Click(actions.onOpenInvites, DowntifyIcons.ChevronRight),
                    ),
                    GroupedRow(
                        title = "Listening stats",
                        summary = "View 30-day & lifetime stats or clear history",
                        icon = DowntifyIcons.Graphic,
                        action = RowAction.Click(
                            {
                                actions.onLoadStats()
                                dialog = SettingsDialog.Stats
                            },
                            DowntifyIcons.ChevronRight,
                        ),
                    ),
                    if (state.username.isNotBlank()) {
                        GroupedRow(
                            title = "Account & preferences",
                            summary = "Profile, display name, and public playlist defaults",
                            icon = DowntifyIcons.Person,
                            action = RowAction.Click(
                                { dialog = SettingsDialog.Account },
                                DowntifyIcons.ChevronRight,
                            ),
                        )
                    } else {
                        null
                    },
                    if (state.role == "admin") {
                        GroupedRow(
                            title = "Library quality upgrade",
                            summary = "Scan and upgrade low-bitrate tracks to 320 kbps",
                            icon = DowntifyIcons.Storage,
                            action = RowAction.Click(
                                {
                                    actions.onLoadUpgrade()
                                    dialog = SettingsDialog.Upgrade
                                },
                                DowntifyIcons.ChevronRight,
                            ),
                        )
                    } else {
                        null
                    },
                    GroupedRow(
                        title = stringResource(R.string.settings_unpair),
                        summary = stringResource(R.string.settings_unpair_body),
                        icon = DowntifyIcons.Unpair,
                        destructive = true,
                        action = RowAction.Click({ dialog = SettingsDialog.Unpair }),
                    ),
                ),
            )
            Spacer(Modifier.height(Spacing.xl))
        }
    }

    when (dialog) {
        SettingsDialog.WifiQuality -> ChoiceDialog(
            title = stringResource(R.string.settings_quality_wifi),
            options = state.qualityOptions,
            selected = state.settings.wifiQuality,
            label = { qualityLabel(it) },
            values = { qualityValues(it) },
            onSelect = actions.onWifiQuality,
            onDismiss = { dialog = null },
        )

        SettingsDialog.MobileQuality -> ChoiceDialog(
            title = stringResource(R.string.settings_quality_mobile),
            options = state.qualityOptions,
            selected = state.settings.mobileQuality,
            label = { qualityLabel(it) },
            values = { qualityValues(it) },
            onSelect = actions.onMobileQuality,
            onDismiss = { dialog = null },
        )

        SettingsDialog.Font -> ChoiceDialog(
            title = stringResource(R.string.settings_font),
            options = AppFont.entries,
            selected = state.settings.font,
            label = { stringResource(it.label) },
            labelFont = { it.previewFamily },
            onSelect = actions.onFont,
            onDismiss = { dialog = null },
        )

        SettingsDialog.OfflineLimit -> ChoiceDialog(
            title = stringResource(R.string.settings_offline_limit),
            options = UserSettings.OFFLINE_LIMITS,
            selected = state.settings.offlineLimitBytes,
            label = { limitLabel(it) },
            values = { if (it == OfflinePlanner.UNLIMITED) emptyList() else listOf(limitLabel(it)) },
            onSelect = actions.onOfflineLimit,
            onDismiss = { dialog = null },
        )

        SettingsDialog.ReadAhead -> ChoiceDialog(
            title = stringResource(R.string.settings_read_ahead),
            options = listOf(0, 1, 2, 3),
            selected = state.settings.readAhead.tracks,
            label = { readAheadLabel(it) },
            onSelect = actions.onReadAhead,
            onDismiss = { dialog = null },
        )

        SettingsDialog.StreamCache -> CacheLimitDialog(
            state.settings.readAhead.cacheMb,
            actions.onStreamCacheMb,
            onDismiss = { dialog = null },
        )

        SettingsDialog.Unpair -> AlertDialog(
            onDismissRequest = { dialog = null },
            icon = { Icon(painterResource(DowntifyIcons.Unpair), contentDescription = null) },
            title = { Text(stringResource(R.string.settings_unpair_title)) },
            text = { Text(stringResource(R.string.settings_unpair_message)) },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    actions.onUnpair()
                }) { Text(stringResource(R.string.settings_unpair_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )

        SettingsDialog.Stats -> StatsDialog(
            state = state,
            onRefresh = actions.onLoadStats,
            onClear = actions.onClearStats,
            onDismiss = { dialog = null },
        )

        SettingsDialog.Account -> AccountDialog(
            state = state,
            onSave = actions.onUpdateProfile,
            onDismiss = { dialog = null },
        )

        SettingsDialog.Upgrade -> UpgradeDialog(
            state = state,
            onScan = actions.onScanUpgrade,
            onStart = actions.onStartUpgrade,
            onRefresh = actions.onLoadUpgrade,
            onDismiss = { dialog = null },
        )

        null -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatsDialog(
    state: SettingsUiState,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var allTime by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val stats = state.stats
    val covers = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear listening data?") },
            text = {
                Text(
                    "Reset your 30-day and lifetime listening stats on the server? Your library, playlists, and liked songs are untouched.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClear()
                    },
                ) {
                    Text("Clear data", color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = { Text("Listening stats", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(painterResource(DowntifyIcons.Back), contentDescription = "Close")
                        }
                    },
                    actions = {
                        IconButton(onClick = onRefresh) {
                            Icon(painterResource(DowntifyIcons.Refresh), contentDescription = "Refresh")
                        }
                    },
                )
            },
        ) { innerPadding ->
            val window: ListeningStatsWindowDto? = stats?.window(allTime)
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item(key = "scope") {
                    ChoiceGroup(
                        options = listOf(false, true),
                        selected = allTime,
                        label = { if (it) "Lifetime" else "Last 30 days" },
                        onSelect = { allTime = it },
                        containerColor = scheme.surfaceContainerHigh,
                    )
                }

                when {
                    state.statsLoading && stats == null -> item(key = "loading") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = Spacing.xxl),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    window == null || window.totalPlays == 0 -> item(key = "empty") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = scheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.xl),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            ) {
                                Icon(
                                    painterResource(DowntifyIcons.Graphic),
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = if (!allTime && (stats?.window(true)?.totalPlays ?: 0) > 0) {
                                        "No plays in the last 30 days"
                                    } else {
                                        "No listening stats yet"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (!allTime && (stats?.window(true)?.totalPlays ?: 0) > 0) {
                                        "Switch to Lifetime to view your all-time listening history."
                                    } else {
                                        "Play songs from your library and your stats will appear here."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                                if (!allTime && (stats?.window(true)?.totalPlays ?: 0) > 0) {
                                    TextButton(onClick = { allTime = true }) {
                                        Text("View Lifetime Stats")
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        item(key = "kpis") {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    StatsKpiCard(
                                        label = "Time listened",
                                        value = formatListeningDuration(window.totalDuration),
                                        detail = "${formatListeningDuration(window.avgDailyDuration)} / active day",
                                        accent = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatsKpiCard(
                                        label = "Total plays",
                                        value = "${window.totalPlays}",
                                        detail = "${window.activeDays} active ${if (window.activeDays == 1) "day" else "days"}",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    StatsKpiCard(
                                        label = "Streak",
                                        value = "${window.currentStreak}d",
                                        detail = "Best: ${window.longestStreak}d",
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatsKpiCard(
                                        label = "Explored",
                                        value = "${window.uniqueArtists} artists",
                                        detail = "${window.uniqueTracks} songs · ${window.libraryCoverage?.tracksPct?.roundToInt() ?: 0}%",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        if (window.peakHour != null || window.topGenres.isNotEmpty()) {
                            item(key = "signature") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = scheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(Spacing.md),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(scheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painterResource(DowntifyIcons.Graphic),
                                                contentDescription = null,
                                                tint = scheme.onPrimaryContainer,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = window.peakHour?.persona?.ifBlank { "Listening rhythm" }
                                                    ?: "Listening rhythm",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            val parts = buildList {
                                                window.topGenres.firstOrNull()?.let {
                                                    add("Top genre: ${it.genre} (${it.percentage.roundToInt()}%)")
                                                }
                                                window.peakHour?.takeIf { it.label.isNotBlank() }?.let {
                                                    add("Peak ${it.label}")
                                                }
                                            }
                                            if (parts.isNotEmpty()) {
                                                Text(
                                                    text = parts.joinToString(" · "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (window.byWeekday.any { it.plays > 0 }) {
                            item(key = "weekday") {
                                val maxPlays = window.byWeekday.maxOf { it.plays }.coerceAtLeast(1)
                                StatsSectionCard(title = "Weekly rhythm") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(112.dp),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        verticalAlignment = Alignment.Bottom,
                                    ) {
                                        window.byWeekday.forEach { day ->
                                            val ratio = day.plays.toFloat() / maxPlays.toFloat()
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = if (day.plays > 0) "${day.plays}" else "",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.65f)
                                                        .height((64f * ratio).coerceAtLeast(4f).dp)
                                                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                        .background(
                                                            if (day.plays > 0) scheme.primary else scheme.surfaceContainerHighest,
                                                        ),
                                                )
                                                Text(
                                                    text = day.weekday,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (window.topArtists.isNotEmpty()) {
                            item(key = "artists") {
                                val maxPlays = window.topArtists.first().plays.coerceAtLeast(1)
                                StatsSectionCard(title = "Top artists") {
                                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                        window.topArtists.take(8).forEachIndexed { idx, artist ->
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                            ) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (idx < 3) scheme.primary else scheme.onSurfaceVariant,
                                                    modifier = Modifier.width(20.dp),
                                                )
                                                Artwork(
                                                    url = covers.artistPhoto(artist.artist),
                                                    contentDescription = null,
                                                    shape = CircleShape,
                                                    placeholderIcon = DowntifyIcons.Artist,
                                                    modifier = Modifier.size(40.dp),
                                                )
                                                Column(
                                                    Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Row(
                                                        Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Text(
                                                            text = artist.artist,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        Text(
                                                            text = "${artist.plays} plays · ${formatListeningDuration(artist.duration)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = scheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(start = Spacing.xs),
                                                        )
                                                    }
                                                    LinearProgressIndicator(
                                                        progress = { (artist.plays.toFloat() / maxPlays).coerceIn(0.05f, 1f) },
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(5.dp)
                                                            .clip(CircleShape),
                                                        trackColor = scheme.surfaceContainerHighest,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (window.topTracks.isNotEmpty()) {
                            item(key = "tracks") {
                                StatsSectionCard(title = "Top tracks") {
                                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                        window.topTracks.take(8).forEachIndexed { idx, track ->
                                            val artUrl = track.file.takeIf { it.isNotBlank() }?.let {
                                                covers.resolve("/cover?file=${Uri.encode(it)}")
                                            }
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                            ) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (idx < 3) scheme.primary else scheme.onSurfaceVariant,
                                                    modifier = Modifier.width(20.dp),
                                                )
                                                Artwork(
                                                    url = artUrl,
                                                    contentDescription = null,
                                                    shape = RoundedCornerShape(10.dp),
                                                    placeholderIcon = DowntifyIcons.Song,
                                                    modifier = Modifier.size(40.dp),
                                                )
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        text = track.title.ifBlank { track.track },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val sub = listOf(track.artist, track.album)
                                                        .filter { it.isNotBlank() }
                                                        .joinToString(" · ")
                                                    if (sub.isNotBlank()) {
                                                        Text(
                                                            text = sub,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = scheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        text = "${track.plays} plays",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = scheme.primary,
                                                    )
                                                    if (track.duration > 0) {
                                                        Text(
                                                            text = formatListeningDuration(track.duration),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = scheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (window.topAlbums.isNotEmpty()) {
                            item(key = "albums") {
                                StatsSectionCard(title = "Top albums") {
                                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                        window.topAlbums.take(6).forEachIndexed { idx, album ->
                                            val artUrl = album.file.takeIf { it.isNotBlank() }?.let {
                                                covers.resolve("/cover?file=${Uri.encode(it)}")
                                            }
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                            ) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (idx < 3) scheme.primary else scheme.onSurfaceVariant,
                                                    modifier = Modifier.width(20.dp),
                                                )
                                                Artwork(
                                                    url = artUrl,
                                                    contentDescription = null,
                                                    shape = RoundedCornerShape(10.dp),
                                                    placeholderIcon = DowntifyIcons.Album,
                                                    modifier = Modifier.size(40.dp),
                                                )
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        text = album.album,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    if (album.artist.isNotBlank()) {
                                                        Text(
                                                            text = album.artist,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = scheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "${album.plays} plays",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (window.topGenres.isNotEmpty()) {
                            item(key = "genres") {
                                StatsSectionCard(title = "Top genres") {
                                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                        window.topGenres.take(6).forEach { genre ->
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text = genre.genre,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                    Text(
                                                        text = "${genre.percentage.roundToInt()}% · ${genre.plays} plays",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = scheme.onSurfaceVariant,
                                                    )
                                                }
                                                LinearProgressIndicator(
                                                    progress = { (genre.percentage.toFloat() / 100f).coerceIn(0.05f, 1f) },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .clip(CircleShape),
                                                    trackColor = scheme.surfaceContainerHighest,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "clear") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = Spacing.xs, bottom = Spacing.lg),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(onClick = { confirmClear = true }) {
                                    Icon(
                                        painterResource(DowntifyIcons.Delete),
                                        contentDescription = null,
                                        tint = scheme.error,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(Spacing.xs))
                                    Text("Clear listening data", color = scheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsKpiCard(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (accent) scheme.primaryContainer.copy(alpha = 0.45f) else scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier,
    ) {
        Column(
            Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (accent) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            content()
        }
    }
}

private fun formatListeningDuration(seconds: Double): String {
    val secs = seconds.roundToInt().coerceAtLeast(0)
    if (secs <= 0) return "0m"
    if (secs < 60) return "${secs}s"
    val mins = secs / 60
    if (mins < 60) return "${mins}m"
    val hrs = mins / 60
    val remMins = mins % 60
    if (hrs < 24) return "${hrs}h ${remMins}m"
    val days = hrs / 24
    val remHrs = hrs % 24
    return "${days}d ${remHrs}h"
}

@Composable
private fun AccountDialog(
    state: SettingsUiState,
    onSave: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var displayName by remember(state.displayName) { mutableStateOf(state.displayName) }
    var email by remember(state.email) { mutableStateOf(state.email) }
    var hidePublic by remember(state.hidePublicPlaylistsByDefault) {
        mutableStateOf(state.hidePublicPlaylistsByDefault)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Account & preferences") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    "Signed in as @${state.username}" +
                        if (state.role.isNotBlank()) " (${state.role})" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Hide others' public playlists by default",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = hidePublic, onCheckedChange = { hidePublic = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(displayName, email, hidePublic)
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun UpgradeDialog(
    state: SettingsUiState,
    onScan: () -> Unit,
    onStart: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val up = state.upgradeStatus
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Library quality upgrade") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (up == null) {
                    Text("Checking library upgrade status...")
                } else {
                    Text(
                        if (up.running) {
                            "Running (${up.phase}): ${up.processed}/${up.total} · Upgraded: ${up.upgraded}"
                        } else {
                            "Idle · Candidates (< 280 kbps): ${up.candidatesCount} · Upgraded: ${up.upgraded}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (up.current.isNotBlank()) {
                        Text(
                            "Current: ${up.current}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    OutlinedButton(
                        onClick = onScan,
                        enabled = up?.running != true,
                    ) { Text("Scan") }
                    OutlinedButton(
                        onClick = onStart,
                        enabled = up?.running != true,
                    ) { Text("Upgrade all") }
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

/**
 * The paired server, the screen's one hero card: its name, its address in the data style, and its
 * state as tags (color, icon and words) that wrap between each other, never inside one.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ServerCard(state: SettingsUiState, onChangeServer: () -> Unit, onOpenWeb: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    SectionCard(
        hero = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DowntifyLogo(size = 48.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    state.serverName,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    state.address,
                    style = DowntifyType.dataMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            ConnectionTag(state.connection)
            if (state.version.isNotBlank()) {
                Tag(stringResource(R.string.settings_server_version, state.version))
            }
        }
        if (state.username.isNotBlank()) {
            Text(
                stringResource(R.string.settings_signed_in_as, state.username),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        // Stacked: the labels are long in some languages and would wrap inside a half-width button.
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            OutlinedButton(
                onClick = onChangeServer,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.settings_change_server))
            }
            OutlinedButton(
                onClick = onOpenWeb,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(
                    painterResource(DowntifyIcons.OpenInNew),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.settings_open_web))
            }
        }
    }
}

@Composable
private fun ConnectionTag(connection: ConnectionState) {
    when (connection) {
        ConnectionState.Connected ->
            Tag(stringResource(R.string.settings_connected), icon = DowntifyIcons.CheckCircle, tone = TagTone.Primary)

        ConnectionState.Unknown ->
            Tag(stringResource(R.string.settings_checking), icon = DowntifyIcons.Refresh)

        ConnectionState.Unreachable ->
            Tag(stringResource(R.string.settings_unreachable), icon = DowntifyIcons.Offline)

        ConnectionState.DifferentServer ->
            Tag(stringResource(R.string.settings_different_server), icon = DowntifyIcons.Warning, tone = TagTone.Error)
    }
}

@Composable
private fun playbackRows(
    state: SettingsUiState,
    actions: SettingsActions,
    open: (SettingsDialog) -> Unit,
): List<GroupedRow> = listOfNotNull(
    GroupedRow(
        title = stringResource(R.string.settings_normalize_volume),
        summary = stringResource(R.string.settings_normalize_volume_hint),
        icon = DowntifyIcons.Graphic,
        action = RowAction.Toggle(state.settings.normalizeVolume, actions.onNormalizeVolume),
    ),
    if (state.settings.normalizeVolume) {
        GroupedRow(
            title = stringResource(R.string.settings_normalization_level),
            summary = stringResource(R.string.settings_normalization_level_hint),
            action = RowAction.Control {
                ChoiceGroup(
                    options = NormalizationLevel.entries,
                    selected = state.settings.normalizationLevel,
                    label = { level ->
                        stringResource(
                            when (level) {
                                NormalizationLevel.Normal -> R.string.settings_normalization_normal
                                NormalizationLevel.Louder -> R.string.settings_normalization_louder
                                NormalizationLevel.Maximum -> R.string.settings_normalization_maximum
                            },
                        )
                    },
                    onSelect = actions.onNormalizationLevel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
            },
        )
    } else {
        null
    },
    GroupedRow(
        title = stringResource(R.string.settings_quality_wifi),
        summary = qualitySummary(state.settings.wifiQuality),
        summaryValues = qualityValues(state.settings.wifiQuality),
        icon = DowntifyIcons.Wifi,
        action = RowAction.Click({ open(SettingsDialog.WifiQuality) }),
    ),
    GroupedRow(
        title = stringResource(R.string.settings_quality_mobile),
        summary = if (state.transcoding.available) {
            qualitySummary(state.settings.mobileQuality)
        } else {
            stringResource(R.string.settings_quality_no_transcoding)
        },
        summaryValues = if (state.transcoding.available) qualityValues(state.settings.mobileQuality) else emptyList(),
        icon = DowntifyIcons.Cellular,
        enabled = state.transcoding.available,
        action = RowAction.Click({ open(SettingsDialog.MobileQuality) }),
    ),
)

@Composable
private fun downloadRows(
    state: SettingsUiState,
    actions: SettingsActions,
    open: (SettingsDialog) -> Unit,
): List<GroupedRow> = buildList {
    add(
        GroupedRow(
            title = stringResource(R.string.nav_downloads),
            summary = "View and manage downloaded music on this device",
            icon = DowntifyIcons.Downloads,
            action = RowAction.Click(actions.onOpenDownloads),
        ),
    )
    if (actions.onOpenTrash != null) {
        add(
            GroupedRow(
                title = stringResource(R.string.trash_title),
                summary = "Manage deleted music in server trash",
                icon = DowntifyIcons.Delete,
                action = RowAction.Click(actions.onOpenTrash),
            ),
        )
    }
    add(
        GroupedRow(
            title = stringResource(R.string.settings_download_wifi_only),
            summary = stringResource(R.string.settings_download_wifi_only_body),
            icon = DowntifyIcons.Downloads,
            action = RowAction.Toggle(state.settings.downloadWifiOnly, actions.onDownloadWifiOnly),
        ),
    )
    add(
        GroupedRow(
            title = stringResource(R.string.settings_offline_limit),
            summary = stringResource(
                R.string.settings_offline_limit_summary,
                limitLabel(state.settings.offlineLimitBytes),
                formatBytes(state.offlineUsedBytes),
            ),
            summaryValues = listOfNotNull(
                limitLabel(state.settings.offlineLimitBytes).takeIf {
                    state.settings.offlineLimitBytes != OfflinePlanner.UNLIMITED
                },
                formatBytes(state.offlineUsedBytes),
            ),
            icon = DowntifyIcons.Storage,
            action = RowAction.Click({ open(SettingsDialog.OfflineLimit) }),
        ),
    )
}

@Composable
private fun bufferRows(
    state: SettingsUiState,
    actions: SettingsActions,
    open: (SettingsDialog) -> Unit,
): List<GroupedRow> = listOf(
    GroupedRow(
        title = stringResource(R.string.settings_read_ahead),
        summary = readAheadLabel(state.settings.readAhead.tracks),
        icon = DowntifyIcons.Downloads,
        action = RowAction.Click({ open(SettingsDialog.ReadAhead) }),
    ),
    GroupedRow(
        title = stringResource(R.string.settings_stream_cache),
        summary = stringResource(R.string.settings_stream_cache_size, state.settings.readAhead.cacheMb),
        summaryValues = listOf(stringResource(R.string.settings_stream_cache_size, state.settings.readAhead.cacheMb)),
        icon = DowntifyIcons.Storage,
        action = RowAction.Click({ open(SettingsDialog.StreamCache) }),
    ),
    GroupedRow(
        title = stringResource(R.string.settings_read_ahead_mobile),
        summary = stringResource(R.string.settings_read_ahead_mobile_body),
        icon = DowntifyIcons.Cellular,
        enabled = state.settings.readAhead.tracks > 0,
        action = RowAction.Toggle(state.settings.readAhead.mobile, actions.onReadAheadMobile),
    ),
)

/** The cache size on a stepped slider (10 to 200 MB), the value over it; nothing is saved until Apply. */
@Composable
private fun CacheLimitDialog(current: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    var value by rememberSaveable(current) { mutableStateOf(current.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_stream_cache)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                Text(stringResource(R.string.settings_stream_cache_body))
                Tag(
                    stringResource(R.string.settings_stream_cache_size, value.roundToInt()),
                    tone = TagTone.Secondary,
                )
                Slider(value = value, onValueChange = { value = it }, valueRange = 10f..200f, steps = 18)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSelect(value.roundToInt())
                onDismiss()
            }) {
                Text(stringResource(R.string.settings_cache_apply))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun appearanceRows(
    state: SettingsUiState,
    actions: SettingsActions,
    open: (SettingsDialog) -> Unit,
): List<GroupedRow> = buildList {
    add(
        GroupedRow(
            title = stringResource(R.string.settings_theme),
            summary = stringResource(R.string.settings_theme_body),
            icon = DowntifyIcons.DarkMode,
            action = RowAction.Control {
                ChoiceGroup(
                    options = listOf(ThemeMode.System, ThemeMode.Light, ThemeMode.Dark),
                    selected = state.settings.theme,
                    label = { stringResource(it.label) },
                    onSelect = actions.onTheme,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            },
        ),
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        add(
            GroupedRow(
                title = stringResource(R.string.settings_dynamic_color),
                summary = stringResource(R.string.settings_dynamic_color_body),
                icon = DowntifyIcons.Palette,
                action = RowAction.Toggle(state.settings.dynamicColor, actions.onDynamicColor),
            ),
        )
    }
    add(
        GroupedRow(
            title = stringResource(R.string.settings_amoled),
            summary = stringResource(R.string.settings_amoled_body),
            icon = DowntifyIcons.Contrast,
            action = RowAction.Toggle(state.settings.amoled, actions.onAmoled),
        ),
    )
    add(
        GroupedRow(
            title = stringResource(R.string.settings_font),
            summary = stringResource(state.settings.font.label),
            icon = DowntifyIcons.Font,
            action = RowAction.Click({ open(SettingsDialog.Font) }),
        ),
    )
    add(
        GroupedRow(
            title = stringResource(R.string.settings_floating_nav_bar),
            summary = stringResource(R.string.settings_floating_nav_bar_body),
            icon = DowntifyIcons.FloatingBar,
            action = RowAction.Toggle(state.settings.floatingNavBar, actions.onFloatingNavBar),
        ),
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(
            GroupedRow(
                title = stringResource(R.string.settings_language),
                summary = stringResource(R.string.settings_language_summary, currentLanguageName()),
                icon = DowntifyIcons.Language,
                action = RowAction.Click(actions.onOpenLanguage, DowntifyIcons.OpenInNew),
            ),
        )
    }
}

/** The name of the language the app shows now, in that language. */
@Composable
private fun currentLanguageName(): String {
    val locale = LocalLocale.current.platformLocale
    return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
}

/** Android 13+ keeps a language per app; its screen is where the user picks it. */
private fun openAppLanguageSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    values: @Composable (T) -> List<String> = { emptyList() },
    labelFont: (T) -> FontFamily? = { null },
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = option == selected, role = Role.RadioButton) {
                                onSelect(option)
                                onDismiss()
                            }
                            .heightIn(min = 48.dp)
                            .padding(vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(
                            withDataValues(label(option), values(option)),
                            style = MaterialTheme.typography.bodyLarge,
                            fontFamily = labelFont(option),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun qualitySummary(quality: StreamQuality): String = if (quality.isOriginal) {
    stringResource(R.string.settings_quality_original)
} else {
    stringResource(R.string.settings_quality_transcoded, quality.format.displayName, quality.bitrate)
}

@Composable
private fun qualityLabel(quality: StreamQuality): String = if (quality.isOriginal) {
    stringResource(R.string.settings_quality_original)
} else {
    stringResource(R.string.settings_quality_label, quality.format.displayName, quality.bitrate)
}

/** A transcoded quality's format and bitrate, in tabular figures; the " · " between them isn't. */
@Composable
private fun qualityValues(quality: StreamQuality): List<String> =
    if (quality.isOriginal) emptyList() else qualityLabel(quality).split(" · ")

@Composable
private fun readAheadLabel(tracks: Int): String = if (tracks == 0) {
    stringResource(R.string.settings_read_ahead_off)
} else {
    stringResource(R.string.settings_read_ahead_count, tracks)
}

private val StreamFormat.displayName: String
    get() = when (this) {
        StreamFormat.Original -> "Original"
        StreamFormat.Opus -> "Opus"
        StreamFormat.Aac -> "AAC"
        StreamFormat.Mp3 -> "MP3"
    }

private val AppFont.label: Int
    get() = when (this) {
        AppFont.Downtify -> R.string.settings_font_downtify
        AppFont.System -> R.string.settings_font_system
        AppFont.GoogleSansFlex -> R.string.settings_font_google_sans_flex
    }

/** Each option in its own typeface, so the list is its own preview. */
private val AppFont.previewFamily: FontFamily
    get() = when (this) {
        AppFont.Downtify -> DmSans
        AppFont.System -> FontFamily.Default
        AppFont.GoogleSansFlex -> GoogleSansFlex
    }

private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.System -> R.string.settings_theme_system
        ThemeMode.Dark -> R.string.settings_theme_dark
        ThemeMode.Light -> R.string.settings_theme_light
    }

@PhonePreviews
@Composable
private fun SettingsPreview() {
    DowntifyTheme {
        val transcoding = Transcoding(true, listOf("aac", "mp3", "opus"), listOf(96, 128, 160, 192, 256, 320))
        SettingsScreen(
            state = SettingsUiState(
                serverName = "nas.local",
                username = "admin",
                address = "192.168.1.20:8000",
                version = "3.2.0",
                apiVersion = 1,
                connection = ConnectionState.Connected,
                transcoding = transcoding,
                qualityOptions = SettingsViewModel.qualityOptions(transcoding),
            ),
            actions = SettingsActions(),
        )
    }
}

@Composable
private fun limitLabel(bytes: Long): String = if (bytes == OfflinePlanner.UNLIMITED) {
    stringResource(R.string.settings_offline_limit_none)
} else {
    formatBytes(bytes)
}

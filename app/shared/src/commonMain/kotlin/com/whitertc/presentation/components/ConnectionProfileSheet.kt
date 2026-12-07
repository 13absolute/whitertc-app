package com.whitertc.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Trash2
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Clock
import com.whitertc.core.provider.RelayChannelConfig
import com.whitertc.core.provider.RelayProvider
import com.whitertc.core.provider.RelayProviderRegistry
import com.whitertc.domain.model.ConnectionProfile
import com.whitertc.domain.model.ProfileLinkParser
import com.whitertc.domain.model.SubscriptionResolver
import com.whitertc.domain.model.TurnProviderType
import com.whitertc.domain.model.getLocalDeviceId
import com.whitertc.domain.model.getLocalDeviceName
import com.whitertc.presentation.theme.OledTheme
import org.jetbrains.compose.resources.stringResource
import com.whitertc.resources.Res
import com.whitertc.resources.*

enum class ProfileSheetStep {
    LIST,
    ADD,
    EDIT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionProfileSheet(
    profiles: List<ConnectionProfile>,
    activeProfileId: String?,
    onSelectProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSaveProfile: (ConnectionProfile) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    var currentStep by remember { mutableStateOf(ProfileSheetStep.LIST) }
    var editingProfile by remember { mutableStateOf<ConnectionProfile?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = Color(0xFF000000),
        scrimColor = Color.Black.copy(alpha = 0.75f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(OledTheme.colors.borderHairline)
            )
        },
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 20.dp)
        ) {
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "ProfileSheetTransition"
            ) { step ->
                when (step) {
                    ProfileSheetStep.LIST -> {
                        ProfileListView(
                            profiles = profiles,
                            activeProfileId = activeProfileId,
                            onSelectProfile = onSelectProfile,
                            onDeleteProfile = onDeleteProfile,
                            onEditProfile = { profile ->
                                editingProfile = profile
                                currentStep = ProfileSheetStep.EDIT
                            },
                            onGoToAddStep = { currentStep = ProfileSheetStep.ADD }
                        )
                    }
                    ProfileSheetStep.ADD -> {
                        ProfileAddView(
                            onBack = { currentStep = ProfileSheetStep.LIST },
                            onSave = { newProfile ->
                                onSaveProfile(newProfile)
                                currentStep = ProfileSheetStep.LIST
                            }
                        )
                    }
                    ProfileSheetStep.EDIT -> {
                        val profileToEdit = editingProfile
                        if (profileToEdit != null) {
                            ProfileEditView(
                                profile = profileToEdit,
                                onBack = { currentStep = ProfileSheetStep.LIST },
                                onSave = { updatedProfile ->
                                    onSaveProfile(updatedProfile)
                                    currentStep = ProfileSheetStep.LIST
                                }
                            )
                        } else {
                            currentStep = ProfileSheetStep.LIST
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileListView(
    profiles: List<ConnectionProfile>,
    activeProfileId: String?,
    onSelectProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onEditProfile: (ConnectionProfile) -> Unit,
    onGoToAddStep: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.profile_sheet_title),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OledTheme.typography.sans,
                letterSpacing = 1.sp,
                color = OledTheme.colors.textPrimary
            )

            Text(
                text = "${profiles.size}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = OledTheme.typography.mono,
                color = OledTheme.colors.textMuted
            )
        }

        Text(
            text = stringResource(Res.string.profile_sheet_subtitle),
            fontSize = 8.5.sp,
            fontFamily = OledTheme.typography.sans,
            color = OledTheme.colors.textMuted,
            letterSpacing = 0.5.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Profiles List
        if (profiles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(Res.string.profile_sheet_empty),
                    fontSize = 10.sp,
                    fontFamily = OledTheme.typography.mono,
                    letterSpacing = 0.5.sp,
                    color = OledTheme.colors.textMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(profiles, key = { it.id }) { profile ->
                    val isSelected = profile.id == activeProfileId || profile.isActive
                    ProfileCardItem(
                        profile = profile,
                        isSelected = isSelected,
                        onSelect = { onSelectProfile(profile.id) },
                        onDelete = { onDeleteProfile(profile.id) },
                        onEdit = { onEditProfile(profile) },
                        canDelete = true
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Primary Action Button (Unified Design Token: Solid Dusty Rose, bold black text)
        OledPrimaryButton(
            text = stringResource(Res.string.profile_sheet_btn_add),
            onClick = onGoToAddStep,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ProfileAddView(
    onBack: () -> Unit,
    onSave: (ConnectionProfile) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var serverInput by remember { mutableStateOf("") }
    var isBackupRouteEnabled by remember { mutableStateOf(false) }
    var selectedProviderType by remember { mutableStateOf(TurnProviderType.DIRECT_WEBRTC) }
    var backupRouteInput by remember { mutableStateOf("") }
    var dnsDomainInput by remember { mutableStateOf("") }
    var dnsResolversInput by remember { mutableStateOf("") }
    var dnsStealthLabels by remember { mutableStateOf(false) }
    var selectedChannels by remember { mutableStateOf(8) }
    var isResolving by remember { mutableStateOf(false) }
    var resolveError by remember { mutableStateOf<String?>(null) }

    val isSubLink = remember(serverInput) {
        SubscriptionResolver.isSubscriptionUrl(serverInput)
    }

    val parsedProfile = remember(serverInput, isSubLink) {
        if (isSubLink) null else ProfileLinkParser.parseProfileFromLink(serverInput)
    }

    LaunchedEffect(serverInput) {
        val trimmed = serverInput.trim()
        val match = RelayProviderRegistry.matchAndValidate(trimmed)
        if (match != null) {
            isBackupRouteEnabled = true
            selectedProviderType = TurnProviderType.fromId(match.provider.providerId)
            backupRouteInput = trimmed
        } else if (parsedProfile != null) {
            if (parsedProfile.providerType != TurnProviderType.DIRECT_WEBRTC || parsedProfile.signalingSource.isNotBlank()) {
                isBackupRouteEnabled = true
                selectedProviderType = parsedProfile.providerType
                if (parsedProfile.signalingSource.isNotBlank()) {
                    backupRouteInput = parsedProfile.signalingSource
                }
            }
            if (parsedProfile.dnsDomain.isNotBlank()) {
                dnsDomainInput = parsedProfile.dnsDomain
            }
            if (parsedProfile.dnsResolvers.isNotEmpty()) {
                dnsResolversInput = parsedProfile.dnsResolvers.joinToString(", ")
            }
            dnsStealthLabels = parsedProfile.dnsStealthLabels
            if (parsedProfile.parallelChannels in 4..32) {
                selectedChannels = parsedProfile.parallelChannels
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        // Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.profile_sheet_new_title),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OledTheme.typography.sans,
                letterSpacing = 1.sp,
                color = OledTheme.colors.textPrimary
            )
        }

        Text(
            text = stringResource(Res.string.profile_sheet_new_subtitle),
            fontSize = 8.5.sp,
            fontFamily = OledTheme.typography.sans,
            color = OledTheme.colors.textMuted,
            letterSpacing = 0.5.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Single Link Input
        OledTextField(
            value = serverInput,
            onValueChange = {
                serverInput = it
                resolveError = null
            },
            label = stringResource(Res.string.profile_sheet_input_label),
            placeholder = "white://... / http://host:8085/sub/...",
            headerRightContent = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .border(1.dp, OledTheme.colors.borderHairline, RoundedCornerShape(4.dp))
                        .clickable {
                            val clip = clipboardManager.getText()?.text
                            if (!clip.isNullOrBlank()) {
                                serverInput = clip.trim()
                                resolveError = null
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.profile_sheet_btn_paste),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OledTheme.typography.mono,
                        color = OledTheme.colors.rose
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        val hasRelayProviders = remember { RelayProviderRegistry.hasRelayProviders() }
        val isDnsSelected = isBackupRouteEnabled && selectedProviderType == TurnProviderType.DNS_TUNNEL
        val trimmedBackup = backupRouteInput.trim()
        val trimmedDnsDomain = dnsDomainInput.trim()
        val parsedDnsResolvers = remember(dnsResolversInput) {
            dnsResolversInput.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        }
        val backupValidation = remember(trimmedBackup, isDnsSelected) {
            if (!isDnsSelected && trimmedBackup.isNotBlank()) RelayProviderRegistry.matchAndValidate(trimmedBackup) else null
        }
        val isAddLinkError = hasRelayProviders && isBackupRouteEnabled && !isDnsSelected && trimmedBackup.isNotBlank() && (
            backupValidation == null || backupValidation.errorMessage != null
        )
        val backupErrorMessage = if (hasRelayProviders && isBackupRouteEnabled && !isDnsSelected && trimmedBackup.isNotBlank()) {
            if (backupValidation == null) stringResource(Res.string.profile_sheet_err_relay_format) else backupValidation.errorMessage
        } else null

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "TRANSPORT MODE",
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = OledTheme.typography.mono,
            letterSpacing = 1.sp,
            color = OledTheme.colors.textMuted
        )
        Spacer(modifier = Modifier.height(6.dp))

        RelayProviderCards(
            selectedType = if (!isBackupRouteEnabled) TurnProviderType.DIRECT_WEBRTC else selectedProviderType,
            includeRelayProviders = hasRelayProviders,
            onSelectType = { type ->
                if (type == TurnProviderType.DIRECT_WEBRTC) {
                    isBackupRouteEnabled = false
                } else {
                    isBackupRouteEnabled = true
                    selectedProviderType = type
                }
            }
        )

        AnimatedVisibility(
            visible = isBackupRouteEnabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(12.dp))
                if (isDnsSelected) {
                    DnsTunnelFieldsSection(
                        dnsDomain = dnsDomainInput,
                        onDnsDomainChange = { dnsDomainInput = it },
                        dnsResolvers = dnsResolversInput,
                        onDnsResolversChange = { dnsResolversInput = it },
                        stealthLabels = dnsStealthLabels,
                        onStealthLabelsChange = { dnsStealthLabels = it }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    RelayChannelsSelector(
                        selectedChannels = selectedChannels,
                        onChannelsSelected = { selectedChannels = it },
                        channelOptions = remember { listOf(8, 12, 16, 20, 24) }
                    )
                } else if (hasRelayProviders) {
                    val badgeText = backupValidation?.badgeLabel ?: selectedProviderType.meshLabel
                    val fieldLabel = "${selectedProviderType.displayName} ($badgeText)"
                    val placeholderText = when (selectedProviderType) {
                        TurnProviderType.JAZZ -> "https://salutejazz.ru/calls/... (leave empty for auto-guest)"
                        TurnProviderType.VK_CALLS -> "https://vk.com/call/join/..."
                        TurnProviderType.STANDARD_TURN -> "turn://user:pass@host:port"
                        else -> RelayProviderRegistry.getPlaceholderHint()
                    }
                    OledTextField(
                        value = backupRouteInput,
                        onValueChange = { input ->
                            backupRouteInput = input
                            val matched = RelayProviderRegistry.findProvider(input.trim())
                            if (matched != null) {
                                selectedProviderType = TurnProviderType.fromId(matched.providerId)
                            }
                        },
                        label = fieldLabel,
                        placeholder = placeholderText,
                        isError = isAddLinkError,
                        supportingText = if (selectedProviderType == TurnProviderType.JAZZ && trimmedBackup.isBlank()) {
                            {
                                Text(
                                    text = "✓ Automatic guest meeting created on connect",
                                    fontSize = 9.5.sp,
                                    fontFamily = OledTheme.typography.sans,
                                    color = OledTheme.colors.emerald
                                )
                            }
                        } else if (backupErrorMessage != null) {
                            {
                                Text(
                                    text = backupErrorMessage,
                                    fontSize = 9.5.sp,
                                    fontFamily = OledTheme.typography.sans,
                                    color = OledTheme.colors.crimson
                                )
                            }
                        } else null,
                        headerRightContent = {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .border(1.dp, OledTheme.colors.borderHairline, RoundedCornerShape(4.dp))
                                    .clickable {
                                        val clip = clipboardManager.getText()?.text
                                        if (!clip.isNullOrBlank()) {
                                            backupRouteInput = clip.trim()
                                            val matched = RelayProviderRegistry.findProvider(clip.trim())
                                            if (matched != null) {
                                                selectedProviderType = TurnProviderType.fromId(matched.providerId)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.profile_sheet_btn_paste),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OledTheme.typography.mono,
                                    color = OledTheme.colors.rose
                                )
                            }
                        }
                    )

                    val defaultChannelOptions = remember { listOf(8, 12, 16, 20, 24) }
                    val matchedProvider = if (trimmedBackup.isNotBlank()) {
                        backupValidation?.provider ?: RelayProviderRegistry.findProvider(trimmedBackup)
                    } else {
                        RelayProviderRegistry.get(selectedProviderType.id)
                    }
                    val channelConfig = matchedProvider?.channelConfig
                    val channelOptions = remember(channelConfig, selectedProviderType) {
                        if (channelConfig != null) {
                            (channelConfig.range.first..channelConfig.range.last step channelConfig.step).toList()
                        } else {
                            defaultChannelOptions
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    RelayChannelsSelector(
                        selectedChannels = selectedChannels,
                        onChannelsSelected = { selectedChannels = it },
                        channelOptions = channelOptions
                    )
                }
            }
        }

        // Live Preview Card or Error Hint
        if (isSubLink) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(BorderStroke(1.dp, OledTheme.colors.borderHairline), RoundedCornerShape(8.dp))
                    .background(Color(0xFF080808))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.profile_sheet_sub_title),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OledTheme.typography.sans,
                            color = OledTheme.colors.textPrimary,
                            modifier = Modifier.alignByBaseline()
                        )

                        val activePreviewBadge = if (isBackupRouteEnabled) {
                            backupValidation?.badgeLabel ?: RelayProviderRegistry.getBadge(trimmedBackup) ?: "+RELAY"
                        } else null

                        if (activePreviewBadge != null) {
                            Text(
                                text = activePreviewBadge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OledTheme.typography.sans,
                                color = OledTheme.colors.rose,
                                letterSpacing = 0.5.sp,
                                modifier = Modifier.alignByBaseline()
                            )
                        }
                    }

                    Text(
                        text = stringResource(Res.string.profile_sheet_sub_desc),
                        fontSize = 9.5.sp,
                        fontFamily = OledTheme.typography.sans,
                        color = OledTheme.colors.textMuted
                    )
                }
            }
        } else if (parsedProfile != null) {
            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(BorderStroke(1.dp, OledTheme.colors.borderHairline), RoundedCornerShape(8.dp))
                    .background(Color(0xFF080808))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = parsedProfile.displayName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OledTheme.typography.sans,
                            color = OledTheme.colors.textPrimary,
                            modifier = Modifier.alignByBaseline()
                        )

                        val parsedActiveBadge = if (isBackupRouteEnabled) {
                            backupValidation?.badgeLabel ?: RelayProviderRegistry.getBadge(trimmedBackup) ?: "+RELAY"
                        } else null

                        if (parsedActiveBadge != null) {
                            Text(
                                text = parsedActiveBadge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OledTheme.typography.sans,
                                color = OledTheme.colors.rose,
                                letterSpacing = 0.5.sp,
                                modifier = Modifier.alignByBaseline()
                            )
                        }
                    }

                    val portsSummary = if (parsedProfile.serverPorts.size > 1) {
                        stringResource(Res.string.profile_sheet_ports_fmt, parsedProfile.serverPorts.size)
                    } else ""
                    val channelsSummary = if (isBackupRouteEnabled) {
                        stringResource(Res.string.profile_sheet_streams_fmt, selectedChannels)
                    } else ""

                    Text(
                        text = "${parsedProfile.serverHost}:${parsedProfile.serverPort}$portsSummary$channelsSummary",
                        fontSize = 9.5.sp,
                        fontFamily = OledTheme.typography.mono,
                        color = OledTheme.colors.textMuted
                    )
                }
            }
        } else if (serverInput.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(Res.string.profile_sheet_err_format),
                fontSize = 9.sp,
                fontFamily = OledTheme.typography.mono,
                color = OledTheme.colors.crimson,
                letterSpacing = 0.5.sp
            )
        }

        if (resolveError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "// $resolveError",
                fontSize = 9.sp,
                fontFamily = OledTheme.typography.mono,
                color = OledTheme.colors.crimson,
                letterSpacing = 0.5.sp
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Bottom Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OledSecondaryButton(
                text = stringResource(Res.string.common_cancel),
                onClick = onBack,
                modifier = Modifier.weight(1f)
            )

            val isBackupInputValid = !isBackupRouteEnabled ||
                (isDnsSelected && trimmedDnsDomain.isNotBlank()) ||
                (!isDnsSelected && trimmedBackup.isBlank() && selectedProviderType == TurnProviderType.JAZZ) ||
                (!isDnsSelected && trimmedBackup.isNotBlank() && backupValidation != null && backupValidation.errorMessage == null)
            val errResolveText = stringResource(Res.string.profile_sheet_err_resolve)
            OledPrimaryButton(
                text = if (isResolving) stringResource(Res.string.profile_sheet_resolving) else stringResource(Res.string.common_add),
                enabled = (parsedProfile != null || isSubLink) && !isResolving && isBackupInputValid,
                onClick = {
                    val effectiveBackupLink = if (isBackupRouteEnabled && !isDnsSelected) trimmedBackup else ""

                    if (isSubLink) {
                        isResolving = true
                        resolveError = null
                        scope.launch {
                            val profile = SubscriptionResolver.resolveSubscription(
                                rawUrl = serverInput,
                                deviceId = getLocalDeviceId(),
                                deviceName = getLocalDeviceName()
                            )
                            isResolving = false
                            if (profile != null) {
                                val linkToUse = if (isBackupRouteEnabled && !isDnsSelected) {
                                    if (effectiveBackupLink.isNotBlank()) effectiveBackupLink else profile.signalingSource
                                } else ""
                                val matched = if (linkToUse.isNotBlank()) RelayProviderRegistry.matchAndValidate(linkToUse) else null
                                val effectiveType = when {
                                    isDnsSelected -> TurnProviderType.DNS_TUNNEL
                                    isBackupRouteEnabled -> {
                                        if (linkToUse.isNotBlank()) {
                                            TurnProviderType.fromId(matched?.provider?.providerId ?: selectedProviderType.id)
                                        } else {
                                            selectedProviderType
                                        }
                                    }
                                    else -> TurnProviderType.DIRECT_WEBRTC
                                }

                                onSave(
                                    profile.copy(
                                        id = "profile_${Clock.System.now().toEpochMilliseconds()}",
                                        providerType = effectiveType,
                                        signalingSource = linkToUse,
                                        parallelChannels = if (isBackupRouteEnabled) selectedChannels else profile.parallelChannels,
                                        dnsDomain = trimmedDnsDomain.ifBlank { profile.dnsDomain },
                                        dnsResolvers = if (parsedDnsResolvers.isNotEmpty()) parsedDnsResolvers else profile.dnsResolvers,
                                        dnsStealthLabels = dnsStealthLabels || profile.dnsStealthLabels,
                                        isActive = true
                                    )
                                )
                            } else {
                                resolveError = errResolveText
                            }
                        }
                    } else {
                        val profileToSave = parsedProfile ?: return@OledPrimaryButton
                        val linkToUse = if (isBackupRouteEnabled && !isDnsSelected) {
                            if (effectiveBackupLink.isNotBlank()) effectiveBackupLink else profileToSave.signalingSource
                        } else ""
                        val matched = if (linkToUse.isNotBlank()) RelayProviderRegistry.matchAndValidate(linkToUse) else null
                        val effectiveType = when {
                            isDnsSelected -> TurnProviderType.DNS_TUNNEL
                            isBackupRouteEnabled -> {
                                if (linkToUse.isNotBlank()) {
                                    TurnProviderType.fromId(matched?.provider?.providerId ?: selectedProviderType.id)
                                } else {
                                    selectedProviderType
                                }
                            }
                            else -> TurnProviderType.DIRECT_WEBRTC
                        }

                        onSave(
                            profileToSave.copy(
                                id = "profile_${Clock.System.now().toEpochMilliseconds()}",
                                providerType = effectiveType,
                                signalingSource = linkToUse,
                                parallelChannels = if (isBackupRouteEnabled) selectedChannels else profileToSave.parallelChannels,
                                dnsDomain = trimmedDnsDomain.ifBlank { profileToSave.dnsDomain },
                                dnsResolvers = if (parsedDnsResolvers.isNotEmpty()) parsedDnsResolvers else profileToSave.dnsResolvers,
                                dnsStealthLabels = dnsStealthLabels || profileToSave.dnsStealthLabels,
                                isActive = true
                            )
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ProfileCardItem(
    profile: ConnectionProfile,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    canDelete: Boolean,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isSelected) OledTheme.colors.rose else OledTheme.colors.borderHairline
    val badge = remember(profile.signalingSource, profile.providerType, profile.dnsDomain) {
        when {
            profile.providerType == TurnProviderType.DNS_TUNNEL -> "DNS"
            profile.dnsDomain.isNotBlank() -> (RelayProviderRegistry.getBadge(profile.signalingSource, profile.providerType.id) ?: "") + "+DNS"
            else -> RelayProviderRegistry.getBadge(profile.signalingSource, profile.providerType.id)
        }?.ifBlank { null }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(BorderStroke(1.dp, borderColor), RoundedCornerShape(8.dp))
            .background(if (isSelected) Color(0xFF080808) else Color.Transparent)
            .clickable(onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = profile.displayName,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = OledTheme.typography.sans,
                        color = OledTheme.colors.textPrimary,
                        modifier = Modifier.alignByBaseline()
                    )

                    if (!badge.isNullOrBlank()) {
                        Text(
                            text = badge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OledTheme.typography.sans,
                            color = OledTheme.colors.rose,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                }

                val channelsSummary = if (profile.providerType != TurnProviderType.DIRECT_WEBRTC || profile.signalingSource.isNotBlank()) {
                    stringResource(Res.string.profile_sheet_streams_fmt, profile.parallelChannels)
                } else ""

                val hostText = if (profile.serverHost.isNotBlank()) "${profile.serverHost}:${profile.serverPort}" else stringResource(Res.string.profile_sheet_no_address)
                Text(
                    text = "$hostText$channelsSummary",
                    fontSize = 9.5.sp,
                    fontFamily = OledTheme.typography.mono,
                    color = OledTheme.colors.textMuted
                )
            }

            // Right Actions: Pencil for edit, Trash for delete
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onEdit),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Lucide.Pencil,
                        contentDescription = stringResource(Res.string.profile_sheet_edit_desc),
                        tint = OledTheme.colors.textMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }

                if (canDelete) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onDelete),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Lucide.Trash2,
                            contentDescription = stringResource(Res.string.profile_sheet_delete_desc),
                            tint = OledTheme.colors.textMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileEditView(
    profile: ConnectionProfile,
    onBack: () -> Unit,
    onSave: (ConnectionProfile) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var isBackupRouteEnabled by remember(profile.id) {
        mutableStateOf(profile.providerType != TurnProviderType.DIRECT_WEBRTC || profile.signalingSource.isNotBlank())
    }
    var selectedProviderType by remember(profile.id) {
        mutableStateOf(
            if (profile.providerType != TurnProviderType.DIRECT_WEBRTC) profile.providerType
            else TurnProviderType.VK_CALLS
        )
    }
    var backupRouteInput by remember(profile.id) { mutableStateOf(profile.signalingSource) }
    var dnsDomainInput by remember(profile.id) { mutableStateOf(profile.dnsDomain) }
    var dnsResolversInput by remember(profile.id) { mutableStateOf(profile.dnsResolvers.joinToString(", ")) }
    var dnsStealthLabels by remember(profile.id) { mutableStateOf(profile.dnsStealthLabels) }
    var selectedChannels by remember(profile.id) { mutableStateOf(profile.parallelChannels) }

    val hasRelayProviders = remember { RelayProviderRegistry.hasRelayProviders() }
    val isDnsSelected = isBackupRouteEnabled && selectedProviderType == TurnProviderType.DNS_TUNNEL
    val trimmedLink = backupRouteInput.trim()
    val trimmedDnsDomain = dnsDomainInput.trim()
    val parsedDnsResolvers = remember(dnsResolversInput) {
        dnsResolversInput.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }
    val validationResult = remember(trimmedLink, isDnsSelected) {
        if (!isDnsSelected && trimmedLink.isNotBlank()) RelayProviderRegistry.matchAndValidate(trimmedLink) else null
    }
    val isLinkError = hasRelayProviders && isBackupRouteEnabled && !isDnsSelected && trimmedLink.isNotBlank() && (
        validationResult == null || validationResult.errorMessage != null
    )
    val errorMessage = if (hasRelayProviders && isBackupRouteEnabled && !isDnsSelected && trimmedLink.isNotBlank()) {
        if (validationResult == null) stringResource(Res.string.profile_sheet_err_relay_format) else validationResult.errorMessage
    } else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        // Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.profile_sheet_backup_title),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OledTheme.typography.sans,
                letterSpacing = 1.sp,
                color = OledTheme.colors.textPrimary
            )
        }

        Text(
            text = stringResource(Res.string.profile_sheet_backup_subtitle),
            fontSize = 8.5.sp,
            fontFamily = OledTheme.typography.sans,
            color = OledTheme.colors.textMuted,
            letterSpacing = 0.5.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Target profile info preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .border(BorderStroke(1.dp, OledTheme.colors.borderHairline), RoundedCornerShape(8.dp))
                .background(Color(0xFF080808))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = profile.displayName,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OledTheme.typography.sans,
                    color = OledTheme.colors.textPrimary
                )
                Text(
                    text = "${profile.serverHost}:${profile.serverPort}",
                    fontSize = 9.5.sp,
                    fontFamily = OledTheme.typography.mono,
                    color = OledTheme.colors.textMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "TRANSPORT MODE",
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = OledTheme.typography.mono,
            letterSpacing = 1.sp,
            color = OledTheme.colors.textMuted
        )
        Spacer(modifier = Modifier.height(6.dp))

        RelayProviderCards(
            selectedType = if (!isBackupRouteEnabled) TurnProviderType.DIRECT_WEBRTC else selectedProviderType,
            includeRelayProviders = hasRelayProviders,
            onSelectType = { type ->
                if (type == TurnProviderType.DIRECT_WEBRTC) {
                    isBackupRouteEnabled = false
                } else {
                    isBackupRouteEnabled = true
                    selectedProviderType = type
                }
            }
        )

        AnimatedVisibility(
            visible = isBackupRouteEnabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(12.dp))
                if (isDnsSelected) {
                    DnsTunnelFieldsSection(
                        dnsDomain = dnsDomainInput,
                        onDnsDomainChange = { dnsDomainInput = it },
                        dnsResolvers = dnsResolversInput,
                        onDnsResolversChange = { dnsResolversInput = it },
                        stealthLabels = dnsStealthLabels,
                        onStealthLabelsChange = { dnsStealthLabels = it }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    RelayChannelsSelector(
                        selectedChannels = selectedChannels,
                        onChannelsSelected = { selectedChannels = it },
                        channelOptions = remember { listOf(8, 12, 16, 20, 24) }
                    )
                } else if (hasRelayProviders) {
                    val badgeText = validationResult?.badgeLabel ?: selectedProviderType.meshLabel
                    val fieldLabel = "${selectedProviderType.displayName} ($badgeText)"
                    val placeholderText = when (selectedProviderType) {
                        TurnProviderType.JAZZ -> "https://salutejazz.ru/calls/... (leave empty for auto-guest)"
                        TurnProviderType.VK_CALLS -> "https://vk.com/call/join/..."
                        TurnProviderType.STANDARD_TURN -> "turn://user:pass@host:port"
                        else -> RelayProviderRegistry.getPlaceholderHint()
                    }

                    OledTextField(
                        value = backupRouteInput,
                        onValueChange = { input ->
                            backupRouteInput = input
                            val matched = RelayProviderRegistry.findProvider(input.trim())
                            if (matched != null) {
                                selectedProviderType = TurnProviderType.fromId(matched.providerId)
                            }
                        },
                        label = fieldLabel,
                        placeholder = placeholderText,
                        isError = isLinkError,
                        supportingText = if (selectedProviderType == TurnProviderType.JAZZ && trimmedLink.isBlank()) {
                            {
                                Text(
                                    text = "✓ Automatic guest meeting created on connect",
                                    fontSize = 9.5.sp,
                                    fontFamily = OledTheme.typography.sans,
                                    color = OledTheme.colors.emerald
                                )
                            }
                        } else if (errorMessage != null) {
                            {
                                Text(
                                    text = errorMessage,
                                    fontSize = 9.5.sp,
                                    fontFamily = OledTheme.typography.sans,
                                    color = OledTheme.colors.crimson
                                )
                            }
                        } else null,
                        headerRightContent = {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .border(1.dp, OledTheme.colors.borderHairline, RoundedCornerShape(4.dp))
                                    .clickable {
                                        val clip = clipboardManager.getText()?.text
                                        if (!clip.isNullOrBlank()) {
                                            backupRouteInput = clip.trim()
                                            val matched = RelayProviderRegistry.findProvider(clip.trim())
                                            if (matched != null) {
                                                selectedProviderType = TurnProviderType.fromId(matched.providerId)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.profile_sheet_btn_paste),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OledTheme.typography.mono,
                                    color = OledTheme.colors.rose
                                )
                            }
                        }
                    )

                    val defaultChannelOptions = remember { listOf(8, 12, 16, 20, 24) }
                    val matchedProvider = if (trimmedLink.isNotBlank()) {
                        validationResult?.provider ?: RelayProviderRegistry.findProvider(trimmedLink)
                    } else {
                        RelayProviderRegistry.get(selectedProviderType.id)
                    }
                    val channelConfig = matchedProvider?.channelConfig
                    val channelOptions = remember(channelConfig, selectedProviderType) {
                        if (channelConfig != null) {
                            (channelConfig.range.first..channelConfig.range.last step channelConfig.step).toList()
                        } else {
                            defaultChannelOptions
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    RelayChannelsSelector(
                        selectedChannels = selectedChannels,
                        onChannelsSelected = { selectedChannels = it },
                        channelOptions = channelOptions
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Bottom Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OledSecondaryButton(
                text = stringResource(Res.string.common_cancel),
                onClick = onBack,
                modifier = Modifier.weight(1f)
            )

            val canSave = !isBackupRouteEnabled ||
                (isDnsSelected && trimmedDnsDomain.isNotBlank()) ||
                (!isDnsSelected && trimmedLink.isBlank() && selectedProviderType == TurnProviderType.JAZZ) ||
                (!isDnsSelected && trimmedLink.isNotBlank() && validationResult != null && validationResult.errorMessage == null)

            OledPrimaryButton(
                text = stringResource(Res.string.common_save),
                enabled = canSave,
                onClick = {
                    val effectiveSource = if (isBackupRouteEnabled && !isDnsSelected) trimmedLink else ""
                    val matched = if (effectiveSource.isNotBlank()) RelayProviderRegistry.matchAndValidate(effectiveSource) else null
                    val effectiveType = when {
                        isDnsSelected -> TurnProviderType.DNS_TUNNEL
                        isBackupRouteEnabled -> {
                            if (effectiveSource.isNotBlank()) {
                                TurnProviderType.fromId(matched?.provider?.providerId ?: selectedProviderType.id)
                            } else {
                                selectedProviderType
                            }
                        }
                        else -> TurnProviderType.DIRECT_WEBRTC
                    }
                    val baseName = profile.displayName
                    val updatedName = if (effectiveType == TurnProviderType.VK_CALLS && (
                            baseName == "VK Calls" ||
                            baseName.startsWith("VK Calls (") ||
                            baseName.startsWith("VK Relay")
                        )) {
                        val joinHash = effectiveSource.substringAfterLast('/').substringBefore('?').substringBefore('#')
                        if (joinHash.isNotBlank()) "VK Calls ($joinHash)" else baseName
                    } else if (effectiveType == TurnProviderType.JAZZ && (
                            baseName == "SaluteJazz" ||
                            baseName.startsWith("SaluteJazz (") ||
                            baseName.startsWith("Jazz Relay")
                        )) {
                        val room = effectiveSource.substringAfterLast('/').substringBefore('?').substringBefore('#')
                        if (room.isNotBlank()) "SaluteJazz ($room)" else "SaluteJazz (Guest)"
                    } else if (effectiveType == TurnProviderType.STANDARD_TURN && (
                            baseName == "Standard TURN" ||
                            baseName.startsWith("Standard TURN (") ||
                            baseName.startsWith("TURN Relay")
                        )) {
                        val host = effectiveSource.removePrefix("turn:").removePrefix("turns:").removePrefix("//")
                            .split("@").lastOrNull()?.substringBefore('/')?.substringBefore(':') ?: ""
                        if (host.isNotBlank()) "TURN ($host)" else baseName
                    } else {
                        baseName
                    }
                    val updatedProfile = profile.copy(
                        providerType = effectiveType,
                        signalingSource = effectiveSource,
                        parallelChannels = if (isBackupRouteEnabled) selectedChannels else 8,
                        dnsDomain = trimmedDnsDomain,
                        dnsResolvers = parsedDnsResolvers,
                        dnsStealthLabels = dnsStealthLabels,
                        name = updatedName
                    )
                    onSave(updatedProfile)
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun RelayChannelsSelector(
    selectedChannels: Int,
    onChannelsSelected: (Int) -> Unit,
    channelOptions: List<Int>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.profile_sheet_channels_title),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OledTheme.typography.sans,
                letterSpacing = 0.5.sp,
                color = OledTheme.colors.textSecondary
            )

            Text(
                text = stringResource(Res.string.hero_channels_fmt, selectedChannels),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OledTheme.typography.mono,
                color = OledTheme.colors.rose
            )
        }

        OledSegmentedControl(
            items = channelOptions,
            selectedItem = selectedChannels,
            onItemSelected = onChannelsSelected,
            itemLabel = { "$it" }
        )

        Text(
            text = stringResource(Res.string.profile_sheet_channels_desc),
            fontSize = 9.sp,
            fontFamily = OledTheme.typography.sans,
            color = OledTheme.colors.textMuted,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun DnsTunnelFieldsSection(
    dnsDomain: String,
    onDnsDomainChange: (String) -> Unit,
    dnsResolvers: String,
    onDnsResolversChange: (String) -> Unit,
    stealthLabels: Boolean,
    onStealthLabelsChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OledTextField(
            value = dnsDomain,
            onValueChange = onDnsDomainChange,
            label = "DNS Tunnel Domain (NS delegated)",
            placeholder = "t.example.com",
            isError = dnsDomain.isBlank()
        )
        OledTextField(
            value = dnsResolvers,
            onValueChange = onDnsResolversChange,
            label = "Custom Resolvers (optional, comma-separated)",
            placeholder = "Leave blank for automatic resolver scan"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .border(BorderStroke(1.dp, OledTheme.colors.borderHairline), RoundedCornerShape(8.dp))
                .background(Color(0xFF080808))
                .clickable { onStealthLabelsChange(!stealthLabels) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Stealth DNS Labels (NoizDNS)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OledTheme.typography.sans,
                    color = OledTheme.colors.textPrimary
                )
                Text(
                    text = "Variable 15..40 char QNAME labels to evade strict DPI",
                    fontSize = 9.sp,
                    fontFamily = OledTheme.typography.sans,
                    color = OledTheme.colors.textMuted
                )
            }
            Switch(
                checked = stealthLabels,
                onCheckedChange = onStealthLabelsChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OledTheme.colors.rose,
                    checkedTrackColor = Color(0xFF2B0E15)
                )
            )
        }
    }
}

@Composable
private fun RelayProviderCards(
    selectedType: TurnProviderType,
    includeRelayProviders: Boolean,
    onSelectType: (TurnProviderType) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        val options = buildList {
            add(TurnProviderType.DIRECT_WEBRTC)
            if (includeRelayProviders) {
                add(TurnProviderType.VK_CALLS)
                add(TurnProviderType.JAZZ)
                add(TurnProviderType.STANDARD_TURN)
            }
            add(TurnProviderType.DNS_TUNNEL)
        }
        options.forEach { type ->
            val isSelected = type == selectedType
            val borderColor = if (isSelected) OledTheme.colors.rose else OledTheme.colors.borderHairline
            val bgColor = if (isSelected) Color(0xFF160A0D) else Color(0xFF080808)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .border(BorderStroke(1.dp, borderColor), RoundedCornerShape(8.dp))
                    .background(bgColor)
                    .clickable { onSelectType(type) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = when (type) {
                            TurnProviderType.DIRECT_WEBRTC -> "Direct"
                            TurnProviderType.VK_CALLS -> "VK"
                            TurnProviderType.JAZZ -> "Jazz"
                            TurnProviderType.STANDARD_TURN -> "TURN"
                            TurnProviderType.DNS_TUNNEL -> "DNS"
                        },
                        fontSize = 9.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = OledTheme.typography.sans,
                        color = if (isSelected) OledTheme.colors.textPrimary else OledTheme.colors.textSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = type.meshLabel,
                        fontSize = 6.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OledTheme.typography.mono,
                        color = if (isSelected) OledTheme.colors.rose else OledTheme.colors.textMuted,
                        letterSpacing = 0.3.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

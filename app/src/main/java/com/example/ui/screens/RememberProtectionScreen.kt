package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppRepository
import com.example.service.AccessibilityHelper
import com.example.service.safety.RememberProtectionEngine
import com.example.service.safety.SavedProtectionTarget
import com.example.ui.InlineUnlockTimer
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.StandardCardSurface
import com.example.ui.components.StatusBadge
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.*

/**
 * Remember Protection — Configuration Management Screen.
 */
@Composable
fun RememberProtectionScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val context = LocalContext.current

    val savedTargetsRaw = uiState.settingsMap[AppRepository.KEY_SAVED_PROTECTION_TARGET].orEmpty()
    val rememberedTargets = remember(savedTargetsRaw) {
        RememberProtectionEngine.decodeTargets(savedTargetsRaw).ifEmpty {
            RememberProtectionEngine.getSavedTargets(context)
        }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var targetToDelete by remember { mutableStateOf<SavedProtectionTarget?>(null) }
    var focusedTargetForDetails by remember { mutableStateOf<SavedProtectionTarget?>(null) }

    val pendingDeleteRequestsMap = remember(uiState.unlockRequests) {
        uiState.unlockRequests
            .filter { it.targetType == "REMEMBER_TARGET_DELETE" || it.targetType == "REMEMBER_PATH_DELETE" }
            .associateBy { it.targetKey }
    }

    val pendingDisableRequestsMap = remember(uiState.unlockRequests) {
        uiState.unlockRequests
            .filter { it.targetType == "REMEMBER_TARGET_DISABLE" }
            .associateBy { it.targetKey }
    }

    val listState = rememberLazyListState()

    LaunchedEffect(uiState.selectedRememberTargetId, rememberedTargets) {
        uiState.selectedRememberTargetId?.let { id ->
            rememberedTargets.find { it.id == id }?.let { target ->
                focusedTargetForDetails = target
                val idx = rememberedTargets.indexOf(target)
                if (idx >= 0) listState.animateScrollToItem(idx + 1)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(BgDark).padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "remember_protection_top_bar") {
            SubScreenTopBar(title = "Remember Protection", onBack = { viewModel.navigateBack() }, backTestTag = "back_button_remember_protection")
        }

        item(key = "remember_protection_master_card") {
            StandardCardSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = EmeraldGreenLight,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.title_remember_protection), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text(
                                text = "Remember Protection is active",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                        StatusBadge(
                            text = "ON",
                            textColor = EmeraldGreenLight,
                            containerColor = EmeraldGreen.copy(alpha = 0.2f),
                            modifier = Modifier.testTag("status_remember_protection_master")
                        )
                    }
                }
            }
        }

        if (rememberedTargets.isNotEmpty()) {
            item(key = "remember_paths_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.label_saved_configurations), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                    Text("${rememberedTargets.size}", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF38BDF8))
                }
            }
        } else {
            item(key = "empty_targets_state") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(stringResource(R.string.msg_no_saved_configurations), fontSize = 14.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.fillMaxWidth().height(42.dp).testTag("add_remember_path_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text(stringResource(R.string.btn_add_target), fontWeight = FontWeight.Bold) }
                }
            }
        }

        itemsIndexed(
            items = rememberedTargets,
            key = { index, item -> "remember_target_${item.id.ifEmpty { index.toString() }}" }
        ) { _, target ->
            val isPreset = target.id.startsWith("default_remember_target_")
            val isTargetEnabled = uiState.settingsMap["${AppRepository.KEY_REMEMBER_TARGET_ENABLED_PREFIX}${target.id}"] != "false"
            RememberTargetRow(
                target = target,
                isSelected = target.id == uiState.selectedRememberTargetId,
                isPreset = isPreset,
                isEnabled = isTargetEnabled,
                pendingDeleteReq = pendingDeleteRequestsMap[target.id],
                pendingDisableReq = pendingDisableRequestsMap[target.id],
                onClick = { focusedTargetForDetails = target },
                onDeleteClick = { if (!isPreset) targetToDelete = target },
                onToggleClick = { viewModel.toggleRememberTarget(target.id, isTargetEnabled) },
                onCancelDelete = { viewModel.cancelUnlockRequest(it) },
                onCancelDisable = { viewModel.cancelUnlockRequest(it) },
                onTimerExpired = { viewModel.checkAndProcessUnlockRequests() }
            )
        }

        if (rememberedTargets.isNotEmpty()) {
            item(key = "add_target_button") {
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.fillMaxWidth().height(42.dp).testTag("add_remember_path_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(8.dp)
                ) { Text(stringResource(R.string.btn_add_target), fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (showAddDialog) {
        AddTargetDialog(
            onDismiss = { showAddDialog = false },
            onSave = { newTarget ->
                viewModel.addSavedProtectionTarget(newTarget)
                showAddDialog = false
            }
        )
    }

    targetToDelete?.let { target ->
        if (!target.id.startsWith("default_remember_target_")) {
            DeleteTargetDialog(
                target = target,
                onDismiss = { targetToDelete = null },
                onConfirm = {
                    viewModel.deleteSavedProtectionTarget(it.id)
                    targetToDelete = null
                }
            )
        }
    }

    focusedTargetForDetails?.let { target ->
        val isPreset = target.id.startsWith("default_remember_target_")
        TargetDetailsDialog(
            target = target,
            onDismiss = {
                focusedTargetForDetails = null
                viewModel.clearSelectedRememberTarget()
            },
            onDeleteRequest = if (isPreset) null else { toDelete ->
                focusedTargetForDetails = null
                targetToDelete = toDelete
                viewModel.clearSelectedRememberTarget()
            }
        )
    }
}



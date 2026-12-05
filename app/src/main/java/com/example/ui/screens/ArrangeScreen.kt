package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AddonPair
import com.example.model.PackKind
import com.example.model.PackSubfolder
import com.example.ui.PackPairUiState
import com.example.ui.components.formatFileSize
import com.example.ui.theme.LocalPackPairColors

private data class PickerRequest(
  val pairId: String,
  val kind: PackKind,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrangeScreen(
  state: PackPairUiState,
  onAutoMatch: () -> Unit,
  onToggleIncludeSingles: () -> Unit,
  onAddEmptyPair: () -> Unit,
  onCreatePair: (PackSubfolder, PackSubfolder) -> Unit,
  onAddSinglePack: (PackSubfolder) -> Unit,
  onAddAllSingles: () -> Unit,
  onAssignSubfolder: (pairId: String, kind: PackKind, subfolder: PackSubfolder?) -> Unit,
  onUpdatePairName: (pairId: String, name: String) -> Unit,
  onTogglePairEnabled: (pairId: String) -> Unit,
  onMovePair: (pairId: String, delta: Int) -> Unit,
  onRemovePair: (pairId: String) -> Unit,
  onCompressSinglePair: (pairId: String) -> Unit,
  onGoToExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var pickerRequest by remember { mutableStateOf<PickerRequest?>(null) }
  var stagedRp by remember { mutableStateOf<PackSubfolder?>(null) }
  var stagedBp by remember { mutableStateOf<PackSubfolder?>(null) }

  val pairedRpIds = state.pairs.mapNotNull { it.resourcePack?.id }.toSet()
  val pairedBpIds = state.pairs.mapNotNull { it.behaviorPack?.id }.toSet()
  val unpairedRps = state.resourceSubfolders.filter { it.isSelected && it.id !in pairedRpIds }
  val unpairedBps = state.behaviorSubfolders.filter { it.isSelected && it.id !in pairedBpIds }

  val readyCount = state.pairs.count { it.isEnabled && it.isReady }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text(
        text = "Arrange Addon Pairs",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Pair each Resource Pack subfolder with its matching Behavior Pack subfolder, then rename or reorder pairs.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onAutoMatch,
          modifier = Modifier.weight(1f).height(46.dp),
          shape = RoundedCornerShape(10.dp),
        ) {
          Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Auto-Match", maxLines = 1)
        }
        OutlinedButton(
          onClick = onAddEmptyPair,
          modifier = Modifier.height(46.dp),
          shape = RoundedCornerShape(10.dp),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("New Item", maxLines = 1)
        }
      }
    }

    item {
      Surface(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggleIncludeSingles),
        shape = RoundedCornerShape(10.dp),
        color =
          if (state.includeSingles) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
          else MaterialTheme.colorScheme.surface,
        border =
          BorderStroke(
            1.dp,
            if (state.includeSingles) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
          ),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector =
              if (state.includeSingles) Icons.Rounded.CheckBox
              else Icons.Rounded.CheckBoxOutlineBlank,
            contentDescription = null,
            tint =
              if (state.includeSingles) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Include unpaired single subfolders as standalone ${state.outputExtension.ext}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }

    if (readyCount > 0) {
      item {
        OutlinedButton(
          onClick = onGoToExport,
          modifier = Modifier.fillMaxWidth().height(46.dp),
          shape = RoundedCornerShape(10.dp),
        ) {
          Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Export $readyCount Ready Pack${if (readyCount == 1) "" else "s"} to ${state.outputExtension.ext}",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    if (state.pairs.isEmpty()) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "No addon pairs arranged yet",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text =
                if (state.resourceSubfolders.isEmpty() || state.behaviorSubfolders.isEmpty()) {
                  "First select both Resource Packs and Behavior Packs folders in the Sources tab."
                } else {
                  "Tap Auto-Match to link matching subfolders by manifest UUID and name, or link unpaired folders below."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      itemsIndexed(items = state.pairs, key = { _, item -> item.id }) { index, pair ->
        AddonPairCard(
          pair = pair,
          index = index,
          totalCount = state.pairs.size,
          extensionLabel = state.outputExtension.ext,
          isPackaging = state.progress.isRunning,
          onToggleEnabled = { onTogglePairEnabled(pair.id) },
          onNameChange = { onUpdatePairName(pair.id, it) },
          onPickResource = { pickerRequest = PickerRequest(pair.id, PackKind.RESOURCE) },
          onPickBehavior = { pickerRequest = PickerRequest(pair.id, PackKind.BEHAVIOR) },
          onMoveUp = { onMovePair(pair.id, -1) },
          onMoveDown = { onMovePair(pair.id, +1) },
          onRemove = { onRemovePair(pair.id) },
          onCompressNow = { onCompressSinglePair(pair.id) },
        )
      }
    }

    if (unpairedRps.isNotEmpty() || unpairedBps.isNotEmpty()) {
      item {
        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "Unpaired Subfolders",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "Tap 1 Resource + 1 Behavior to pair them, or tap + Single to export alone.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = onAddAllSingles,
          modifier = Modifier.fillMaxWidth().height(44.dp),
          shape = RoundedCornerShape(10.dp),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Add All Unpaired as Single ${state.outputExtension.ext}", maxLines = 1)
        }
      }

      if (stagedRp != null || stagedBp != null) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "RP: ${stagedRp?.folderName ?: "Select below"}",
                  style = MaterialTheme.typography.bodySmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "BP: ${stagedBp?.folderName ?: "Select below"}",
                  style = MaterialTheme.typography.bodySmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Button(
                onClick = {
                  val rp = stagedRp
                  val bp = stagedBp
                  if (rp != null && bp != null) {
                    onCreatePair(rp, bp)
                    stagedRp = null
                    stagedBp = null
                  }
                },
                enabled = stagedRp != null && stagedBp != null,
                modifier = Modifier.height(44.dp),
              ) {
                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Link")
              }
            }
          }
        }
      }

      if (unpairedRps.isNotEmpty()) {
        item {
          UnpairedGroupSection(
            title = "Resource Packs (${unpairedRps.size})",
            items = unpairedRps,
            selectedId = stagedRp?.id,
            onSelect = { item -> stagedRp = if (stagedRp?.id == item.id) null else item },
            onAddSingle = onAddSinglePack,
          )
        }
      }

      if (unpairedBps.isNotEmpty()) {
        item {
          UnpairedGroupSection(
            title = "Behavior Packs (${unpairedBps.size})",
            items = unpairedBps,
            selectedId = stagedBp?.id,
            onSelect = { item -> stagedBp = if (stagedBp?.id == item.id) null else item },
            onAddSingle = onAddSinglePack,
          )
        }
      }
    }

    item { Spacer(modifier = Modifier.height(16.dp)) }
  }

  pickerRequest?.let { request ->
    val available =
      if (request.kind == PackKind.RESOURCE) state.resourceSubfolders else state.behaviorSubfolders
    val pairedIds = if (request.kind == PackKind.RESOURCE) pairedRpIds else pairedBpIds
    val sorted =
      available.sortedWith(
        compareBy<PackSubfolder> { it.id in pairedIds }.thenBy { it.folderName.lowercase() }
      )

    ModalBottomSheet(onDismissRequest = { pickerRequest = null }) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Choose ${request.kind.displayLabel}",
            style = MaterialTheme.typography.titleMedium,
          )
          TextButton(
            onClick = {
              onAssignSubfolder(request.pairId, request.kind, null)
              pickerRequest = null
            }
          ) {
            Text("Clear Slot")
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxWidth().height(320.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          itemsIndexed(sorted, key = { _, it -> it.id }) { _, subfolder ->
            val alreadyPaired = subfolder.id in pairedIds
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    onAssignSubfolder(request.pairId, request.kind, subfolder)
                    pickerRequest = null
                  },
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text(
                  text = subfolder.displayName,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    buildString {
                      append(subfolder.folderName)
                      append(" · ")
                      append("${subfolder.fileCount} files")
                      append(" · ")
                      append(formatFileSize(subfolder.totalBytes))
                      if (alreadyPaired) append(" · Already in a pair")
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AddonPairCard(
  pair: AddonPair,
  index: Int,
  totalCount: Int,
  extensionLabel: String,
  isPackaging: Boolean,
  onToggleEnabled: () -> Unit,
  onNameChange: (String) -> Unit,
  onPickResource: () -> Unit,
  onPickBehavior: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onRemove: () -> Unit,
  onCompressNow: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (pair.isComplete && pair.isEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
          else MaterialTheme.colorScheme.outline,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        IconButton(onClick = onToggleEnabled, modifier = Modifier.size(44.dp)) {
          Icon(
            imageVector =
              if (pair.isEnabled) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
            contentDescription = if (pair.isEnabled) "Included" else "Excluded",
            tint =
              if (pair.isEnabled) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Pair ${index + 1} · ${pair.matchReason.label}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        IconButton(
          onClick = onMoveUp,
          enabled = index > 0,
          modifier = Modifier.size(40.dp),
        ) {
          Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
        }
        IconButton(
          onClick = onMoveDown,
          enabled = index < totalCount - 1,
          modifier = Modifier.size(40.dp),
        ) {
          Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
          Icon(
            Icons.Rounded.DeleteOutline,
            contentDescription = "Remove pair",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      OutlinedTextField(
        value = pair.outputName,
        onValueChange = onNameChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Output file name") },
        suffix = {
          Text(
            text = extensionLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        },
        shape = RoundedCornerShape(10.dp),
      )

      PairSlotButton(
        kind = PackKind.RESOURCE,
        subfolder = pair.resourcePack,
        onClick = onPickResource,
      )

      PairSlotButton(
        kind = PackKind.BEHAVIOR,
        subfolder = pair.behaviorPack,
        onClick = onPickBehavior,
      )

      if (pair.isReady) {
        val totalFiles =
          (pair.resourcePack?.fileCount ?: 0) + (pair.behaviorPack?.fileCount ?: 0)
        val totalBytes =
          (pair.resourcePack?.totalBytes ?: 0L) + (pair.behaviorPack?.totalBytes ?: 0L)
        val kindLabel =
          when {
            pair.isComplete -> "2 subfolders"
            pair.resourcePack != null -> "1 subfolder (Single RP)"
            else -> "1 subfolder (Single BP)"
          }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "$kindLabel · $totalFiles files · ${formatFileSize(totalBytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          TextButton(onClick = onCompressNow, enabled = !isPackaging) {
            Text("Compress")
          }
        }
      }
    }
  }
}

@Composable
private fun PairSlotButton(
  kind: PackKind,
  subfolder: PackSubfolder?,
  onClick: () -> Unit,
) {
  val packColors = LocalPackPairColors.current
  val accentColor =
    if (kind == PackKind.RESOURCE) packColors.resourceAccent else packColors.behaviorAccent
  val containerColor =
    if (kind == PackKind.RESOURCE) packColors.resourceContainer else packColors.behaviorContainer

  Surface(
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = kind.shortLabel,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = accentColor,
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = subfolder?.displayName ?: "Tap to select ${kind.displayLabel}",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = if (subfolder != null) FontWeight.Medium else FontWeight.Normal,
          color =
            if (subfolder != null) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (subfolder != null) {
          Text(
            text = "${subfolder.folderName} · ${subfolder.fileCount} files",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Icon(
        imageVector = Icons.Rounded.SwapHoriz,
        contentDescription = "Change ${kind.displayLabel}",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun UnpairedGroupSection(
  title: String,
  items: List<PackSubfolder>,
  selectedId: String?,
  onSelect: (PackSubfolder) -> Unit,
  onAddSingle: (PackSubfolder) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    items.forEach { item ->
      val isPicked = item.id == selectedId
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color =
          if (isPicked) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surface,
        border =
          BorderStroke(
            width = 1.dp,
            color =
              if (isPicked) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.outlineVariant,
          ),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier =
              Modifier.weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onSelect(item) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${item.folderName} · ${item.fileCount} files",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (isPicked) {
              Icon(
                Icons.Rounded.Close,
                contentDescription = "Selected for linking",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          TextButton(onClick = { onAddSingle(item) }) {
            Text("+ Single", maxLines = 1)
          }
        }
      }
    }
  }
}

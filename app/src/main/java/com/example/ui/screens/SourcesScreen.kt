package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PackKind
import com.example.model.PackSubfolder
import com.example.ui.PackPairUiState
import com.example.ui.components.formatFileSize
import com.example.ui.theme.LocalPackPairColors

@Composable
fun SourcesScreen(
  state: PackPairUiState,
  onPickResourceFolder: () -> Unit,
  onPickBehaviorFolder: () -> Unit,
  onToggleSubfolder: (String, PackKind) -> Unit,
  onSelectAll: (PackKind, Boolean) -> Unit,
  onGoToArrange: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var activeTab by rememberSaveable { mutableStateOf(PackKind.RESOURCE) }
  var searchQuery by rememberSaveable { mutableStateOf("") }

  val currentList =
    when (activeTab) {
      PackKind.RESOURCE -> state.resourceSubfolders
      PackKind.BEHAVIOR -> state.behaviorSubfolders
    }

  val filteredList =
    if (searchQuery.isBlank()) currentList
    else {
      val q = searchQuery.trim().lowercase()
      currentList.filter {
        it.folderName.lowercase().contains(q) || it.displayName.lowercase().contains(q)
      }
    }

  val selectedRpCount = state.resourceSubfolders.count { it.isSelected }
  val selectedBpCount = state.behaviorSubfolders.count { it.isSelected }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text(
        text = "Pack Folders",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Select your Resource Packs and Behavior Packs folders from phone storage, then choose the subfolders to pair.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      FolderPickerCard(
        kind = PackKind.RESOURCE,
        folderUri = state.resourceFolderUri,
        folderName = state.resourceFolderName,
        subfolderCount = state.resourceSubfolders.size,
        selectedCount = selectedRpCount,
        isScanning = state.isScanningResource,
        error = state.resourceError,
        onPickFolder = onPickResourceFolder,
      )
    }

    item {
      FolderPickerCard(
        kind = PackKind.BEHAVIOR,
        folderUri = state.behaviorFolderUri,
        folderName = state.behaviorFolderName,
        subfolderCount = state.behaviorSubfolders.size,
        selectedCount = selectedBpCount,
        isScanning = state.isScanningBehavior,
        error = state.behaviorError,
        onPickFolder = onPickBehaviorFolder,
      )
    }

    if (selectedRpCount > 0 || selectedBpCount > 0) {
      item {
        Button(
          onClick = onGoToArrange,
          modifier = Modifier.fillMaxWidth().height(48.dp),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text(
            text = "Arrange & Pack ($selectedRpCount RP · $selectedBpCount BP)",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(4.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PackKindTabButton(
          label = "Resource (${state.resourceSubfolders.size})",
          selected = activeTab == PackKind.RESOURCE,
          onClick = { activeTab = PackKind.RESOURCE },
          modifier = Modifier.weight(1f),
        )
        PackKindTabButton(
          label = "Behavior (${state.behaviorSubfolders.size})",
          selected = activeTab == PackKind.BEHAVIOR,
          onClick = { activeTab = PackKind.BEHAVIOR },
          modifier = Modifier.weight(1f),
        )
      }
    }

    if (currentList.isNotEmpty()) {
      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          placeholder = {
            Text(
              text = "Search ${activeTab.displayLabel.lowercase()} subfolders...",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
              }
            }
          },
          shape = RoundedCornerShape(12.dp),
        )
      }

      item {
        val allSelected = currentList.all { it.isSelected }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${currentList.count { it.isSelected }} of ${currentList.size} selected",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          TextButton(onClick = { onSelectAll(activeTab, !allSelected) }) {
            Text(text = if (allSelected) "Deselect All" else "Select All")
          }
        }
      }
    }

    if (filteredList.isEmpty()) {
      item {
        EmptyFolderNotice(
          kind = activeTab,
          folderPicked =
            when (activeTab) {
              PackKind.RESOURCE -> state.resourceFolderUri != null
              PackKind.BEHAVIOR -> state.behaviorFolderUri != null
            },
          hasQuery = searchQuery.isNotBlank(),
          onPickFolder =
            if (activeTab == PackKind.RESOURCE) onPickResourceFolder else onPickBehaviorFolder,
        )
      }
    } else {
      items(items = filteredList, key = { it.id }) { subfolder ->
        SubfolderRow(
          subfolder = subfolder,
          onToggle = { onToggleSubfolder(subfolder.id, activeTab) },
        )
      }
    }

    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}

@Composable
private fun FolderPickerCard(
  kind: PackKind,
  folderUri: Uri?,
  folderName: String?,
  subfolderCount: Int,
  selectedCount: Int,
  isScanning: Boolean,
  error: String?,
  onPickFolder: () -> Unit,
) {
  val packColors = LocalPackPairColors.current
  val accentColor =
    if (kind == PackKind.RESOURCE) packColors.resourceAccent else packColors.behaviorAccent
  val containerColor =
    if (kind == PackKind.RESOURCE) packColors.resourceContainer else packColors.behaviorContainer

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = kind.shortLabel,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = accentColor,
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${kind.displayLabel}s Folder",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        if (isScanning) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            Text(
              text = "Scanning subfolders...",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else if (error != null) {
          Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        } else if (folderUri == null) {
          Text(
            text = "No folder selected",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Text(
            text = folderName ?: "Selected Folder",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "$subfolderCount subfolders · $selectedCount selected",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      OutlinedButton(
        onClick = onPickFolder,
        modifier = Modifier.height(44.dp),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.FolderOpen,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = if (folderUri == null) "Select" else "Change",
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun PackKindTabButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.height(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
    shape = RoundedCornerShape(10.dp),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceVariant,
    border =
      if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
      else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color =
          if (selected) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SubfolderRow(subfolder: PackSubfolder, onToggle: () -> Unit) {
  val packColors = LocalPackPairColors.current
  val accentColor =
    if (subfolder.kind == PackKind.RESOURCE) packColors.resourceAccent else packColors.behaviorAccent

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onToggle),
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (subfolder.isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
          else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector =
          if (subfolder.isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
        contentDescription = if (subfolder.isSelected) "Selected" else "Not selected",
        tint =
          if (subfolder.isSelected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
      )

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = subfolder.kind.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accentColor,
          )
          Text(
            text = subfolder.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
        val versionPart = subfolder.manifest?.version?.let { " · v$it" } ?: ""
        val folderPart =
          if (!subfolder.displayName.equals(subfolder.folderName, ignoreCase = true)) {
            "${subfolder.folderName} · "
          } else ""
        Text(
          text = "$folderPart${subfolder.fileCount} files · ${formatFileSize(subfolder.totalBytes)}$versionPart",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun EmptyFolderNotice(
  kind: PackKind,
  folderPicked: Boolean,
  hasQuery: Boolean,
  onPickFolder: () -> Unit,
) {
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
        text =
          when {
            hasQuery -> "No matching ${kind.displayLabel.lowercase()} subfolders"
            folderPicked -> "No subfolders found inside this folder"
            else -> "Select your ${kind.displayLabel}s folder"
          },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text =
          when {
            hasQuery -> "Try clearing your search filter."
            folderPicked ->
              "Each addon pack must be its own subfolder containing manifest.json and assets."
            else ->
              "Pick the folder on phone storage containing your ${kind.displayLabel.lowercase()} subfolders."
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!folderPicked && !hasQuery) {
        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = onPickFolder,
          colors = ButtonDefaults.buttonColors(),
          modifier = Modifier.height(44.dp),
        ) {
          Text("Pick ${kind.displayLabel}s Folder")
        }
      }
    }
  }
}

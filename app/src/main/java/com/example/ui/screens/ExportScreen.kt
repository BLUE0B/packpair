package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ExportedPack
import com.example.model.OutputExtension
import com.example.ui.PackPairUiState
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatTimestamp

@Composable
fun ExportScreen(
  state: PackPairUiState,
  onPickOutputFolder: () -> Unit,
  onResetOutputFolder: () -> Unit,
  onSelectExtension: (OutputExtension) -> Unit,
  onCompressAll: () -> Unit,
  onOpenPack: (ExportedPack) -> Unit,
  onSharePack: (ExportedPack) -> Unit,
  modifier: Modifier = Modifier,
) {
  val readyPairs = state.pairs.filter { it.isEnabled && it.isReady }
  val pairedCount = readyPairs.count { it.isComplete }
  val singleCount = readyPairs.size - pairedCount
  val totalFiles =
    readyPairs.sumOf { (it.resourcePack?.fileCount ?: 0) + (it.behaviorPack?.fileCount ?: 0) }
  val totalBytes =
    readyPairs.sumOf { (it.resourcePack?.totalBytes ?: 0L) + (it.behaviorPack?.totalBytes ?: 0L) }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text(
        text = "Compress & Export",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Each pair of subfolders is compressed into a .zip archive and renamed to ${state.outputExtension.ext}.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Save Location",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = state.outputFolderName ?: "Downloads/PackPair (Default)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (state.outputFolderUri != null) {
                TextButton(onClick = onResetOutputFolder) { Text("Default") }
              }
              OutlinedButton(
                onClick = onPickOutputFolder,
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(10.dp),
              ) {
                Icon(
                  Icons.Rounded.FolderOpen,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Folder", maxLines = 1)
              }
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Target File Extension",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutputExtension.entries.forEach { ext ->
                val selected = state.outputExtension == ext
                Surface(
                  modifier =
                    Modifier.weight(1f)
                      .height(44.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { onSelectExtension(ext) },
                  shape = RoundedCornerShape(10.dp),
                  color =
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                  border =
                    BorderStroke(
                      1.dp,
                      if (selected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = ext.label,
                      style = MaterialTheme.typography.labelLarge,
                      color =
                        if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text =
              if (readyPairs.isEmpty()) "No packs selected"
              else "${readyPairs.size} pack${if (readyPairs.size == 1) "" else "s"} ready ($pairedCount paired · $singleCount single) · $totalFiles files · ${formatFileSize(totalBytes)}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )

          if (state.progress.isRunning) {
            val fraction =
              if (state.progress.totalFiles > 0) {
                state.progress.filesProcessed.toFloat() / state.progress.totalFiles.toFloat()
              } else {
                0f
              }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = state.progress.currentPairName,
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${state.progress.currentPairIndex}/${state.progress.totalPairs}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (state.progress.totalFiles > 0) {
                LinearProgressIndicator(
                  progress = { fraction.coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
              } else {
                LinearProgressIndicator(
                  modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                )
              }
              Text(
                text = state.progress.stage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          Button(
            onClick = onCompressAll,
            enabled = readyPairs.isNotEmpty() && !state.progress.isRunning,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                if (state.progress.isRunning) "Compressing..."
                else "Compress to .zip & Rename to ${state.outputExtension.ext}",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    if (state.exportedPacks.isNotEmpty()) {
      item {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Exported Files (${state.exportedPacks.size})",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      items(items = state.exportedPacks, key = { it.id }) { pack ->
        ExportedPackCard(
          pack = pack,
          onOpen = { onOpenPack(pack) },
          onShare = { onSharePack(pack) },
        )
      }
    }

    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}

@Composable
private fun ExportedPackCard(
  pack: ExportedPack,
  onOpen: () -> Unit,
  onShare: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = pack.fileName,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      val sourceSummary =
        when {
          pack.resourceFolderName != null && pack.behaviorFolderName != null ->
            "${pack.resourceFolderName} + ${pack.behaviorFolderName}"
          pack.resourceFolderName != null -> "${pack.resourceFolderName} (Single RP)"
          else -> "${pack.behaviorFolderName ?: ""} (Single BP)"
        }
      Text(
        text = sourceSummary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "${formatFileSize(pack.sizeBytes)} · ${pack.displayLocation} · ${formatTimestamp(pack.createdAtMillis)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onOpen,
          modifier = Modifier.weight(1f).height(44.dp),
          shape = RoundedCornerShape(10.dp),
        ) {
          Icon(
            Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Open", maxLines = 1)
        }
        Button(
          onClick = onShare,
          modifier = Modifier.weight(1f).height(44.dp),
          shape = RoundedCornerShape(10.dp),
        ) {
          Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Share", maxLines = 1)
        }
      }
    }
  }
}

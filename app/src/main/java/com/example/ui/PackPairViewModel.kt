package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AddonPairingEngine
import com.example.data.PackPairPreferences
import com.example.data.SafStorageRepository
import com.example.model.AddonPair
import com.example.model.ExportedPack
import com.example.model.MatchReason
import com.example.model.OutputExtension
import com.example.model.PackKind
import com.example.model.PackSubfolder
import com.example.model.PackagingProgress
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PackPairUiState(
  val resourceFolderUri: Uri? = null,
  val resourceFolderName: String? = null,
  val isScanningResource: Boolean = false,
  val resourceError: String? = null,
  val behaviorFolderUri: Uri? = null,
  val behaviorFolderName: String? = null,
  val isScanningBehavior: Boolean = false,
  val behaviorError: String? = null,
  val outputFolderUri: Uri? = null,
  val outputFolderName: String? = null,
  val outputExtension: OutputExtension = OutputExtension.MCPACK,
  val resourceSubfolders: List<PackSubfolder> = emptyList(),
  val behaviorSubfolders: List<PackSubfolder> = emptyList(),
  val pairs: List<AddonPair> = emptyList(),
  val includeSingles: Boolean = true,
  val exportedPacks: List<ExportedPack> = emptyList(),
  val progress: PackagingProgress = PackagingProgress(),
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

class PackPairViewModel(application: Application) : AndroidViewModel(application) {
  private val prefs = PackPairPreferences(application)
  private val repository = SafStorageRepository(application)

  private val _uiState = MutableStateFlow(PackPairUiState())
  val uiState: StateFlow<PackPairUiState> = _uiState.asStateFlow()

  init {
    restoreSavedFolders()
  }

  private fun restoreSavedFolders() {
    val rpUri = prefs.resourceFolderUri
    val bpUri = prefs.behaviorFolderUri
    val outUri = prefs.outputFolderUri
    val ext = prefs.outputExtension

    _uiState.update {
      it.copy(
        resourceFolderUri = rpUri,
        behaviorFolderUri = bpUri,
        outputFolderUri = outUri,
        outputFolderName = outUri?.let { uri -> repository.getTreeDisplayName(uri) },
        outputExtension = ext,
      )
    }

    if (rpUri != null) scanFolder(rpUri, PackKind.RESOURCE, autoMatchAfter = false)
    if (bpUri != null) scanFolder(bpUri, PackKind.BEHAVIOR, autoMatchAfter = true)
  }

  fun onFolderSelected(uri: Uri, kind: PackKind) {
    repository.takePersistablePermission(uri)
    when (kind) {
      PackKind.RESOURCE -> prefs.resourceFolderUri = uri
      PackKind.BEHAVIOR -> prefs.behaviorFolderUri = uri
    }
    scanFolder(uri, kind, autoMatchAfter = true)
  }

  fun onOutputFolderSelected(uri: Uri?) {
    if (uri != null) {
      repository.takePersistablePermission(uri)
    }
    prefs.outputFolderUri = uri
    _uiState.update {
      it.copy(
        outputFolderUri = uri,
        outputFolderName = uri?.let { u -> repository.getTreeDisplayName(u) },
        statusMessage =
          if (uri != null) "Output folder updated." else "Using Downloads/PackPair as output.",
      )
    }
  }

  fun setOutputExtension(extension: OutputExtension) {
    prefs.outputExtension = extension
    _uiState.update { it.copy(outputExtension = extension) }
  }

  fun rescanAllFolders() {
    val state = _uiState.value
    if (state.resourceFolderUri != null) {
      scanFolder(state.resourceFolderUri, PackKind.RESOURCE, autoMatchAfter = false)
    }
    if (state.behaviorFolderUri != null) {
      scanFolder(state.behaviorFolderUri, PackKind.BEHAVIOR, autoMatchAfter = true)
    }
  }

  private fun scanFolder(uri: Uri, kind: PackKind, autoMatchAfter: Boolean) {
    viewModelScope.launch {
      _uiState.update {
        when (kind) {
          PackKind.RESOURCE ->
            it.copy(
              resourceFolderUri = uri,
              isScanningResource = true,
              resourceError = null,
            )
          PackKind.BEHAVIOR ->
            it.copy(
              behaviorFolderUri = uri,
              isScanningBehavior = true,
              behaviorError = null,
            )
        }
      }

      val result = repository.scanPackFolder(uri, kind)
      _uiState.update { state ->
        val updated =
          when (kind) {
            PackKind.RESOURCE ->
              state.copy(
                resourceFolderName = result.folderName,
                resourceSubfolders = result.subfolders,
                isScanningResource = false,
                resourceError =
                  if (!result.permissionValid) "Folder permission expired. Please select it again."
                  else null,
              )
            PackKind.BEHAVIOR ->
              state.copy(
                behaviorFolderName = result.folderName,
                behaviorSubfolders = result.subfolders,
                isScanningBehavior = false,
                behaviorError =
                  if (!result.permissionValid) "Folder permission expired. Please select it again."
                  else null,
              )
          }

        if (
          autoMatchAfter &&
            (updated.resourceSubfolders.isNotEmpty() || updated.behaviorSubfolders.isNotEmpty()) &&
            updated.pairs.isEmpty()
        ) {
          val matched =
            AddonPairingEngine.autoMatchPairs(
              updated.resourceSubfolders,
              updated.behaviorSubfolders,
              updated.includeSingles,
            )
          updated.copy(pairs = matched)
        } else {
          // Refresh PackSubfolder references inside existing pairs
          val rpById = updated.resourceSubfolders.associateBy { it.id }
          val bpById = updated.behaviorSubfolders.associateBy { it.id }
          updated.copy(
            pairs =
              updated.pairs.map { pair ->
                pair.copy(
                  resourcePack = pair.resourcePack?.let { rpById[it.id] },
                  behaviorPack = pair.behaviorPack?.let { bpById[it.id] },
                )
              }
          )
        }
      }
    }
  }

  fun toggleSubfolderSelection(subfolderId: String, kind: PackKind) {
    _uiState.update { state ->
      when (kind) {
        PackKind.RESOURCE ->
          state.copy(
            resourceSubfolders =
              state.resourceSubfolders.map {
                if (it.id == subfolderId) it.copy(isSelected = !it.isSelected) else it
              }
          )
        PackKind.BEHAVIOR ->
          state.copy(
            behaviorSubfolders =
              state.behaviorSubfolders.map {
                if (it.id == subfolderId) it.copy(isSelected = !it.isSelected) else it
              }
          )
      }
    }
  }

  fun setAllSelected(kind: PackKind, selected: Boolean) {
    _uiState.update { state ->
      when (kind) {
        PackKind.RESOURCE ->
          state.copy(
            resourceSubfolders = state.resourceSubfolders.map { it.copy(isSelected = selected) }
          )
        PackKind.BEHAVIOR ->
          state.copy(
            behaviorSubfolders = state.behaviorSubfolders.map { it.copy(isSelected = selected) }
          )
      }
    }
  }

  fun toggleIncludeSingles() {
    val next = !_uiState.value.includeSingles
    _uiState.update { it.copy(includeSingles = next) }
    autoMatchPairs(next)
  }

  fun autoMatchPairs(includeSingles: Boolean = _uiState.value.includeSingles) {
    val state = _uiState.value
    val matched =
      AddonPairingEngine.autoMatchPairs(
        state.resourceSubfolders,
        state.behaviorSubfolders,
        includeSingles,
      )
    val pairCount = matched.count { it.isComplete }
    val singleCount = matched.size - pairCount
    _uiState.update {
      it.copy(
        pairs = matched,
        statusMessage =
          if (matched.isEmpty()) "No subfolders selected. Pair or add subfolders manually below."
          else
            "Prepared $pairCount pair${if (pairCount == 1) "" else "s"} and $singleCount single pack${if (singleCount == 1) "" else "s"}.",
      )
    }
  }

  fun addSinglePack(subfolder: PackSubfolder) {
    _uiState.update { state ->
      val newItem =
        AddonPair(
          id = UUID.randomUUID().toString(),
          outputName =
            if (subfolder.kind == PackKind.RESOURCE) AddonPairingEngine.deriveOutputName(subfolder, null)
            else AddonPairingEngine.deriveOutputName(null, subfolder),
          resourcePack = if (subfolder.kind == PackKind.RESOURCE) subfolder else null,
          behaviorPack = if (subfolder.kind == PackKind.BEHAVIOR) subfolder else null,
          matchReason = MatchReason.SINGLE_PACK,
        )
      state.copy(
        pairs = state.pairs + newItem,
        statusMessage = "Added ${subfolder.folderName} as a standalone ${state.outputExtension.ext}.",
      )
    }
  }

  fun addAllUnpairedAsSingles() {
    _uiState.update { state ->
      val pairedRpIds = state.pairs.mapNotNull { it.resourcePack?.id }.toSet()
      val pairedBpIds = state.pairs.mapNotNull { it.behaviorPack?.id }.toSet()
      val unpairedRps = state.resourceSubfolders.filter { it.isSelected && it.id !in pairedRpIds }
      val unpairedBps = state.behaviorSubfolders.filter { it.isSelected && it.id !in pairedBpIds }

      val additions =
        unpairedRps.map { rp ->
          AddonPair(
            id = UUID.randomUUID().toString(),
            outputName = AddonPairingEngine.deriveOutputName(rp, null),
            resourcePack = rp,
            behaviorPack = null,
            matchReason = MatchReason.SINGLE_PACK,
          )
        } +
          unpairedBps.map { bp ->
            AddonPair(
              id = UUID.randomUUID().toString(),
              outputName = AddonPairingEngine.deriveOutputName(null, bp),
              resourcePack = null,
              behaviorPack = bp,
              matchReason = MatchReason.SINGLE_PACK,
            )
          }

      if (additions.isEmpty()) return@update state
      state.copy(
        pairs = state.pairs + additions,
        statusMessage = "Added ${additions.size} unpaired subfolder${if (additions.size == 1) "" else "s"} as single packs.",
      )
    }
  }

  fun addEmptyPair() {
    _uiState.update { state ->
      val newPair =
        AddonPair(
          id = UUID.randomUUID().toString(),
          outputName = "Addon_${state.pairs.size + 1}",
          resourcePack = null,
          behaviorPack = null,
          matchReason = MatchReason.MANUAL,
        )
      state.copy(pairs = listOf(newPair) + state.pairs)
    }
  }

  fun createPair(rp: PackSubfolder, bp: PackSubfolder) {
    _uiState.update { state ->
      val newPair =
        AddonPair(
          id = UUID.randomUUID().toString(),
          outputName = AddonPairingEngine.deriveOutputName(rp, bp),
          resourcePack = rp,
          behaviorPack = bp,
          matchReason = MatchReason.MANUAL,
        )
      state.copy(
        pairs = state.pairs + newPair,
        statusMessage = "Paired ${rp.folderName} + ${bp.folderName}.",
      )
    }
  }

  fun assignSubfolderToPair(pairId: String, kind: PackKind, subfolder: PackSubfolder?) {
    _uiState.update { state ->
      state.copy(
        pairs =
          state.pairs.map { pair ->
            if (pair.id != pairId) return@map pair
            val updated =
              when (kind) {
                PackKind.RESOURCE -> pair.copy(resourcePack = subfolder, matchReason = MatchReason.MANUAL)
                PackKind.BEHAVIOR -> pair.copy(behaviorPack = subfolder, matchReason = MatchReason.MANUAL)
              }
            val shouldUpdateName =
              pair.outputName.startsWith("Addon_") || pair.outputName.isBlank()
            if (shouldUpdateName) {
              updated.copy(
                outputName = AddonPairingEngine.deriveOutputName(updated.resourcePack, updated.behaviorPack)
              )
            } else {
              updated
            }
          }
      )
    }
  }

  fun updatePairOutputName(pairId: String, name: String) {
    _uiState.update { state ->
      state.copy(
        pairs =
          state.pairs.map { pair ->
            if (pair.id == pairId) pair.copy(outputName = name) else pair
          }
      )
    }
  }

  fun togglePairEnabled(pairId: String) {
    _uiState.update { state ->
      state.copy(
        pairs =
          state.pairs.map { pair ->
            if (pair.id == pairId) pair.copy(isEnabled = !pair.isEnabled) else pair
          }
      )
    }
  }

  fun movePair(pairId: String, delta: Int) {
    _uiState.update { state ->
      val list = state.pairs.toMutableList()
      val index = list.indexOfFirst { it.id == pairId }
      if (index == -1) return@update state
      val target = (index + delta).coerceIn(0, list.lastIndex)
      if (target == index) return@update state
      val item = list.removeAt(index)
      list.add(target, item)
      state.copy(pairs = list)
    }
  }

  fun removePair(pairId: String) {
    _uiState.update { state ->
      state.copy(pairs = state.pairs.filterNot { it.id == pairId })
    }
  }

  fun compressSinglePair(pairId: String) {
    val pair = _uiState.value.pairs.firstOrNull { it.id == pairId } ?: return
    if (!pair.isReady) {
      _uiState.update {
        it.copy(errorMessage = "Select at least one Resource Pack or Behavior Pack subfolder first.")
      }
      return
    }
    compressPairs(listOf(pair))
  }

  fun compressAllReadyPairs() {
    val readyPairs = _uiState.value.pairs.filter { it.isEnabled && it.isReady }
    if (readyPairs.isEmpty()) {
      _uiState.update {
        it.copy(errorMessage = "No packs ready to compress.")
      }
      return
    }
    compressPairs(readyPairs)
  }

  private fun compressPairs(targets: List<AddonPair>) {
    if (_uiState.value.progress.isRunning) return

    viewModelScope.launch {
      val outputUri = _uiState.value.outputFolderUri
      val extension = _uiState.value.outputExtension
      val newExports = mutableListOf<ExportedPack>()

      try {
        targets.forEachIndexed { index, pair ->
          _uiState.update {
            it.copy(
              errorMessage = null,
              progress =
                PackagingProgress(
                  isRunning = true,
                  currentPairIndex = index + 1,
                  totalPairs = targets.size,
                  currentPairName = pair.outputName,
                  stage = "Preparing ${pair.outputName}...",
                  filesProcessed = 0,
                  totalFiles = 0,
                ),
            )
          }

          val exported =
            repository.packagePairToMcpack(
              pair = pair,
              outputTreeUri = outputUri,
              extension = extension,
            ) { stage, filesDone, totalFiles ->
              _uiState.update { state ->
                state.copy(
                  progress =
                    state.progress.copy(
                      stage = stage,
                      filesProcessed = filesDone,
                      totalFiles = totalFiles,
                    )
                )
              }
            }
          newExports.add(exported)
        }

        _uiState.update { state ->
          state.copy(
            progress = PackagingProgress(isRunning = false),
            exportedPacks = newExports.reversed() + state.exportedPacks,
            statusMessage =
              "Compressed and renamed ${newExports.size} ${extension.ext} file${if (newExports.size == 1) "" else "s"}.",
          )
        }
      } catch (e: Exception) {
        _uiState.update { state ->
          state.copy(
            progress = PackagingProgress(isRunning = false),
            errorMessage = e.message ?: "Failed while compressing packs.",
          )
        }
      }
    }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }
}

package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.ExportedPack
import com.example.model.PackKind
import com.example.ui.PackPairViewModel
import com.example.ui.screens.ArrangeScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.SourcesScreen
import com.example.ui.theme.MyApplicationTheme

private enum class AppTab(val label: String, val icon: ImageVector) {
  SOURCES("Sources", Icons.Rounded.FolderCopy),
  ARRANGE("Arrange", Icons.Rounded.Link),
  EXPORT("Export", Icons.Rounded.Archive),
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        PackPairApp()
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackPairApp(viewModel: PackPairViewModel = viewModel()) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var activeTab by rememberSaveable { mutableStateOf(AppTab.SOURCES) }
  val snackbarHostState = remember { SnackbarHostState() }

  val resourceFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) viewModel.onFolderSelected(uri, PackKind.RESOURCE)
    }

  val behaviorFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) viewModel.onFolderSelected(uri, PackKind.BEHAVIOR)
    }

  val outputFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) viewModel.onOutputFolderSelected(uri)
    }

  LaunchedEffect(state.statusMessage, state.errorMessage) {
    val msg = state.errorMessage ?: state.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearMessages()
    }
  }

  val openExportedPack: (ExportedPack) -> Unit = { pack ->
    val shareUri = Uri.parse(pack.shareUriString)
    val intent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(shareUri, "application/octet-stream")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    runCatching {
      context.startActivity(Intent.createChooser(intent, "Open ${pack.fileName}"))
    }
  }

  val shareExportedPack: (ExportedPack) -> Unit = { pack ->
    val shareUri = Uri.parse(pack.shareUriString)
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "application/octet-stream"
        putExtra(Intent.EXTRA_STREAM, shareUri)
        putExtra(Intent.EXTRA_SUBJECT, pack.fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    runCatching {
      context.startActivity(Intent.createChooser(intent, "Share ${pack.fileName}"))
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        title = { Text("PackPair") },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
          ),
        actions = {
          if (state.resourceFolderUri != null || state.behaviorFolderUri != null) {
            IconButton(onClick = { viewModel.rescanAllFolders() }) {
              Icon(Icons.Rounded.Refresh, contentDescription = "Rescan folders")
            }
          }
        },
      )
    },
    bottomBar = {
      NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        AppTab.entries.forEach { tab ->
          NavigationBarItem(
            selected = activeTab == tab,
            onClick = { activeTab = tab },
            icon = { Icon(tab.icon, contentDescription = tab.label) },
            label = { Text(tab.label) },
          )
        }
      }
    },
  ) { innerPadding ->
    val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
    when (activeTab) {
      AppTab.SOURCES ->
        SourcesScreen(
          state = state,
          onPickResourceFolder = { resourceFolderLauncher.launch(state.resourceFolderUri) },
          onPickBehaviorFolder = { behaviorFolderLauncher.launch(state.behaviorFolderUri) },
          onToggleSubfolder = { id, kind -> viewModel.toggleSubfolderSelection(id, kind) },
          onSelectAll = { kind, selected -> viewModel.setAllSelected(kind, selected) },
          onGoToArrange = { activeTab = AppTab.ARRANGE },
          modifier = contentModifier,
        )
      AppTab.ARRANGE ->
        ArrangeScreen(
          state = state,
          onAutoMatch = { viewModel.autoMatchPairs() },
          onToggleIncludeSingles = { viewModel.toggleIncludeSingles() },
          onAddEmptyPair = { viewModel.addEmptyPair() },
          onCreatePair = { rp, bp -> viewModel.createPair(rp, bp) },
          onAddSinglePack = { sub -> viewModel.addSinglePack(sub) },
          onAddAllSingles = { viewModel.addAllUnpairedAsSingles() },
          onAssignSubfolder = { pairId, kind, sub ->
            viewModel.assignSubfolderToPair(pairId, kind, sub)
          },
          onUpdatePairName = { pairId, name -> viewModel.updatePairOutputName(pairId, name) },
          onTogglePairEnabled = { pairId -> viewModel.togglePairEnabled(pairId) },
          onMovePair = { pairId, delta -> viewModel.movePair(pairId, delta) },
          onRemovePair = { pairId -> viewModel.removePair(pairId) },
          onCompressSinglePair = { pairId ->
            viewModel.compressSinglePair(pairId)
            activeTab = AppTab.EXPORT
          },
          onGoToExport = { activeTab = AppTab.EXPORT },
          modifier = contentModifier,
        )
      AppTab.EXPORT ->
        ExportScreen(
          state = state,
          onPickOutputFolder = { outputFolderLauncher.launch(state.outputFolderUri) },
          onResetOutputFolder = { viewModel.onOutputFolderSelected(null) },
          onSelectExtension = { ext -> viewModel.setOutputExtension(ext) },
          onCompressAll = { viewModel.compressAllReadyPairs() },
          onOpenPack = openExportedPack,
          onSharePack = shareExportedPack,
          modifier = contentModifier,
        )
    }
  }
}

package com.example.model

enum class PackKind(val shortLabel: String, val displayLabel: String) {
  RESOURCE("RP", "Resource Pack"),
  BEHAVIOR("BP", "Behavior Pack"),
}

data class PackManifestInfo(
  val name: String? = null,
  val description: String? = null,
  val uuid: String? = null,
  val version: String? = null,
  val dependencyUuids: List<String> = emptyList(),
  val moduleTypes: List<String> = emptyList(),
)

data class PackSubfolder(
  val id: String,
  val folderName: String,
  val treeUriString: String,
  val documentId: String,
  val kind: PackKind,
  val manifest: PackManifestInfo? = null,
  val fileCount: Int = 0,
  val totalBytes: Long = 0L,
  val isSelected: Boolean = true,
) {
  val displayName: String
    get() {
      val manifestName = manifest?.name?.trim()
      return if (
        !manifestName.isNullOrBlank() &&
          !manifestName.equals("pack.name", ignoreCase = true) &&
          !manifestName.startsWith("resourcePack.") &&
          !manifestName.startsWith("behaviorPack.")
      ) {
        manifestName
      } else {
        folderName
      }
    }
}

enum class MatchReason(val label: String) {
  MANIFEST_UUID("Matched by manifest UUID"),
  NAME_SIMILARITY("Matched by folder name"),
  MANUAL("Paired manually"),
  SINGLE_PACK("Single pack (no pair)"),
}

data class AddonPair(
  val id: String,
  val outputName: String,
  val resourcePack: PackSubfolder?,
  val behaviorPack: PackSubfolder?,
  val matchReason: MatchReason,
  val isEnabled: Boolean = true,
) {
  val isComplete: Boolean
    get() = resourcePack != null && behaviorPack != null

  val isReady: Boolean
    get() = resourcePack != null || behaviorPack != null
}

enum class OutputExtension(val ext: String, val label: String) {
  MCPACK(".mcpack", ".mcpack"),
  MCADDON(".mcaddon", ".mcaddon"),
}

data class ExportedPack(
  val id: String,
  val fileName: String,
  val displayLocation: String,
  val shareUriString: String,
  val destinationUriString: String?,
  val sizeBytes: Long,
  val createdAtMillis: Long,
  val resourceFolderName: String?,
  val behaviorFolderName: String?,
)

data class PackagingProgress(
  val isRunning: Boolean = false,
  val currentPairIndex: Int = 0,
  val totalPairs: Int = 0,
  val currentPairName: String = "",
  val stage: String = "",
  val filesProcessed: Int = 0,
  val totalFiles: Int = 0,
)

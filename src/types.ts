export type PackKind = 'RESOURCE' | 'BEHAVIOR';

export interface PackManifestInfo {
  name?: string;
  description?: string;
  uuid?: string;
  version?: string;
  dependencyUuids: string[];
  moduleTypes: string[];
}

export interface PackFileEntry {
  relativePath: string; // path relative to the subfolder root, e.g. "textures/terrain_texture.json"
  file: File;
}

export interface PackSubfolder {
  id: string;
  folderName: string;
  kind: PackKind;
  manifest: PackManifestInfo | null;
  files: PackFileEntry[];
  fileCount: number;
  totalBytes: number;
  isSelected: boolean;
}

export type MatchReason =
  | 'MANIFEST_UUID'
  | 'NAME_SIMILARITY'
  | 'MANUAL'
  | 'SINGLE_PACK';

export interface AddonPair {
  id: string;
  outputName: string;
  resourcePack: PackSubfolder | null;
  behaviorPack: PackSubfolder | null;
  matchReason: MatchReason;
  isEnabled: boolean;
}

export type OutputExtension = '.mcpack' | '.mcaddon';

export interface ExportedPack {
  id: string;
  fileName: string;
  zipFileName: string;
  sizeBytes: number;
  createdAt: number;
  resourceFolderName: string | null;
  behaviorFolderName: string | null;
  downloadUrl: string;
  savedToDirectory?: string;
}

export interface PackagingProgress {
  isRunning: boolean;
  currentPairIndex: number;
  totalPairs: number;
  currentPairName: string;
  stage: string;
  percent: number;
}

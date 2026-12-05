import JSZip from 'jszip';
import {
  AddonPair,
  ExportedPack,
  OutputExtension,
  PackFileEntry,
  PackKind,
  PackManifestInfo,
  PackSubfolder,
} from '../types';
import {parseManifestJson} from './manifest';

export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb.toFixed(1)} KB`;
  const mb = kb / 1024;
  if (mb < 1024) return `${mb.toFixed(1)} MB`;
  return `${(mb / 1024).toFixed(2)} GB`;
}

export function sanitizeFileName(raw: string): string {
  return (
    raw
      .trim()
      .replace(/[\\/:*?"<>|]/g, '_')
      .replace(/\s+/g, ' ')
      .replace(/^\.+|\.+$/g, '') || 'MinecraftAddon'
  );
}

export async function parseSubfoldersFromFileList(
  fileList: FileList,
  kind: PackKind,
): Promise<{rootFolderName: string; subfolders: PackSubfolder[]}> {
  const files = Array.from(fileList);
  if (!files.length) {
    return {rootFolderName: 'Selected Folder', subfolders: []};
  }

  const firstParts = (files[0].webkitRelativePath || files[0].name).split('/').filter(Boolean);
  const rootFolderName = firstParts.length > 1 ? firstParts[0] : 'Selected Folder';

  const grouped = new Map<string, PackFileEntry[]>();

  for (const file of files) {
    const rel = (file.webkitRelativePath || file.name).replace(/^\/+/, '');
    const parts = rel.split('/').filter(Boolean);
    if (parts.length < 2) continue;

    // Skip hidden dot directories
    if (parts.some((p) => p.startsWith('.'))) continue;

    // When picking resource_packs/, parts = ["resource_packs", "MyPack_RP", "manifest.json", ...]
    // If user picked a single pack folder directly, parts = ["MyPack_RP", "manifest.json"]
    const hasRootWrapper = parts.length >= 3 || firstParts.length >= 3;
    const subfolderName = hasRootWrapper ? parts[1] : parts[0];
    const innerPath = hasRootWrapper ? parts.slice(2).join('/') : parts.slice(1).join('/');
    if (!innerPath) continue;

    const bucket = grouped.get(subfolderName) ?? [];
    bucket.push({relativePath: innerPath, file});
    grouped.set(subfolderName, bucket);
  }

  // Fallback if user selected a single pack folder directly where files sit at depth 2 (pack/file)
  if (grouped.size === 0) {
    for (const file of files) {
      const rel = (file.webkitRelativePath || file.name).replace(/^\/+/, '');
      const parts = rel.split('/').filter(Boolean);
      if (parts.length < 2 || parts.some((p) => p.startsWith('.'))) continue;
      const subfolderName = parts[0];
      const innerPath = parts.slice(1).join('/');
      const bucket = grouped.get(subfolderName) ?? [];
      bucket.push({relativePath: innerPath, file});
      grouped.set(subfolderName, bucket);
    }
  }

  const subfolders: PackSubfolder[] = [];
  for (const [folderName, entries] of Array.from(grouped.entries()).sort(([a], [b]) =>
    a.localeCompare(b, undefined, {sensitivity: 'base'}),
  )) {
    let manifest: PackManifestInfo | null = null;
    const manifestEntry = entries.find(
      (e) => e.relativePath.toLowerCase() === 'manifest.json',
    );
    if (manifestEntry) {
      try {
        const text = await manifestEntry.file.text();
        manifest = parseManifestJson(text);
      } catch {
        manifest = null;
      }
    }

    const totalBytes = entries.reduce((sum, item) => sum + item.file.size, 0);
    subfolders.push({
      id: `${kind}:${folderName}`,
      folderName,
      kind,
      manifest,
      files: entries,
      fileCount: entries.length,
      totalBytes,
      isSelected: true,
    });
  }

  return {rootFolderName, subfolders};
}

export async function compressPairToMcpack(
  pair: AddonPair,
  extension: OutputExtension,
  onProgress: (stage: string, percent: number) => void,
): Promise<ExportedPack> {
  const rp = pair.resourcePack;
  const bp = pair.behaviorPack;
  if (!rp && !bp) {
    throw new Error('Select at least one Resource Pack or Behavior Pack subfolder.');
  }

  const soloPack = rp && !bp ? rp : !rp && bp ? bp : null;
  const fallbackName = rp?.folderName ?? bp?.folderName ?? 'MinecraftAddon';
  const baseName = sanitizeFileName(pair.outputName || fallbackName);
  const zipFileName = `${baseName}.zip`;
  const finalFileName = `${baseName}${extension}`;

  const zip = new JSZip();

  if (soloPack) {
    onProgress(`Adding ${soloPack.folderName} to ${zipFileName}...`, 5);
    for (const entry of soloPack.files) {
      zip.file(entry.relativePath, entry.file);
    }
  } else if (rp && bp) {
    onProgress(`Adding ${rp.folderName} & ${bp.folderName} to ${zipFileName}...`, 5);
    for (const entry of rp.files) {
      zip.file(`${rp.folderName}/${entry.relativePath}`, entry.file);
    }

    const bpFolderPrefix =
      bp.folderName.toLowerCase() === rp.folderName.toLowerCase()
        ? `${bp.folderName}_BP`
        : bp.folderName;

    for (const entry of bp.files) {
      zip.file(`${bpFolderPrefix}/${entry.relativePath}`, entry.file);
    }
  }

  // Step 1: Compress into .zip Blob
  const zipBlob = await zip.generateAsync(
    {
      type: 'blob',
      compression: 'DEFLATE',
      compressionOptions: {level: 6},
    },
    (metadata) => {
      onProgress(
        `Compressing ${zipFileName} (${Math.round(metadata.percent)}%)...`,
        Math.min(92, Math.round(metadata.percent * 0.9)),
      );
    },
  );

  // Step 2: Create .zip File and rename to .mcpack
  onProgress(`Renaming ${zipFileName} to ${finalFileName}...`, 96);
  const zipFile = new File([zipBlob], zipFileName, {type: 'application/zip'});
  const renamedPackFile = new File([zipFile], finalFileName, {
    type: 'application/octet-stream',
  });

  const downloadUrl = URL.createObjectURL(renamedPackFile);
  onProgress(`Ready: ${finalFileName}`, 100);

  return {
    id: crypto.randomUUID(),
    fileName: renamedPackFile.name,
    zipFileName,
    sizeBytes: renamedPackFile.size,
    createdAt: Date.now(),
    resourceFolderName: rp?.folderName ?? null,
    behaviorFolderName: bp?.folderName ?? null,
    downloadUrl,
  };
}

export function triggerFileDownload(url: string, fileName: string): void {
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = fileName;
  anchor.style.display = 'none';
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
}

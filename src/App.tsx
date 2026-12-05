import React, {useEffect, useMemo, useRef, useState} from 'react';
import {
  Archive,
  ArrowDown,
  ArrowUp,
  Check,
  Download,
  FolderOpen,
  Link2,
  Moon,
  Plus,
  Search,
  Sparkles,
  Sun,
  Trash2,
  X,
} from 'lucide-react';
import {
  AddonPair,
  ExportedPack,
  OutputExtension,
  PackKind,
  PackSubfolder,
  PackagingProgress,
} from './types';
import {getDisplayName} from './utils/manifest';
import {autoMatchPairs, deriveOutputName} from './utils/pairing';
import {
  compressPairToMcpack,
  formatBytes,
  parseSubfoldersFromFileList,
  triggerFileDownload,
} from './utils/packager';

type AppTab = 'SOURCES' | 'ARRANGE' | 'EXPORT';

const MATCH_LABELS: Record<AddonPair['matchReason'], string> = {
  MANIFEST_UUID: 'Matched by manifest UUID',
  NAME_SIMILARITY: 'Matched by folder name',
  MANUAL: 'Paired manually',
  SINGLE_PACK: 'Single pack (no pair)',
};

export default function App() {
  const [darkMode, setDarkMode] = useState<boolean>(() => {
    if (typeof window !== 'undefined' && window.matchMedia) {
      return window.matchMedia('(prefers-color-scheme: dark)').matches;
    }
    return false;
  });

  useEffect(() => {
    document.documentElement.classList.toggle('dark', darkMode);
  }, [darkMode]);

  const [activeTab, setActiveTab] = useState<AppTab>('SOURCES');
  const [sourceKindTab, setSourceKindTab] = useState<PackKind>('RESOURCE');
  const [searchQuery, setSearchQuery] = useState('');

  const [rpFolderName, setRpFolderName] = useState<string | null>(null);
  const [bpFolderName, setBpFolderName] = useState<string | null>(null);
  const [resourceSubfolders, setResourceSubfolders] = useState<PackSubfolder[]>([]);
  const [behaviorSubfolders, setBehaviorSubfolders] = useState<PackSubfolder[]>([]);

  const [pairs, setPairs] = useState<AddonPair[]>([]);
  const [includeSingles, setIncludeSingles] = useState<boolean>(true);
  const [outputExtension, setOutputExtension] = useState<OutputExtension>('.mcpack');
  const [exportedPacks, setExportedPacks] = useState<ExportedPack[]>([]);
  const [progress, setProgress] = useState<PackagingProgress>({
    isRunning: false,
    currentPairIndex: 0,
    totalPairs: 0,
    currentPairName: '',
    stage: '',
    percent: 0,
  });

  const [notice, setNotice] = useState<{type: 'info' | 'error'; text: string} | null>(null);
  const [stagedRp, setStagedRp] = useState<PackSubfolder | null>(null);
  const [stagedBp, setStagedBp] = useState<PackSubfolder | null>(null);
  const [pickerTarget, setPickerTarget] = useState<{pairId: string; kind: PackKind} | null>(null);

  const rpInputRef = useRef<HTMLInputElement | null>(null);
  const bpInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (!notice) return;
    const timer = window.setTimeout(() => setNotice(null), 5000);
    return () => window.clearTimeout(timer);
  }, [notice]);

  const handleFolderPicked = async (files: FileList | null, kind: PackKind) => {
    if (!files || files.length === 0) return;
    try {
      const result = await parseSubfoldersFromFileList(files, kind);
      if (kind === 'RESOURCE') {
        setRpFolderName(result.rootFolderName);
        setResourceSubfolders(result.subfolders);
        setSourceKindTab('RESOURCE');
        if (pairs.length === 0 && (behaviorSubfolders.length > 0 || includeSingles)) {
          setPairs(autoMatchPairs(result.subfolders, behaviorSubfolders, includeSingles));
        }
      } else {
        setBpFolderName(result.rootFolderName);
        setBehaviorSubfolders(result.subfolders);
        setSourceKindTab('BEHAVIOR');
        if (pairs.length === 0 && (resourceSubfolders.length > 0 || includeSingles)) {
          setPairs(autoMatchPairs(resourceSubfolders, result.subfolders, includeSingles));
        }
      }
      setNotice({
        type: 'info',
        text: `Loaded ${result.subfolders.length} ${kind === 'RESOURCE' ? 'Resource' : 'Behavior'} Pack subfolder${result.subfolders.length === 1 ? '' : 's'} from ${result.rootFolderName}.`,
      });
    } catch (err) {
      setNotice({
        type: 'error',
        text: err instanceof Error ? err.message : 'Unable to read selected folder.',
      });
    }
  };

  const toggleSubfolder = (id: string, kind: PackKind) => {
    if (kind === 'RESOURCE') {
      setResourceSubfolders((prev) =>
        prev.map((item) => (item.id === id ? {...item, isSelected: !item.isSelected} : item)),
      );
    } else {
      setBehaviorSubfolders((prev) =>
        prev.map((item) => (item.id === id ? {...item, isSelected: !item.isSelected} : item)),
      );
    }
  };

  const setAllSubfoldersSelected = (kind: PackKind, selected: boolean) => {
    if (kind === 'RESOURCE') {
      setResourceSubfolders((prev) => prev.map((item) => ({...item, isSelected: selected})));
    } else {
      setBehaviorSubfolders((prev) => prev.map((item) => ({...item, isSelected: selected})));
    }
  };

  const runAutoMatch = (withSingles = includeSingles) => {
    const matched = autoMatchPairs(resourceSubfolders, behaviorSubfolders, withSingles);
    setPairs(matched);
    const pairCount = matched.filter((p) => p.resourcePack && p.behaviorPack).length;
    const singleCount = matched.length - pairCount;
    setNotice({
      type: 'info',
      text: matched.length
        ? `Prepared ${pairCount} pair${pairCount === 1 ? '' : 's'} and ${singleCount} single pack${singleCount === 1 ? '' : 's'}.`
        : 'No packs selected. Pair or add subfolders manually below.',
    });
  };

  const addSinglePack = (subfolder: PackSubfolder) => {
    setPairs((prev) => [
      ...prev,
      {
        id: crypto.randomUUID(),
        outputName:
          subfolder.kind === 'RESOURCE'
            ? deriveOutputName(subfolder, null)
            : deriveOutputName(null, subfolder),
        resourcePack: subfolder.kind === 'RESOURCE' ? subfolder : null,
        behaviorPack: subfolder.kind === 'BEHAVIOR' ? subfolder : null,
        matchReason: 'SINGLE_PACK',
        isEnabled: true,
      },
    ]);
    if (stagedRp?.id === subfolder.id) setStagedRp(null);
    if (stagedBp?.id === subfolder.id) setStagedBp(null);
    setNotice({type: 'info', text: `Added ${subfolder.folderName} as a standalone ${outputExtension}.`});
  };

  const addAllUnpairedAsSingles = () => {
    const additions: AddonPair[] = [
      ...unpairedRps.map((rp) => ({
        id: crypto.randomUUID(),
        outputName: deriveOutputName(rp, null),
        resourcePack: rp,
        behaviorPack: null,
        matchReason: 'SINGLE_PACK' as const,
        isEnabled: true,
      })),
      ...unpairedBps.map((bp) => ({
        id: crypto.randomUUID(),
        outputName: deriveOutputName(null, bp),
        resourcePack: null,
        behaviorPack: bp,
        matchReason: 'SINGLE_PACK' as const,
        isEnabled: true,
      })),
    ];
    if (!additions.length) return;
    setPairs((prev) => [...prev, ...additions]);
    setStagedRp(null);
    setStagedBp(null);
    setNotice({
      type: 'info',
      text: `Added ${additions.length} unpaired subfolder${additions.length === 1 ? '' : 's'} as standalone packs.`,
    });
  };

  const addEmptyPair = () => {
    setPairs((prev) => [
      {
        id: crypto.randomUUID(),
        outputName: `Addon_${prev.length + 1}`,
        resourcePack: null,
        behaviorPack: null,
        matchReason: 'MANUAL',
        isEnabled: true,
      },
      ...prev,
    ]);
  };

  const createManualPair = (rp: PackSubfolder, bp: PackSubfolder) => {
    setPairs((prev) => [
      ...prev,
      {
        id: crypto.randomUUID(),
        outputName: deriveOutputName(rp, bp),
        resourcePack: rp,
        behaviorPack: bp,
        matchReason: 'MANUAL',
        isEnabled: true,
      },
    ]);
    setStagedRp(null);
    setStagedBp(null);
    setNotice({type: 'info', text: `Paired ${rp.folderName} + ${bp.folderName}.`});
  };

  const assignSubfolder = (pairId: string, kind: PackKind, subfolder: PackSubfolder | null) => {
    setPairs((prev) =>
      prev.map((pair) => {
        if (pair.id !== pairId) return pair;
        const updated: AddonPair =
          kind === 'RESOURCE'
            ? {...pair, resourcePack: subfolder, matchReason: 'MANUAL'}
            : {...pair, behaviorPack: subfolder, matchReason: 'MANUAL'};
        if (!updated.outputName.trim() || updated.outputName.startsWith('Addon_')) {
          updated.outputName = deriveOutputName(updated.resourcePack, updated.behaviorPack);
        }
        return updated;
      }),
    );
  };

  const movePair = (pairId: string, delta: number) => {
    setPairs((prev) => {
      const idx = prev.findIndex((p) => p.id === pairId);
      if (idx === -1) return prev;
      const target = Math.max(0, Math.min(prev.length - 1, idx + delta));
      if (target === idx) return prev;
      const copy = [...prev];
      const [item] = copy.splice(idx, 1);
      copy.splice(target, 0, item);
      return copy;
    });
  };

  const compressPairs = async (targets: AddonPair[]) => {
    if (progress.isRunning || targets.length === 0) return;

    try {
      const results: ExportedPack[] = [];
      for (let i = 0; i < targets.length; i++) {
        const pair = targets[i];
        setProgress({
          isRunning: true,
          currentPairIndex: i + 1,
          totalPairs: targets.length,
          currentPairName: pair.outputName,
          stage: `Preparing ${pair.outputName}...`,
          percent: 0,
        });

        const exported = await compressPairToMcpack(pair, outputExtension, (stage, percent) => {
          setProgress((prev) => ({...prev, stage, percent}));
        });
        results.push(exported);
        triggerFileDownload(exported.downloadUrl, exported.fileName);
      }

      setExportedPacks((prev) => [...results.reverse(), ...prev]);
      setProgress({
        isRunning: false,
        currentPairIndex: 0,
        totalPairs: 0,
        currentPairName: '',
        stage: '',
        percent: 0,
      });
      setNotice({
        type: 'info',
        text: `Compressed into .zip and renamed ${results.length} file${results.length === 1 ? '' : 's'} to ${outputExtension}.`,
      });
    } catch (err) {
      setProgress({
        isRunning: false,
        currentPairIndex: 0,
        totalPairs: 0,
        currentPairName: '',
        stage: '',
        percent: 0,
      });
      setNotice({
        type: 'error',
        text: err instanceof Error ? err.message : 'Compression failed.',
      });
    }
  };

  const selectedRpCount = resourceSubfolders.filter((p) => p.isSelected).length;
  const selectedBpCount = behaviorSubfolders.filter((p) => p.isSelected).length;

  const currentSourceList =
    sourceKindTab === 'RESOURCE' ? resourceSubfolders : behaviorSubfolders;
  const filteredSourceList = useMemo(() => {
    if (!searchQuery.trim()) return currentSourceList;
    const q = searchQuery.trim().toLowerCase();
    return currentSourceList.filter(
      (item) =>
        item.folderName.toLowerCase().includes(q) ||
        getDisplayName(item).toLowerCase().includes(q),
    );
  }, [currentSourceList, searchQuery]);

  const pairedRpIds = useMemo(
    () => new Set(pairs.map((p) => p.resourcePack?.id).filter(Boolean) as string[]),
    [pairs],
  );
  const pairedBpIds = useMemo(
    () => new Set(pairs.map((p) => p.behaviorPack?.id).filter(Boolean) as string[]),
    [pairs],
  );

  const unpairedRps = resourceSubfolders.filter((p) => p.isSelected && !pairedRpIds.has(p.id));
  const unpairedBps = behaviorSubfolders.filter((p) => p.isSelected && !pairedBpIds.has(p.id));

  const readyPairs = pairs.filter((p) => p.isEnabled && (p.resourcePack || p.behaviorPack));
  const readyPairCount = readyPairs.filter((p) => p.resourcePack && p.behaviorPack).length;
  const readySingleCount = readyPairs.length - readyPairCount;
  const readyTotalFiles = readyPairs.reduce(
    (sum, p) => sum + (p.resourcePack?.fileCount ?? 0) + (p.behaviorPack?.fileCount ?? 0),
    0,
  );
  const readyTotalBytes = readyPairs.reduce(
    (sum, p) => sum + (p.resourcePack?.totalBytes ?? 0) + (p.behaviorPack?.totalBytes ?? 0),
    0,
  );

  return (
    <div className="min-h-screen bg-[#F6F7F9] text-slate-900 dark:bg-[#0E1216] dark:text-slate-100">
      {/* Hidden webkitdirectory folder inputs for phone & desktop storage */}
      <input
        ref={rpInputRef}
        type="file"
        className="hidden"
        multiple
        webkitdirectory=""
        onChange={(e) => {
          void handleFolderPicked(e.target.files, 'RESOURCE');
          e.target.value = '';
        }}
      />
      <input
        ref={bpInputRef}
        type="file"
        className="hidden"
        multiple
        webkitdirectory=""
        onChange={(e) => {
          void handleFolderPicked(e.target.files, 'BEHAVIOR');
          e.target.value = '';
        }}
      />

      {/* Top Bar Contract: Brand wordmark — Nav tabs — 1 Primary Action */}
      <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur-md dark:border-slate-800 dark:bg-[#161B22]/95">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-4 py-3 sm:gap-8 sm:px-6">
          <span className="text-lg font-bold tracking-tight whitespace-nowrap shrink-0">
            PackPair
          </span>

          <nav className="hidden md:flex items-center gap-6 text-sm font-medium">
            {(['SOURCES', 'ARRANGE', 'EXPORT'] as AppTab[]).map((tab) => {
              const labels: Record<AppTab, string> = {
                SOURCES: 'Sources',
                ARRANGE: 'Arrange Pairs',
                EXPORT: 'Compress & Export',
              };
              const active = activeTab === tab;
              return (
                <button
                  key={tab}
                  type="button"
                  onClick={() => setActiveTab(tab)}
                  className={`py-1 whitespace-nowrap shrink-0 border-b-2 transition-colors cursor-pointer ${
                    active
                      ? 'border-emerald-700 text-slate-900 dark:border-emerald-400 dark:text-white'
                      : 'border-transparent text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-slate-100'
                  }`}
                >
                  {labels[tab]}
                </button>
              );
            })}
          </nav>

          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => setDarkMode((d) => !d)}
              aria-label="Toggle theme"
              className="flex h-10 w-10 items-center justify-center rounded-lg border border-slate-200 text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
            >
              {darkMode ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>
          </div>
        </div>
      </header>

      {/* Main Content */}
      <main className="mx-auto max-w-6xl px-4 py-6 pb-24 sm:px-6 md:pb-10">
        {notice && (
          <div
            role="status"
            className={`mb-5 flex items-center justify-between gap-3 rounded-xl border px-4 py-3 text-sm ${
              notice.type === 'error'
                ? 'border-red-200 bg-red-50 text-red-800 dark:border-red-900/60 dark:bg-red-950/40 dark:text-red-200'
                : 'border-emerald-200 bg-emerald-50 text-emerald-900 dark:border-emerald-900/60 dark:bg-emerald-950/40 dark:text-emerald-200'
            }`}
          >
            <span>{notice.text}</span>
            <button
              type="button"
              onClick={() => setNotice(null)}
              className="shrink-0 p-1 opacity-75 hover:opacity-100 cursor-pointer"
              aria-label="Dismiss message"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        )}

        {activeTab === 'SOURCES' && (
          <div className="space-y-6">
            <div>
              <h1 className="text-xl font-bold tracking-tight sm:text-2xl">
                Select Pack Folders
              </h1>
              <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
                Choose your Minecraft <span className="font-mono">resource_packs</span> and{' '}
                <span className="font-mono">behavior_packs</span> folders from storage, then select
                the subfolders belonging to your addons.
              </p>
            </div>

            <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
              <FolderSourceCard
                kind="RESOURCE"
                folderName={rpFolderName}
                totalCount={resourceSubfolders.length}
                selectedCount={selectedRpCount}
                onSelectFolder={() => rpInputRef.current?.click()}
              />
              <FolderSourceCard
                kind="BEHAVIOR"
                folderName={bpFolderName}
                totalCount={behaviorSubfolders.length}
                selectedCount={selectedBpCount}
                onSelectFolder={() => bpInputRef.current?.click()}
              />
            </div>

            {(selectedRpCount > 0 || selectedBpCount > 0) && (
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50/70 px-4 py-3 dark:border-emerald-900/50 dark:bg-emerald-950/30">
                <span className="text-sm font-medium text-emerald-950 dark:text-emerald-200">
                  Selected {selectedRpCount} Resource and {selectedBpCount} Behavior subfolder
                  {selectedRpCount + selectedBpCount === 1 ? '' : 's'}
                </span>
                <button
                  type="button"
                  onClick={() => {
                    if (pairs.length === 0) {
                      setPairs(
                        autoMatchPairs(resourceSubfolders, behaviorSubfolders, includeSingles),
                      );
                    }
                    setActiveTab('ARRANGE');
                  }}
                  className="inline-flex min-h-[44px] items-center gap-2 rounded-lg bg-emerald-700 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-800 dark:bg-emerald-500 dark:text-slate-950 dark:hover:bg-emerald-400 whitespace-nowrap shrink-0 cursor-pointer"
                >
                  <Link2 className="h-4 w-4" />
                  Arrange &amp; Pack
                </button>
              </div>
            )}

            {/* Subfolder Selector */}
            <section className="rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 dark:border-slate-800 dark:bg-[#161B22]">
              <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <div className="flex items-center gap-1 rounded-xl bg-slate-100 p-1 dark:bg-slate-800/80">
                  <button
                    type="button"
                    onClick={() => setSourceKindTab('RESOURCE')}
                    className={`min-h-[40px] flex-1 rounded-lg px-4 py-2 text-sm font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                      sourceKindTab === 'RESOURCE'
                        ? 'bg-white text-slate-900 shadow-sm dark:bg-slate-900 dark:text-white'
                        : 'text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white'
                    }`}
                  >
                    Resource ({resourceSubfolders.length})
                  </button>
                  <button
                    type="button"
                    onClick={() => setSourceKindTab('BEHAVIOR')}
                    className={`min-h-[40px] flex-1 rounded-lg px-4 py-2 text-sm font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                      sourceKindTab === 'BEHAVIOR'
                        ? 'bg-white text-slate-900 shadow-sm dark:bg-slate-900 dark:text-white'
                        : 'text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white'
                    }`}
                  >
                    Behavior ({behaviorSubfolders.length})
                  </button>
                </div>

                {currentSourceList.length > 0 && (
                  <div className="flex items-center gap-3">
                    <div className="relative flex-1 sm:w-64">
                      <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                      <input
                        type="text"
                        value={searchQuery}
                        onChange={(e) => setSearchQuery(e.target.value)}
                        placeholder="Search subfolders..."
                        className="h-11 w-full rounded-lg border border-slate-200 bg-slate-50 pl-9 pr-8 text-sm outline-none focus:border-emerald-600 dark:border-slate-700 dark:bg-slate-900 dark:focus:border-emerald-400"
                      />
                      {searchQuery && (
                        <button
                          type="button"
                          onClick={() => setSearchQuery('')}
                          aria-label="Clear search"
                          className="absolute right-2 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-700 cursor-pointer"
                        >
                          <X className="h-4 w-4" />
                        </button>
                      )}
                    </div>
                    <button
                      type="button"
                      onClick={() => {
                        const allChecked = currentSourceList.every((s) => s.isSelected);
                        setAllSubfoldersSelected(sourceKindTab, !allChecked);
                      }}
                      className="min-h-[44px] px-3 text-sm font-medium text-emerald-700 hover:underline dark:text-emerald-400 whitespace-nowrap shrink-0 cursor-pointer"
                    >
                      {currentSourceList.every((s) => s.isSelected) ? 'Deselect All' : 'Select All'}
                    </button>
                  </div>
                )}
              </div>

              <div className="mt-4">
                {filteredSourceList.length === 0 ? (
                  <div className="rounded-xl border border-dashed border-slate-200 px-6 py-10 text-center dark:border-slate-700">
                    <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
                      {currentSourceList.length === 0
                        ? `No ${sourceKindTab === 'RESOURCE' ? 'Resource Pack' : 'Behavior Pack'} subfolders loaded yet`
                        : 'No subfolders match your search'}
                    </p>
                    <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                      {currentSourceList.length === 0
                        ? 'Select the parent folder containing your pack subfolders from device storage.'
                        : 'Try clearing the search query.'}
                    </p>
                    {currentSourceList.length === 0 && (
                      <button
                        type="button"
                        onClick={() =>
                          sourceKindTab === 'RESOURCE'
                            ? rpInputRef.current?.click()
                            : bpInputRef.current?.click()
                        }
                        className="mt-4 inline-flex min-h-[44px] items-center gap-2 rounded-lg bg-slate-900 px-4 py-2 text-sm font-medium text-white hover:bg-slate-800 dark:bg-slate-100 dark:text-slate-900 dark:hover:bg-white cursor-pointer"
                      >
                        <FolderOpen className="h-4 w-4" />
                        Pick {sourceKindTab === 'RESOURCE' ? 'Resource' : 'Behavior'} Folder
                      </button>
                    )}
                  </div>
                ) : (
                  <div className="grid grid-cols-1 gap-2.5 lg:grid-cols-2">
                    {filteredSourceList.map((sub) => (
                      <button
                        key={sub.id}
                        type="button"
                        onClick={() => toggleSubfolder(sub.id, sourceKindTab)}
                        className={`flex min-h-[60px] w-full items-center gap-3 rounded-xl border p-3.5 text-left transition-colors cursor-pointer ${
                          sub.isSelected
                            ? 'border-emerald-600/60 bg-emerald-50/40 dark:border-emerald-500/50 dark:bg-emerald-950/20'
                            : 'border-slate-200 bg-white hover:bg-slate-50 dark:border-slate-800 dark:bg-[#161B22] dark:hover:bg-slate-800/40'
                        }`}
                      >
                        <span
                          className={`flex h-5 w-5 shrink-0 items-center justify-center rounded border ${
                            sub.isSelected
                              ? 'border-emerald-700 bg-emerald-700 text-white dark:border-emerald-500 dark:bg-emerald-500 dark:text-slate-950'
                              : 'border-slate-300 dark:border-slate-600'
                          }`}
                        >
                          {sub.isSelected && <Check className="h-3.5 w-3.5 stroke-[2.5]" />}
                        </span>
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-2">
                            <span
                              className={`text-xs font-semibold ${
                                sub.kind === 'RESOURCE'
                                  ? 'text-teal-700 dark:text-teal-400'
                                  : 'text-amber-700 dark:text-amber-400'
                              }`}
                            >
                              {sub.kind === 'RESOURCE' ? 'RP' : 'BP'}
                            </span>
                            <span className="truncate text-sm font-semibold">
                              {getDisplayName(sub)}
                            </span>
                          </div>
                          <div className="mt-0.5 truncate font-mono text-xs text-slate-500 dark:text-slate-400">
                            {getDisplayName(sub) !== sub.folderName ? `${sub.folderName} · ` : ''}
                            {sub.fileCount} files · {formatBytes(sub.totalBytes)}
                            {sub.manifest?.version ? ` · v${sub.manifest.version}` : ''}
                          </div>
                        </div>
                      </button>
                    ))}
                  </div>
                )}
              </div>
            </section>
          </div>
        )}

        {activeTab === 'ARRANGE' && (
          <div className="space-y-6">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
              <div>
                <h1 className="text-xl font-bold tracking-tight sm:text-2xl">
                  Arrange Addon Pairs
                </h1>
                <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
                  Link each Resource Pack subfolder with its matching Behavior Pack subfolder, edit
                  output names, or reorder pairs.
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={() => {
                    const next = !includeSingles;
                    setIncludeSingles(next);
                    runAutoMatch(next);
                  }}
                  className={`inline-flex min-h-[44px] items-center gap-2 rounded-lg border px-3 py-2 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer ${
                    includeSingles
                      ? 'border-emerald-600 bg-emerald-50 text-emerald-800 dark:border-emerald-500 dark:bg-emerald-950/40 dark:text-emerald-300'
                      : 'border-slate-300 bg-white text-slate-600 dark:border-slate-700 dark:bg-[#161B22] dark:text-slate-400'
                  }`}
                >
                  <span
                    className={`flex h-4 w-4 items-center justify-center rounded border ${
                      includeSingles
                        ? 'border-emerald-700 bg-emerald-700 text-white dark:border-emerald-500 dark:bg-emerald-500 dark:text-slate-950'
                        : 'border-slate-300 dark:border-slate-600'
                    }`}
                  >
                    {includeSingles && <Check className="h-3 w-3 stroke-[2.5]" />}
                  </span>
                  Include singles
                </button>
                <button
                  type="button"
                  onClick={() => runAutoMatch(includeSingles)}
                  className="inline-flex min-h-[44px] items-center gap-2 rounded-lg bg-emerald-700 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-800 dark:bg-emerald-500 dark:text-slate-950 dark:hover:bg-emerald-400 whitespace-nowrap shrink-0 cursor-pointer"
                >
                  <Sparkles className="h-4 w-4" />
                  Auto-Match
                </button>
                <button
                  type="button"
                  onClick={addEmptyPair}
                  className="inline-flex min-h-[44px] items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium hover:bg-slate-50 dark:border-slate-700 dark:bg-[#161B22] dark:hover:bg-slate-800 whitespace-nowrap shrink-0 cursor-pointer"
                >
                  <Plus className="h-4 w-4" />
                  New Item
                </button>
              </div>
            </div>

            {readyPairs.length > 0 && (
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white px-4 py-3 dark:border-slate-800 dark:bg-[#161B22]">
                <span className="text-sm text-slate-700 dark:text-slate-300">
                  <strong className="font-semibold">{readyPairs.length}</strong> pack
                  {readyPairs.length === 1 ? '' : 's'} ready ({readyPairCount} paired ·{' '}
                  {readySingleCount} single · {readyTotalFiles} files ·{' '}
                  {formatBytes(readyTotalBytes)})
                </span>
                <button
                  type="button"
                  onClick={() => setActiveTab('EXPORT')}
                  className="inline-flex min-h-[44px] items-center gap-2 rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white hover:bg-slate-800 dark:bg-slate-100 dark:text-slate-900 dark:hover:bg-white whitespace-nowrap shrink-0 cursor-pointer"
                >
                  <Archive className="h-4 w-4" />
                  Go to Export
                </button>
              </div>
            )}

            {pairs.length === 0 ? (
              <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center dark:border-slate-800 dark:bg-[#161B22]">
                <p className="text-sm font-semibold">No addon pairs arranged yet</p>
                <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                  {resourceSubfolders.length === 0 || behaviorSubfolders.length === 0
                    ? 'Start in Sources to pick both Resource Packs and Behavior Packs folders.'
                    : 'Click Auto-Match above to pair matching subfolders automatically, or link unpaired folders below.'}
                </p>
              </div>
            ) : (
              <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                {pairs.map((pair, idx) => (
                  <div
                    key={pair.id}
                    className={`rounded-2xl border bg-white p-4 dark:bg-[#161B22] ${
                      pair.isEnabled && pair.resourcePack && pair.behaviorPack
                        ? 'border-emerald-600/50 dark:border-emerald-500/40'
                        : 'border-slate-200 dark:border-slate-800'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <button
                        type="button"
                        onClick={() =>
                          setPairs((prev) =>
                            prev.map((p) =>
                              p.id === pair.id ? {...p, isEnabled: !p.isEnabled} : p,
                            ),
                          )
                        }
                        className="flex min-h-[40px] items-center gap-2.5 text-left cursor-pointer"
                      >
                        <span
                          className={`flex h-5 w-5 items-center justify-center rounded border ${
                            pair.isEnabled
                              ? 'border-emerald-700 bg-emerald-700 text-white dark:border-emerald-500 dark:bg-emerald-500 dark:text-slate-950'
                              : 'border-slate-300 dark:border-slate-600'
                          }`}
                        >
                          {pair.isEnabled && <Check className="h-3.5 w-3.5 stroke-[2.5]" />}
                        </span>
                        <span className="text-xs font-medium text-slate-500 dark:text-slate-400">
                          Pair {idx + 1} · {MATCH_LABELS[pair.matchReason]}
                        </span>
                      </button>

                      <div className="flex items-center gap-1">
                        <button
                          type="button"
                          onClick={() => movePair(pair.id, -1)}
                          disabled={idx === 0}
                          aria-label="Move up"
                          className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 disabled:opacity-30 dark:hover:bg-slate-800 cursor-pointer"
                        >
                          <ArrowUp className="h-4 w-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => movePair(pair.id, 1)}
                          disabled={idx === pairs.length - 1}
                          aria-label="Move down"
                          className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 disabled:opacity-30 dark:hover:bg-slate-800 cursor-pointer"
                        >
                          <ArrowDown className="h-4 w-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            setPairs((prev) => prev.filter((p) => p.id !== pair.id))
                          }
                          aria-label="Remove pair"
                          className="flex h-9 w-9 items-center justify-center rounded-lg text-red-600 hover:bg-red-50 dark:text-red-400 dark:hover:bg-red-950/40 cursor-pointer"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                    </div>

                    <div className="mt-3">
                      <label className="mb-1 block text-xs font-medium text-slate-500 dark:text-slate-400">
                        Output filename
                      </label>
                      <div className="flex items-center overflow-hidden rounded-lg border border-slate-200 bg-slate-50 focus-within:border-emerald-600 dark:border-slate-700 dark:bg-slate-900 dark:focus-within:border-emerald-400">
                        <input
                          type="text"
                          value={pair.outputName}
                          onChange={(e) => {
                            const val = e.target.value;
                            setPairs((prev) =>
                              prev.map((p) =>
                                p.id === pair.id ? {...p, outputName: val} : p,
                              ),
                            );
                          }}
                          className="h-10 min-w-0 flex-1 bg-transparent px-3 text-sm font-medium outline-none"
                        />
                        <span className="border-l border-slate-200 px-3 font-mono text-xs text-slate-500 dark:border-slate-700 dark:text-slate-400">
                          {outputExtension}
                        </span>
                      </div>
                    </div>

                    <div className="mt-3 space-y-2">
                      <PairSlotSelector
                        kind="RESOURCE"
                        subfolder={pair.resourcePack}
                        onClick={() => setPickerTarget({pairId: pair.id, kind: 'RESOURCE'})}
                      />
                      <PairSlotSelector
                        kind="BEHAVIOR"
                        subfolder={pair.behaviorPack}
                        onClick={() => setPickerTarget({pairId: pair.id, kind: 'BEHAVIOR'})}
                      />
                    </div>

                    {(pair.resourcePack || pair.behaviorPack) && (
                      <div className="mt-3 flex items-center justify-between border-t border-slate-100 pt-3 dark:border-slate-800">
                        <span className="font-mono text-xs text-slate-500 dark:text-slate-400">
                          {pair.resourcePack && pair.behaviorPack
                            ? '2 subfolders'
                            : pair.resourcePack
                              ? '1 subfolder (Single RP)'
                              : '1 subfolder (Single BP)'}{' '}
                          · {(pair.resourcePack?.fileCount ?? 0) + (pair.behaviorPack?.fileCount ?? 0)}{' '}
                          files ·{' '}
                          {formatBytes(
                            (pair.resourcePack?.totalBytes ?? 0) +
                              (pair.behaviorPack?.totalBytes ?? 0),
                          )}
                        </span>
                        <button
                          type="button"
                          disabled={progress.isRunning}
                          onClick={() => {
                            void compressPairs([pair]);
                            setActiveTab('EXPORT');
                          }}
                          className="min-h-[36px] rounded-lg px-3 text-xs font-semibold text-emerald-700 hover:bg-emerald-50 dark:text-emerald-400 dark:hover:bg-emerald-950/40 whitespace-nowrap shrink-0 cursor-pointer"
                        >
                          Compress
                        </button>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}

            {(unpairedRps.length > 0 || unpairedBps.length > 0) && (
              <section className="space-y-4 border-t border-slate-200 pt-6 dark:border-slate-800">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <h2 className="text-base font-semibold">Unpaired Subfolders</h2>
                    <p className="text-xs text-slate-500 dark:text-slate-400">
                      Select one Resource Pack and one Behavior Pack below to link them into a pair.
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <button
                      type="button"
                      onClick={addAllUnpairedAsSingles}
                      className="inline-flex min-h-[44px] items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold hover:bg-slate-50 dark:border-slate-700 dark:bg-[#161B22] dark:hover:bg-slate-800 whitespace-nowrap shrink-0 cursor-pointer"
                    >
                      <Plus className="h-4 w-4" />
                      Add All as Single {outputExtension}
                    </button>
                    {(stagedRp || stagedBp) && (
                      <button
                        type="button"
                        disabled={!stagedRp || !stagedBp}
                        onClick={() => stagedRp && stagedBp && createManualPair(stagedRp, stagedBp)}
                        className="inline-flex min-h-[44px] items-center gap-2 rounded-lg bg-emerald-700 px-4 py-2 text-sm font-semibold text-white disabled:opacity-40 hover:bg-emerald-800 dark:bg-emerald-500 dark:text-slate-950 cursor-pointer"
                      >
                        <Link2 className="h-4 w-4" />
                        Link Selected Pair
                      </button>
                    )}
                  </div>
                </div>

                <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                  <UnpairedList
                    title={`Resource Packs (${unpairedRps.length})`}
                    items={unpairedRps}
                    selectedId={stagedRp?.id ?? null}
                    onSelect={(item) =>
                      setStagedRp((prev) => (prev?.id === item.id ? null : item))
                    }
                    onAddSingle={addSinglePack}
                  />
                  <UnpairedList
                    title={`Behavior Packs (${unpairedBps.length})`}
                    items={unpairedBps}
                    selectedId={stagedBp?.id ?? null}
                    onSelect={(item) =>
                      setStagedBp((prev) => (prev?.id === item.id ? null : item))
                    }
                    onAddSingle={addSinglePack}
                  />
                </div>
              </section>
            )}
          </div>
        )}

        {activeTab === 'EXPORT' && (
          <div className="space-y-6">
            <div>
              <h1 className="text-xl font-bold tracking-tight sm:text-2xl">
                Compress to .zip &amp; Rename to {outputExtension}
              </h1>
              <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
                Each arranged pair of 2 subfolders is compressed into a standard ZIP archive and
                renamed to <span className="font-mono">{outputExtension}</span>.
              </p>
            </div>

            <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
              <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#161B22]">
                <h2 className="text-sm font-semibold">Output Extension</h2>
                <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                  Defaults to <span className="font-mono">.mcpack</span> after compressing into{' '}
                  <span className="font-mono">.zip</span>.
                </p>
                <div className="mt-3 grid grid-cols-2 gap-2">
                  {(['.mcpack', '.mcaddon'] as OutputExtension[]).map((ext) => (
                    <button
                      key={ext}
                      type="button"
                      onClick={() => setOutputExtension(ext)}
                      className={`min-h-[44px] rounded-lg border font-mono text-sm font-semibold transition-colors cursor-pointer ${
                        outputExtension === ext
                          ? 'border-emerald-600 bg-emerald-50 text-emerald-800 dark:border-emerald-500 dark:bg-emerald-950/40 dark:text-emerald-300'
                          : 'border-slate-200 bg-slate-50 text-slate-600 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-400'
                      }`}
                    >
                      {ext}
                    </button>
                  ))}
                </div>
              </div>

              <div className="rounded-2xl border border-slate-200 bg-white p-5 lg:col-span-2 dark:border-slate-800 dark:bg-[#161B22]">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h2 className="text-sm font-semibold">
                    {readyPairs.length === 0
                      ? 'No packs ready'
                      : `${readyPairs.length} pack${readyPairs.length === 1 ? '' : 's'} ready (${readyPairCount} paired · ${readySingleCount} single) · ${readyTotalFiles} files · ${formatBytes(readyTotalBytes)}`}
                  </h2>
                </div>

                {progress.isRunning && (
                  <div className="mt-4 space-y-2">
                    <div className="flex items-center justify-between text-xs">
                      <span className="font-medium">{progress.currentPairName}</span>
                      <span className="font-mono text-slate-500">
                        {progress.currentPairIndex}/{progress.totalPairs}
                      </span>
                    </div>
                    <div className="h-2 w-full overflow-hidden rounded-full bg-slate-200 dark:bg-slate-800">
                      <div
                        className="h-full bg-emerald-600 transition-all duration-150 dark:bg-emerald-400"
                        style={{width: `${progress.percent}%`}}
                      />
                    </div>
                    <p className="text-xs text-slate-500 dark:text-slate-400">{progress.stage}</p>
                  </div>
                )}

                <button
                  type="button"
                  disabled={readyPairs.length === 0 || progress.isRunning}
                  onClick={() => void compressPairs(readyPairs)}
                  className="mt-4 inline-flex min-h-[48px] w-full items-center justify-center gap-2 rounded-xl bg-emerald-700 px-5 py-3 text-sm font-semibold text-white hover:bg-emerald-800 disabled:cursor-not-allowed disabled:opacity-45 dark:bg-emerald-500 dark:text-slate-950 dark:hover:bg-emerald-400 cursor-pointer"
                >
                  <Archive className="h-4 w-4" />
                  {progress.isRunning
                    ? 'Compressing & Renaming...'
                    : `Compress to .zip & Rename to ${outputExtension}`}
                </button>
              </div>
            </div>

            {exportedPacks.length > 0 && (
              <section className="space-y-3">
                <h2 className="text-base font-semibold">
                  Exported Files ({exportedPacks.length})
                </h2>
                <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
                  {exportedPacks.map((pack) => (
                    <div
                      key={pack.id}
                      className="flex items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#161B22]"
                    >
                      <div className="min-w-0 flex-1">
                        <p className="truncate font-mono text-sm font-semibold">{pack.fileName}</p>
                        <p className="mt-0.5 truncate text-xs text-slate-500 dark:text-slate-400">
                          {pack.resourceFolderName && pack.behaviorFolderName
                            ? `${pack.resourceFolderName} + ${pack.behaviorFolderName}`
                            : pack.resourceFolderName
                              ? `${pack.resourceFolderName} (Single RP)`
                              : `${pack.behaviorFolderName ?? ''} (Single BP)`}{' '}
                          · {formatBytes(pack.sizeBytes)}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => triggerFileDownload(pack.downloadUrl, pack.fileName)}
                        className="inline-flex min-h-[44px] items-center gap-1.5 rounded-lg border border-slate-200 px-3.5 py-2 text-xs font-semibold hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800 whitespace-nowrap shrink-0 cursor-pointer"
                      >
                        <Download className="h-4 w-4" />
                        Download
                      </button>
                    </div>
                  ))}
                </div>
              </section>
            )}
          </div>
        )}
      </main>

      {/* Mobile Bottom Navigation (<= 15% viewport height) */}
      <nav className="fixed bottom-0 left-0 right-0 z-30 grid grid-cols-3 border-t border-slate-200 bg-white/95 backdrop-blur-md md:hidden dark:border-slate-800 dark:bg-[#161B22]/95">
        {(
          [
            {id: 'SOURCES', label: 'Sources', icon: FolderOpen},
            {id: 'ARRANGE', label: 'Arrange', icon: Link2},
            {id: 'EXPORT', label: 'Export', icon: Archive},
          ] as const
        ).map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => setActiveTab(item.id)}
              className={`flex min-h-[56px] flex-col items-center justify-center gap-1 text-[11px] font-medium cursor-pointer ${
                active
                  ? 'text-emerald-700 dark:text-emerald-400'
                  : 'text-slate-500 dark:text-slate-400'
              }`}
            >
              <Icon className="h-5 w-5" />
              <span>{item.label}</span>
            </button>
          );
        })}
      </nav>

      {/* Slot Subfolder Picker Modal */}
      {pickerTarget && (
        <div
          className="fixed inset-0 z-50 flex items-end justify-center bg-black/50 p-0 sm:items-center sm:p-4"
          onClick={() => setPickerTarget(null)}
        >
          <div
            className="w-full max-w-lg rounded-t-2xl bg-white p-5 shadow-xl sm:rounded-2xl dark:bg-[#161B22]"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between gap-3">
              <h3 className="text-base font-semibold">
                Select {pickerTarget.kind === 'RESOURCE' ? 'Resource Pack' : 'Behavior Pack'}
              </h3>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => {
                    assignSubfolder(pickerTarget.pairId, pickerTarget.kind, null);
                    setPickerTarget(null);
                  }}
                  className="min-h-[36px] px-2 text-xs font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white cursor-pointer"
                >
                  Clear Slot
                </button>
                <button
                  type="button"
                  onClick={() => setPickerTarget(null)}
                  className="flex h-9 w-9 items-center justify-center rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                  aria-label="Close"
                >
                  <X className="h-4 w-4" />
                </button>
              </div>
            </div>

            <div className="mt-3 max-h-80 space-y-2 overflow-y-auto pr-1">
              {(pickerTarget.kind === 'RESOURCE'
                ? resourceSubfolders
                : behaviorSubfolders
              ).map((sub) => (
                <button
                  key={sub.id}
                  type="button"
                  onClick={() => {
                    assignSubfolder(pickerTarget.pairId, pickerTarget.kind, sub);
                    setPickerTarget(null);
                  }}
                  className="w-full rounded-xl border border-slate-200 p-3 text-left hover:bg-slate-50 dark:border-slate-800 dark:hover:bg-slate-800/50 cursor-pointer"
                >
                  <p className="truncate text-sm font-semibold">{getDisplayName(sub)}</p>
                  <p className="mt-0.5 truncate font-mono text-xs text-slate-500 dark:text-slate-400">
                    {sub.folderName} · {sub.fileCount} files · {formatBytes(sub.totalBytes)}
                  </p>
                </button>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function FolderSourceCard({
  kind,
  folderName,
  totalCount,
  selectedCount,
  onSelectFolder,
}: {
  kind: PackKind;
  folderName: string | null;
  totalCount: number;
  selectedCount: number;
  onSelectFolder: () => void;
}) {
  const isRp = kind === 'RESOURCE';
  return (
    <div className="flex items-center justify-between gap-4 rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#161B22]">
      <div className="flex min-w-0 items-center gap-3">
        <div
          className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-xl text-sm font-bold ${
            isRp
              ? 'bg-teal-50 text-teal-700 dark:bg-teal-950/60 dark:text-teal-300'
              : 'bg-amber-50 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300'
          }`}
        >
          {isRp ? 'RP' : 'BP'}
        </div>
        <div className="min-w-0">
          <h2 className="text-sm font-semibold">
            {isRp ? 'Resource Packs Folder' : 'Behavior Packs Folder'}
          </h2>
          {folderName ? (
            <p className="mt-0.5 truncate font-mono text-xs text-slate-500 dark:text-slate-400">
              {folderName} · {totalCount} subfolders · {selectedCount} selected
            </p>
          ) : (
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
              No folder selected
            </p>
          )}
        </div>
      </div>

      <button
        type="button"
        onClick={onSelectFolder}
        className="inline-flex min-h-[44px] items-center gap-2 rounded-lg border border-slate-200 px-3.5 py-2 text-sm font-medium hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800 whitespace-nowrap shrink-0 cursor-pointer"
      >
        <FolderOpen className="h-4 w-4" />
        {folderName ? 'Change' : 'Select'}
      </button>
    </div>
  );
}

function PairSlotSelector({
  kind,
  subfolder,
  onClick,
}: {
  kind: PackKind;
  subfolder: PackSubfolder | null;
  onClick: () => void;
}) {
  const isRp = kind === 'RESOURCE';
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex min-h-[52px] w-full items-center gap-3 rounded-xl border border-slate-200 bg-slate-50/70 px-3 py-2 text-left hover:bg-slate-100/80 dark:border-slate-800 dark:bg-slate-900/60 dark:hover:bg-slate-800/70 cursor-pointer"
    >
      <span
        className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-xs font-bold ${
          isRp
            ? 'bg-teal-50 text-teal-700 dark:bg-teal-950/60 dark:text-teal-300'
            : 'bg-amber-50 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300'
        }`}
      >
        {isRp ? 'RP' : 'BP'}
      </span>
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium">
          {subfolder
            ? getDisplayName(subfolder)
            : `Select ${isRp ? 'Resource Pack' : 'Behavior Pack'} subfolder`}
        </p>
        {subfolder && (
          <p className="truncate font-mono text-xs text-slate-500 dark:text-slate-400">
            {subfolder.folderName} · {subfolder.fileCount} files
          </p>
        )}
      </div>
    </button>
  );
}

function UnpairedList({
  title,
  items,
  selectedId,
  onSelect,
  onAddSingle,
}: {
  title: string;
  items: PackSubfolder[];
  selectedId: string | null;
  onSelect: (item: PackSubfolder) => void;
  onAddSingle: (item: PackSubfolder) => void;
}) {
  return (
    <div className="space-y-2">
      <h3 className="text-xs font-semibold text-slate-500 dark:text-slate-400">{title}</h3>
      {items.length === 0 ? (
        <p className="rounded-xl border border-dashed border-slate-200 p-4 text-xs text-slate-500 dark:border-slate-800 dark:text-slate-400">
          All selected subfolders are arranged.
        </p>
      ) : (
        <div className="space-y-2">
          {items.map((item) => {
            const active = item.id === selectedId;
            return (
              <div
                key={item.id}
                className={`flex min-h-[52px] w-full items-center justify-between gap-2 rounded-xl border p-2.5 transition-colors ${
                  active
                    ? 'border-emerald-600 bg-emerald-50 dark:border-emerald-500 dark:bg-emerald-950/30'
                    : 'border-slate-200 bg-white dark:border-slate-800 dark:bg-[#161B22]'
                }`}
              >
                <button
                  type="button"
                  onClick={() => onSelect(item)}
                  className="flex min-w-0 flex-1 items-center gap-2 text-left cursor-pointer"
                >
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium">{getDisplayName(item)}</p>
                    <p className="truncate font-mono text-xs text-slate-500 dark:text-slate-400">
                      {item.folderName} · {item.fileCount} files
                    </p>
                  </div>
                  {active && (
                    <Check className="h-4 w-4 shrink-0 text-emerald-700 dark:text-emerald-400" />
                  )}
                </button>
                <button
                  type="button"
                  onClick={() => onAddSingle(item)}
                  className="min-h-[36px] shrink-0 rounded-lg border border-slate-200 px-2.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-50 dark:border-slate-700 dark:text-emerald-400 dark:hover:bg-emerald-950/40 cursor-pointer"
                >
                  + Single
                </button>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

import {AddonPair, PackSubfolder} from '../types';
import {getDisplayName} from './manifest';

const PACK_TAG_REGEX =
  /(?:^|[\s._\-[\](]+)(?:resource[\s._-]*packs?|behavior[\s._-]*packs?|behaviour[\s._-]*packs?|resources?|behaviors?|behaviours?|res|beh|rp|bp|r|b)(?:$|[\s._\-\])]+)/gi;
const VERSION_TOKEN_REGEX = /\bv?\d+(?:\.\d+){1,3}\b/gi;
const NON_ALNUM_REGEX = /[^a-z0-9]+/g;

export function normalizePackName(raw: string): string {
  let cleaned = ` ${raw} `;
  cleaned = cleaned.replace(PACK_TAG_REGEX, ' ').replace(PACK_TAG_REGEX, ' ');
  cleaned = cleaned.replace(VERSION_TOKEN_REGEX, ' ');
  return cleaned.toLowerCase().replace(NON_ALNUM_REGEX, ' ').trim();
}

export function deriveOutputName(
  rp: PackSubfolder | null,
  bp: PackSubfolder | null,
): string {
  const candidate = rp ? getDisplayName(rp) : bp ? getDisplayName(bp) : 'MinecraftAddon';
  const stripped = candidate
    .replace(
      /[\s._-]*\[?(?:rp|bp|res|beh|resource[\s._-]*pack|behavior[\s._-]*pack|behaviour[\s._-]*pack|r|b)\]?$/i,
      '',
    )
    .replace(/^\[?(?:rp|bp|res|beh|r|b)\]?[\s._-]+/i, '')
    .trim()
    .replace(/^[_-\s]+|[_-\s]+$/g, '');
  return stripped || candidate || 'MinecraftAddon';
}

function levenshtein(a: string, b: string): number {
  if (a === b) return 0;
  if (!a.length) return b.length;
  if (!b.length) return a.length;

  let prev = Array.from({length: b.length + 1}, (_, i) => i);
  let curr = new Array<number>(b.length + 1).fill(0);

  for (let i = 0; i < a.length; i++) {
    curr[0] = i + 1;
    for (let j = 0; j < b.length; j++) {
      const cost = a[i] === b[j] ? 0 : 1;
      curr[j + 1] = Math.min(curr[j] + 1, prev[j + 1] + 1, prev[j] + cost);
    }
    const tmp = prev;
    prev = curr;
    curr = tmp;
  }
  return prev[b.length];
}

function stringSimilarity(a: string, b: string): number {
  if (a === b) return 1;
  if (!a || !b) return 0;

  const tokensA = new Set(a.split(' ').filter(Boolean));
  const tokensB = new Set(b.split(' ').filter(Boolean));
  const union = new Set([...tokensA, ...tokensB]);
  let intersection = 0;
  for (const token of tokensA) {
    if (tokensB.has(token)) intersection++;
  }
  const jaccard = union.size === 0 ? 0 : intersection / union.size;

  const compactA = a.replace(/\s+/g, '');
  const compactB = b.replace(/\s+/g, '');
  const maxLen = Math.max(compactA.length, compactB.length);
  const editSim = maxLen === 0 ? 0 : 1 - levenshtein(compactA, compactB) / maxLen;

  return Math.max(jaccard, editSim);
}

function computeSimilarity(rp: PackSubfolder, bp: PackSubfolder): number {
  const rpKeys = [rp.folderName, getDisplayName(rp)].map(normalizePackName).filter(Boolean);
  const bpKeys = [bp.folderName, getDisplayName(bp)].map(normalizePackName).filter(Boolean);
  let best = 0;
  for (const rk of rpKeys) {
    for (const bk of bpKeys) {
      best = Math.max(best, stringSimilarity(rk, bk));
    }
  }
  return best;
}

export function autoMatchPairs(
  resourcePacks: PackSubfolder[],
  behaviorPacks: PackSubfolder[],
  includeSingles = true,
): AddonPair[] {
  const selectedRps = resourcePacks.filter((p) => p.isSelected);
  const selectedBps = behaviorPacks.filter((p) => p.isSelected);
  if (!selectedRps.length && !selectedBps.length) return [];

  const usedRpIds = new Set<string>();
  const usedBpIds = new Set<string>();
  const pairs: AddonPair[] = [];

  // Pass 1: Manifest dependency UUID cross-reference
  for (const bp of selectedBps) {
    if (usedBpIds.has(bp.id)) continue;
    const bpDeps = bp.manifest?.dependencyUuids ?? [];
    const bpUuid = bp.manifest?.uuid;

    const matchingRp = selectedRps.find((rp) => {
      if (usedRpIds.has(rp.id)) return false;
      const rpUuid = rp.manifest?.uuid;
      const rpDeps = rp.manifest?.dependencyUuids ?? [];
      return (rpUuid && bpDeps.includes(rpUuid)) || (bpUuid && rpDeps.includes(bpUuid));
    });

    if (matchingRp) {
      usedRpIds.add(matchingRp.id);
      usedBpIds.add(bp.id);
      pairs.push({
        id: crypto.randomUUID(),
        outputName: deriveOutputName(matchingRp, bp),
        resourcePack: matchingRp,
        behaviorPack: bp,
        matchReason: 'MANIFEST_UUID',
        isEnabled: true,
      });
    }
  }

  // Pass 2: Normalized name similarity
  const candidates: Array<{rp: PackSubfolder; bp: PackSubfolder; score: number}> = [];
  for (const rp of selectedRps) {
    if (usedRpIds.has(rp.id)) continue;
    for (const bp of selectedBps) {
      if (usedBpIds.has(bp.id)) continue;
      const score = computeSimilarity(rp, bp);
      if (score >= 0.6) {
        candidates.push({rp, bp, score});
      }
    }
  }

  candidates.sort((a, b) => b.score - a.score);
  for (const c of candidates) {
    if (usedRpIds.has(c.rp.id) || usedBpIds.has(c.bp.id)) continue;
    usedRpIds.add(c.rp.id);
    usedBpIds.add(c.bp.id);
    pairs.push({
      id: crypto.randomUUID(),
      outputName: deriveOutputName(c.rp, c.bp),
      resourcePack: c.rp,
      behaviorPack: c.bp,
      matchReason: 'NAME_SIMILARITY',
      isEnabled: true,
    });
  }

  // Pass 3: Standalone single subfolders without a pair
  if (includeSingles) {
    for (const rp of selectedRps) {
      if (usedRpIds.has(rp.id)) continue;
      pairs.push({
        id: crypto.randomUUID(),
        outputName: deriveOutputName(rp, null),
        resourcePack: rp,
        behaviorPack: null,
        matchReason: 'SINGLE_PACK',
        isEnabled: true,
      });
    }
    for (const bp of selectedBps) {
      if (usedBpIds.has(bp.id)) continue;
      pairs.push({
        id: crypto.randomUUID(),
        outputName: deriveOutputName(null, bp),
        resourcePack: null,
        behaviorPack: bp,
        matchReason: 'SINGLE_PACK',
        isEnabled: true,
      });
    }
  }

  return pairs;
}

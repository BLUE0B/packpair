import {PackManifestInfo} from '../types';

const COLOR_CODE_REGEX = /§[0-9a-zA-Z]/g;

export function stripMinecraftCodes(text: string): string {
  return text.replace(COLOR_CODE_REGEX, '').trim();
}

export function stripJsonComments(input: string): string {
  let out = '';
  let inString = false;
  let escaped = false;
  let inSingleLine = false;
  let inMultiLine = false;

  for (let i = 0; i < input.length; i++) {
    const c = input[i];
    const next = i + 1 < input.length ? input[i + 1] : '';

    if (inSingleLine) {
      if (c === '\n' || c === '\r') {
        inSingleLine = false;
        out += c;
      }
      continue;
    }

    if (inMultiLine) {
      if (c === '*' && next === '/') {
        inMultiLine = false;
        i++;
      }
      continue;
    }

    if (inString) {
      out += c;
      if (escaped) {
        escaped = false;
      } else if (c === '\\') {
        escaped = true;
      } else if (c === '"') {
        inString = false;
      }
      continue;
    }

    if (c === '"') {
      inString = true;
      out += c;
    } else if (c === '/' && next === '/') {
      inSingleLine = true;
      i++;
    } else if (c === '/' && next === '*') {
      inMultiLine = true;
      i++;
    } else {
      out += c;
    }
  }

  return out;
}

export function parseManifestJson(rawJson: string): PackManifestInfo | null {
  const sanitized = stripJsonComments(rawJson).trim();
  if (!sanitized) return null;

  try {
    const root = JSON.parse(sanitized) as {
      header?: {
        name?: unknown;
        description?: unknown;
        uuid?: unknown;
        version?: unknown;
      };
      modules?: Array<{type?: unknown}>;
      dependencies?: Array<{uuid?: unknown}>;
    };

    const header = root.header;
    const rawName = typeof header?.name === 'string' ? stripMinecraftCodes(header.name) : undefined;
    const rawDesc =
      typeof header?.description === 'string'
        ? stripMinecraftCodes(header.description)
        : undefined;
    const uuid =
      typeof header?.uuid === 'string' && header.uuid.trim()
        ? header.uuid.trim().toLowerCase()
        : undefined;

    let version: string | undefined;
    if (Array.isArray(header?.version)) {
      version = header.version.map((n) => Number(n) || 0).join('.');
    } else if (typeof header?.version === 'string' && header.version.trim()) {
      version = header.version.trim();
    }

    const moduleTypes = Array.isArray(root.modules)
      ? root.modules
          .map((m) => (typeof m?.type === 'string' ? m.type.trim().toLowerCase() : ''))
          .filter(Boolean)
      : [];

    const dependencyUuids = Array.isArray(root.dependencies)
      ? root.dependencies
          .map((d) => (typeof d?.uuid === 'string' ? d.uuid.trim().toLowerCase() : ''))
          .filter(Boolean)
      : [];

    return {
      name: rawName || undefined,
      description: rawDesc || undefined,
      uuid,
      version,
      dependencyUuids,
      moduleTypes,
    };
  } catch {
    return null;
  }
}

export function getDisplayName(subfolder: {
  folderName: string;
  manifest: PackManifestInfo | null;
}): string {
  const manifestName = subfolder.manifest?.name?.trim();
  if (
    manifestName &&
    manifestName.toLowerCase() !== 'pack.name' &&
    !manifestName.startsWith('resourcePack.') &&
    !manifestName.startsWith('behaviorPack.')
  ) {
    return manifestName;
  }
  return subfolder.folderName;
}

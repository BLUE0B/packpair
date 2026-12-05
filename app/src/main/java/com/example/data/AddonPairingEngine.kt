package com.example.data

import com.example.model.AddonPair
import com.example.model.MatchReason
import com.example.model.PackSubfolder
import java.util.UUID
import kotlin.math.max

object AddonPairingEngine {
  private val packTagRegex =
    Regex(
      """(?i)(?:^|[\s._\-\[\(]+)(?:resource[\s._\-]*packs?|behavior[\s._\-]*packs?|behaviour[\s._\-]*packs?|resources?|behaviors?|behaviours?|res|beh|rp|bp|r|b)(?:$|[\s._\-\]\)]+)"""
    )
  private val versionTokenRegex = Regex("""(?i)\bv?\d+(?:\.\d+){1,3}\b""")
  private val nonAlphaNumRegex = Regex("""[^a-z0-9]+""")

  fun autoMatchPairs(
    resourcePacks: List<PackSubfolder>,
    behaviorPacks: List<PackSubfolder>,
    includeSingles: Boolean = true,
  ): List<AddonPair> {
    val selectedRps = resourcePacks.filter { it.isSelected }
    val selectedBps = behaviorPacks.filter { it.isSelected }
    if (selectedRps.isEmpty() && selectedBps.isEmpty()) return emptyList()

    val usedRpIds = mutableSetOf<String>()
    val usedBpIds = mutableSetOf<String>()
    val pairs = mutableListOf<AddonPair>()

    // Pass 1: Exact manifest.json dependency UUID cross-reference
    for (bp in selectedBps) {
      if (bp.id in usedBpIds) continue
      val bpDeps = bp.manifest?.dependencyUuids.orEmpty()
      val bpUuid = bp.manifest?.uuid

      val matchingRp =
        selectedRps.firstOrNull { rp ->
          if (rp.id in usedRpIds) return@firstOrNull false
          val rpUuid = rp.manifest?.uuid
          val rpDeps = rp.manifest?.dependencyUuids.orEmpty()
          (rpUuid != null && rpUuid in bpDeps) || (bpUuid != null && bpUuid in rpDeps)
        }

      if (matchingRp != null) {
        usedRpIds.add(matchingRp.id)
        usedBpIds.add(bp.id)
        pairs.add(
          AddonPair(
            id = UUID.randomUUID().toString(),
            outputName = deriveOutputName(matchingRp, bp),
            resourcePack = matchingRp,
            behaviorPack = bp,
            matchReason = MatchReason.MANIFEST_UUID,
          )
        )
      }
    }

    // Pass 2: Normalized folder & manifest name similarity
    data class Candidate(val rp: PackSubfolder, val bp: PackSubfolder, val score: Double)
    val candidates = mutableListOf<Candidate>()

    for (rp in selectedRps) {
      if (rp.id in usedRpIds) continue
      for (bp in selectedBps) {
        if (bp.id in usedBpIds) continue
        val score = computeSimilarity(rp, bp)
        if (score >= 0.60) {
          candidates.add(Candidate(rp, bp, score))
        }
      }
    }

    for (candidate in candidates.sortedByDescending { it.score }) {
      if (candidate.rp.id in usedRpIds || candidate.bp.id in usedBpIds) continue
      usedRpIds.add(candidate.rp.id)
      usedBpIds.add(candidate.bp.id)
      pairs.add(
        AddonPair(
          id = UUID.randomUUID().toString(),
          outputName = deriveOutputName(candidate.rp, candidate.bp),
          resourcePack = candidate.rp,
          behaviorPack = candidate.bp,
          matchReason = MatchReason.NAME_SIMILARITY,
        )
      )
    }

    // Pass 3: Standalone single subfolders without a pair
    if (includeSingles) {
      for (rp in selectedRps) {
        if (rp.id in usedRpIds) continue
        pairs.add(
          AddonPair(
            id = UUID.randomUUID().toString(),
            outputName = deriveOutputName(rp, null),
            resourcePack = rp,
            behaviorPack = null,
            matchReason = MatchReason.SINGLE_PACK,
          )
        )
      }
      for (bp in selectedBps) {
        if (bp.id in usedBpIds) continue
        pairs.add(
          AddonPair(
            id = UUID.randomUUID().toString(),
            outputName = deriveOutputName(null, bp),
            resourcePack = null,
            behaviorPack = bp,
            matchReason = MatchReason.SINGLE_PACK,
          )
        )
      }
    }

    return pairs
  }

  fun deriveOutputName(rp: PackSubfolder?, bp: PackSubfolder?): String {
    val rawCandidate = rp?.displayName ?: bp?.displayName ?: "MinecraftAddon"
    val stripped =
      rawCandidate
        .replace(Regex("""(?i)[\s._\-]*\[?(?:rp|bp|res|beh|resource[\s._\-]*pack|behavior[\s._\-]*pack|behaviour[\s._\-]*pack|r|b)\]?$"""), "")
        .replace(Regex("""(?i)^\[?(?:rp|bp|res|beh|r|b)\]?[\s._\-]+"""), "")
        .trim()
        .trim('_', '-', ' ')
    return stripped.ifBlank { rawCandidate.ifBlank { "MinecraftAddon" } }
  }

  internal fun normalizePackName(raw: String): String {
    var cleaned = " $raw "
    // Apply twice in case of adjacent markers like "[RP] MyAddon v1.2"
    repeat(2) { cleaned = packTagRegex.replace(cleaned, " ") }
    cleaned = versionTokenRegex.replace(cleaned, " ")
    return nonAlphaNumRegex.replace(cleaned.lowercase(), " ").trim()
  }

  internal fun computeSimilarity(rp: PackSubfolder, bp: PackSubfolder): Double {
    val rpKeys = listOf(rp.folderName, rp.displayName).map(::normalizePackName).filter { it.isNotBlank() }
    val bpKeys = listOf(bp.folderName, bp.displayName).map(::normalizePackName).filter { it.isNotBlank() }
    var best = 0.0
    for (rKey in rpKeys) {
      for (bKey in bpKeys) {
        best = max(best, stringSimilarity(rKey, bKey))
      }
    }
    return best
  }

  private fun stringSimilarity(a: String, b: String): Double {
    if (a == b) return 1.0
    if (a.isEmpty() || b.isEmpty()) return 0.0

    val tokensA = a.split(' ').filter { it.isNotBlank() }.toSet()
    val tokensB = b.split(' ').filter { it.isNotBlank() }.toSet()
    val unionSize = (tokensA union tokensB).size
    val tokenJaccard =
      if (unionSize == 0) 0.0 else (tokensA intersect tokensB).size.toDouble() / unionSize

    val compactA = a.replace(" ", "")
    val compactB = b.replace(" ", "")
    val maxLen = max(compactA.length, compactB.length)
    val editSim =
      if (maxLen == 0) 0.0 else 1.0 - (levenshtein(compactA, compactB).toDouble() / maxLen)

    return max(tokenJaccard, editSim)
  }

  private fun levenshtein(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)

    for (i in a.indices) {
      curr[0] = i + 1
      for (j in b.indices) {
        val cost = if (a[i] == b[j]) 0 else 1
        curr[j + 1] = minOf(curr[j] + 1, prev[j + 1] + 1, prev[j] + cost)
      }
      val temp = prev
      prev = curr
      curr = temp
    }
    return prev[b.length]
  }
}

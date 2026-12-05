package com.example

import com.example.data.AddonPairingEngine
import com.example.data.ManifestParser
import com.example.data.SafStorageRepository
import com.example.model.MatchReason
import com.example.model.PackKind
import com.example.model.PackManifestInfo
import com.example.model.PackSubfolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PackPairUnitTest {

  @Test
  fun `manifest parser extracts uuid dependencies and strips color codes`() {
    val json =
      """
      {
        // Header comment
        "format_version": 2,
        "header": {
          "name": "§aDragon §lMounts",
          "description": "§7Custom dragons",
          "uuid": "11111111-2222-3333-4444-555555555555",
          "version": [1, 2, 0]
        },
        "modules": [
          { "type": "data", "uuid": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", "version": [1, 0, 0] }
        ],
        "dependencies": [
          { "uuid": "99999999-8888-7777-6666-555555555555", "version": [1, 2, 0] }
        ]
      }
      """
        .trimIndent()

    val info = ManifestParser.parse(json)
    assertNotNull(info)
    assertEquals("Dragon Mounts", info!!.name)
    assertEquals("11111111-2222-3333-4444-555555555555", info.uuid)
    assertEquals("1.2.0", info.version)
    assertEquals(listOf("99999999-8888-7777-6666-555555555555"), info.dependencyUuids)
    assertEquals(listOf("data"), info.moduleTypes)
  }

  @Test
  fun `autoMatchPairs links packs by manifest dependency uuid first then folder name`() {
    val rpUuidMatch =
      PackSubfolder(
        id = "rp1",
        folderName = "CustomName_Res",
        treeUriString = "content://tree/rp",
        documentId = "rp1",
        kind = PackKind.RESOURCE,
        manifest =
          PackManifestInfo(
            name = "Solar Shaders",
            uuid = "aaaa-1111",
          ),
      )
    val bpUuidMatch =
      PackSubfolder(
        id = "bp1",
        folderName = "CompletelyDifferentFolderName",
        treeUriString = "content://tree/bp",
        documentId = "bp1",
        kind = PackKind.BEHAVIOR,
        manifest =
          PackManifestInfo(
            name = "Solar Mechanics",
            uuid = "bbbb-2222",
            dependencyUuids = listOf("aaaa-1111"),
          ),
      )

    val rpNameMatch =
      PackSubfolder(
        id = "rp2",
        folderName = "BetterTrees_RP",
        treeUriString = "content://tree/rp",
        documentId = "rp2",
        kind = PackKind.RESOURCE,
      )
    val bpNameMatch =
      PackSubfolder(
        id = "bp2",
        folderName = "BetterTrees_BP",
        treeUriString = "content://tree/bp",
        documentId = "bp2",
        kind = PackKind.BEHAVIOR,
      )

    val pairs =
      AddonPairingEngine.autoMatchPairs(
        resourcePacks = listOf(rpUuidMatch, rpNameMatch),
        behaviorPacks = listOf(bpUuidMatch, bpNameMatch),
      )

    assertEquals(2, pairs.size)

    val uuidPair = pairs.first { it.matchReason == MatchReason.MANIFEST_UUID }
    assertEquals("rp1", uuidPair.resourcePack?.id)
    assertEquals("bp1", uuidPair.behaviorPack?.id)

    val namePair = pairs.first { it.matchReason == MatchReason.NAME_SIMILARITY }
    assertEquals("rp2", namePair.resourcePack?.id)
    assertEquals("bp2", namePair.behaviorPack?.id)
    assertEquals("BetterTrees", namePair.outputName)
  }

  @Test
  fun `autoMatchPairs ignores unselected subfolders`() {
    val rp =
      PackSubfolder(
        id = "rp1",
        folderName = "Magic_RP",
        treeUriString = "content://tree/rp",
        documentId = "rp1",
        kind = PackKind.RESOURCE,
        isSelected = false,
      )
    val bp =
      PackSubfolder(
        id = "bp1",
        folderName = "Magic_BP",
        treeUriString = "content://tree/bp",
        documentId = "bp1",
        kind = PackKind.BEHAVIOR,
        isSelected = true,
      )

    val pairs = AddonPairingEngine.autoMatchPairs(listOf(rp), listOf(bp))
    assertEquals(1, pairs.size)
    assertEquals(MatchReason.SINGLE_PACK, pairs[0].matchReason)
    assertEquals("bp1", pairs[0].behaviorPack?.id)
  }

  @Test
  fun `autoMatchPairs emits standalone single packs for leftover subfolders when includeSingles is true`() {
    val rpOnly =
      PackSubfolder(
        id = "rp_solo",
        folderName = "VanillaTweaks_RP",
        treeUriString = "content://tree/rp",
        documentId = "rp_solo",
        kind = PackKind.RESOURCE,
      )
    val bpOnly =
      PackSubfolder(
        id = "bp_solo",
        folderName = "OnePlayerSleep_BP",
        treeUriString = "content://tree/bp",
        documentId = "bp_solo",
        kind = PackKind.BEHAVIOR,
      )

    val withSingles = AddonPairingEngine.autoMatchPairs(listOf(rpOnly), listOf(bpOnly), includeSingles = true)
    assertEquals(2, withSingles.size)
    assertTrue(withSingles.all { it.matchReason == MatchReason.SINGLE_PACK })
    assertEquals("VanillaTweaks", withSingles[0].outputName)
    assertEquals("OnePlayerSleep", withSingles[1].outputName)

    val withoutSingles = AddonPairingEngine.autoMatchPairs(listOf(rpOnly), listOf(bpOnly), includeSingles = false)
    assertTrue(withoutSingles.isEmpty())
  }

  @Test
  fun `sanitizeFileName removes illegal filesystem characters`() {
    assertEquals("Dragon_Mounts_v1", SafStorageRepository.sanitizeFileName("  Dragon/Mounts:v1  "))
    assertEquals("MinecraftAddon", SafStorageRepository.sanitizeFileName("..."))
  }
}

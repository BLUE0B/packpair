package com.example.data

import com.example.model.PackManifestInfo
import org.json.JSONArray
import org.json.JSONObject

object ManifestParser {
  private val colorCodeRegex = Regex("§[0-9a-zA-Z]")

  fun parse(rawJson: String): PackManifestInfo? {
    val sanitized = stripJsonComments(rawJson).trim()
    if (sanitized.isEmpty()) return null

    return try {
      val root = JSONObject(sanitized)
      val header = root.optJSONObject("header")
      val name = header?.optString("name")?.takeIf { it.isNotBlank() }?.let(::stripMinecraftCodes)
      val description =
        header?.optString("description")?.takeIf { it.isNotBlank() }?.let(::stripMinecraftCodes)
      val uuid = header?.optString("uuid")?.takeIf { it.isNotBlank() }?.lowercase()
      val version = parseVersion(header?.opt("version"))

      val moduleTypes = buildList {
        val modules = root.optJSONArray("modules")
        if (modules != null) {
          for (i in 0 until modules.length()) {
            val module = modules.optJSONObject(i) ?: continue
            val type = module.optString("type").trim()
            if (type.isNotEmpty()) add(type.lowercase())
          }
        }
      }

      val dependencyUuids = buildList {
        val deps = root.optJSONArray("dependencies")
        if (deps != null) {
          for (i in 0 until deps.length()) {
            val dep = deps.optJSONObject(i) ?: continue
            val depUuid = dep.optString("uuid").trim().lowercase()
            if (depUuid.isNotEmpty()) add(depUuid)
          }
        }
      }

      PackManifestInfo(
        name = name,
        description = description,
        uuid = uuid,
        version = version,
        dependencyUuids = dependencyUuids,
        moduleTypes = moduleTypes,
      )
    } catch (_: Exception) {
      null
    }
  }

  fun stripMinecraftCodes(text: String): String {
    return colorCodeRegex.replace(text, "").trim()
  }

  private fun parseVersion(rawVersion: Any?): String? {
    return when (rawVersion) {
      is JSONArray -> {
        val parts = (0 until rawVersion.length()).map { rawVersion.optInt(it, 0) }
        if (parts.isEmpty()) null else parts.joinToString(".")
      }
      is String -> rawVersion.trim().takeIf { it.isNotEmpty() }
      else -> null
    }
  }

  internal fun stripJsonComments(input: String): String {
    val sb = StringBuilder(input.length)
    var inString = false
    var escaped = false
    var inSingleLineComment = false
    var inMultiLineComment = false
    var i = 0

    while (i < input.length) {
      val c = input[i]
      val next = if (i + 1 < input.length) input[i + 1] else '\u0000'

      if (inSingleLineComment) {
        if (c == '\n' || c == '\r') {
          inSingleLineComment = false
          sb.append(c)
        }
        i++
        continue
      }

      if (inMultiLineComment) {
        if (c == '*' && next == '/') {
          inMultiLineComment = false
          i += 2
        } else {
          i++
        }
        continue
      }

      if (inString) {
        sb.append(c)
        if (escaped) {
          escaped = false
        } else if (c == '\\') {
          escaped = true
        } else if (c == '"') {
          inString = false
        }
        i++
        continue
      }

      if (c == '"') {
        inString = true
        sb.append(c)
        i++
      } else if (c == '/' && next == '/') {
        inSingleLineComment = true
        i += 2
      } else if (c == '/' && next == '*') {
        inMultiLineComment = true
        i += 2
      } else {
        sb.append(c)
        i++
      }
    }
    return sb.toString()
  }
}

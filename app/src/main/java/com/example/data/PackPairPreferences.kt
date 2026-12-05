package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.OutputExtension

class PackPairPreferences(context: Context) {
  private val prefs = context.getSharedPreferences("packpair_prefs", Context.MODE_PRIVATE)

  var resourceFolderUri: Uri?
    get() = prefs.getString(KEY_RESOURCE_URI, null)?.let(Uri::parse)
    set(value) {
      prefs.edit().putString(KEY_RESOURCE_URI, value?.toString()).apply()
    }

  var behaviorFolderUri: Uri?
    get() = prefs.getString(KEY_BEHAVIOR_URI, null)?.let(Uri::parse)
    set(value) {
      prefs.edit().putString(KEY_BEHAVIOR_URI, value?.toString()).apply()
    }

  var outputFolderUri: Uri?
    get() = prefs.getString(KEY_OUTPUT_URI, null)?.let(Uri::parse)
    set(value) {
      prefs.edit().putString(KEY_OUTPUT_URI, value?.toString()).apply()
    }

  var outputExtension: OutputExtension
    get() {
      val stored = prefs.getString(KEY_EXTENSION, OutputExtension.MCPACK.name)
      return OutputExtension.entries.firstOrNull { it.name == stored } ?: OutputExtension.MCPACK
    }
    set(value) {
      prefs.edit().putString(KEY_EXTENSION, value.name).apply()
    }

  companion object {
    private const val KEY_RESOURCE_URI = "resource_folder_uri"
    private const val KEY_BEHAVIOR_URI = "behavior_folder_uri"
    private const val KEY_OUTPUT_URI = "output_folder_uri"
    private const val KEY_EXTENSION = "output_extension"
  }
}

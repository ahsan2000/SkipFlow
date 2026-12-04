package com.ahsan.skipflow

object SkipPolicy {
 const val YOUTUBE = "com.google.android.youtube"
 const val MUSIC = "com.google.android.apps.youtube.music"
 // Fullscreen, inline/tablet ("modern") and miniplayer skip controls.
 private val ids = setOf(
  "skip_ad_button", "skip_ad_button_text", "skip_ad_button_container", "skip_ad_button_container_wrapper",
  "skip_ad_button_icon", "skip_ad_text", "skip_ad_icon", "ad_skip_button", "ad_skip_button_text",
  "modern_skip_ad_button", "modern_skip_ad_button_container", "modern_skip_ad_text", "modern_skip_ad_icon",
  "modern_miniplayer_skip_ad_button", "modern_miniplayer_icon_only_skip_ad_button"
 )
 private val labels = setOf("skip ad", "skip ads", "skip advertisement", "skip advertisements", "skip this ad", "اشتہار چھوڑیں", "اشتہارات چھوڑیں")
 /** Short labels used by the newer player. Accepted only inside the player during a detected ad. */
 private val shortLabels = setOf("skip", "چھوڑیں")
 private val trailing = Regex("[\\s›»>▶►⏭→.!]+$")
 private val spaces = Regex("\\s+")
 fun supports(pkg: String) = pkg == YOUTUBE || pkg == MUSIC
 internal fun normalize(value: String) = value.trim().lowercase().replace(spaces, " ").replace(trailing, "")
 fun matches(pkg: String, id: String?, text: String?, description: String?): Boolean {
  if (!supports(pkg)) return false
  // "Skip in 5" is a countdown preview, not an available control.
  if (listOfNotNull(text, description).any { value -> value.any { it.isDigit() } }) return false
  if (id?.substringBefore(":id/") == pkg && id.substringAfter(":id/", "") in ids) return true
  return listOfNotNull(text, description).any { normalize(it) in labels }
 }
 /** A bare "Skip" button; the caller must confirm it is inside the player during an ad. */
 fun matchesShort(pkg: String, text: String?, description: String?): Boolean =
  supports(pkg) && listOfNotNull(text, description).any { normalize(it) in shortLabels }
}

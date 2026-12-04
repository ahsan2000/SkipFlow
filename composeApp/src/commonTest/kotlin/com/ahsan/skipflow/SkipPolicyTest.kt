package com.ahsan.skipflow
import kotlin.test.*
class SkipPolicyTest {
 @Test fun matchesAdControlsOnly() {
  assertTrue(SkipPolicy.matches(SkipPolicy.YOUTUBE, null, "Skip ad", null))
  assertTrue(SkipPolicy.matches(SkipPolicy.MUSIC, null, null, "Skip ads"))
  assertTrue(SkipPolicy.matches(SkipPolicy.YOUTUBE, SkipPolicy.YOUTUBE+":id/skip_ad_button", null, null))
  for (label in listOf("Skip", "Next", "Skip ad in 5", "Skip trial", "Learn more")) assertFalse(SkipPolicy.matches(SkipPolicy.YOUTUBE, null, label, null))
  assertFalse(SkipPolicy.matches("com.other.app", null, "Skip ad", null))
  assertFalse(SkipPolicy.matches(SkipPolicy.YOUTUBE, "com.other.app:id/skip_ad_button", null, null))
 }
 @Test fun matchesModernAndMiniplayerControls() {
  val yt = SkipPolicy.YOUTUBE
  for (id in listOf("modern_skip_ad_button", "modern_skip_ad_text", "modern_miniplayer_skip_ad_button", "modern_miniplayer_icon_only_skip_ad_button"))
   assertTrue(SkipPolicy.matches(yt, "$yt:id/$id", null, null), id)
  assertTrue(SkipPolicy.matches(yt, null, "Skip ad ›", null))
  assertTrue(SkipPolicy.matches(yt, null, null, "  Skip  Ads "))
  // A countdown that reuses a skip id is not yet clickable.
  assertFalse(SkipPolicy.matches(yt, "$yt:id/modern_skip_ad_text", "Skip in 5", null))
  assertFalse(SkipPolicy.matches(yt, "$yt:id/skip_button", null, null))
 }
 @Test fun shortSkipNeedsCaller() {
  assertTrue(SkipPolicy.matchesShort(SkipPolicy.YOUTUBE, "Skip", null))
  assertTrue(SkipPolicy.matchesShort(SkipPolicy.MUSIC, null, "Skip ›"))
  assertFalse(SkipPolicy.matchesShort(SkipPolicy.YOUTUBE, "Skip Shorts", null))
  assertFalse(SkipPolicy.matchesShort("com.other.app", "Skip", null))
 }
 @Test fun detectsModernAdBadges() {
  val yt = SkipPolicy.YOUTUBE
  for (label in listOf("Ad · 0:15", "Ad · 1 of 2 · 0:30", "Sponsored · 0:05", "Ad•0:07")) assertTrue(AdSignals.isPlayerBadge(yt, null, label, null), label)
  for (label in listOf("Ad - How to cook", "Ads explained", "Adele · Hello", "Sponsored by NordVPN")) assertFalse(AdSignals.isPlayerBadge(yt, null, label, null), label)
  assertTrue(AdSignals.isStrongAd(yt, "$yt:id/modern_miniplayer_ad_badge", null, null))
  assertTrue(AdSignals.isStrongAd(yt, null, "Skip in 5", null))
  assertTrue(AdSignals.isPlayer(yt, "$yt:id/inline_player_container"))
 }
}

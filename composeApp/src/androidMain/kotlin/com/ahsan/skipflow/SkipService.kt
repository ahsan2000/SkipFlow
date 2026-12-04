package com.ahsan.skipflow

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

class SkipService : AccessibilityService() {
    private val watchedKeys = setOf("enabled","lower_ad_volume","floating_controls","skip_animation",SkipPolicy.YOUTUBE,SkipPolicy.MUSIC)
    private val handler = Handler(Looper.getMainLooper())
    private var lastClick = -2000L
    private var lastScan = 0L
    private var lastReadable = 0L
    private lateinit var volume: AdVolumeController
    private lateinit var floating: OverlayHost
    private lateinit var prefs: SharedPreferences
    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key in watchedKeys) handler.post {
            if (::floating.isInitialized) floating.refresh()
            if (key == "skip_animation" && !prefs.getBoolean("skip_animation",true)) floating.clearCelebration()
            inspect()
        }
        if (key == "animation_preview") handler.post {
            if (::floating.isInitialized && screenAvailable()) floating.showCelebration(prefs.getInt("count",0),preview=true)
        }
    }
    private val scan = object : Runnable {
        // Events from YouTube wake the service instantly; the timer is only a fallback.
        override fun run() { inspect(); handler.postDelayed(this,if (playerSeen) 650 else 1500) }
    }
    private val eventScan = Runnable { eventPending = false; inspect() }
    private var eventPending = false
    private var playerSeen = false
    private var floatingShown: Boolean? = null
    private lateinit var power: PowerManager
    private lateinit var keyguard: KeyguardManager
    override fun onServiceConnected() {
        prefs = getSharedPreferences("skipflow",Context.MODE_PRIVATE)
        power = getSystemService(POWER_SERVICE) as PowerManager
        keyguard = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        if (::floating.isInitialized) floating.close()
        floating = OverlayHost(this,prefs)
        floatingShown = null
        volume = AdVolumeController(this,prefs)
        volume.recover()
        prefs.unregisterOnSharedPreferenceChangeListener(settingsListener)
        prefs.registerOnSharedPreferenceChangeListener(settingsListener)
        handler.removeCallbacks(scan)
        handler.post(scan)
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!::volume.isInitialized || eventPending) return
        // Coalesce bursts of content changes into one scan, at most every 200 ms.
        eventPending = true
        handler.postDelayed(eventScan,(lastScan+200-SystemClock.elapsedRealtime()).coerceIn(0,200))
    }
    private fun unknownWindow() {
        // Short gaps can occur during ad transitions or Android's volume overlay.
        if (lastScan-lastReadable > 3000) volume.stop()
    }
    private fun screenAvailable() = power.isInteractive && !keyguard.isKeyguardLocked
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::floating.isInitialized) floating.configurationChanged()
        if (::floating.isInitialized) floating.clearCelebration()
    }
    private fun showFloating(show: Boolean) {
        if (floatingShown == show) return
        floatingShown = show
        floating.setVisible(show)
    }
    /** YouTube roots in every visible app window: full screen, split screen, pop-up view or picture-in-picture. */
    private fun playerRoots(): List<AccessibilityNodeInfo> {
        val roots = ArrayList<AccessibilityNodeInfo>(2)
        val list = try { windows } catch (_: RuntimeException) { emptyList() }
        for (window in list) {
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = window.root ?: continue
            if (SkipPolicy.supports(root.packageName?.toString().orEmpty())) roots.add(root) else root.recycle()
        }
        if (roots.isEmpty()) rootInActiveWindow?.let { root ->
            if (SkipPolicy.supports(root.packageName?.toString().orEmpty())) roots.add(root) else root.recycle()
        }
        return roots
    }
    private class Scan(var ad: Boolean = false, var badge: Boolean = false, var complete: Boolean = true,
        var skip: AccessibilityNodeInfo? = null, var shortSkip: AccessibilityNodeInfo? = null)
    private fun inspect() {
        if (!::volume.isInitialized) return
        handler.removeCallbacks(eventScan); eventPending = false
        lastScan = SystemClock.elapsedRealtime()
        val screenOn=screenAvailable()
        showFloating(screenOn && prefs.getBoolean("floating_controls",true))
        if (!screenOn) floating.clearCelebration()
        if (!prefs.getBoolean("enabled",false) || !screenOn) { volume.stop(); playerSeen = false; return }
        // Keep blocking Accessibility tree queries off the gesture's UI frames.
        // The normal timer resumes scanning as soon as the handle is released.
        if (floating.isInteracting) return
        val roots = playerRoots()
        if (roots.isEmpty()) {
            playerSeen = false
            val active = rootInActiveWindow
            val pkg = active?.packageName?.toString()
            active?.recycle()
            if (pkg == null || pkg == "com.android.systemui" || pkg == "android") unknownWindow() else volume.stop()
            return
        }
        playerSeen = true
        val result = Scan()
        var target: String? = null
        try {
            for (root in roots) {
                val pkg = root.packageName?.toString() ?: continue
                if (!prefs.getBoolean(pkg,true)) continue
                target = target ?: pkg
                scanTree(root,pkg,result)
                if (result.skip != null && result.ad) break
            }
            if (target == null) { volume.stop(); return }
            // The independent overlay can pause while a remote tree query is waiting.
            // Revalidate current settings before applying its result.
            if (!prefs.getBoolean("enabled",false) || !screenAvailable()) { volume.stop(); return }
            val adNow = result.ad || result.badge
            if (adNow || result.complete) {
                lastReadable = lastScan
                if (prefs.getBoolean("lower_ad_volume",true)) volume.observe(adNow,lastScan) else volume.stop()
            } else unknownWindow()
            // A bare "Skip" label only counts inside the player while an ad is showing.
            val skip = result.skip ?: result.shortSkip.takeIf { adNow }
            // Volume is lowered before clicking; disappearance of ad controls restores it later.
            if (skip != null && lastScan-lastClick >= 1400 && click(skip)) {
                lastClick = SystemClock.elapsedRealtime()
                val previous=prefs.getInt("count",0)
                if (previous < Int.MAX_VALUE) {
                    prefs.edit().putInt("count",previous+1).apply()
                    if (prefs.getBoolean("skip_animation",true)) floating.showCelebration(previous)
                }
            }
        } finally {
            result.skip?.recycle(); result.shortSkip?.recycle()
            roots.forEach { it.recycle() }
        }
    }
    /** Depth-first, player subtree first, so a long recommendation list cannot starve the player. */
    private fun scanTree(root: AccessibilityNodeInfo, pkg: String, result: Scan) {
        val stack = java.util.ArrayDeque<Pair<AccessibilityNodeInfo, Boolean>>()
        stack.add(AccessibilityNodeInfo.obtain(root) to false)
        var visited = 0
        try {
            while (stack.isNotEmpty()) {
                if (visited++ >= 1500) { result.complete = false; return }
                val (node, parentIsPlayer) = stack.removeFirst()
                try {
                    // Invisible containers have no visible controls below them.
                    if (!node.isVisibleToUser) continue
                    val id = node.viewIdResourceName
                    val insidePlayer = parentIsPlayer || AdSignals.isPlayer(pkg,id)
                    if (node.packageName?.toString() == pkg) {
                        val text = node.text?.toString()
                        val description = node.contentDescription?.toString()
                        if (text != null || description != null || id != null) {
                            result.ad = result.ad || AdSignals.isStrongAd(pkg,id,text,description)
                            result.badge = result.badge || (insidePlayer && AdSignals.isPlayerBadge(pkg,id,text,description))
                            if (node.isEnabled) {
                                if (result.skip == null && SkipPolicy.matches(pkg,id,text,description)) result.skip = AccessibilityNodeInfo.obtain(node)
                                else if (insidePlayer && result.shortSkip == null && SkipPolicy.matchesShort(pkg,text,description)) result.shortSkip = AccessibilityNodeInfo.obtain(node)
                            }
                        }
                    }
                    if (result.skip != null && result.ad) return
                    val count = node.childCount
                    // Player children go to the front, everything else waits at the back.
                    if (insidePlayer) for (i in count-1 downTo 0) node.getChild(i)?.let { stack.addFirst(it to true) }
                    else for (i in 0 until count) node.getChild(i)?.let { stack.addLast(it to false) }
                } finally { node.recycle() }
            }
        } finally {
            while (stack.isNotEmpty()) stack.removeFirst().first.recycle()
        }
    }
    private fun click(node: AccessibilityNodeInfo): Boolean {
        val pkg = node.packageName?.toString() ?: return false
        var current: AccessibilityNodeInfo? = AccessibilityNodeInfo.obtain(node)
        try {
            repeat(3) {
                val candidate = current ?: return false
                if (candidate.packageName?.toString()!=pkg || !candidate.isEnabled || !candidate.isVisibleToUser) return false
                if (candidate.isClickable) return candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                val parent = candidate.parent
                candidate.recycle()
                current = parent
            }
            return false
        } finally { current?.recycle() }
    }
    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        if (::prefs.isInitialized) prefs.unregisterOnSharedPreferenceChangeListener(settingsListener)
        if (::volume.isInitialized) volume.stop()
        if (::floating.isInitialized) floating.close()
    }
    override fun onInterrupt() { if (::volume.isInitialized) volume.stop() }
    override fun onUnbind(intent: android.content.Intent?): Boolean { cleanup(); return super.onUnbind(intent) }
    override fun onDestroy() { cleanup(); super.onDestroy() }
}

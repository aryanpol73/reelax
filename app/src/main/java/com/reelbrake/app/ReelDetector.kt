package com.reelbrake.app

import android.view.accessibility.AccessibilityNodeInfo
import java.util.ArrayDeque

/**
 * Decides whether the screen in front of the user is a reels/shorts feed, by looking for
 * view ids (or labels) each app uses there. Apps rename these in updates; when counting
 * stops working for an app, this table is the place to fix.
 */
object ReelDetector {
    private val ID_MARKERS = mapOf(
        "com.instagram.android" to listOf("clips_viewer", "clips_video_container", "clips_ufi", "clips_media"),
        "com.google.android.youtube" to listOf("reel_recycler", "reel_player", "reel_watch", "shorts_player"),
        "com.facebook.katana" to listOf("reels_viewer", "reel_viewer", "video_reels"),
        "com.snapchat.android" to listOf("spotlight", "discover_feed_video"),
    )
    private val LABEL_MARKERS = mapOf(
        "com.facebook.katana" to listOf("reels viewer"),
        "com.snapchat.android" to listOf("spotlight"),
    )

    private const val MAX_NODES = 600

    fun isReelScreen(root: AccessibilityNodeInfo?, pkg: String): Boolean {
        root ?: return false
        val ids = ID_MARKERS[pkg] ?: return false
        val labels = LABEL_MARKERS[pkg].orEmpty()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < MAX_NODES) {
            val node = queue.poll() ?: break
            seen++
            val id = node.viewIdResourceName?.lowercase()
            if (id != null && ids.any { id.contains(it) }) return true
            if (labels.isNotEmpty()) {
                val desc = node.contentDescription?.toString()?.lowercase()
                if (desc != null && labels.any { desc.contains(it) }) return true
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return false
    }
}

package com.reelax.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Checks proof for verified goals against public profiles. Only the username leaves the
 * phone, over HTTPS, and only when you tap "Verify". Nothing about your reels is ever sent.
 */
object Verifier {
    /** A piece of proof: a stable id so it only pays once, and a line to show the user. */
    data class Proof(val id: String, val detail: String)

    sealed interface Outcome {
        data class Earned(val reels: Int, val details: List<String>) : Outcome
        data class Nothing(val message: String) : Outcome
        data class Failed(val message: String) : Outcome
    }

    /** Blocking: call off the main thread. Returns today's proofs, newest first. */
    fun fetchProofs(goal: Goal): Result<List<Proof>> = runCatching {
        require(goal.param.isNotBlank()) { "Add a username to this goal first." }
        require(goal.param.matches(Regex("[A-Za-z0-9_.-]{1,40}"))) { "That username doesn't look right." }
        when (goal.type) {
            GoalType.LEETCODE -> leetcode(goal.param)
            GoalType.GITHUB -> github(goal.param)
            else -> emptyList()
        }
    }

    private fun isToday(epochSeconds: Long) =
        Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()).toLocalDate() == LocalDate.now()

    private fun leetcode(user: String): List<Proof> {
        val query = "query r(\$username: String!, \$limit: Int!) { recentAcSubmissionList(username: \$username, limit: \$limit) { id title timestamp } }"
        val body = JSONObject().put("query", query)
            .put("variables", JSONObject().put("username", user).put("limit", 20)).toString()
        val json = JSONObject(http("https://leetcode.com/graphql", body, mapOf("Referer" to "https://leetcode.com/")))
        val list = json.optJSONObject("data")?.optJSONArray("recentAcSubmissionList")
            ?: error("Couldn't find \"$user\" on LeetCode.")
        val seen = mutableSetOf<String>()
        return (0 until list.length()).map { list.getJSONObject(it) }
            .filter { isToday(it.getString("timestamp").toLong()) && seen.add(it.getString("title")) }
            .map { Proof("lc:" + it.getString("id"), "Solved " + it.getString("title")) }
    }

    private fun github(user: String): List<Proof> {
        val url = "https://api.github.com/users/${URLEncoder.encode(user, "UTF-8")}/events/public?per_page=50"
        val text = http(url, null, mapOf("Accept" to "application/vnd.github+json"))
        val events = JSONArray(text)
        return (0 until events.length()).map { events.getJSONObject(it) }
            .filter { it.optString("type") == "PushEvent" }
            .filter { isToday(Instant.parse(it.getString("created_at")).epochSecond) }
            .map {
                val repo = it.optJSONObject("repo")?.optString("name")?.substringAfter('/') ?: "a repo"
                Proof("gh:" + it.getString("id"), "Pushed to $repo")
            }
    }

    private fun http(url: String, postBody: String?, headers: Map<String, String>): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "Reelax-Android")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (postBody != null) {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            postBody?.let { b -> conn.outputStream.use { it.write(b.toByteArray()) } }
            when (conn.responseCode) {
                in 200..299 -> return conn.inputStream.bufferedReader().readText()
                404 -> error("Username not found.")
                403, 429 -> error("The site is rate-limiting. Try again in a few minutes.")
                else -> error("The site answered ${conn.responseCode}.")
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Verifies [goal] and grants any new proofs. Call off the main thread. */
    fun verifyAndGrant(goal: Goal): Outcome {
        val proofs = fetchProofs(goal).getOrElse {
            return Outcome.Failed(it.message ?: "Couldn't connect. Check your internet.")
        }
        val fresh = proofs.filterNot { Store.isClaimed(it.id) }
        if (fresh.isEmpty()) {
            return Outcome.Nothing(
                if (proofs.isEmpty()) "Nothing from today yet. Go do it, then verify." else "Already counted. Do another one!"
            )
        }
        val granted = fresh.filter { Store.grant(goal, it.detail, it.id) }
        if (granted.isEmpty()) return Outcome.Nothing("You've hit today's max for this goal.")
        return Outcome.Earned(granted.size * goal.reward, granted.map { it.detail })
    }
}

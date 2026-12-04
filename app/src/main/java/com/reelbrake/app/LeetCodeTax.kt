package com.reelbrake.app

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The reel tax: every LeetCode problem accepted today that hasn't been claimed yet
 * unlocks more reels. Uses LeetCode's public profile data, so no login is needed.
 */
object LeetCodeTax {
    sealed interface Result {
        data class Paid(val titles: List<String>, val reels: Int) : Result
        data object NothingNew : Result
        data class Error(val message: String) : Result
    }

    private const val QUERY =
        "query r(\$username: String!, \$limit: Int!) { recentAcSubmissionList(username: \$username, limit: \$limit) { id title timestamp } }"

    /** Blocking network call: run it off the main thread. */
    fun check(ctx: Context): Result {
        val user = Store.leetcodeUser(ctx)
        if (user.isBlank()) return Result.Error("Add your LeetCode username in Settings first.")
        return try {
            val body = JSONObject()
                .put("query", QUERY)
                .put("variables", JSONObject().put("username", user).put("limit", 20))
                .toString()
            val conn = (URL("https://leetcode.com/graphql").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Referer", "https://leetcode.com/$user/")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) ReelBrake")
            }
            conn.outputStream.use { it.write(body.toByteArray()) }
            if (conn.responseCode !in 200..299) return Result.Error("LeetCode answered ${conn.responseCode}. Try again in a bit.")
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val list = json.optJSONObject("data")?.optJSONArray("recentAcSubmissionList")
                ?: return Result.Error("Couldn't find user \"$user\" on LeetCode.")

            val today = LocalDate.now()
            val claimed = Store.claimedIds(ctx)
            val fresh = mutableListOf<Pair<String, String>>() // id to title
            val seenTitles = mutableSetOf<String>()
            for (i in 0 until list.length()) {
                val s = list.getJSONObject(i)
                val id = s.getString("id")
                val title = s.getString("title")
                val day = Instant.ofEpochSecond(s.getString("timestamp").toLong())
                    .atZone(ZoneId.systemDefault()).toLocalDate()
                // Only today's work counts, each submission once, and re-submitting the same problem doesn't pay twice.
                if (day == today && id !in claimed && seenTitles.add(title)) fresh += id to title
            }
            if (fresh.isEmpty()) return Result.NothingNew
            Store.claim(ctx, fresh.map { it.first })
            Result.Paid(fresh.map { it.second }, fresh.size * Store.reelsPerProblem(ctx))
        } catch (e: Exception) {
            Result.Error("Couldn't reach LeetCode: ${e.message ?: "network error"}")
        }
    }
}

package mj.store.ui

import android.content.Context
import com.orion.store.data.AppItem

/** v4 discovery: search history, recently viewed, typo-tolerant matching. */
object MjDiscovery {
    private const val PREFS = "mj_discovery"
    fun history(ctx: Context): List<String> =
        ctx.getSharedPreferences(PREFS, 0).getString("history", "")!!.split("\n").filter { it.isNotBlank() }
    fun addHistory(ctx: Context, q: String) {
        val clean = q.trim(); if (clean.length < 2) return
        val next = (listOf(clean) + history(ctx).filterNot { it.equals(clean, true) }).take(12)
        ctx.getSharedPreferences(PREFS, 0).edit().putString("history", next.joinToString("\n")).apply()
    }
    fun clearHistory(ctx: Context) =
        ctx.getSharedPreferences(PREFS, 0).edit().remove("history").apply()
    fun recent(ctx: Context): List<String> =
        ctx.getSharedPreferences(PREFS, 0).getString("recent", "")!!.split("\n").filter { it.isNotBlank() }
    fun addRecent(ctx: Context, id: String) {
        val next = (listOf(id) + recent(ctx).filterNot { it == id }).take(20)
        ctx.getSharedPreferences(PREFS, 0).edit().putString("recent", next.joinToString("\n")).apply()
    }
    /** Score: exact > prefix > contains > subsequence > edit-distance-1 typo. */
    fun score(app: AppItem, q: String): Int {
        val name = app.name.lowercase(); val query = q.lowercase().trim()
        if (query.isEmpty()) return 0
        return when {
            name == query -> 100
            name.startsWith(query) -> 90
            name.contains(query) -> 80
            app.category.lowercase().contains(query) -> 60
            app.author.lowercase().contains(query) -> 55
            app.tags.any { it.lowercase().contains(query) } -> 50
            app.description.lowercase().contains(query) -> 40
            isSubsequence(query, name) -> 30
            query.length >= 4 && name.split(" ", "-", "_").any { levenshtein(it, query) <= 1 } -> 25
            else -> 0
        }
    }
    fun search(pool: List<AppItem>, q: String): List<AppItem> =
        pool.map { it to score(it, q) }.filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<AppItem, Int>> { it.second }
                .thenByDescending { it.first.downloadCount ?: 0L }).map { it.first }
    private fun isSubsequence(q: String, s: String): Boolean {
        var i = 0; for (ch in s) if (i < q.length && ch == q[i]) i++; return i == q.length
    }
    private fun levenshtein(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 1) return 2
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) { var prev = dp[0]; dp[0] = i
            for (j in 1..b.length) { val t = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1); prev = t } }
        return dp[b.length]
    }
    fun sourceLabel(app: AppItem): String = when {
        app.githubRepo != null || app.repoUrl?.contains("github.com") == true -> "GitHub Releases"
        app.gitlabRepo != null || app.repoUrl?.contains("gitlab") == true -> "GitLab Releases"
        app.codebergRepo != null || app.repoUrl?.contains("codeberg.org") == true -> "Codeberg"
        app.tags.any { it.contains("f-droid", true) } -> "F-Droid repository"
        app.officialSite != null -> "Developer website"
        else -> "Catalog feed"
    }
}

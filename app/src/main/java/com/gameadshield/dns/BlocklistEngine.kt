package com.gameadshield.dns

class AppSets(val block: Set<String>, val allow: Set<String>)

/** Thread-safe domain matcher. Matches a domain and all its subdomains.
 *  Priority: per-app allow > per-app block > global allow > global block > lists. */
class BlocklistEngine {
    @Volatile private var lists: Set<String> = emptySet()
    @Volatile private var customBlock: Set<String> = emptySet()
    @Volatile private var customAllow: Set<String> = emptySet()
    @Volatile private var apps: Map<String, AppSets> = emptyMap()

    val hasAppRules get() = apps.isNotEmpty()
    fun setLists(s: Set<String>) { lists = s }
    fun setCustom(block: Set<String>, allow: Set<String>) { customBlock = block; customAllow = allow }
    fun setAppRules(m: Map<String, AppSets>) { apps = m }

    fun isBlocked(raw: String, pkg: String? = null): Boolean {
        val n = raw.lowercase().trimEnd('.')
        val a = if (pkg != null) apps[pkg] else null
        if (a != null) {
            if (matches(a.allow, n)) return false
            if (matches(a.block, n)) return true
        }
        if (matches(customAllow, n)) return false
        return matches(customBlock, n) || matches(lists, n)
    }

    private fun matches(set: Set<String>, name: String): Boolean {
        if (set.isEmpty()) return false
        var d = name
        while (true) {
            if (d in set) return true
            val i = d.indexOf('.')
            if (i < 0) return false
            d = d.substring(i + 1)
        }
    }

    companion object {
        /** Parses hosts-file, plain-domain and AdBlock "||domain^" lines. Returns null for anything else. */
        fun parse(line: String): String? {
            val l = line.trim()
            if (l.isEmpty() || l[0] == '#' || l[0] == '!' || l.startsWith("@@")) return null
            val d: String = if (l.startsWith("||")) {
                l.substring(2).takeWhile { it != '^' && it != '$' && it != '/' }
            } else {
                val t = l.substringBefore('#').trim().split(Regex("\\s+"))
                when {
                    t.size >= 2 && (t[0] == "0.0.0.0" || t[0] == "127.0.0.1") -> t[1]
                    t.size == 1 -> t[0]
                    else -> return null
                }
            }
            val x = d.lowercase()
            if (x == "localhost" || !x.contains('.') || !x.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }) return null
            return x
        }
    }
}

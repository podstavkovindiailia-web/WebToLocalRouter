package webtolocalrouter.agent

/**
 * Decides which local addresses the server may reach through this agent.
 * The check lives here, so a compromised server cannot open the rest of the local network.
 *
 * Rules are comma-separated: `app:80`, `app:*` (any port), or `*` (anything).
 */
class TargetPolicy(rules: String) {

    private val rules = rules.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    init {
        require(this.rules.isNotEmpty()) { "No allowed targets are set" }
        this.rules.forEach { require(it == "*" || RULE.matches(it)) { "Bad target rule: $it" } }
    }

    fun allows(host: String, port: Int): Boolean =
        rules.any { it == "*" || it == "${host.lowercase()}:$port" || it == "${host.lowercase()}:*" }

    private companion object {
        val RULE = Regex("""[a-z0-9._-]+:(\*|\d{1,5})""")
    }
}

package webtolocalrouter.server

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Base64
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

data class Agent(val id: Long, val name: String, val createdAt: Instant, val lastSeenAt: Instant?)

@Repository
class AgentRepository(private val jdbc: JdbcClient) {

    fun findAll(): List<Agent> =
        jdbc.sql("SELECT id, name, created_at, last_seen_at FROM agent ORDER BY name").query { row, _ ->
            Agent(
                id = row.getLong("id"),
                name = row.getString("name"),
                createdAt = row.getObject("created_at", OffsetDateTime::class.java).toInstant(),
                lastSeenAt = row.getObject("last_seen_at", OffsetDateTime::class.java)?.toInstant(),
            )
        }.list()

    fun findIdByToken(token: String): Long? =
        jdbc.sql("SELECT id FROM agent WHERE token_hash = ?").param(hash(token)).query(Long::class.java).optional().orElse(null)

    fun create(name: String, token: String): Long =
        jdbc.sql("INSERT INTO agent (name, token_hash) VALUES (?, ?) RETURNING id")
            .params(name, hash(token)).query(Long::class.java).single()

    fun replaceToken(id: Long, token: String): Boolean =
        jdbc.sql("UPDATE agent SET token_hash = ? WHERE id = ?").params(hash(token), id).update() > 0

    fun touch(id: Long) {
        jdbc.sql("UPDATE agent SET last_seen_at = now() WHERE id = ?").param(id).update()
    }

    fun delete(id: Long): Boolean = jdbc.sql("DELETE FROM agent WHERE id = ?").param(id).update() > 0

    private fun hash(token: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
}

object AgentToken {
    private val random = SecureRandom()

    fun generate(): String = "w2l_" + Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
}

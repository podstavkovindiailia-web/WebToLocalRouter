package webtolocalrouter.server

import org.springframework.jdbc.core.DataClassRowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

data class Route(
    val id: Long,
    val subdomain: String,
    val agentId: Long,
    val targetHost: String,
    val targetPort: Int,
    val enabled: Boolean,
)

private val ROUTE = DataClassRowMapper(Route::class.java)

@Repository
class RouteRepository(private val jdbc: JdbcClient) {

    fun findAll(): List<Route> =
        jdbc.sql("SELECT * FROM route ORDER BY subdomain").query(ROUTE).list()

    fun findEnabled(subdomain: String): Route? =
        jdbc.sql("SELECT * FROM route WHERE subdomain = ? AND enabled").param(subdomain)
            .query(ROUTE).optional().orElse(null)

    fun create(route: Route): Route =
        jdbc.sql(
            """
            INSERT INTO route (subdomain, agent_id, target_host, target_port, enabled)
            VALUES (?, ?, ?, ?, ?) RETURNING *
            """,
        ).params(route.subdomain, route.agentId, route.targetHost, route.targetPort, route.enabled)
            .query(ROUTE).single()

    fun update(route: Route): Route? =
        jdbc.sql(
            """
            UPDATE route SET subdomain = ?, agent_id = ?, target_host = ?, target_port = ?, enabled = ?
            WHERE id = ? RETURNING *
            """,
        ).params(route.subdomain, route.agentId, route.targetHost, route.targetPort, route.enabled, route.id)
            .query(ROUTE).optional().orElse(null)

    fun delete(id: Long): Boolean = jdbc.sql("DELETE FROM route WHERE id = ?").param(id).update() > 0
}

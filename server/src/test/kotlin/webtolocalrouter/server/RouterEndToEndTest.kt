package webtolocalrouter.server

import com.sun.net.httpserver.HttpServer
import java.io.BufferedInputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.time.Duration
import java.time.Instant
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Timeout
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import webtolocalrouter.agent.TargetPolicy
import webtolocalrouter.agent.Agent as LocalAgent

/** The real server and the real agent, joined by a real WebSocket; plain HTTP servers stand in for containers. */
@Testcontainers
@Timeout(60)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["w2l.base-domain=example.test", "w2l.gateway-port=0", "w2l.admin-password=correct-horse"],
)
class RouterEndToEndTest {

    @LocalServerPort var adminPort = 0
    @Autowired lateinit var gateway: Gateway
    @Autowired lateinit var agents: AgentRepository
    @Autowired lateinit var routes: RouteRepository
    @Autowired lateinit var tunnels: TunnelRegistry
    @Autowired lateinit var jdbc: JdbcClient

    private val cleanup = mutableListOf<AutoCloseable>()

    @BeforeTest
    fun clean() {
        jdbc.sql("DELETE FROM agent").update()
    }

    @AfterTest
    fun stop() = cleanup.asReversed().forEach { it.close() }

    @Test
    fun `each subdomain reaches its own container`() {
        val shop = container("shop")
        val blog = container("blog")
        val agentId = startAgent("home", "127.0.0.1:$shop,127.0.0.1:$blog")
        route("shop", agentId, shop)
        route("blog", agentId, blog)

        assertEquals("shop GET /a?b=1", get("shop", "/a?b=1").text)
        assertEquals("blog GET /a?b=1", get("blog", "/a?b=1").text)
        assertEquals("shop GET /", get("SHOP", "/").text)
    }

    @Test
    fun `agents on different machines work side by side`() {
        val shop = container("shop")
        val blog = container("blog")
        route("shop", startAgent("home", "*"), shop)
        route("blog", startAgent("office", "*"), blog)

        assertEquals("shop GET /", get("shop").text)
        assertEquals("blog GET /", get("blog").text)
    }

    @Test
    fun `large bodies survive in both directions`() {
        val port = container("echo")
        route("echo", startAgent("home", "*"), port)
        val body = Random(7).nextBytes(3_000_000)

        val response = request("echo", "POST /echo HTTP/1.1", "Content-Length: ${body.size}", body = body)
        assertContentEquals(body, response.body)
    }

    @Test
    fun `a connection is never offered for reuse`() {
        val port = container("shop")
        route("shop", startAgent("home", "*"), port)

        val response = request("shop", "GET / HTTP/1.1", "Connection: keep-alive")
        assertEquals("close", response.head.header("Connection"))
    }

    @Test
    fun `an upgraded connection carries raw bytes both ways`() {
        val server = ServerSocket(0).also { cleanup += it }
        Thread.ofVirtual().start {
            server.accept().use { socket ->
                val input = BufferedInputStream(socket.getInputStream())
                assertEquals("upgrade", HttpHead.read(input)?.header("Connection"))
                socket.getOutputStream().write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: x\r\nConnection: upgrade\r\n\r\n".toByteArray())
                input.copyTo(socket.getOutputStream())
            }
        }
        route("ws", startAgent("home", "*"), server.localPort)

        Socket("127.0.0.1", gateway.port).use { socket ->
            socket.getOutputStream().write("GET / HTTP/1.1\r\nHost: ws.example.test\r\nUpgrade: x\r\nConnection: upgrade\r\n\r\n".toByteArray())
            val input = BufferedInputStream(socket.getInputStream())
            assertEquals(101, HttpHead.read(input)?.status)
            repeat(3) {
                socket.getOutputStream().write("ping$it".toByteArray())
                assertEquals("ping$it", String(input.readNBytes(5)))
            }
        }
    }

    @Test
    fun `failures are told apart`() {
        val port = container("shop")
        val offline = agents.create("offline", "some-token")
        val online = startAgent("home", "127.0.0.1:$port,127.0.0.1:1")
        route("offline", offline, port)
        route("dead", online, 1)
        route("forbidden", online, 2)
        routes.create(Route(0, "disabled", online, "127.0.0.1", port, enabled = false))

        assertEquals(404, get("unknown").head.status)
        assertEquals(404, get("disabled").head.status)
        assertEquals(404, get("a.shop").head.status)
        assertContains(get("offline").text, "Проект не в сети")
        assertContains(get("dead").text, "Контейнер не отвечает")
        assertContains(get("forbidden").text, "Контейнер не отвечает")
    }

    @Test
    fun `the agent reconnects after the tunnel drops`() {
        val port = container("shop")
        val agentId = startAgent("home", "*")
        route("shop", agentId, port)
        val old = tunnels.find(agentId)

        old?.close()
        waitUntil { tunnels.find(agentId).let { it != null && it !== old } }
        assertEquals("shop GET /", get("shop").text)
    }

    @Test
    fun `the admin api needs a login and a csrf token`() {
        val api = ApiClient(adminPort)
        assertEquals(401, api.send("GET", "/api/agents").statusCode())
        assertEquals(401, api.login("wrong-password").statusCode())
        assertEquals(204, api.login("correct-horse").statusCode())
        assertEquals(403, api.send("POST", "/api/agents", """{"name":"home"}""", csrf = "").statusCode())

        val created = api.send("POST", "/api/agents", """{"name":"home"}""")
        assertEquals(201, created.statusCode())
        val token = Regex("\"token\":\"([^\"]+)").find(created.body())!!.groupValues[1]
        val agentId = agents.findIdByToken(token)!!
        assertFalse(token in api.send("GET", "/api/agents").body())

        fun createRoute(subdomain: String, agent: Long = agentId) = api.send(
            "POST", "/api/routes", """{"subdomain":"$subdomain","agentId":$agent,"targetHost":"app","targetPort":80}""",
        ).statusCode()
        assertEquals(201, createRoute("shop"))
        assertEquals(409, createRoute("shop"))
        assertEquals(400, createRoute("Bad_Name"))
        assertEquals(400, createRoute("admin"))
        assertEquals(400, createRoute("blog", agent = -1))
    }

    @Test
    fun `the public page does not mention services and the hidden list has only published ones`() {
        val api = ApiClient(adminPort).also { it.login("correct-horse") }
        val agentId = agents.create("home", "some-token")
        routes.create(Route(0, "shop", agentId, "secret-host", 80, enabled = true, published = true, title = "Магазин"))
        routes.create(Route(0, "hidden", agentId, "secret-host", 80, enabled = true))
        routes.create(Route(0, "stopped", agentId, "secret-host", 80, enabled = false, published = true))

        fun save(url: String) = api.send(
            "PUT", "/api/site", """{"title":"О сетях","lead":"","body":"","stats":[{"value":"96","unit":"слоёв","label":""}],"links":[{"label":"Почта","url":"$url"}]}""",
        ).statusCode()
        assertEquals(200, save("mailto:a@example.test"))
        assertEquals(400, save("javascript:alert(1)"))

        val visitor = ApiClient(adminPort)
        val page = visitor.send("GET", "/api/public/page").body()
        assertContains(page, "О сетях")
        assertContains(page, "слоёв")
        assertContains(page, "mailto:a@example.test")
        listOf("shop", "Магазин", "services").forEach { assertFalse(it in page, "$it leaked: $page") }
        val list = visitor.send("GET", "/api/public/services").body()
        assertContains(list, "Магазин")
        listOf("hidden", "stopped", "secret-host", "home").forEach { assertFalse(it in list, "$it leaked: $list") }
        assertEquals(401, visitor.send("GET", "/api/site").statusCode())
        assertEquals(401, visitor.send("PUT", "/api/site", "{}").statusCode())
    }

    @Test
    fun `article images are checked, served and cleaned up`() {
        val api = ApiClient(adminPort).also { it.login("correct-horse") }
        // An ASCII-only stand-in for a WebP file, since the client sends text.
        fun upload(content: String = "RIFF0000WEBP") = api.send("POST", "/api/site/images", content, type = "image/png")
        fun uploadedId() = Regex("[0-9a-f-]{36}").find(upload().body())!!.value
        fun status(id: String) = ApiClient(adminPort).send("GET", "/api/public/images/$id").statusCode()
        fun save(body: String, cover: String) = api.send(
            "PUT", "/api/site", """{"title":"","lead":"","body":"$body","links":[],"cover":"$cover"}""",
        ).statusCode()

        assertEquals(400, upload("<svg onload='alert(1)'/>").statusCode())
        val (inText, cover, unused, fresh) = List(4) { uploadedId() }
        assertEquals("image/webp", api.send("GET", "/api/public/images/$cover").headers().firstValue("Content-Type").get())

        jdbc.sql("UPDATE site_image SET created_at = now() - interval '2 days' WHERE id <> ?::uuid").param(fresh).update()
        assertEquals(200, save("![](/api/public/images/$inText)", "/api/public/images/$cover"))
        assertEquals(listOf(200, 200, 404, 200), listOf(inText, cover, unused, fresh).map(::status))
        assertEquals(400, save("", cover = "https://example.test/tracker.png"))
    }

    @Test
    fun `replacing the token or deleting the agent cuts it off`() {
        val api = ApiClient(adminPort).also { it.login("correct-horse") }
        val agentId = startAgent("home", "*")
        assertEquals(200, api.send("POST", "/api/agents/$agentId/token").statusCode())
        // Longer than the agent's first reconnect delay, so an accepted old token would show up.
        Thread.sleep(2_000)
        assertFalse(tunnels.isOnline(agentId))

        assertEquals(204, api.send("DELETE", "/api/agents/$agentId").statusCode())
        assertTrue(agents.findAll().isEmpty())
    }

    /** Answers `/echo` with the request body, and anything else with its own name and the request line. */
    private fun container(name: String): Int {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = exchange.requestBody.readAllBytes()
            val answer = if (exchange.requestURI.path == "/echo") body
            else "$name ${exchange.requestMethod} ${exchange.requestURI}".toByteArray()
            exchange.sendResponseHeaders(200, answer.size.toLong())
            exchange.responseBody.use { it.write(answer) }
        }
        server.start()
        cleanup += AutoCloseable { server.stop(0) }
        return server.address.port
    }

    private fun startAgent(name: String, allowed: String): Long {
        val token = AgentToken.generate()
        val id = agents.create(name, token)
        val agent = LocalAgent(URI("ws://127.0.0.1:$adminPort/tunnel"), token, TargetPolicy(allowed))
        Thread.ofVirtual().start(agent::run)
        cleanup += agent
        waitUntil { tunnels.isOnline(id) }
        return id
    }

    private fun route(subdomain: String, agentId: Long, port: Int) {
        routes.create(Route(0, subdomain, agentId, "127.0.0.1", port, enabled = true))
    }

    private class Response(val head: HttpHead, val body: ByteArray) {
        val text get() = String(body)
    }

    private fun get(subdomain: String, path: String = "/") = request(subdomain, "GET $path HTTP/1.1")

    private fun request(subdomain: String, line: String, vararg headers: String, body: ByteArray = ByteArray(0)): Response =
        Socket("127.0.0.1", gateway.port).use { socket ->
            HttpHead(line, listOf("Host: $subdomain.example.test:443", *headers)).writeTo(socket.getOutputStream())
            Thread.ofVirtual().start { runCatching { socket.getOutputStream().write(body) } }
            val input = BufferedInputStream(socket.getInputStream())
            val head = HttpHead.read(input)!!
            Response(head, input.readNBytes(head.header("Content-Length")!!.toInt()))
        }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = Instant.now() + Duration.ofSeconds(15)
        while (!condition()) {
            check(Instant.now() < deadline) { "Timed out" }
            Thread.sleep(20)
        }
    }

    private companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:17-alpine")
    }
}

package webtolocalrouter.server

import java.net.CookieManager
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers

/** Talks to the admin API the way the web panel does. */
class ApiClient(private val port: Int) {

    private val http = HttpClient.newBuilder().cookieHandler(CookieManager()).build()

    fun login(password: String): HttpResponse<String> =
        send("POST", "/api/login", "username=admin&password=$password", type = "application/x-www-form-urlencoded")

    fun send(
        method: String,
        path: String,
        body: String = "",
        type: String = "application/json",
        csrf: String = csrfToken(),
    ): HttpResponse<String> = http.send(
        HttpRequest.newBuilder(uri(path))
            .method(method, HttpRequest.BodyPublishers.ofString(body))
            .header("Content-Type", type)
            .header("X-CSRF-TOKEN", csrf)
            .build(),
        BodyHandlers.ofString(),
    )

    private fun csrfToken(): String {
        val session = http.send(HttpRequest.newBuilder(uri("/api/session")).build(), BodyHandlers.ofString()).body()
        return Regex("\"csrfToken\":\"([^\"]+)").find(session)!!.groupValues[1]
    }

    private fun uri(path: String) = URI("http://127.0.0.1:$port$path")
}

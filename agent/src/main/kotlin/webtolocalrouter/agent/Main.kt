package webtolocalrouter.agent

import java.net.URI
import kotlin.system.exitProcess

fun main() {
    val agent = Agent(
        serverUrl = URI(env("W2L_SERVER_URL")),
        token = env("W2L_AGENT_TOKEN"),
        policy = TargetPolicy(env("W2L_ALLOWED_TARGETS")),
    )
    Runtime.getRuntime().addShutdownHook(Thread(agent::close))
    agent.run()
}

private fun env(name: String): String = System.getenv(name)?.takeIf { it.isNotBlank() } ?: run {
    System.err.println("Environment variable $name is not set")
    exitProcess(1)
}

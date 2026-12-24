package webtolocalrouter.server

import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.security.Principal
import java.time.Instant
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.DuplicateKeyException
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.server.ResponseStatusException

data class SessionView(val username: String?, val csrfToken: String, val baseDomain: String?)

data class AgentRequest(@field:NotBlank @field:Size(max = 100) val name: String)

data class AgentView(val id: Long, val name: String, val createdAt: Instant, val lastSeenAt: Instant?, val online: Boolean)

/** The only time the token is visible: the database keeps just its hash. */
data class AgentTokenView(val id: Long, val token: String)

data class RouteRequest(
    @field:Pattern(
        regexp = "[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?",
        message = "Субдомен: до 63 латинских букв в нижнем регистре, цифр и дефисов",
    )
    val subdomain: String,
    val agentId: Long,
    @field:Pattern(regexp = "[A-Za-z0-9._-]{1,253}", message = "Укажите имя контейнера или IPv4-адрес")
    val targetHost: String,
    @field:Min(1, message = "Порт от 1 до 65535")
    @field:Max(65535, message = "Порт от 1 до 65535")
    val targetPort: Int,
    val enabled: Boolean = true,
    val published: Boolean = false,
    @field:Size(max = 100, message = "Название не длиннее 100 символов") val title: String = "",
    @field:Size(max = 300, message = "Описание не длиннее 300 символов") val description: String = "",
)

@RestController
@RequestMapping("/api/session")
class SessionController(private val properties: RouterProperties) {

    @GetMapping
    fun current(principal: Principal?, csrf: CsrfToken) =
        SessionView(principal?.name, csrf.token, properties.baseDomain.takeIf { principal != null })
}

@RestController
@RequestMapping("/api/agents")
class AgentController(private val agents: AgentRepository, private val tunnels: TunnelRegistry) {

    @GetMapping
    fun list(): List<AgentView> =
        agents.findAll().map { AgentView(it.id, it.name, it.createdAt, it.lastSeenAt, tunnels.isOnline(it.id)) }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@Valid @RequestBody request: AgentRequest): AgentTokenView {
        val token = AgentToken.generate()
        return AgentTokenView(agents.create(request.name.trim(), token), token)
    }

    /** Issues a new token. The old one stops working and its connections are dropped. */
    @PostMapping("/{id}/token")
    fun replaceToken(@PathVariable id: Long): AgentTokenView {
        val token = AgentToken.generate()
        if (!agents.replaceToken(id, token)) throw notFound()
        tunnels.disconnect(id)
        return AgentTokenView(id, token)
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable id: Long) {
        if (!agents.delete(id)) throw notFound()
        tunnels.disconnect(id)
    }
}

@RestController
@RequestMapping("/api/routes")
class RouteController(private val routes: RouteRepository, private val properties: RouterProperties) {

    @GetMapping
    fun list(): List<Route> = routes.findAll()

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@Valid @RequestBody request: RouteRequest): Route = routes.create(request.toRoute(id = 0))

    @PutMapping("/{id}")
    fun update(@PathVariable id: Long, @Valid @RequestBody request: RouteRequest): Route =
        routes.update(request.toRoute(id)) ?: throw notFound()

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable id: Long) {
        if (!routes.delete(id)) throw notFound()
    }

    private fun RouteRequest.toRoute(id: Long): Route {
        if (subdomain in properties.reservedSubdomains) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Субдомен «$subdomain» зарезервирован")
        }
        return Route(id, subdomain, agentId, targetHost, targetPort, enabled, published, title.trim(), description.trim())
    }
}

@RestControllerAdvice
class ApiErrors {

    @ExceptionHandler
    fun duplicate(e: DuplicateKeyException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Такое имя уже занято")

    /** The only other constraint a valid request can break is the reference from a route to its agent. */
    @ExceptionHandler
    fun missingReference(e: DataIntegrityViolationException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Такого агента нет")

    @ExceptionHandler
    fun invalid(e: MethodArgumentNotValidException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST,
            e.bindingResult.fieldErrors.joinToString(". ") { it.defaultMessage ?: it.field },
        )
}

private fun notFound() = ResponseStatusException(HttpStatus.NOT_FOUND)

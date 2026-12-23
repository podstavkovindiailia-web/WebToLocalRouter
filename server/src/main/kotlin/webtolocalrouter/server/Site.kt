package webtolocalrouter.server

import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.Duration
import java.util.UUID
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue

data class SiteLink(
    @field:NotBlank(message = "У ссылки должно быть название") @field:Size(max = 200) val label: String,
    // Anything else, such as javascript:, would run in the visitor's browser.
    @field:Pattern(regexp = "(https?://|mailto:|tel:)\\S+", message = "Ссылка начинается с https://, mailto: или tel:")
    @field:Size(max = 500)
    val url: String,
)

/** A key figure under the title, such as 175 млрд. */
data class SiteStat(
    @field:NotBlank(message = "У цифры должно быть значение") @field:Size(max = 12) val value: String,
    @field:Size(max = 12) val unit: String,
    @field:Size(max = 80) val label: String,
)

/** The article on the public page. [body] is Markdown; the browser renders it with raw HTML turned off. */
data class SiteContent(
    @field:Size(max = 100, message = "Заголовок не длиннее 100 символов") val title: String,
    @field:Size(max = 400, message = "Вступление не длиннее 400 символов") val lead: String,
    @field:Size(max = 100_000, message = "Текст не длиннее 100 000 символов") val body: String,
    @field:Valid @field:Size(max = 30, message = "Не больше 30 ссылок") val links: List<SiteLink>,
    /** A ready-made or an uploaded picture. Null shows none. */
    @field:Pattern(regexp = "/figures/[a-z-]+\\.webp|/api/public/images/[0-9a-f-]{36}", message = "Неизвестная обложка")
    val cover: String? = null,
    @field:Size(max = 300, message = "Подпись не длиннее 300 символов") val coverCaption: String = "",
    @field:Size(max = 60, message = "Метка не длиннее 60 символов") val tag: String = "",
    @field:Valid @field:Size(max = 4, message = "Не больше 4 цифр") val stats: List<SiteStat> = emptyList(),
)

data class SiteImage(val id: UUID)

data class PublicService(val subdomain: String, val title: String, val description: String, val online: Boolean)

data class PublicPage(val content: SiteContent, val baseDomain: String)

@Repository
class SiteRepository(private val jdbc: JdbcClient, private val json: JsonMapper) {

    fun get(): SiteContent =
        jdbc.sql("SELECT title, lead, body, links, cover, cover_caption, tag, stats FROM site").query { row, _ ->
            SiteContent(
                title = row.getString("title"),
                lead = row.getString("lead"),
                body = row.getString("body"),
                links = json.readValue<List<SiteLink>>(row.getString("links")),
                cover = row.getString("cover"),
                coverCaption = row.getString("cover_caption"),
                tag = row.getString("tag"),
                stats = json.readValue<List<SiteStat>>(row.getString("stats")),
            )
        }.single()

    @Transactional
    fun save(content: SiteContent) {
        jdbc.sql(
            """
            UPDATE site SET title = ?, lead = ?, body = ?, links = ?::jsonb, cover = ?, cover_caption = ?,
                tag = ?, stats = ?::jsonb
            """,
        )
            .params(
                listOf(
                    content.title, content.lead, content.body, json.writeValueAsString(content.links),
                    content.cover, content.coverCaption, content.tag, json.writeValueAsString(content.stats),
                ),
            )
            .update()
        // An image is uploaded before the text that uses it is saved, hence the day of grace.
        jdbc.sql(
            """
            DELETE FROM site_image USING site
            WHERE position(site_image.id::text IN concat(site.cover, site.body)) = 0
              AND site_image.created_at < now() - interval '1 day'
            """,
        ).update()
    }

    fun image(id: UUID): ByteArray? =
        jdbc.sql("SELECT data FROM site_image WHERE id = ?").param(id).query(ByteArray::class.java).optional().orElse(null)

    fun addImage(data: ByteArray): UUID =
        jdbc.sql("INSERT INTO site_image (data) VALUES (?) RETURNING id").param(data).query(UUID::class.java).single()
}

/** The only part of the API that visitors can reach without a login. */
@RestController
@RequestMapping("/api/public")
class PublicPageController(
    private val site: SiteRepository,
    private val routes: RouteRepository,
    private val tunnels: TunnelRegistry,
    private val properties: RouterProperties,
) {
    @GetMapping("/page")
    fun page() = PublicPage(site.get(), properties.baseDomain)

    /**
     * The list that the article hides. It is apart from [page], so that an ordinary visit gives no sign of it.
     * That is concealment, not protection: anyone who knows this address can read the list.
     */
    @GetMapping("/services")
    fun services(): List<PublicService> = routes.findPublished().map {
        PublicService(it.subdomain, it.title, it.description, tunnels.isOnline(it.agentId))
    }

    @GetMapping("/images/{id}")
    fun image(@PathVariable id: UUID): ResponseEntity<ByteArray> {
        val image = site.image(id) ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok()
            .contentType(imageType(image) ?: MediaType.APPLICATION_OCTET_STREAM)
            .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
            .body(image)
    }
}

@RestController
@RequestMapping("/api/site")
class SiteController(private val site: SiteRepository) {

    @GetMapping
    fun get(): SiteContent = site.get()

    @PutMapping
    fun save(@Valid @RequestBody content: SiteContent): SiteContent {
        site.save(content)
        return site.get()
    }

    /** The image becomes visible to visitors once a saved article uses it. */
    @PostMapping("/images")
    @ResponseStatus(HttpStatus.CREATED)
    fun addImage(@RequestBody image: ByteArray): SiteImage {
        if (image.size > MAX_IMAGE_SIZE) throw ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Картинка больше 3 МБ")
        if (imageType(image) == null) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Нужна картинка PNG, JPEG или WebP")
        return SiteImage(site.addImage(image))
    }

    private companion object {
        const val MAX_IMAGE_SIZE = 3 * 1024 * 1024
    }
}

/** Goes by the content, not by what the uploader claims. SVG is left out on purpose: it can carry scripts. */
private fun imageType(bytes: ByteArray): MediaType? {
    val start = String(bytes, 0, minOf(bytes.size, 12), Charsets.ISO_8859_1)
    return when {
        start.startsWith("\u0089PNG\r\n") -> MediaType.IMAGE_PNG
        start.startsWith("\u00ff\u00d8\u00ff") -> MediaType.IMAGE_JPEG
        start.startsWith("RIFF") && start.endsWith("WEBP") -> MediaType("image", "webp")
        else -> null
    }
}

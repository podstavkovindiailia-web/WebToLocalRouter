package webtolocalrouter.server

import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.Duration
import java.time.OffsetDateTime
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue

data class SiteLink(
    @field:NotBlank(message = "У ссылки должно быть название") @field:Size(max = 60) val label: String,
    // Anything else, such as javascript:, would run in the visitor's browser.
    @field:Pattern(regexp = "(https?://|mailto:|tel:)\\S+", message = "Ссылка начинается с https://, mailto: или tel:")
    @field:Size(max = 500)
    val url: String,
)

/** What the owner writes on the public page. */
data class SiteContent(
    @field:Size(max = 100, message = "Заголовок не длиннее 100 символов") val title: String,
    @field:Size(max = 200, message = "Подзаголовок не длиннее 200 символов") val tagline: String,
    @field:Size(max = 5000, message = "Текст не длиннее 5000 символов") val about: String,
    @field:Valid @field:Size(max = 12, message = "Не больше 12 ссылок") val links: List<SiteLink>,
)

/** [imageVersion] is null without an image and changes with every upload, so it can be used to bypass caches. */
data class Site(val content: SiteContent, val imageVersion: Long?)

data class PublicService(val subdomain: String, val title: String, val description: String, val online: Boolean)

data class PublicPage(val site: Site, val baseDomain: String, val services: List<PublicService>)

@Repository
class SiteRepository(private val jdbc: JdbcClient, private val json: JsonMapper) {

    fun get(): Site =
        jdbc.sql("SELECT title, tagline, about, links, image_updated_at FROM site").query { row, _ ->
            Site(
                SiteContent(
                    title = row.getString("title"),
                    tagline = row.getString("tagline"),
                    about = row.getString("about"),
                    links = json.readValue<List<SiteLink>>(row.getString("links")),
                ),
                imageVersion = row.getObject("image_updated_at", OffsetDateTime::class.java)?.toInstant()?.toEpochMilli(),
            )
        }.single()

    fun save(content: SiteContent) {
        jdbc.sql("UPDATE site SET title = ?, tagline = ?, about = ?, links = ?::jsonb")
            .params(content.title, content.tagline, content.about, json.writeValueAsString(content.links)).update()
    }

    fun image(): ByteArray? =
        jdbc.sql("SELECT image FROM site WHERE image IS NOT NULL").query(ByteArray::class.java).optional().orElse(null)

    fun saveImage(image: ByteArray) {
        jdbc.sql("UPDATE site SET image = ?, image_updated_at = now()").param(image).update()
    }

    fun deleteImage() {
        jdbc.sql("UPDATE site SET image = NULL, image_updated_at = NULL").update()
    }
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
    fun page() = PublicPage(
        site = site.get(),
        baseDomain = properties.baseDomain,
        services = routes.findPublished().map {
            PublicService(it.subdomain, it.title, it.description, tunnels.isOnline(it.agentId))
        },
    )

    @GetMapping("/image")
    fun image(): ResponseEntity<ByteArray> {
        val image = site.image() ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok()
            .contentType(imageType(image) ?: MediaType.APPLICATION_OCTET_STREAM)
            .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
            .body(image)
    }
}

@RestController
@RequestMapping("/api/site")
class SiteController(private val site: SiteRepository) {

    @GetMapping
    fun get(): Site = site.get()

    @PutMapping
    fun save(@Valid @RequestBody content: SiteContent): Site {
        site.save(content)
        return site.get()
    }

    @PutMapping("/image")
    fun saveImage(@RequestBody image: ByteArray): Site {
        if (image.size > MAX_IMAGE_SIZE) throw ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Картинка больше 1 МБ")
        if (imageType(image) == null) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Нужна картинка PNG, JPEG или WebP")
        site.saveImage(image)
        return site.get()
    }

    @DeleteMapping("/image")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteImage() = site.deleteImage()

    private companion object {
        const val MAX_IMAGE_SIZE = 1024 * 1024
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

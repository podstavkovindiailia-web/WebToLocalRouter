package webtolocalrouter.server

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.validation.annotation.Validated

@SpringBootApplication
@ConfigurationPropertiesScan
class Application

@Validated
@ConfigurationProperties("w2l")
data class RouterProperties(
    /** Projects are served at `<subdomain>.<baseDomain>`. */
    @field:NotBlank val baseDomain: String,
    /** Plain HTTP port that nginx sends all project traffic to. 0 picks a free one. */
    val gatewayPort: Int,
    val reservedSubdomains: Set<String> = emptySet(),
    @field:NotBlank val adminUsername: String,
    @field:Size(min = 8, message = "must be at least 8 characters") val adminPassword: String,
)

fun main(args: Array<String>) {
    runApplication<Application>(*args)
}

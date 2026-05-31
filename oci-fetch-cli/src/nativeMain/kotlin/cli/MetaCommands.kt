import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import oci.OciClient
import oci.OciRef
import oci.PlatformSelector
import oci.formatPrettyJson
import oci.formatTsvIndex
import oci.formatTsvManifest
import oci.formatTsvReferrers
import org.kotlincrypto.hash.sha2.SHA256

/**
 * Command to fetch the index manifest for a repository.
 */
class IndexCommand(
    private val globalRaw: () -> Boolean,
    private val meta: () -> MetaCommand? = { null }
) : CliktCommand(name = "index") {
    override fun help(context: Context): String = "Fetch the index manifest"

    val requireIndex by option("--fail", help = "Fail if the ref points to an image manifest or other object instead of an index").flag()
    val ref by argument(help = "The OCI image reference (e.g., registry-1.docker.io/library/alpine:latest)")

    @OptIn(ExperimentalForeignApi::class)
    override fun run() {
        val selector = meta()?.platformSelector ?: PlatformSelector()

        runBlocking {
            val raw = globalRaw()
            if (raw && selector.hasConstraints()) {
                throw com.github.ajalt.clikt.core.UsageError("Filtering options (--os, --architecture, etc.) cannot be combined with --raw")
            }
            val output = OciClient().use { client ->
                queryAndFormat(client, raw, selector)
            }
            println(output)
        }
    }

    @Suppress("ThrowsCount")
    private suspend fun queryAndFormat(client: OciClient, raw: Boolean, selector: PlatformSelector): String {
        val imageRef = OciRef.parse(ref)
        val response = client.requestManifest(imageRef)
        if (!response.status.isSuccess()) {
            throw OciFetchRuntimeError("Failed to fetch manifest: ${response.status}")
        }

        val body = response.bodyAsText()
        val contentType = response.headers[HttpHeaders.ContentType] ?: ""
        val json = Json.parseToJsonElement(body).jsonObject

        val isIndex = client.isOciImageIndex(json, contentType)
        val isManifest = client.isOciImageManifest(json)
        if (!(isIndex || isManifest)) {
            throw OciFetchRuntimeError("Reference points to neither an index nor a manifest (Content-Type: $contentType)")
        }
        if (!(isIndex || !requireIndex)) {
            throw OciFetchRuntimeError("--fail was requested and reference points to a non-index.")
        }

        if (raw) return body

        return if (isIndex) {
            formatTsvIndex(body, selector)
        } else {
            val digest = response.headers["Docker-Content-Digest"] ?: ""
            "digest\tmediaType\tos\tarchitecture\tos.version\tos.features\tvariant\n" +
                "$digest\t$contentType\t\t\t\t\t"
        }
    }
}

/**
 * Command to fetch referrers for an image.
 */
class ReferrersCommand(
    private val globalRaw: () -> Boolean,
    private val meta: () -> MetaCommand? = { null }
) : CliktCommand(name = "referrers") {
    override fun help(context: Context): String = "Fetch referrers for an image"

    val type by option("--type", help = "Filter referrers by artifact type (exact match; in --scrape mode this is matched as a regex)")
    val scrape by option("--scrape", help = "Force scrape mode: discover referrers by scraping tags (partial regex match against tag name)")
    val ref by argument(help = "The OCI image reference (e.g., registry-1.docker.io/library/alpine:latest)")

    @OptIn(ExperimentalForeignApi::class)
    override fun run() {
        val selector = meta()?.platformSelector ?: PlatformSelector()

        runBlocking {
            val raw = globalRaw()
            val output = OciClient().use { client ->
                val imageRef = OciRef.parse(ref)

                val digestRef = when {
                    imageRef.isDigest -> imageRef
                    selector.hasConstraints() -> client.resolveToImageManifest(imageRef, selector).also { check(it.isDigest) }
                    else -> {
                        val response = client.requestManifest(imageRef)
                        if (!response.status.isSuccess()) {
                            throw OciFetchRuntimeError("Failed to fetch manifest: ${response.status}")
                        }
                        val digest = response.headers["Docker-Content-Digest"]
                            ?: ("sha256:" + SHA256().digest(response.bodyAsBytes()).toHexString())
                        imageRef.withDigest(digest)
                    }
                }

                val scrapedTagsRegex = scrape
                val referrers = if (scrapedTagsRegex != null) {
                    client.scrapeReferrers(digestRef, Regex(scrapedTagsRegex), type?.let { Regex("^$it$") })
                } else {
                    client.fetchReferrers(digestRef, type)
                }
                if (raw) referrers.toString() else formatTsvReferrers(referrers)
            }
            println(output)
        }
    }
}

/**
 * Command to fetch the manifest for a specific platform.
 */
class ManifestCommand(
    private val globalRaw: () -> Boolean,
    private val meta: () -> MetaCommand? = { null }
) : CliktCommand(name = "manifest") {
    override fun help(context: Context): String = "Fetch the manifest for a specific platform"

    val ref by argument(help = "The OCI image reference (e.g., registry-1.docker.io/library/alpine:latest)")

    @OptIn(ExperimentalForeignApi::class)
    override fun run() {
        val selector = meta()?.platformSelector ?: PlatformSelector()

        runBlocking {
            val raw = globalRaw()
            val output = OciClient().use { client ->
                val imageRef = client.resolveToImageManifest(OciRef.parse(ref), selector)
                val manifestResponse = client.requestManifest(imageRef)
                if (!manifestResponse.status.isSuccess()) {
                    throw OciFetchRuntimeError("Failed to fetch manifest: ${manifestResponse.status}")
                }
                val manifestStr = manifestResponse.bodyAsText()

                if (raw) manifestStr else formatTsvManifest(manifestStr)
            }
            println(output)
        }
    }
}

/**
 * Command to fetch the config for a specific platform.
 */
class ConfigCommand(
    private val globalRaw: () -> Boolean,
    private val meta: () -> MetaCommand? = { null }
) : CliktCommand(name = "config") {
    override fun help(context: Context): String = "Fetch the config for a specific platform"

    val ref by argument(help = "The OCI image reference (e.g., registry-1.docker.io/library/alpine:latest)")

    @OptIn(ExperimentalForeignApi::class)
    override fun run() {
        val selector = meta()?.platformSelector ?: PlatformSelector()

        runBlocking {
            val raw = globalRaw()
            val output = OciClient().use { client ->
                val parsedRef = OciRef.parse(this@ConfigCommand.ref)
                val imageRef = client.resolveToImageManifest(parsedRef, selector)
                val config = client.fetchAllMetadata(imageRef).images.single().config
                    ?: throw OciFetchRuntimeError("Manifest has no config")

                if (raw) config else formatPrettyJson(config)
            }
            println(output)
        }
    }
}

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.arguments.argument
import io.ktor.client.statement.bodyAsText
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import oci.OciClient
import oci.nextPageUrl

/**
 * Command to fetch a URL with OCI authentication.
 */
class GetCommand(private val globalRaw: () -> Boolean) : CliktCommand(name = "get") {
    override fun help(context: Context): String = "Get the url but supports the anonymous auth methods of container registries"

    val url by argument(help = "The URL to fetch")
    private val prettyJson = Json { prettyPrint = true }

    @OptIn(ExperimentalForeignApi::class)
    override fun run() {
        runBlocking {
            val raw = globalRaw()
            OciClient().use { client ->
                fetchWithPagination(client, raw)
            }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun fetchWithPagination(client: OciClient, raw: Boolean) {
        val (registry, v2endpoint) = extractRegistryAndEndpoint(url)
        val visitedPages = mutableSetOf<String>()
        var nextUrl: String? = url

        while (nextUrl != null) {
            if (visitedPages.isNotEmpty()) println("---")

            if (!visitedPages.add(nextUrl)) {
                throw OciFetchRuntimeError("Detected pagination loop at $nextUrl")
            }
            val response = client.requestUrl(nextUrl, null)

            val body = response.bodyAsText()
            val output = if (raw) {
                body
            } else {
                try {
                    val json = Json.parseToJsonElement(body)
                    prettyJson.encodeToString(JsonElement.serializer(), json)
                } catch (_: Exception) {
                    body
                }
            }
            println(output)

            nextUrl = response.nextPageUrl(registry ?: "", v2endpoint ?: "")
        }
    }

    private fun extractRegistryAndEndpoint(url: String): Pair<String?, String?> {
        val withoutScheme = url.removePrefix("https://").removePrefix("http://")
        val slashIndex = withoutScheme.indexOf('/')
        if (slashIndex < 0) return Pair(null, null)
        val registry = withoutScheme.substring(0, slashIndex)
        val path = withoutScheme.substring(slashIndex + 1)
        val v2endpoint = if (path.startsWith("v2/")) path.removePrefix("v2/").substringBefore('?') else null
        return Pair(registry, v2endpoint)
    }
}

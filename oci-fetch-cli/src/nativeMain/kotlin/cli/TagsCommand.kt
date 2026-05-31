import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.arguments.argument
import io.ktor.client.statement.bodyAsText
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.runBlocking
import oci.OciClient
import oci.OciRef

/**
 * Command to list tags for a repository.
 */
class TagsCommand(private val globalRaw: () -> Boolean) : CliktCommand(name = "tags") {
    override fun help(context: Context): String = "List tags for a repository"

    val repositoryRef by argument(help = "The OCI repository (e.g., registry-1.docker.io/library/alpine)")

    @OptIn(ExperimentalForeignApi::class)
    override fun run() {
        runBlocking {
            val raw = globalRaw()
            val output = OciClient().use { client ->
                queryAndFormat(client, raw)
            }
            println(output)
        }
    }

    private suspend fun queryAndFormat(client: OciClient, raw: Boolean): String {
        val ref = OciRef.parse(repositoryRef)
        return if (raw) {
            val response = client.requestTags(ref)
            response.bodyAsText()
        } else {
            val tags = client.fetchAllTags(ref)
            tags.joinToString("\n")
        }
    }
}

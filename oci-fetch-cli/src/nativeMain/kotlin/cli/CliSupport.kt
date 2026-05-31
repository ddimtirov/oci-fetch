import com.github.ajalt.clikt.core.CliktCommand
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.toKString
import oci.AmbiguousPlatformSelectionException
import oci.NoSuchPlatformSelectionException
import oci.Platform
import platform.posix.feof
import platform.posix.fgets
import platform.posix.stdin

private const val STDIN_SLURP_BUFFER_SIZE = 4096

@OptIn(ExperimentalForeignApi::class)
fun readStdin(): String = buildString {
    memScoped {
        val buffer = allocArray<ByteVar>(STDIN_SLURP_BUFFER_SIZE)
        while (feof(stdin) == 0) {
            val result = fgets(buffer, STDIN_SLURP_BUFFER_SIZE, stdin)
            if (result != null) {
                append(result.toKString())
            }
        }
    }
}

fun CliktCommand.showHelpIfNoSubcommand() {
    if (currentContext.invokedSubcommand == null) {
        echo(getFormattedHelp())
        platform.posix.exit(0)
    }
}

class OciFetchRuntimeError(message: String) : RuntimeException(message)

const val ERR_COMMAND_LINE_PARSING = 1
const val ERR_INTERNAL_ERROR = 10
const val ERR_NO_SUCH_PLATFORM = 11
const val ERR_AMBIGUOUS_PLATFORM = 12
const val ERR_RUNTIME_FAILURE = 13

fun platformSelectionError(e: Exception, platforms: Collection<Platform>): String {
    val options = platforms
        .asSequence()
        .filter { it.isValid() }
        .map { platform -> platform.toCliOptionsString() }
        .sorted()
        .distinct()
        .joinToString("\n")

    return "${e.message}\n\n$options"
}

private fun Platform.toCliOptionsString(): String = buildString {
    append("--architecture $arch")
    append(" --os $osName")
    variant?.let { append(" --variant $it") }
    osVersion?.let { append(" --os-version $it") }
    osFeatures.forEach { append(" --os-features $it") }
}

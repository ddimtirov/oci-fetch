import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import oci.PlatformSelector

/**
 * Main command for oci-fetch executable.
 */
class OciFetch : CliktCommand(name = "oci-fetch") {
    val raw by option("--raw", help = "Return raw JSON response").flag()

    override fun run() {
        showHelpIfNoSubcommand()
    }
}

/**
 * Command for meta subcommands.
 */
class MetaCommand : CliktCommand(name = "meta") {
    override fun help(context: Context): String = "Metadata commands"

    val architecture by option("--architecture", help = "The architecture of the image")
    val os by option("--os", help = "The OS of the image")
    val osVersion by option("--os-version", help = "The OS version of the image")
    val osFeatures by option("--os-features", help = "The OS features of the image").multiple()
    val variant by option("--variant", help = "The variant of the image")

    val platformSelector: PlatformSelector
        get() = PlatformSelector(
            architecture = architecture,
            os = os,
            osVersion = osVersion,
            osFeatures = osFeatures,
            variant = variant
        )

    override fun run() {
        showHelpIfNoSubcommand()
    }
}

/**
 * Command for parse subcommands.
 */
class ParseCommand : CliktCommand(name = "parse") {
    override fun help(context: Context): String = "Parse and pretty-print OCI objects from stdin"

    override fun run() {
        showHelpIfNoSubcommand()
    }
}

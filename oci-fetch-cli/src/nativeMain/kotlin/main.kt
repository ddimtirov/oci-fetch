import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.PrintHelpMessage
import com.github.ajalt.clikt.core.parse
import com.github.ajalt.clikt.core.subcommands
import oci.AmbiguousPlatformSelectionException
import oci.NoSuchPlatformSelectionException
import oci.formatPrettyJson
import oci.formatTsvIndex
import oci.formatTsvManifest

@Suppress("TooGenericExceptionCaught")
fun main(args: Array<String>) {
    val ociFetch = OciFetch()
    val metaCommand = MetaCommand()

    val raw = { ociFetch.raw }
    ociFetch.subcommands(
        GetCommand(globalRaw = raw),
        TagsCommand(globalRaw = raw),
        ParseCommand().subcommands(
            ParseFormatCommand(name = "index", helpText = "Parse an index from stdin", globalRaw = raw, formatter = { formatTsvIndex(it) }),
            ParseFormatCommand(name = "manifest", helpText = "Parse a manifest from stdin", globalRaw = raw, formatter = { formatTsvManifest(it) }),
            ParseFormatCommand(name = "config", helpText = "Parse a config from stdin", globalRaw = raw, formatter = { formatPrettyJson(it) })
        ),
        metaCommand.subcommands(
            IndexCommand(globalRaw = raw, meta = { metaCommand }),
            ManifestCommand(globalRaw = raw, meta = { metaCommand }),
            ConfigCommand(globalRaw = raw, meta = { metaCommand }),
            ReferrersCommand(globalRaw = raw, meta = { metaCommand })
        )
    )

    try {
        ociFetch.parse(args)
    } catch (_: PrintHelpMessage) {
        ociFetch.echo(ociFetch.getFormattedHelp())
        platform.posix.exit(0)
    } catch (e: CliktError) {
        ociFetch.echo(e.message ?: "Error: command line processing for ${e::class.simpleName}", err = true)
        platform.posix.exit(ERR_COMMAND_LINE_PARSING)
    } catch (e: NoSuchPlatformSelectionException) {
        ociFetch.echo(platformSelectionError(e, e.available), err = true)
        platform.posix.exit(ERR_NO_SUCH_PLATFORM)
    } catch (e: AmbiguousPlatformSelectionException) {
        ociFetch.echo(platformSelectionError(e, e.candidates), err = true)
        platform.posix.exit(ERR_AMBIGUOUS_PLATFORM)
    } catch (e: OciFetchRuntimeError) {
        ociFetch.echo(e.message ?: "Runtime error", err = true)
        platform.posix.exit(ERR_RUNTIME_FAILURE)
    } catch (topLevel: Exception) {
        ociFetch.echo("Error: " + (topLevel.message ?: "Unknown error"), err = true)
        platform.posix.exit(ERR_INTERNAL_ERROR)
    }
}

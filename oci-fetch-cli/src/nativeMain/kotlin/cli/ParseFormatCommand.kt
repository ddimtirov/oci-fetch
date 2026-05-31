import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError

class ParseFormatCommand(
    name: String,
    private val helpText: String,
    private val globalRaw: () -> Boolean,
    private val formatter: (String) -> String
) : CliktCommand(name = name) {
    override fun help(context: Context): String = helpText

    override fun run() {
        if (globalRaw()) {
            throw UsageError("--raw is not supported for parse command")
        }
        val input = readStdin()
        if (input.isBlank()) return
        println(formatter(input))
    }
}

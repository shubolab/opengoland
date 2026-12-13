package dev.openidea.goide.terminal

import com.intellij.DynamicBundle
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.registry.Registry
import com.intellij.ide.util.PropertiesComponent
import dev.openidea.goide.settings.GoToolchain
import org.jetbrains.plugins.terminal.LocalTerminalCustomizer
import org.jetbrains.plugins.terminal.TerminalOptionsProvider
import org.jetbrains.plugins.terminal.block.completion.TerminalCommandCompletionShowingMode
import java.io.File

/** Make the project-selected Go toolchain authoritative in new local terminals. */
@Suppress("DEPRECATION")
class GoTerminalCustomizer : LocalTerminalCustomizer() {
    companion object {
        internal const val TERMINAL_COMPLETION_POPUP_REGISTRY_KEY = "terminal.new.ui.completion.popup"
    }

    override fun customizeCommandAndEnvironment(
        project: Project,
        shellCommand: String?,
        command: Array<String>,
        envs: MutableMap<String, String>,
    ): Array<String> {
        Registry.get(TERMINAL_COMPLETION_POPUP_REGISTRY_KEY).setValue(true, project)
        GoTerminalCompletionDefaults.applyOnce()
        GoTerminalEnvironment.apply(project, envs)
        return command
    }
}

internal object GoTerminalCompletionDefaults {
    internal const val MIGRATION_KEY = "openideago.terminal.completion.defaults.v1"

    fun applyOnce() {
        val properties = PropertiesComponent.getInstance()
        if (properties.getBoolean(MIGRATION_KEY, false)) return
        // The pinned terminal engine localizes its enum labels in <clinit>.
        // Resolve the current locale first so its persistent-state services are
        // initialized outside that static initializer, including on cold startup.
        DynamicBundle.getLocale()
        val options = TerminalOptionsProvider.instance
        options.showCompletionPopupAutomatically = true
        options.commandCompletionShowingMode = TerminalCommandCompletionShowingMode.ALWAYS
        options.overrideIdeShortcuts = true
        properties.setValue(MIGRATION_KEY, true)
    }
}

internal class GoTerminalCompletionInitializer : com.intellij.ide.ApplicationInitializedListener {
    override suspend fun execute() {
        GoTerminalCompletionDefaults.applyOnce()
    }
}

internal object GoTerminalEnvironment {
    private const val PREPEND_PATH = "_INTELLIJ_FORCE_PREPEND_PATH"

    fun apply(project: Project, terminalEnvironment: MutableMap<String, String>) {
        val settings = GoToolchain.capture(project)
        val configured = GoToolchain.parseEnvironment(settings.environment)
        val (command, toolDirectories) = GoToolchain.prepareCommand(project, "go", emptyList(), settings)
        // With zsh integration, add the SDK only after .zshrc. If mise sees it in
        // the initial PATH it can move it behind its shims on the first prompt.
        val integratedZsh = !terminalEnvironment["JETBRAINS_INTELLIJ_ZSH_DIR"].isNullOrBlank()
        val initialTools = if (integratedZsh) emptyList() else toolDirectories
        val projectPath = environmentValue(configured, "PATH")
        if (initialTools.isNotEmpty() || projectPath.isNotEmpty()) {
            val shellPath = environmentValue(terminalEnvironment, "PATH")
            val combinedPath = (initialTools + projectPath.split(File.pathSeparatorChar) + shellPath.split(File.pathSeparatorChar))
                .filter(String::isNotBlank).distinct().joinToString(File.pathSeparator)
            putEnvironment(terminalEnvironment, "PATH", combinedPath)
        }
        // Shell integration concatenates the prefix verbatim, including the
        // separator before any other customizer's prefix and the user's PATH.
        val prefix = toolDirectories.joinToString(File.pathSeparator, postfix = File.pathSeparator)
        putEnvironment(terminalEnvironment, PREPEND_PATH, prefix + environmentValue(terminalEnvironment, PREPEND_PATH))

        // Use the command's effective overrides, including build tags and target fields.
        command.environment.forEach { (name, value) ->
            if (!name.equals("PATH", ignoreCase = System.getProperty("os.name").startsWith("Windows"))) {
                putEnvironment(terminalEnvironment, name, value)
                putEnvironment(terminalEnvironment, "_INTELLIJ_FORCE_SET_$name", value)
            }
        }
    }

    private fun environmentValue(environment: Map<String, String>, name: String): String =
        if (System.getProperty("os.name").startsWith("Windows")) {
            environment.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value.orEmpty()
        } else environment[name].orEmpty()

    private fun putEnvironment(environment: MutableMap<String, String>, name: String, value: String) {
        if (System.getProperty("os.name").startsWith("Windows")) {
            environment.keys.firstOrNull { it.equals(name, ignoreCase = true) }?.let(environment::remove)
        }
        environment[name] = value
    }
}

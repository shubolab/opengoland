package dev.openidea.goide.terminal

import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.registry.Registry
import com.intellij.testFramework.EdtTestUtil
import com.intellij.testFramework.LightPlatformTestCase
import com.intellij.util.xmlb.XmlSerializerUtil
import dev.openidea.goide.settings.GoProjectSettings
import org.jetbrains.plugins.terminal.TerminalOptionsProvider
import org.jetbrains.plugins.terminal.block.completion.TerminalCommandCompletionShowingMode
import java.io.File
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class GoTerminalCustomizerTest : LightPlatformTestCase() {
    override fun runInDispatchThread() = false

    fun testTerminalCompletionDefaultsApplyOnceWithoutOverwritingLaterUserChoice() {
        val properties = PropertiesComponent.getInstance()
        val previousMigration = properties.getValue(GoTerminalCompletionDefaults.MIGRATION_KEY)
        val options = TerminalOptionsProvider.instance
        val previousAutomatic = options.showCompletionPopupAutomatically
        val previousMode = options.commandCompletionShowingMode
        val previousOverride = options.overrideIdeShortcuts
        try {
            properties.unsetValue(GoTerminalCompletionDefaults.MIGRATION_KEY)
            options.showCompletionPopupAutomatically = false
            options.commandCompletionShowingMode = TerminalCommandCompletionShowingMode.ONLY_PARAMETERS
            options.overrideIdeShortcuts = false

            GoTerminalCompletionDefaults.applyOnce()

            assertTrue(options.showCompletionPopupAutomatically)
            assertEquals(TerminalCommandCompletionShowingMode.ALWAYS, options.commandCompletionShowingMode)
            assertTrue(options.overrideIdeShortcuts)
            assertTrue(properties.getBoolean(GoTerminalCompletionDefaults.MIGRATION_KEY, false))

            options.showCompletionPopupAutomatically = false
            options.commandCompletionShowingMode = TerminalCommandCompletionShowingMode.ONLY_PARAMETERS
            options.overrideIdeShortcuts = false
            GoTerminalCompletionDefaults.applyOnce()

            assertFalse(options.showCompletionPopupAutomatically)
            assertEquals(TerminalCommandCompletionShowingMode.ONLY_PARAMETERS, options.commandCompletionShowingMode)
            assertFalse(options.overrideIdeShortcuts)
        } finally {
            if (previousMigration == null) properties.unsetValue(GoTerminalCompletionDefaults.MIGRATION_KEY)
            else properties.setValue(GoTerminalCompletionDefaults.MIGRATION_KEY, previousMigration)
            options.showCompletionPopupAutomatically = previousAutomatic
            options.commandCompletionShowingMode = previousMode
            options.overrideIdeShortcuts = previousOverride
        }
    }

    private fun selectedGo() = Path.of(requireNotNull(
        System.getProperty("opengoland.testGo")?.takeIf(String::isNotBlank)
            ?: System.getenv("OPENGOLAND_GO_TEST")?.takeIf(String::isNotBlank)
    ) { "A real selected Go SDK is required" }).toRealPath()

    fun testProjectGoSdkPrecedesShellPathAndAppliesProjectEnvironment() {
        val settings = GoProjectSettings.get(project)
        val previous = GoProjectSettings.Data().also { XmlSerializerUtil.copyBean(settings, it) }
        val go = selectedGo()
        val shellBin = Path.of(project.basePath!!).resolve("shell-bin").toString()
        try {
            EdtTestUtil.runInEdtAndWait<RuntimeException> {
                settings.goExecutable = go.toString()
                settings.goplsExecutable = ""
                settings.delveExecutable = ""
                settings.buildTags = "terminal_native terminal_extra"
                settings.goos = "darwin"
                settings.goarch = "arm64"
                settings.cgoEnabled = "0"
                settings.environment = "GOPROXY=off\nCUSTOM_TERMINAL=中文😀"
            }
            val result = CompletableFuture<Pair<Array<String>, MutableMap<String, String>>>()
            ApplicationManager.getApplication().executeOnPooledThread {
                try {
                    val command = arrayOf("zsh", "-l")
                    val environment = mutableMapOf("PATH" to shellBin, "KEEP_SHELL" to "yes")
                    val returned = GoTerminalCustomizer().customizeCommandAndEnvironment(project, "zsh", command, environment)
                    result.complete(returned to environment)
                } catch (failure: Throwable) { result.completeExceptionally(failure) }
            }
            val (command, environment) = result.get(10, TimeUnit.SECONDS)
            assertEquals(listOf("zsh", "-l"), command.toList())
            val path = environment.getValue("PATH").split(File.pathSeparatorChar)
            assertEquals("The project-selected Go bin must win over the shell PATH", go.parent.toString(), path.first())
            assertTrue("The original shell PATH must remain available", shellBin in path)
            assertEquals(go.parent.parent.toString(), environment["GOROOT"])
            assertEquals(go.parent.parent.toString(), environment["_INTELLIJ_FORCE_SET_GOROOT"])
            assertEquals("off", environment["GOPROXY"])
            assertEquals("off", environment["_INTELLIJ_FORCE_SET_GOPROXY"])
            assertEquals("中文😀", environment["CUSTOM_TERMINAL"])
            assertEquals("中文😀", environment["_INTELLIJ_FORCE_SET_CUSTOM_TERMINAL"])
            assertEquals("yes", environment["KEEP_SHELL"])
            assertTrue(environment.getValue("GOFLAGS").contains("-tags=terminal_native,terminal_extra"))
            assertTrue(environment.getValue("_INTELLIJ_FORCE_SET_GOFLAGS").contains("-tags=terminal_native,terminal_extra"))
            assertEquals(go.parent.toString(), environment.getValue("_INTELLIJ_FORCE_PREPEND_PATH").split(File.pathSeparatorChar).first())
            assertEquals("darwin", environment["GOOS"])
            assertEquals("arm64", environment["GOARCH"])
            assertEquals("0", environment["CGO_ENABLED"])
            assertTrue(Registry.get(GoTerminalCustomizer.TERMINAL_COMPLETION_POPUP_REGISTRY_KEY).asBoolean())
        } finally {
            EdtTestUtil.runInEdtAndWait<RuntimeException> { XmlSerializerUtil.copyBean(previous, settings) }
        }
    }

    fun testShellStartupPreservesLocalBinAndMiseOrderWhenToolsShareABin() {
        val settings = GoProjectSettings.get(project)
        val previous = GoProjectSettings.Data().also { XmlSerializerUtil.copyBean(settings, it) }
        val go = selectedGo()
        val tools = Path.of(System.getProperty("opengoland.completionGopls")?.takeIf(String::isNotBlank)
            ?: System.getenv("OPENGOLAND_GOPLS_TEST")?.takeIf(String::isNotBlank) ?: go.toString()).toRealPath()
        val goBins = listOf(
            go.parent.toString(), tools.parent.toString(), Path.of(System.getProperty("user.home"), "go", "bin").toString(),
        ).distinct()
        val separator = File.pathSeparator
        val loginBins = listOf("/home/me/.local/bin", "/mise/installs/node/24/bin", "/mise/shims", "/usr/bin")
        val loginPath = loginBins.joinToString(separator)
        val key = "_INTELLIJ_FORCE_PREPEND_PATH"
        try {
            EdtTestUtil.runInEdtAndWait<RuntimeException> {
                settings.goExecutable = go.toString()
                // Only resolve these paths. The bundled gopls and dlv share a directory.
                settings.goplsExecutable = tools.toString()
                settings.delveExecutable = tools.toString()
                settings.environment = ""
            }
            val shell = mutableMapOf("PATH" to "/usr/bin", "JETBRAINS_INTELLIJ_ZSH_DIR" to "/terminal/zsh")
            GoTerminalEnvironment.apply(project, shell)
            assertEquals("mise must see the original PATH during activation", "/usr/bin", shell["PATH"])
            // The platform concatenates the raw prefix with the PATH produced by .zshrc.
            assertEquals(goBins + loginBins, (shell.getValue(key) + loginPath).split(separator))

            val plain = mutableMapOf("PATH" to loginPath)
            GoTerminalEnvironment.apply(project, plain)
            assertEquals(goBins + loginBins, plain.getValue("PATH").split(separator))

            EdtTestUtil.runInEdtAndWait<RuntimeException> { settings.environment = "PATH=/mise/shims" }
            val custom = mutableMapOf("PATH" to "/usr/bin", key to "/other plugin/bin$separator")
            GoTerminalEnvironment.apply(project, custom)
            assertEquals(goBins + listOf("/mise/shims", "/usr/bin"), custom.getValue("PATH").split(separator))
            assertEquals(goBins + "/other plugin/bin" + loginBins, (custom.getValue(key) + loginPath).split(separator))
        } finally {
            EdtTestUtil.runInEdtAndWait<RuntimeException> { XmlSerializerUtil.copyBean(previous, settings) }
        }
    }
}

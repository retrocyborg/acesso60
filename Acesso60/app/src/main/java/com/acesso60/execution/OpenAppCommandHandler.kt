package com.acesso60.execution

import br.com.acesso60.core.executor.CommandHandler
import br.com.acesso60.core.model.Command
import br.com.acesso60.core.model.ExecutionResult

/** Handler para abrir aplicativos: alias conhecido primeiro, depois nome visível dos apps instalados. */
class OpenAppCommandHandler(
    private val registry: AppRegistry,
    private val launcher: AppLauncher,
    private val installedApps: InstalledAppsSource? = null,
) : CommandHandler {

    override fun supports(command: Command): Boolean = command is Command.OpenApp

    override fun handle(command: Command): ExecutionResult {
        val openApp = command as? Command.OpenApp ?: return ExecutionResult.Unavailable
        val target: Pair<String, String> = registry.resolve(openApp.appName)
            ?.let { it.id to it.packageName }
            ?: installedApps?.all()?.let { AppNameMatcher.find(openApp.appName, it) }
                ?.let { it.label to it.packageName }
            ?: return ExecutionResult.Unavailable

        return when (launcher.launch(target.second)) {
            LaunchResult.Started -> ExecutionResult.Success("Solicitei a abertura de ${target.first}.")
            LaunchResult.NotInstalled -> ExecutionResult.Unavailable
            is LaunchResult.Failed -> ExecutionResult.Failure("Não foi possível abrir ${target.first}.")
        }
    }
}

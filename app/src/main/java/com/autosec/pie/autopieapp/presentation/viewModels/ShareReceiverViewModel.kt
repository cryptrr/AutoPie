package com.autopi.autopieapp.presentation.viewModels

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat.startForegroundService
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autopi.core.DispatcherProvider
import com.autopi.autopieapp.data.CommandFlags
import com.autopi.autopieapp.data.CommandExtraInput
import com.autopi.autopieapp.data.CommandModel
import com.autopi.autopieapp.data.CommandStepResolutionException
import com.autopi.autopieapp.data.CommandType
import com.autopi.autopieapp.data.ExtraFlags
import com.autopi.autopieapp.data.JobType
import com.autopi.autopieapp.data.RealtimeShellRun
import com.autopi.autopieapp.data.ShareInputs
import com.autopi.autopieapp.data.firstStepOrSelf
import com.autopi.autopieapp.data.hasFlag
import com.autopi.autopieapp.data.hasUserFacingExtras
import com.autopi.autopieapp.data.matchesSearch
import com.autopi.autopieapp.data.nextStepOrNull
import com.autopi.autopieapp.data.resolveCommandSteps
import com.autopi.autopieapp.data.preferences.AppPreferences
import com.autopi.autopieapp.domain.ViewModelError
import com.autopi.autopieapp.domain.AppNotification
import com.autopi.autopieapp.domain.ViewModelEvent
import com.autopi.autopieapp.data.services.notifications.AutoPieNotification
import com.autopi.autopieapp.data.services.AutoPieCoreService
import com.autopi.autopieapp.data.services.ForegroundService
import com.autopi.autopieapp.data.services.ProcessManagerService
import com.autopi.autopieapp.domain.model.CloudCommandModel
import com.autopi.autopieapp.domain.model.matchesSearch
import com.autopi.use_case.AutoPieUseCases
import com.autopi.use_case.getCommandTags
import com.google.gson.Gson
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.EmptyCoroutineContext
import org.koin.java.KoinJavaComponent.inject
import timber.log.Timber
import java.io.File
import java.io.FileNotFoundException

class ShareReceiverViewModel(private val application1: Application) : ViewModel() {

    companion object {
        private const val KEY_SEARCH_QUERY = "search_query"
    }

    val main: MainViewModel by inject(MainViewModel::class.java)
    val useCases: AutoPieUseCases by inject(AutoPieUseCases::class.java)
    val dispatchers: DispatcherProvider by inject(DispatcherProvider::class.java)
    val processManagerService: ProcessManagerService by inject(ProcessManagerService::class.java)

    private val appPreferences: AppPreferences by inject(AppPreferences::class.java)

    var shareItemsResult = MutableStateFlow<List<CommandModel>>(emptyList())
    var filteredShareItemsResult = MutableStateFlow<List<CommandModel>>(emptyList())
    val repositorySearchResults = MutableStateFlow<List<CloudCommandModel>>(emptyList())
    val repositoryInstalledCommandVersions = MutableStateFlow<Map<String, String>>(emptyMap())
    val isRepositorySearchLoading = mutableStateOf(false)
    private var repositorySearchJob: Job? = null
    val mostUsedPackages: StateFlow<List<String>> =
        useCases.getCommandTags(
            shareItemsResult,
            appPreferences.getBool(AppPreferences.HIDE_AUTOMATIC_TAGS)
        )
            .flowOn(dispatchers.io)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10000), emptyList())

    private val autoPieNotification: AutoPieNotification by inject(
        AutoPieNotification::class.java)

    val currentExtrasDetails = mutableStateOf<Triple<Boolean, CommandModel, ShareInputs>?>(null)
    private val multiStageInputs = mutableMapOf<Int, ShareInputs>()
    private val multiStageCompletionCallbacks = mutableMapOf<Int, () -> Unit>()
    private val realtimeProcessIds = mutableSetOf<Int>()
    private val realtimeRunLocks = mutableMapOf<Int, Mutex>()
    val commandNotFound = mutableStateOf<Boolean?>(false)

    fun isOpenRealtimeExtrasProcess(processId: Int): Boolean {
        val currentDetails = currentExtrasDetails.value ?: return false
        return processId in realtimeProcessIds ||
            currentDetails.third.processId == processId &&
            currentDetails.second.flags.hasFlag(CommandFlags.REALTIME)
    }

    fun abandonCurrentInvocation() {
        val currentDetails = currentExtrasDetails.value
        val processId = currentDetails?.third?.processId

        if (processId != null) {
            main.dispatchEvent(ViewModelEvent.CancelProcess(processId))
            multiStageInputs.remove(processId)
            multiStageCompletionCallbacks.remove(processId)
            realtimeProcessIds.remove(processId)
            realtimeRunLocks.remove(processId)
        }

        currentExtrasDetails.value = null
    }

    init {
        try {
            viewModelScope.launch {
                getShareCommands()

                main.eventFlow.collect{
                    when(it){
                        is ViewModelEvent.CommandsConfigChanged -> {
                            Timber.d("Commands config changed: Reloading share commands")
                            getShareCommands()
                        }
                        is ViewModelEvent.CommandCompleted -> {
                            if (it.jobType == JobType.CRON) return@collect
                            if (it.partial) {
                                val nextCommand = it.command.nextStepOrNull()
                                if (nextCommand == null) {
                                    multiStageInputs.remove(it.processId)
                                    multiStageCompletionCallbacks.remove(it.processId)?.invoke()
                                    if (!isOpenRealtimeExtrasProcess(it.processId)) {
                                        main.dispatchEvent(ViewModelEvent.StopShell(it.processId))
                                    }
                                } else {
                                    val currentInputs = multiStageInputs[it.processId]
                                        ?: currentExtrasDetails.value?.third
                                        ?.takeIf { inputs -> inputs.processId == it.processId }
                                        ?: ShareInputs(processId = it.processId)
                                    if (nextCommand.hasUserFacingExtras() || nextCommand.flags.hasFlag(CommandFlags.REALTIME)) {
                                        currentExtrasDetails.value = Triple(
                                            true,
                                            nextCommand,
                                            currentInputs.copy(processId = it.processId)
                                        )
                                    } else {
                                        if (
                                            currentExtrasDetails.value?.third?.processId == it.processId &&
                                            !isOpenRealtimeExtrasProcess(it.processId)
                                        ) {
                                            currentExtrasDetails.value = null
                                        }
                                        if (isOpenRealtimeExtrasProcess(it.processId)) {
                                            runCommandDirectly(
                                                nextCommand,
                                                currentInputs.inputText,
                                                currentInputs.inputFiles.orEmpty(),
                                                processId = it.processId,
                                                sendNotifications = false,
                                                closeExtrasOnComplete = false,
                                                keepShellAlive = true
                                            )
                                        } else {
                                            onCommandClick(
                                                nextCommand,
                                                currentInputs.inputFiles.orEmpty(),
                                                currentInputs.inputText,
                                                it.processId
                                            ) {}
                                        }
                                    }
                                }
                            } else if (
                                currentExtrasDetails.value?.third?.processId == it.processId &&
                                !isOpenRealtimeExtrasProcess(it.processId)
                            ) {
                                currentExtrasDetails.value = null
                            }
                            if (!it.partial) {
                                multiStageInputs.remove(it.processId)
                                multiStageCompletionCallbacks.remove(it.processId)?.invoke()
                            }
                        }
                        is ViewModelEvent.CommandFailed -> {
                            if (it.jobType == JobType.CRON) return@collect
                            multiStageInputs.remove(it.processId)
                            multiStageCompletionCallbacks.remove(it.processId)?.invoke()
                            if (
                                currentExtrasDetails.value?.third?.processId == it.processId &&
                                !isOpenRealtimeExtrasProcess(it.processId)
                            ) {
                                currentExtrasDetails.value = null
                            }
                        }
                        is ViewModelEvent.CommandStoppedByUser -> {
                            multiStageInputs.remove(it.processId)
                            multiStageCompletionCallbacks.remove(it.processId)?.invoke()
                            if (
                                currentExtrasDetails.value?.third?.processId == it.processId &&
                                !isOpenRealtimeExtrasProcess(it.processId)
                            ) {
                                currentExtrasDetails.value = null
                            }
                        }
                        else -> {}
                    }
                }
            }
        }catch (e:Exception){
            Timber.e(e)
        }
    }

    fun search(query: String) {

        Timber.d("Searching ${query}")
        val trimmedQuery = query.trim()
        val localMatches = shareItemsResult.value.filter { it.matchesSearch(trimmedQuery) }

        filteredShareItemsResult.update {
            localMatches
        }

        repositorySearchJob?.cancel()
        if (trimmedQuery.isBlank()) {
            repositorySearchResults.value = emptyList()
            isRepositorySearchLoading.value = false
            return
        }

        searchRepositoryCommands(trimmedQuery)

    }

    private fun searchRepositoryCommands(query: String) {
        repositorySearchResults.value = emptyList()
        isRepositorySearchLoading.value = true
        repositorySearchJob = viewModelScope.launch(dispatchers.io) {
            delay(250L)
            try {
                AutoPieCoreService.fetchLatestRepositoryJson()
                val installedVersions = shareItemsResult.value
                    .filter { it.id.isNotBlank() }
                    .associate { it.id to it.version }
                val matches = useCases
                    .getRepoCommandsList(AutoPieCoreService.repositoryJsonFile().absolutePath)
                    .filter { it.type == CommandType.SHARE && it.matchesSearch(query) }
                    .sortedBy { it.name.lowercase() }

                withContext(dispatchers.main) {
                    if (main.shareReceiverSearchQuery.value.trim() == query) {
                        repositoryInstalledCommandVersions.value = installedVersions
                        repositorySearchResults.value = matches
                        isRepositorySearchLoading.value = false
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Timber.w(error, "Unable to search the commands repository from the share sheet")
                withContext(dispatchers.main) {
                    if (main.shareReceiverSearchQuery.value.trim() == query) {
                        repositorySearchResults.value = emptyList()
                        isRepositorySearchLoading.value = false
                    }
                }
            }
        }
    }


    fun getShareCommands() {

        Timber.d("GetShareCommands")

        if(!main.storageManagerPermissionGranted){
            main.showError(ViewModelError.StoragePermissionDenied)
            return
        }


        viewModelScope.launch(dispatchers.io){
            try {
                useCases.getShareCommands { skippedCommands ->
                    main.showNotification(AppNotification.CommandsSkipped(skippedCommands))
                }.let{ newCommands ->
                    shareItemsResult.update { newCommands }
                    filteredShareItemsResult.update { newCommands }
                    main.shareReceiverSearchQuery.value.let {
                        if(it.isNotEmpty()){
                            search(it)
                        }
                    }
                    //setFrequentPackages(shareItemsResult.value)
                }
            }catch (e: Exception){
                when(e){
                    is FileNotFoundException -> {}
                    is ViewModelError.CommandConfigUnavailable -> main.showError(ViewModelError.CommandConfigUnavailable)
                    is ViewModelError.InvalidCommandConfig -> main.showError(ViewModelError.InvalidCommandConfig)
                    else -> main.showError(ViewModelError.Unknown)
                }
            }
        }
    }


    fun runCommandDirectly(
        item: CommandModel,
        inputText: String?,
        inputFiles: List<String>,
        commandExtraInputs: List<CommandExtraInput> = emptyList(),
        processId: Int,
        sendNotifications: Boolean = true,
        closeExtrasOnComplete: Boolean = true,
        keepShellAlive: Boolean = false,
        environmentWrites: Map<String, String> = emptyMap(),
        shellOwnedInputs: Set<String> = emptySet(),
        onRunFinished: () -> Unit = {}
    )  {

        Timber.d(item.toString())
        Timber.d(inputText.toString())

        try {
            useCases.storeCommandExtraInputs(item, commandExtraInputs)
        } catch (e: Exception) {
            Timber.e(e)
            return
        }

        if (keepShellAlive) {
            realtimeProcessIds.add(processId)
        }

        val runLock = if (keepShellAlive) realtimeRunLocks.getOrPut(processId) { Mutex() } else null
        val shellRun = if (keepShellAlive) {
            RealtimeShellRun(processId, environmentWrites, shellOwnedInputs)
        } else {
            EmptyCoroutineContext
        }

        suspend fun execute() = withContext(dispatchers.io + shellRun) {
            try {

                val logsFile = File(application1.cacheDir, "${processId}.log")

                useCases.runCommand(item, inputText, inputFiles, commandExtraInputs, processId).catch { e ->
                    if (e is CancellationException) throw e

                    if (item.multiStage == true && !keepShellAlive) {
                        main.dispatchEvent(ViewModelEvent.StopShell(processId))
                    }
                    Timber.e(e)

                    if (sendNotifications) {
                        autoPieNotification.sendNotification(
                            "Command Failed",
                            "${item.name}  ${e.message}",
                            item,
                            logsFile.absolutePath,
                            processId,
                            reuseProcessNotification = item.multiStage == true
                        )
                    }

                }.collect{ receipt ->
                    if (receipt.success) {
                        Timber.d("Process Success".uppercase())
                        if (sendNotifications) {
                            autoPieNotification.sendNotification(
                                if (receipt.partial) "Open Logs" else "Command Success",
                                "${item.name} ${receipt.jobKey}",
                                item,
                                logsFile.absolutePath,
                                processId,
                                reuseProcessNotification = item.multiStage == true
                            )
                        }
                        if (item.multiStage == true && !receipt.partial && !keepShellAlive) {
                            main.dispatchEvent(ViewModelEvent.StopShell(processId))
                        }
                    } else {
                        Timber.d("Process FAILED".uppercase())
                        if (item.multiStage == true && !keepShellAlive) {
                            main.dispatchEvent(ViewModelEvent.StopShell(processId))
                        }
                        if (sendNotifications) {
                            autoPieNotification.sendNotification(
                                "Command Failed",
                                "${item.name} ${receipt.jobKey}",
                                item,
                                logsFile.absolutePath,
                                processId,
                                reuseProcessNotification = item.multiStage == true
                            )
                        }
                    }

                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Timber.e(e)
            }
            withContext(dispatchers.main) { onRunFinished() }
        }

        viewModelScope.launch {
            if (runLock == null) {
                execute()
            } else {
                runLock.withLock {
                    if (realtimeRunLocks[processId] === runLock) execute()
                }
            }
        }

        if (closeExtrasOnComplete && item.multiStage != true) {
            viewModelScope.launch {
                delay(900L)
                currentExtrasDetails.value = null
            }
        }
    }

    fun openCommandExtras(
        command: CommandModel,
        inputs: ShareInputs = ShareInputs(),
        processId: Int? = inputs.processId
    ): Int {
        val resolvedProcessId = processId ?: (100000..999999).random()
        val activeCommand = prepareCommand(command, resolvedProcessId)?.firstStepOrSelf()
            ?: return resolvedProcessId
        if (activeCommand.multiStage == true) {
            multiStageInputs[resolvedProcessId] = inputs.copy(processId = resolvedProcessId)
            main.dispatchEvent(ViewModelEvent.CreateShell(resolvedProcessId))
        }
        currentExtrasDetails.value = Triple(
            true,
            activeCommand,
            inputs.copy(processId = resolvedProcessId)
        )
        return resolvedProcessId
    }

    suspend fun selectCommandFromDirectActivity(commandId: String, input: String?,callerType: String, activity: Activity?, processId: Int? = null): Boolean{
        try {
            val installedCommands = withContext(dispatchers.io) {
                useCases.getCommandsList()
            }
            val command = installedCommands.find { it.id == commandId || it.name == commandId }

            if(command == null){
                Timber.d("Command not found: $commandId")
                commandNotFound.value = true
                return false
            }

            commandNotFound.value = null

            val activeCommand = prepareCommand(
                command = command,
                processId = processId,
                availableCommands = installedCommands
            )?.firstStepOrSelf()
                ?: return false

            if (activeCommand.multiStage == true || activeCommand.extras?.any { !it.flags.hasFlag(ExtraFlags.INTERNAL_CONFIG) } == true) {
                Timber.d("Opening Extras sheet for $commandId")
                openCommandExtras(activeCommand, ShareInputs(input, null, processId), processId)
            }
            else if(callerType == "EXTERNAL_APP"){
                openCommandExtras(activeCommand, ShareInputs(input, null, processId), processId)
            }
            else{
                onCommandClick(activeCommand, emptyList(), input, processId) {
                    viewModelScope.launch {
                        delay(1000L)
                        currentExtrasDetails.value = null
                        activity?.finish()
                    }
                }
            }
            return true
        }catch (e: Exception){
            Timber.e(e)
            return false
        }
    }

    fun prepareCommand(
        command: CommandModel,
        processId: Int? = null,
        availableCommands: List<CommandModel> = shareItemsResult.value
    ): CommandModel? {
        return try {
            val commandsById = availableCommands
                .filter { it.id.isNotBlank() }
                .associateBy { it.id }
            command.resolveCommandSteps(commandsById)
        } catch (exception: CommandStepResolutionException) {
            val resolvedProcessId = processId ?: (100000..999999).random()
            val logsFile = File(application1.cacheDir, "$resolvedProcessId.log")
            runCatching { logsFile.writeText(exception.message.orEmpty()) }
            autoPieNotification.sendNotification(
                "Command Failed",
                exception.message.orEmpty(),
                command,
                logsFile.absolutePath,
                resolvedProcessId
            )
            Timber.e(exception)
            null
        }
    }


    fun onCommandClick(card: CommandModel, inputFiles: List<String>, inputText: String?, processId: Int? = null, onComplete: () -> Unit){
        viewModelScope.launch {
            try {
                val resolvedProcessId = processId ?: (100000..999999).random()
                val runnableCard = prepareCommand(card, resolvedProcessId)?.firstStepOrSelf()
                    ?: return@launch
                if (runnableCard.multiStage == true && multiStageInputs[resolvedProcessId] == null) {
                    multiStageInputs[resolvedProcessId] = ShareInputs(
                        inputText,
                        inputFiles,
                        processId = resolvedProcessId
                    )
                    multiStageCompletionCallbacks[resolvedProcessId] = onComplete
                    main.dispatchEvent(ViewModelEvent.CreateShell(resolvedProcessId))
                }
                val commandJson = Gson().toJson(runnableCard)
                val inputFilesJson = Gson().toJson(inputFiles)

                val intent = Intent(application1, ForegroundService::class.java).apply {
                    putExtra("command", commandJson)
                    putExtra("inputText", inputText)
                    putExtra("inputFiles", inputFilesJson)
                    //Optional
                    putExtra("processId", resolvedProcessId)
                }

                startForegroundService(application1, intent)

                if (runnableCard.multiStage != true) {
                    onComplete()
                }

            }catch (e: Exception){
                Timber.e(e)
            }
        }
    }

    fun onCommandClickWithExtras(command: CommandModel,inputText: String?, inputFiles: List<String>, commandExtraInputs: List<CommandExtraInput>, processId: Int? = null){
        viewModelScope.launch {

            try {
                val resolvedProcessId = processId ?: (100000..999999).random()
                val runnableCommand = prepareCommand(command, resolvedProcessId)?.firstStepOrSelf()
                    ?: return@launch
                useCases.storeCommandExtraInputs(
                    runnableCommand,
                    commandExtraInputs
                )

                val gson = Gson()
                val commandJson = gson.toJson(runnableCommand)
                val inputFilesJson = gson.toJson(inputFiles)

                val commandExtraInputsJson = gson.toJson(commandExtraInputs)

                //Timber.d(" fileUrisJson: $fileUrisJson \n commandExtraInputsJson: $commandExtraInputsJson \n extraInputList: $extraInputList \n extraInput: $extraInput \n fileUris: $fileUris")

                val intent = Intent(application1, ForegroundService::class.java).apply {
                    putExtra("command", commandJson)
                    putExtra("inputText", inputText)
                    putExtra("inputFiles", inputFilesJson)
                    putExtra("commandExtraInputs", commandExtraInputsJson)
                    //Optional
                    putExtra("processId", resolvedProcessId)
                }


                startForegroundService(application1, intent)

            }catch (e: Exception){
                Timber.e(e)
            }
        }
    }


}

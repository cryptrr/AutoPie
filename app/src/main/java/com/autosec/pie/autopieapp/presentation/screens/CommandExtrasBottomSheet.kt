package com.autopi.autopieapp.presentation.screens

import android.app.Activity
import android.app.Activity.RESULT_OK
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.widget.Space
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat.startForegroundService
import androidx.lifecycle.viewModelScope
import com.autopi.autopieapp.data.CommandExtraInput
import com.autopi.autopieapp.data.CommandExtra
import com.autopi.autopieapp.data.CommandFlags
import com.autopi.autopieapp.data.CommandModel
import com.autopi.autopieapp.data.RealtimeExtraRefreshTracker
import com.autopi.autopieapp.data.ExtraFlags
import com.autopi.autopieapp.data.SECRET_VALUE_PLACEHOLDER
import com.autopi.autopieapp.data.environmentVariableReferenceOrNull
import com.autopi.autopieapp.data.flagValue
import com.autopi.autopieapp.data.hasFlag
import com.autopi.autopieapp.data.hasNextStep
import com.autopi.autopieapp.data.isMultilineText
import com.autopi.autopieapp.data.isSecretExtra
import com.autopi.autopieapp.data.matchesExtraValues
import com.autopi.autopieapp.data.resolveMultiSelectableDefaults
import com.autopi.autopieapp.data.sliderDefaultValue
import com.autopi.autopieapp.data.resolveEnvironmentBackedValue
import com.autopi.autopieapp.data.services.SecretsService
import com.autopi.autopieapp.data.services.get
import com.autopi.autopieapp.data.services.InternalConfigService
import com.autopi.autopieapp.data.toMultiSelectableValue
import com.autopi.autopieapp.domain.ViewModelEvent
import com.autopi.autopieapp.presentation.elements.GenericTextFormField
import com.autopi.autopieapp.presentation.elements.OptionSelector
import com.autopi.autopieapp.data.services.ForegroundService
import com.autopi.autopieapp.presentation.elements.EmptyItemsBadge
import com.autopi.autopieapp.presentation.elements.ButtonOptionSelector
import com.autopi.autopieapp.presentation.elements.FlagSelector
import com.autopi.autopieapp.presentation.elements.FlatMultiOptionSelector
import com.autopi.autopieapp.presentation.elements.FlatOptionSelector
import com.autopi.autopieapp.presentation.elements.FolderPicker
import com.autopi.autopieapp.presentation.elements.GenericTextAndSelectorFormField
import com.autopi.autopieapp.presentation.elements.MultiFilePicker
import com.autopi.autopieapp.presentation.elements.MultiOptionSelector
import com.autopi.autopieapp.presentation.elements.OptionSelectorBoolean
import com.autopi.autopieapp.presentation.elements.PasswordFormField
import com.autopi.autopieapp.presentation.elements.SingleFilePicker
import com.autopi.autopieapp.presentation.elements.SliderSelector
import com.autopi.autopieapp.presentation.elements.toSliderValue
import com.autopi.utils.getActivity
import com.autopi.autopieapp.presentation.viewModels.ShareReceiverViewModel
import com.google.gson.Gson
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.java.KoinJavaComponent
import kotlin.math.roundToInt

private fun String.toShellBooleanOrNull(): String? = when (trim().lowercase()) {
    "true", "1", "yes", "on" -> "true"
    "false", "0", "no", "off" -> "false"
    else -> null
}

private fun String.toSelectableOptions(): Map<String, String> =
    split(',')
        .map(String::trim)
        .filter(String::isNotEmpty)
        .associateTo(linkedMapOf()) { option ->
            val label = option.substringBefore("=").trim()
            val value = option.substringAfter("=", option).trim()
            label to value
        }

private fun CommandExtra.toInitialInput(): CommandExtraInput =
    CommandExtraInput(
        name,
        default,
        when {
            type == "BOOLEAN" -> defaultBoolean.toString()
            type == "SLIDER" -> sliderDefaultValue()
            type == "FLAG" -> if (defaultBoolean) default else ""
            type == "SELECTABLE" || type == "SELECTABLE_FLAT" || type == "BUTTON" -> {
                selectableOptions[default] ?: default
            }
            else -> default
        },
        type,
        defaultBoolean,
        id,
        description
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandExtrasBottomSheet(
    state: SheetState,
    open: MutableState<Boolean>,
    parentSheetState: SheetState? = null,
    callerName: String = "SHARE",
    isAsync: Boolean,
    onHide: () -> Unit = {},
    onExpand: () -> Unit = {},
) {

    val viewModel: ShareReceiverViewModel = koinViewModel()

    val scope = rememberCoroutineScope()

    val activity = LocalContext.current.getActivity()

    LaunchedEffect(key1 = state.targetValue) {
        if (state.targetValue == SheetValue.Expanded) {
            parentSheetState?.hide()
        } else {
            parentSheetState?.show()
        }
    }




    @Composable
    fun bottomSheetContent() {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
            //.height(700.dp)
            //.fillMaxHeight(0.40F)
            ,
            contentAlignment = Alignment.TopStart

        )
        {


            Column(
                Modifier
                    //.fillMaxSize()
                    .padding(horizontal = 15.dp)

            ) {


                if(viewModel.commandNotFound.value == true){
                    Box(Modifier.fillMaxWidth()){
                        EmptyItemsBadge(Icons.Default.PlaylistRemove, "Command does not exist.")
                    }
                }

                viewModel.currentExtrasDetails.value?.let {
                    val activeCommand = it.second
                    key(activeCommand.id, it.third.processId) {
                        var isVisible by remember { mutableStateOf(false) }

                        LaunchedEffect(Unit) {
                            isVisible = true
                        }

                        AnimatedVisibility(
                            visible = isVisible,
                            enter = fadeIn(animationSpec = tween(durationMillis = 300))
                        ) {
                            Column {
                                CommandExtraInputs(
                                    activeCommand,
                                    parentSheetState,
                                    open,
                                    state,
                                    callerName,
                                    isAsync
                                )
                            }
                        }
                    }
                }

            }
        }


    }

    ModalBottomSheet(
        sheetState = state,
        content = { bottomSheetContent() },
        shape = RoundedCornerShape(topStart = 15.dp, topEnd = 15.dp),
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        onDismissRequest = {
            scope.launch {
                viewModel.abandonCurrentInvocation()
                if(callerName == "DIRECT_ICON" || callerName == "EXTERNAL_APP"){
                    activity?.finish()
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CommandExtraInputs(command: CommandModel, parentSheetState: SheetState? = null, openState: MutableState<Boolean>,sheetState: SheetState, callerName: String,isAsync: Boolean,) {

    val activity = LocalContext.current.getActivity()


    val viewModel: ShareReceiverViewModel = koinViewModel()
    val secretsService: SecretsService by KoinJavaComponent.inject(SecretsService::class.java)
    val internalConfigService: InternalConfigService by KoinJavaComponent.inject(InternalConfigService::class.java)

    // Keep these tied to the active invocation. Remembering the first values caused a
    // reused sheet to retain the null inputs from an earlier non-share invocation.
    val currentInputs = viewModel.currentExtrasDetails.value?.third
    val inputFiles = currentInputs?.inputFiles
    val inputText = currentInputs?.inputText

    val extraInput = remember {
        mutableStateOf("")
    }

    val extraInputList = remember {
        derivedStateOf { if(extraInput.value.isNotEmpty()) extraInput.value.split(",") else emptyList() }
    }


    var isLoading by remember(command) {
        mutableStateOf(false)
    }
    val requestedProcessId = viewModel.currentExtrasDetails.value?.third?.processId
    val processId = remember(command, requestedProcessId) {
        requestedProcessId ?: (100000..999999).random()
    }

    LaunchedEffect(command, processId) {
        if (command.multiStage == true) {
            val currentDetails = viewModel.currentExtrasDetails.value
            if (currentDetails != null && currentDetails.third.processId == null) {
                viewModel.currentExtrasDetails.value = Triple(
                    currentDetails.first,
                    currentDetails.second,
                    currentDetails.third.copy(processId = processId)
                )
            }
            viewModel.main.dispatchEvent(ViewModelEvent.CreateShell(processId))
        }
    }


    val resolvedExtras = remember(command.id, command.extras) {
        command.extras.orEmpty().map { internalConfigService.resolve(command, it) }
    }

    val commandExtraInputs = remember(resolvedExtras) {
        mutableStateOf(
            resolvedExtras.map { extra ->
                val input = extra.toInitialInput()
                if (extra.isSecretExtra() && secretsService.get(command, extra) != null) {
                    input.copy(value = SECRET_VALUE_PLACEHOLDER)
                } else {
                    input
                }
            }
        )
    }

    fun isUnsetInternalConfigExtra(extra: CommandExtra): Boolean {
        if (!extra.flags.hasFlag(ExtraFlags.INTERNAL_CONFIG)) return false
        if (extra.isSecretExtra()) {
            return commandExtraInputs.value.firstOrNull { it.id == extra.id }?.value.isNullOrBlank()
        }
        return when (extra.type) {
            "BOOLEAN", "FLAG" -> false
            else -> extra.default.isBlank()
        }
    }

    val internalConfigExtras = resolvedExtras
        .filter { it.flags.hasFlag(ExtraFlags.INTERNAL_CONFIG) && !it.flags.hasFlag(ExtraFlags.HIDDEN) }
    val hasEmptyInternalConfigExtra = internalConfigExtras.any(::isUnsetInternalConfigExtra)
    var showInternalConfigExtras by rememberSaveable(command.id, internalConfigExtras.map { it.id }.joinToString()) {
        mutableStateOf(hasEmptyInternalConfigExtra)
    }

    var showHiddenExtras by rememberSaveable(command.id, processId) { mutableStateOf(false) }
    val extraValuesById = commandExtraInputs.value.associate { it.id to it.value }
    val applicableExtras = resolvedExtras.filter { extra ->
        extra.visibleWhen?.matchesExtraValues(extraValuesById) != false
    }
    val visibleExtras = applicableExtras.filter { extra ->
        when {
            extra.flags.hasFlag(ExtraFlags.HIDDEN) -> showHiddenExtras
            extra.flags.hasFlag(ExtraFlags.INTERNAL_CONFIG) -> showInternalConfigExtras
            else -> true
        }
    }

    fun addToExtraInputs(commandExtraInput: CommandExtraInput): List<CommandExtraInput> {
        val updatedInputs = if (commandExtraInputs.value.any { it.id == commandExtraInput.id }) {
            commandExtraInputs.value.toMutableList().also {
                val index = it.indexOfFirst { it.id == commandExtraInput.id }

                it.set(index, commandExtraInput)
            }
        } else {
            commandExtraInputs.value.toMutableList().also { it.add(0, commandExtraInput) }
        }
        commandExtraInputs.value = updatedInputs
        return updatedInputs
    }

    val isRealtimeCommand = command.flags.hasFlag(CommandFlags.REALTIME)
    var realtimeEditRevision by remember(processId) { mutableStateOf(0L) }
    val envRefreshTracker = remember(processId) { RealtimeExtraRefreshTracker() }
    var envRefreshRuns by remember(processId) {
        mutableStateOf(emptyMap<String, RealtimeExtraRefreshTracker.Run>())
    }

    fun recordExtraEdit(extra: CommandExtra, value: String?) {
        val variable = value?.let { extra.default.environmentVariableReferenceOrNull() }
        envRefreshTracker.edited(extra.id, variable, value.orEmpty())
    }

    fun onExtraEdited(extra: CommandExtra, value: String? = null) {
        recordExtraEdit(extra, value)
        if (!extra.flags.hasFlag(ExtraFlags.INTERNAL_CONFIG) &&
            (isRealtimeCommand || extra.flags.hasFlag(ExtraFlags.REALTIME))) {
            realtimeEditRevision++
        }
    }

    fun runRealtimeCommand(inputs: List<CommandExtraInput>) {
        val run = envRefreshTracker.startRun()
        viewModel.runCommandDirectly(
            command,
            inputText ?: extraInput.value,
            inputFiles ?: extraInputList.value,
            inputs,
            processId,
            sendNotifications = false,
            closeExtrasOnComplete = false,
            keepShellAlive = true,
            environmentWrites = run.environmentWrites,
            shellOwnedInputs = resolvedExtras.filter { extra ->
                extra.type != "FLAG" && extra.default.environmentVariableReferenceOrNull() == extra.name
            }.map { it.name }.toSet(),
            onRunFinished = {
                envRefreshRuns = envRefreshRuns.toMutableMap().apply {
                    resolvedExtras.forEach { extra ->
                        if (envRefreshTracker.canRefresh(extra.id, run)) {
                            this[extra.id] = run
                        }
                    }
                }
            }
        )
    }

    val hasRealtimeInputs = resolvedExtras.any { extra ->
        extra.type != "BUTTON" &&
            !extra.flags.hasFlag(ExtraFlags.INTERNAL_CONFIG) &&
            (isRealtimeCommand || extra.flags.hasFlag(ExtraFlags.REALTIME))
    }
    val isRealtimeEnabled = isRealtimeCommand || resolvedExtras.any { extra ->
        !extra.flags.hasFlag(ExtraFlags.INTERNAL_CONFIG) && extra.flags.hasFlag(ExtraFlags.REALTIME)
    }
    LaunchedEffect(
        realtimeEditRevision,
        if (isRealtimeCommand) inputText else null,
        if (isRealtimeCommand) inputFiles else null,
        if (isRealtimeCommand) extraInput.value else null
    ) {
        if (!isRealtimeCommand && !hasRealtimeInputs) return@LaunchedEffect
        // Only user edits invalidate this effect. Environment refreshes still update
        // commandExtraInputs, but must never schedule another realtime invocation.
        delay(150L)
        runRealtimeCommand(commandExtraInputs.value)
    }

    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = command.name,
            modifier = Modifier.weight(1F),
            lineHeight = 32.sp,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        if (internalConfigExtras.isNotEmpty()) {
            IconButton(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(12.dp)
                    ),
                onClick = {
                    showInternalConfigExtras = !showInternalConfigExtras
                },
            ) {
                Icon(
                    imageVector = if (showInternalConfigExtras) {
                        Icons.Default.KeyboardArrowDown
                    } else {
                        Icons.Default.KeyboardArrowUp
                    },
                    contentDescription = if (showInternalConfigExtras) {
                        "Hide internal config extras"
                    } else {
                        "Show internal config extras"
                    },
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    
    if (!showHiddenExtras && applicableExtras.any { it.flags.hasFlag(ExtraFlags.HIDDEN) }) {
        TextButton(onClick = { showHiddenExtras = true }) {
            Text("Show hidden extras")
        }
    }

    Spacer(modifier = Modifier.height(20.dp))

    Box(){
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(bottom = if (isRealtimeCommand) 0.dp else 90.dp)
        ) {

            if(inputFiles == null && inputText == null && listOf("INPUT_FILE", "INPUT_URL", "INPUT_URLS", "INPUT_FILES").any{command.command.contains(it)}){
                GenericTextAndSelectorFormField(text = extraInput, title = "INPUT", subtitle = "Put file, url or text here to set as INPUT for the command.", useRelativePaths = false)
            }


            for(extra in visibleExtras.filter { it.type != "FLAG" }) {
                key(extra.id) {
                    val displayName = extra.name.replace('_', ' ')
                    val isMultilineText = extra.isMultilineText()
                    val useSmallWidth = extra.description.isEmpty() &&
                        !extra.flags.hasFlag(ExtraFlags.LARGE) &&
                        !isMultilineText &&
                        extra.type != "SELECTABLE_FLAT" &&
                        extra.type != "MULTI_SELECTABLE_FLAT" &&
                        extra.type != "BUTTON"
                    Column(Modifier.fillMaxWidth(if (useSmallWidth) 0.47F else 1F)) {
                    val envRefreshKey = if (
                        isRealtimeCommand || extra.flags.hasFlag(ExtraFlags.REALTIME)
                    ) envRefreshRuns[extra.id] else null
                    when (extra.type) {
                        "STRING", "TEXT" -> {
                            val readOnly = extra.flags.hasFlag(ExtraFlags.READ_ONLY)

                            val isPasswordField = remember(extra.name, extra.flags) {
                                extra.isSecretExtra()
                            }
                            val useMultiFilePicker = remember(extra.name, extra.flags) {
                                extra.flags.hasFlag(ExtraFlags.MULTI_FILE_PICKER) || extra.name.endsWith("FILES")
                            }
                            val useSingleFilePicker = remember(extra.name, extra.flags) {
                                extra.flags.hasFlag(ExtraFlags.FILE_PICKER) || extra.name.endsWith("FILE")
                            }
                            val useFolderPicker = remember(extra.name, extra.flags) {
                                extra.flags.hasFlag(ExtraFlags.FOLDER_PICKER) || extra.name.endsWith("FOLDER")
                            }
                            val pickerMimeType = extra.flags.flagValue(ExtraFlags.MIME_TYPE) ?: "*/*"

                            val textValue = remember(extra.id, extra.default) {
                                mutableStateOf(extraValuesById[extra.id] ?: extra.default)
                            }

                            val shellEnvironmentVariable = remember(extra.default) {
                                extra.default.environmentVariableReferenceOrNull()
                            }

                            fun updateTextInput(value: String, fromUser: Boolean = true) {
                                if (fromUser && readOnly) return
                                val changed = extraValuesById[extra.id] != value
                                textValue.value = value
                                addToExtraInputs(extra.toInitialInput().copy(value = value))
                                if (fromUser && changed) onExtraEdited(extra, value)
                            }

                            LaunchedEffect(processId, extra.id, shellEnvironmentVariable, envRefreshKey) {
                                if (textValue.value == SECRET_VALUE_PLACEHOLDER) return@LaunchedEffect
                                if (envRefreshKey != null && !envRefreshTracker.canRefresh(extra.id, envRefreshKey)) {
                                    return@LaunchedEffect
                                }
                                val editRevision = envRefreshTracker.editRevision(extra.id)
                                shellEnvironmentVariable?.let {
                                    val value = resolveEnvironmentBackedValue(extra.default) {
                                        viewModel.processManagerService
                                            .getShellEnvironmentVariable(processId, it)
                                    }
                                    if (envRefreshTracker.editRevision(extra.id) == editRevision) {
                                        updateTextInput(value, fromUser = false)
                                    }
                                }
                            }

                            if(isPasswordField){
                                PasswordFormField(
                                    text = textValue,
                                    title = displayName,
                                    subtitle = extra.description,
                                    mask = '⬤',
                                    onValueChange = { updateTextInput(it) },
                                    singleLine = !isMultilineText,
                                    readOnly = readOnly,
                                    minLines = if (isMultilineText) 4 else 1
                                )
                            }
                            else{
                                val picker: (@Composable () -> Unit)? = if (readOnly) {
                                    null
                                } else if(useFolderPicker){
                                    {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                            FolderPicker(useRelativePaths = true) {
                                                updateTextInput(it)
                                            }
                                        }
                                    }
                                }
                                else if(useMultiFilePicker){
                                    {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                            MultiFilePicker(
                                                useRelativePaths = true,
                                                mimeType = pickerMimeType
                                            ) {
                                                updateTextInput(it.joinToString(","))
                                            }
                                        }
                                    }
                                }
                                else if(useSingleFilePicker){
                                    {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                            SingleFilePicker(
                                                useRelativePaths = true,
                                                mimeType = pickerMimeType
                                            ) {
                                                updateTextInput(it)
                                            }
                                        }
                                    }
                                }
                                else {
                                    null
                                }
                                val showCopyButton = extra.flags.hasFlag(ExtraFlags.COPY_BUTTON)
                                val context = LocalContext.current
                                GenericTextFormField(
                                    text = textValue,
                                    title = displayName,
                                    subtitle = extra.description,
                                    onValueChange = { updateTextInput(it) },
                                    singleLine = !isMultilineText,
                                    readOnly = readOnly,
                                    minLines = if (isMultilineText) 4 else 1,
                                    trailingIcon = if (showCopyButton) {
                                        {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                picker?.invoke()
                                                IconButton(
                                                    enabled = textValue.value.isNotEmpty(),
                                                    onClick = {
                                                        context.getSystemService(ClipboardManager::class.java)
                                                            ?.setPrimaryClip(ClipData.newPlainText(displayName, textValue.value))
                                                    }
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy $displayName")
                                                }
                                            }
                                        }
                                    } else {
                                        picker
                                    }
                                )
                            }



                        }

                        "BOOLEAN" -> {
                            val booleanExpanded = remember { mutableStateOf(false) }
                            val shellEnvironmentVariable = remember(extra.default) {
                                extra.default.environmentVariableReferenceOrNull()
                            }
                            val selectedOptionForBoolean =
                                rememberSaveable(extra.id, extra.default, extra.defaultBoolean) {
                                    mutableStateOf(extra.defaultBoolean.toString())
                                }
                            val booleanOptions = listOf("TRUE", "FALSE")

                            LaunchedEffect(processId, extra.id, shellEnvironmentVariable, envRefreshKey) {
                                if (envRefreshKey != null && !envRefreshTracker.canRefresh(extra.id, envRefreshKey)) {
                                    return@LaunchedEffect
                                }
                                val editRevision = envRefreshTracker.editRevision(extra.id)
                                shellEnvironmentVariable?.let { variableName ->
                                    resolveEnvironmentBackedValue(extra.default) {
                                        viewModel.processManagerService
                                            .getShellEnvironmentVariable(processId, it)
                                    }
                                        ?.toShellBooleanOrNull()
                                        ?.let {
                                            if (envRefreshTracker.editRevision(extra.id) == editRevision) {
                                                selectedOptionForBoolean.value = it
                                            }
                                        }
                                }
                            }

                            LaunchedEffect(key1 = selectedOptionForBoolean.value) {
                                addToExtraInputs(
                                    CommandExtraInput(
                                        extra.name,
                                        extra.default,
                                        selectedOptionForBoolean.value,
                                        extra.type,
                                        extra.defaultBoolean,
                                        extra.id,
                                        extra.description
                                    )
                                )
                            }

                            Text(text = displayName, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            if(extra.description.isNotEmpty()){
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(text = extra.description, fontSize = 14.sp, fontWeight = FontWeight.Normal)
                            }
                            Spacer(modifier = Modifier.height(10.dp))


                            OptionSelectorBoolean(
                                options = booleanOptions,
                                selectedOption = selectedOptionForBoolean,
                                expanded = booleanExpanded,
                                onUserChange = { onExtraEdited(extra, selectedOptionForBoolean.value) }
                            )
                        }

                        "SELECTABLE", "SELECTABLE_FLAT", "BUTTON" -> {
                            val isFlat = extra.type == "SELECTABLE_FLAT"
                            val isButton = extra.type == "BUTTON"
                            val expanded = remember { mutableStateOf(false) }
                            val configuredOptions = extra.selectableOptions
                            val shellEnvironmentVariable = remember(configuredOptions) {
                                configuredOptions.values.singleOrNull()
                                    ?.environmentVariableReferenceOrNull()
                            }
                            val defaultEnvironmentVariable = remember(extra.default) {
                                extra.default.environmentVariableReferenceOrNull()
                            }
                            var options by remember(extra.id, configuredOptions) {
                                mutableStateOf(configuredOptions)
                            }
                            var selectableFetchFailed by remember(extra.id, configuredOptions) {
                                mutableStateOf(false)
                            }
                            val selectedOption =
                                rememberSaveable(extra.id, extra.default, configuredOptions) {
                                    mutableStateOf(
                                        configuredOptions[extra.default]
                                            ?: if (isButton) {
                                                extra.default
                                            } else {
                                                extra.default.ifEmpty {
                                                    configuredOptions.values.firstOrNull().orEmpty()
                                                }
                                            }
                                    )
                                }

                            LaunchedEffect(
                                processId,
                                extra.id,
                                shellEnvironmentVariable,
                                defaultEnvironmentVariable,
                                if (shellEnvironmentVariable != null || defaultEnvironmentVariable != null)
                                    envRefreshKey else null
                            ) {
                                if (envRefreshKey != null && !envRefreshTracker.canRefresh(extra.id, envRefreshKey)) {
                                    return@LaunchedEffect
                                }
                                val editRevision = envRefreshTracker.editRevision(extra.id)
                                val resolvedDefault = resolveEnvironmentBackedValue(extra.default) {
                                    viewModel.processManagerService
                                        .getShellEnvironmentVariable(processId, it)
                                }
                                val resolvedOptions = if (shellEnvironmentVariable != null) {
                                    viewModel.processManagerService
                                        .getShellEnvironmentVariable(processId, shellEnvironmentVariable)
                                        ?.toSelectableOptions()
                                        ?.takeIf { it.isNotEmpty() }
                                } else {
                                    configuredOptions
                                }

                                if (envRefreshTracker.editRevision(extra.id) != editRevision) return@LaunchedEffect
                                if (resolvedOptions == null) {
                                    selectableFetchFailed = true
                                    expanded.value = false
                                    options = emptyMap()
                                    selectedOption.value = "Error fetching"
                                } else {
                                    selectableFetchFailed = false
                                    options = resolvedOptions
                                    selectedOption.value = resolvedOptions[resolvedDefault]
                                        ?: if (isButton) {
                                            resolvedDefault
                                        } else {
                                            if (defaultEnvironmentVariable != null) resolvedDefault
                                            else resolvedDefault.ifEmpty {
                                                resolvedOptions.values.firstOrNull().orEmpty()
                                            }
                                        }
                                }
                            }

                            LaunchedEffect(key1 = selectedOption.value) {
                                addToExtraInputs(
                                    CommandExtraInput(
                                        extra.name,
                                        selectedOption.value,
                                        selectedOption.value,
                                        extra.type,
                                        extra.defaultBoolean,
                                        extra.id,
                                        extra.description
                                    )
                                )
                            }

                            Column {
                                Text(
                                    text = displayName,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if(extra.description.isNotEmpty()){
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(text = extra.description, fontSize = 14.sp, fontWeight = FontWeight.Normal)
                                }
                                Spacer(modifier = Modifier.height(10.dp))

                                if (isButton) {
                                    ButtonOptionSelector(
                                        options = options,
                                        selectedOption = selectedOption,
                                        enabled = !selectableFetchFailed,
                                        onOptionClick = { value ->
                                            val updatedInputs = addToExtraInputs(
                                                CommandExtraInput(
                                                    extra.name,
                                                    value,
                                                    value,
                                                    extra.type,
                                                    extra.defaultBoolean,
                                                    extra.id,
                                                    extra.description
                                                )
                                            )
                                            if (
                                                isRealtimeCommand ||
                                                extra.flags.hasFlag(ExtraFlags.REALTIME)
                                            ) {
                                                recordExtraEdit(extra, value)
                                                runRealtimeCommand(updatedInputs)
                                            }
                                        }
                                    )
                                } else if (isFlat) {
                                    FlatOptionSelector(
                                        options = options,
                                        selectedOption = selectedOption,
                                        enabled = !selectableFetchFailed,
                                        onUserChange = { onExtraEdited(extra, selectedOption.value) }
                                    )
                                } else {
                                    OptionSelector(
                                        options = options,
                                        selectedOption = selectedOption,
                                        expanded = expanded,
                                        enabled = !selectableFetchFailed,
                                        onUserChange = { onExtraEdited(extra, selectedOption.value) }
                                    )
                                }
                            }
                        }
                        "MULTI_SELECTABLE", "MULTI_SELECTABLE_FLAT" -> {
                            val isFlat = extra.type == "MULTI_SELECTABLE_FLAT"
                            val expanded = remember { mutableStateOf(false) }
                            val configuredOptions = extra.selectableOptions
                            val shellEnvironmentVariable = remember(configuredOptions) {
                                configuredOptions.values.singleOrNull()
                                    ?.environmentVariableReferenceOrNull()
                            }
                            val defaultEnvironmentVariable = remember(extra.default) {
                                extra.default.environmentVariableReferenceOrNull()
                            }
                            var options by remember(extra.id, configuredOptions) {
                                mutableStateOf(configuredOptions)
                            }
                            var selectableFetchFailed by remember(extra.id, configuredOptions) {
                                mutableStateOf(false)
                            }
                            val selectedOptions =
                                rememberSaveable(extra.id, extra.default, configuredOptions) {
                                    mutableStateOf(
                                        resolveMultiSelectableDefaults(extra.default, configuredOptions)
                                    )
                                }

                            LaunchedEffect(
                                processId,
                                extra.id,
                                shellEnvironmentVariable,
                                defaultEnvironmentVariable,
                                if (shellEnvironmentVariable != null || defaultEnvironmentVariable != null)
                                    envRefreshKey else null
                            ) {
                                if (envRefreshKey != null && !envRefreshTracker.canRefresh(extra.id, envRefreshKey)) {
                                    return@LaunchedEffect
                                }
                                val editRevision = envRefreshTracker.editRevision(extra.id)
                                val resolvedDefault = resolveEnvironmentBackedValue(extra.default) {
                                    viewModel.processManagerService
                                        .getShellEnvironmentVariable(processId, it)
                                }
                                val resolvedOptions = if (shellEnvironmentVariable != null) {
                                    viewModel.processManagerService
                                        .getShellEnvironmentVariable(processId, shellEnvironmentVariable)
                                        ?.toSelectableOptions()
                                        ?.takeIf { it.isNotEmpty() }
                                } else {
                                    configuredOptions
                                }

                                if (envRefreshTracker.editRevision(extra.id) != editRevision) return@LaunchedEffect
                                if (resolvedOptions == null) {
                                        selectableFetchFailed = true
                                        expanded.value = false
                                        options = emptyMap()
                                        selectedOptions.value = emptyList()
                                } else {
                                        selectableFetchFailed = false
                                        options = resolvedOptions
                                        selectedOptions.value =
                                            if (defaultEnvironmentVariable != null && resolvedDefault.isEmpty()) {
                                                emptyList()
                                            } else {
                                                resolveMultiSelectableDefaults(resolvedDefault, resolvedOptions)
                                            }
                                }
                            }

                            LaunchedEffect(selectedOptions.value) {
                                val value = selectedOptions.value.toMultiSelectableValue()
                                addToExtraInputs(
                                    CommandExtraInput(
                                        extra.name,
                                        extra.default,
                                        value,
                                        extra.type,
                                        extra.defaultBoolean,
                                        extra.id,
                                        extra.description
                                    )
                                )
                            }

                            Column {
                                Text(
                                    text = displayName,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (extra.description.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = extra.description,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Normal
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))

                                if (isFlat) {
                                    FlatMultiOptionSelector(
                                        options = options,
                                        selectedOptions = selectedOptions,
                                        enabled = !selectableFetchFailed,
                                        onUserChange = { onExtraEdited(extra, selectedOptions.value.toMultiSelectableValue()) }
                                    )
                                } else {
                                    MultiOptionSelector(
                                        options = options,
                                        selectedOptions = selectedOptions,
                                        expanded = expanded,
                                        enabled = !selectableFetchFailed,
                                        onUserChange = { onExtraEdited(extra, selectedOptions.value.toMultiSelectableValue()) }
                                    )
                                }
                            }
                        }
                        "SLIDER" -> {
                            val isIntegerSlider = extra.flags.hasFlag(ExtraFlags.INT)
                            val shellEnvironmentVariable = remember(extra.default) {
                                extra.default.environmentVariableReferenceOrNull()
                            }
                            var sliderConfiguration by remember(extra.id, extra.default) {
                                mutableStateOf(extra.default)
                            }

                            LaunchedEffect(processId, extra.id, shellEnvironmentVariable, envRefreshKey) {
                                if (envRefreshKey != null && !envRefreshTracker.canRefresh(extra.id, envRefreshKey)) {
                                    return@LaunchedEffect
                                }
                                val editRevision = envRefreshTracker.editRevision(extra.id)
                                shellEnvironmentVariable?.let { variableName ->
                                    val configuration = resolveEnvironmentBackedValue(extra.default) {
                                        viewModel.processManagerService
                                            .getShellEnvironmentVariable(processId, it)
                                    }
                                    if (envRefreshTracker.editRevision(extra.id) == editRevision) {
                                        sliderConfiguration = configuration
                                    }
                                }
                            }

                            val sliderValues = sliderConfiguration.split(",")
                            val configuredStart = sliderValues.elementAtOrNull(0)?.trim()?.toFloatOrNull() ?: 0F
                            val configuredEnd = sliderValues.elementAtOrNull(2)?.trim()?.toFloatOrNull() ?: 100F
                            val startValue = if (isIntegerSlider) configuredStart.roundToInt().toFloat() else configuredStart
                            val endValue = if (isIntegerSlider) configuredEnd.roundToInt().toFloat() else configuredEnd
                            val rangeStart = minOf(startValue, endValue)
                            val rangeEnd = maxOf(startValue, endValue).takeIf { it > rangeStart }
                                ?: (rangeStart + 1F)
                            val configuredDefault = sliderValues.elementAtOrNull(1)
                                ?.trim()
                                ?.toFloatOrNull()
                                ?: 57F
                            val defaultValue = (if (isIntegerSlider) {
                                configuredDefault.roundToInt().toFloat()
                            } else {
                                configuredDefault
                            }).coerceIn(rangeStart, rangeEnd)

                            //Timber.d("RawDef: ${extra.default} DEFAULT: ${extra.default.split(",")} Start value: $startValue, End value: $endValue, Default Value: $defaultValue")


                            val sliderState = remember(sliderConfiguration, isIntegerSlider) {
                                SliderState(
                                    value = defaultValue,
                                    valueRange = rangeStart..rangeEnd,
                                    steps = if (isIntegerSlider) {
                                        (rangeEnd - rangeStart).roundToInt().minus(1).coerceAtLeast(0)
                                    } else {
                                        0
                                    }
                                )
                            }

                            LaunchedEffect(key1 = sliderState.value) {
                                addToExtraInputs(
                                    CommandExtraInput(
                                        extra.name,
                                        extra.default,
                                        sliderState.value.toSliderValue(isIntegerSlider),
                                        extra.type,
                                        extra.defaultBoolean,
                                        extra.id,
                                        extra.description
                                    )
                                )
                            }

                            Column {
                                Text(
                                    text = displayName,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if(extra.description.isNotEmpty()){
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(text = extra.description, fontSize = 14.sp, fontWeight = FontWeight.Normal)
                                }
                                Spacer(modifier = Modifier.height(10.dp))

                                SliderSelector(
                                    state = sliderState,
                                    value = sliderState.value.toSliderValue(isIntegerSlider),
                                    isInteger = isIntegerSlider,
                                    onUserChange = {
                                        val value = sliderState.value.toSliderValue(isIntegerSlider)
                                        onExtraEdited(extra, "$rangeStart,$value,$rangeEnd")
                                    }
                                )

                            }
                        }
                    }
                    }
                }
            }

            val horizontalScrollState = rememberScrollState()


            if(visibleExtras.any { it.type == "FLAG" }){
                Column {
                    Text(
                        text = "FLAGS",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(text = "Extra flags to enable/disable.", fontSize = 14.sp, fontWeight = FontWeight.Normal)
                }
            }



            Row(Modifier.horizontalScroll(horizontalScrollState), horizontalArrangement = Arrangement.spacedBy(5.dp)){
                for(flag in visibleExtras.filter { it.type == "FLAG" }){
                    key(flag.id) {
                    val isChecked = rememberSaveable(flag.id, flag.defaultBoolean) {
                        mutableStateOf(flag.defaultBoolean)
                    }

                    //Timber.d("RawDef: ${extra.default} DEFAULT: ${extra.default.split(",")} Start value: $startValue, End value: $endValue, Default Value: $defaultValue")

                    LaunchedEffect(key1 = isChecked.value) {
                        addToExtraInputs(
                            CommandExtraInput(
                                flag.name,
                                flag.default,
                                if (isChecked.value) flag.default else "",
                                flag.type,
                                flag.defaultBoolean,
                                flag.id,
                                flag.description
                            )
                        )
                    }

                    Column(Modifier.widthIn(min = 100.dp, max = 250.dp)){

                        FlagSelector(
                            flag.copy(name = flag.name.replace('_', ' ')),
                            isChecked.value
                        ) {
                            isChecked.value = it
                            onExtraEdited(flag)
                        }

                    }

                }
                }
            }

        }


        if (!isRealtimeCommand) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Button(
                    modifier = Modifier
                        .padding(vertical = 15.dp)
                        .height(52.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(20),
                    //contentPadding = PaddingValues(vertical = 20.dp),
                    onClick = {
                        viewModel.main.viewModelScope.launch {

                            if(isLoading){
                                return@launch
                            }

                            isLoading = true

                            viewModel.onCommandClickWithExtras(command, inputText ?: extraInput.value, inputFiles ?: extraInputList.value, commandExtraInputs.value, processId)

                            if (command.hasNextStep()) {
                                return@launch
                            }

                            if (isRealtimeEnabled) {
                                isLoading = false
                                return@launch
                            }

                            //Don't close the activity if intent is started with async false.
                            //If intent is started with async true, the closing logic is in the event listener inside DirectCommandActivity
                            if(callerName == "EXTERNAL_APP"){
                                return@launch
                            }

                            if(parentSheetState != null){
                                //When this activity is opened from share receiver
                                delay(900)
                                activity?.finish()
                                viewModel.currentExtrasDetails.value = null
                            }else{
                                //when this activity is opened from the app itself.
                                delay(1500)
                                openState.value = false
                                viewModel.currentExtrasDetails.value = null
                            }
                        }
                    },

                    ) {


                    Column {
                        when (isLoading) {
                            true -> {
                                CircularProgressIndicator(
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(24.dp),
                                    color = Color.Black.copy(alpha = 0.4F)
                                )
                            }

                            false -> {
                                Text(
                                    text = "RUN",
                                    //modifier = Modifier.align(Alignment.Center),
                                    letterSpacing = 1.11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                }
            }
        }


    }

}

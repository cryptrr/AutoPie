package com.autopi.autopieapp.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import com.google.gson.annotations.JsonAdapter
import java.lang.reflect.Type
import java.util.Locale

const val SECRET_VALUE_PLACEHOLDER = "⬤⬤⬤⬤⬤⬤⬤⬤"

data class CommandModel(
    override val id: String = "",
    override val type: CommandType? = null,
    override val name: String = "",
    override val path: String = "",
    override val command: String = "",
    //TODO: Exec - Marked for deletion
    override val exec: String = "",
    override val selectors: List<String>? = emptyList(),
    override val cronInterval: String? = "",
    override val flags: List<String>? = null,
    override val extras: List<CommandExtra>? = null,
    override val multiStage: Boolean? = false,
    override val steps: List<CommandStep> = emptyList(),
    override val version: String = "",
    val installerVersion: String? = null,
    override val summary: String = "",
    internal val stageParentId: String? = null,
    ) : CommandInterface

data class CommandStep(
    val id: String = "",
    val commandId: String? = null,
    val path: String = "",
    val command: String = "",
    val flags: List<String>? = null,
    val extras: List<CommandExtra>? = null
)

class CommandStepResolutionException(val commandId: String) :
    IllegalArgumentException("Command not found: $commandId")

fun CommandModel.resolveCommandSteps(commandsById: Map<String, CommandModel>): CommandModel {
    if (multiStage != true || stageParentId != null) return this
    return copy(
        steps = steps.map { step ->
            val referencedId = step.commandId?.takeIf(String::isNotBlank) ?: return@map step
            val referencedCommand = commandsById[referencedId]
                ?: throw CommandStepResolutionException(referencedId)
            step.copy(
                path = referencedCommand.path,
                command = referencedCommand.command,
                flags = (referencedCommand.flags.orEmpty() + step.flags.orEmpty())
                    .distinct()
                    .takeIf { it.isNotEmpty() },
                extras = referencedCommand.extras
            )
        }
    )
}

fun CommandModel.firstStepOrSelf(): CommandModel {
    if (multiStage != true || stageParentId != null) return this
    val parentId = id.ifBlank { name }
    val identifiedSteps = steps.mapIndexed { index, step ->
        if (step.id.isBlank()) step.copy(id = index.toString()) else step
    }
    val step = identifiedSteps.firstOrNull() ?: return this
    return copy(
        id = step.namespacedId(parentId),
        stageParentId = parentId,
        path = step.path,
        command = step.command,
        flags = (flags.orEmpty() + step.flags.orEmpty())
            .distinct()
            .takeIf { it.isNotEmpty() },
        extras = step.extras,
        steps = identifiedSteps
    )
}

fun CommandModel.nextStepOrNull(): CommandModel? {
    if (multiStage != true || steps.size <= 1) return null
    val remainingSteps = steps.drop(1)
    val nextStep = remainingSteps.first()
    val parentId = stageParentId ?: id.substringBeforeLast('.', id).ifBlank { name }
    return copy(
        id = nextStep.namespacedId(parentId),
        stageParentId = parentId,
        path = nextStep.path,
        command = nextStep.command,
        flags = nextStep.flags,
        extras = nextStep.extras,
        steps = remainingSteps
    )
}

fun CommandStep.namespacedId(parentId: String): String =
    if (parentId.isBlank()) id else "$parentId.$id"

internal fun CommandInterface.configCommandIds(): List<String> {
    val commandId = id.ifBlank { name }
    val stage = (this as? CommandModel)?.takeIf { it.stageParentId != null }?.steps?.firstOrNull()
        ?: return listOf(commandId)
    // Older extras sheets could append the active step ID again before saving.
    val legacyId = stage.namespacedId(commandId)
    return listOf(commandId, legacyId, stage.namespacedId(legacyId))
}

fun CommandModel.hasNextStep(): Boolean = multiStage == true && steps.size > 1

enum class HomeCommandPreview(val preferenceValue: String) {
    SUMMARY("summary"),
    COMMAND("command");

    companion object {
        fun fromPreference(value: String): HomeCommandPreview =
            entries.firstOrNull { it.preferenceValue == value } ?: SUMMARY
    }
}

fun CommandModel.homePreview(mode: HomeCommandPreview): String =
    if (mode == HomeCommandPreview.SUMMARY) {
        summary.takeIf(String::isNotBlank) ?: commandPreview()
    } else {
        commandPreview()
    }

private fun CommandModel.commandPreview(): String = firstStepOrSelf().command
        .lines()
        .filter(String::isNotBlank)
        .joinToString("\n")
        .ifBlank { steps.map { it.commandId }.joinToString("\n") }

fun CommandModel.matchesSearch(query: String): Boolean {
    if (query.isBlank()) return true

    return name.contains(query, ignoreCase = true) ||
        summary.contains(query, ignoreCase = true) ||
        command.contains(query, ignoreCase = true) ||
        exec.contains(query, ignoreCase = true) ||
        type.toString().contains(query, ignoreCase = true) ||
        steps.any { step ->
            step.command.contains(query, ignoreCase = true) ||
                step.commandId.orEmpty().contains(query, ignoreCase = true)
        }
}

fun CommandModel.hasUserFacingExtras(): Boolean = extras.orEmpty().any {
    !it.flags.hasFlag(ExtraFlags.INTERNAL_CONFIG)
}

internal fun CommandModel.shouldOpenExtrasOnShareTap(): Boolean =
    flags.hasFlag(CommandFlags.REALTIME) || hasUnsetRequiredExtras()

fun CommandModel.hasUnsetRequiredExtras(): Boolean = extras.orEmpty().any {
    !it.flags.hasFlag(ExtraFlags.INTERNAL_CONFIG) &&
        !it.isSecretExtra() &&
        it.type.isTextExtraType() &&
        it.default.isEmpty() &&
        it.required
}

fun String.isTextExtraType(): Boolean = this == "STRING" || this == "TEXT"

fun CommandExtra.isMultilineText(): Boolean =
    type == "TEXT" || (type == "STRING" && flags.hasFlag(ExtraFlags.MULTILINE))

data class CommandCreationModel(
    val selectedCommandType: String,
    val commandName: String,
    val directory: String,
    val command: String,
    val exec: String = "",
    val cronInterval: String,
    val selectors: String,
    val isValidCommand: Boolean,
    val commandExtras: List<CommandExtra>
)

interface CommandInterface {
    val id: String
    val type: CommandType?
    val name: String
    val summary: String
    val path: String
    val command: String
    val exec: String?
    val selectors: List<String>?
    val cronInterval: String?
    val multiStage: Boolean?
    val steps: List<CommandStep>
    val flags: List<String>?
    val extras: List<CommandExtra>?
    val version: String
}

@JsonAdapter(CommandExtraAdapter::class)
data class CommandExtra(
    val id: String,
    val name: String = "",
    val type: String = "",
    val default: String = "",
    val description: String = "",
    val defaultBoolean: Boolean = true,
    val required: Boolean = true,
    val flags: List<String>? = null,
    val visibleWhen: ExtraVisibilityRule? = null,
    @field:JsonAdapter(SelectableOptionsAdapter::class)
    val selectableOptions: Map<String, String> = emptyMap()
)

fun CommandExtra.isSecretExtra(): Boolean =
    flags.hasFlag(ExtraFlags.PASSWORD) ||
        flags.hasFlag(ExtraFlags.SECRET) ||
        name.uppercase(Locale.ROOT).let { normalizedName ->
            normalizedName.endsWith("PASSWORD") ||
                normalizedName.endsWith("PASSWD") ||
                normalizedName.endsWith("SECRET")
        }

fun CommandExtra.secretKey(commandId: String): String = "$commandId@$name"

fun CommandExtra.withoutStoredSecretDefault(): CommandExtra =
    if (isSecretExtra()) copy(default = "") else this

class CommandExtraAdapter : JsonDeserializer<CommandExtra> {
    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext
    ): CommandExtra {
        val source = json.asJsonObject
        return CommandExtra(
            id = source.stringOrDefault("id"),
            name = source.stringOrDefault("name"),
            type = source.stringOrDefault("type"),
            default = source.stringOrDefault("default"),
            description = source.stringOrDefault("description"),
            defaultBoolean = source.booleanOrDefault("defaultBoolean", true),
            required = source.booleanOrDefault("required", true),
            flags = source.get("flags")?.takeUnless { it.isJsonNull }?.asJsonArray?.map { it.asString },
            visibleWhen = source.get("visibleWhen")?.takeUnless { it.isJsonNull }?.let {
                context.deserialize(it, ExtraVisibilityRule::class.java)
            },
            selectableOptions = source.get("selectableOptions")?.takeUnless { it.isJsonNull }?.let {
                SelectableOptionsAdapter().deserialize(it, Map::class.java, context)
            }.orEmpty()
        )
    }
}

private fun JsonObject.stringOrDefault(name: String, default: String = ""): String =
    get(name)?.takeUnless { it.isJsonNull }?.asString ?: default

private fun JsonObject.booleanOrDefault(name: String, default: Boolean): Boolean =
    get(name)?.takeUnless { it.isJsonNull }?.asBoolean ?: default

class SelectableOptionsAdapter :
    JsonDeserializer<Map<String, String>>,
    JsonSerializer<Map<String, String>> {

    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext
    ): Map<String, String> = when {
        json.isJsonObject -> json.asJsonObject.entrySet().associateTo(linkedMapOf()) { (label, value) ->
            label to value.asString
        }

        json.isJsonArray -> json.asJsonArray.associateTo(linkedMapOf()) { option ->
            option.asString to option.asString
        }

        else -> emptyMap()
    }

    override fun serialize(
        src: Map<String, String>,
        typeOfSrc: Type,
        context: JsonSerializationContext
    ): JsonElement = context.serialize(src)
}

data class ExtraVisibilityRule(
    val all: List<ExtraVisibilityRule>? = null,
    val or: List<ExtraVisibilityRule>? = null,
    val any: List<ExtraVisibilityRule>? = null,
    val not: ExtraVisibilityRule? = null,
    val extraId: String? = null,
    val equals: JsonElement? = null,
    val notEquals: JsonElement? = null,
    val startsWith: String? = null,
    val endsWith: String? = null,
    val contains: String? = null,
    val matches: String? = null,
    val gt: JsonElement? = null,
    val gte: JsonElement? = null,
    val lt: JsonElement? = null,
    val lte: JsonElement? = null,
    val oneOf: List<JsonElement>? = null,
    val exists: Boolean? = null,
    val isEmpty: Boolean? = null
)

data class ProcessResult(
    val key: String,
    val processId: Int,
    val success: Boolean,
    val output: String,
    val partial: Boolean = false,
    val exportedOutput: String? = null,
)

data class CommandResult(
    val key: String,
    val processId: Int,
    val success: Boolean,
    val output: String,
    val jobType: JobType,
    val jobKey: String,
    val partial: Boolean = false,
    val exportedOutput: String? = null,
)

data class InputParsedData(
    val id: Int = (1000..9999).random(),
    val name: String = "",
    val type: String = "",
    val value: String = "",
    val description: String = "",
    val defaultBoolean: Boolean = true,
    val selectableOptions: List<String> = emptyList()
)

data class CommandExtraInput(
    val name: String,
    val default: String,
    val value: String,
    val type: String,
    val defaultBoolean: Boolean,
    val id: String,
    val description: String
)

enum class CommandType {
    SHARE,
    MANUAL,
    FILE_OBSERVER,
    CRON
}

enum class JobType {
    URL,
    URLS,
    FILE,
    FILES,
    DIRECTORY,
    TEXT,
    STANDALONE,
    CRON
}

data class ExecAndCommand(
    val type: ExecType,
    val execPath: String,
    val command: String

)

enum class ExecType {
    ABSOLUTE_PATH,
    AUTOPIE_PACKAGE,
    SHELL_INSTALLED
}

data class InstalledPackageModel(
    val name: String,
    val path: String,
    val version: String,
    val hasUpdate: Boolean,
)

package com.reminderapp.parser

enum class SlashCommandType {
    AI,
    OFF,
    ALARM,
    NAG,
    PLAN,
    NOTE,
    LIST
}

data class SlashCommandSpec(
    val type: SlashCommandType,
    val command: String,
    val hint: String
)

data class ParsedSlashCommand(
    val type: SlashCommandType?,
    val body: String
)

object SlashCommands {

    val ALL: List<SlashCommandSpec> = listOf(
        SlashCommandSpec(SlashCommandType.AI, "/ai", "Ask AI directly"),
        SlashCommandSpec(SlashCommandType.OFF, "/off", "Offline parser only"),
        SlashCommandSpec(SlashCommandType.ALARM, "/alarm", "Set ringing alarm"),
        SlashCommandSpec(SlashCommandType.NAG, "/nag", "Urgent 15m nag loop"),
        SlashCommandSpec(SlashCommandType.PLAN, "/plan", "Break down a big task"),
        SlashCommandSpec(SlashCommandType.NOTE, "/note", "Save to Obsidian"),
        SlashCommandSpec(SlashCommandType.LIST, "/list", "Show upcoming tasks")
    )

    fun filterForInput(input: String): List<SlashCommandSpec> {
        if (!input.startsWith("/")) return emptyList()
        if (input.contains(' ') || input.contains('\n') || input.contains('\t')) return emptyList()
        val query = input.lowercase()
        return ALL.filter { it.command.startsWith(query) }
    }

    fun parse(input: String): ParsedSlashCommand {
        val trimmed = input.trim()
        if (!trimmed.startsWith("/")) {
            return ParsedSlashCommand(type = null, body = trimmed)
        }

        val firstSpace = trimmed.indexOfFirst { it.isWhitespace() }
        val token = if (firstSpace == -1) trimmed else trimmed.substring(0, firstSpace)
        val body = if (firstSpace == -1) "" else trimmed.substring(firstSpace + 1).trim()

        val matched = ALL.firstOrNull { it.command.equals(token, ignoreCase = true) }
        return if (matched != null) {
            ParsedSlashCommand(type = matched.type, body = body)
        } else {
            ParsedSlashCommand(type = null, body = trimmed)
        }
    }
}

// Interface preference only; no translated string is used as a protocol value.
package com.twindesk.android

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private const val SystemLanguage = "system"
private const val ChineseLanguage = "zh-Hans"
private const val EnglishLanguage = "en"
private const val InterfacePreferences = "duodesk-interface"
private const val PreferenceLanguage = "language"

internal fun localizedText(context: Context, text: String, vararg args: Any?): String {
    val choice = context.getSharedPreferences(InterfacePreferences, Context.MODE_PRIVATE)
        .getString(PreferenceLanguage, SystemLanguage)
    val chinese = when (choice) {
        ChineseLanguage -> true
        EnglishLanguage -> false
        else -> context.resources.configuration.locales[0]?.language == "zh"
    }
    return formatMessage(if (chinese) DuoDeskChinese[text] ?: text else text, args)
}

private data class InterfaceLanguage(val choice: String = SystemLanguage, val chinese: Boolean = false, val change: (String) -> Unit = {})
private val LocalInterfaceLanguage = staticCompositionLocalOf { InterfaceLanguage() }

@Composable
internal fun LocaleProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(InterfacePreferences, Context.MODE_PRIVATE) }
    val choices = listOf(SystemLanguage, ChineseLanguage, EnglishLanguage)
    var choice by remember(prefs) {
        mutableStateOf(prefs.getString(PreferenceLanguage, SystemLanguage)?.takeIf { it in choices } ?: SystemLanguage)
    }
    val configuration = LocalConfiguration.current
    val chinese = choice == ChineseLanguage || (choice == SystemLanguage && configuration.locales[0]?.language == "zh")
    CompositionLocalProvider(LocalInterfaceLanguage provides InterfaceLanguage(choice, chinese, { requested ->
        if (requested in choices && requested != choice) {
            prefs.edit().putString(PreferenceLanguage, requested).apply()
            Notify.channels(context)
            choice = requested
        }
    }), content = content)
}

@Composable
internal fun l10n(text: String): String =
    if (LocalInterfaceLanguage.current.chinese) DuoDeskChinese[text] ?: text else text

// Translate the message template before inserting device names or other user data.
private val messageArgument = Regex("\\{arg([0-9]+)\\}")

private fun formatMessage(text: String, args: Array<out Any?>): String =
    if (args.isEmpty()) text else messageArgument.replace(text) { match ->
        val index = match.groupValues[1].toIntOrNull()
        if (index != null && index in args.indices) args[index].toString() else match.value
    }

@Composable
internal fun l10n(text: String, vararg args: Any?): String = formatMessage(l10n(text), args)

@Composable
internal fun LanguageCard() {
    val current = LocalInterfaceLanguage.current
    MacCard("Language") {
        MacRow("Choose the language shown in DuoDesk", first = true) {}
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((value, label) in listOf(SystemLanguage to "Follow system", ChineseLanguage to "简体中文", EnglishLanguage to "English")) {
                SecondaryButton(if (value == current.choice) "✓ " + l10n(label) else l10n(label),
                    modifier = Modifier.fillMaxWidth()) { current.change(value) }
            }
        }
    }
}

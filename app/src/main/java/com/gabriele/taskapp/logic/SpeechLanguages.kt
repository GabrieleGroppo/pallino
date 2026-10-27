package com.gabriele.taskapp.logic

import java.util.Locale

/** A language to ask the speech recognizer for ([tag], as "en-US"), and whether to ask it to stay on the phone. */
data class SpeechChoice(val tag: String, val offline: Boolean) {
    val language: String get() = Locale.forLanguageTag(tag).language
}

/** The region a language is usually recognised in, when the phone's isn't one the recognizer knows ("en-IT"). */
private fun mainTag(language: String) = when (language) {
    "en" -> "en-US"
    "pt" -> "pt-BR"
    "zh" -> "zh-CN"
    "ar" -> "ar-SA"
    "sv" -> "sv-SE"
    "da" -> "da-DK"
    "ja" -> "ja-JP"
    "ko" -> "ko-KR"
    "el" -> "el-GR"
    "cs" -> "cs-CZ"
    "uk" -> "uk-UA"
    "hi" -> "hi-IN"
    else -> "$language-${language.uppercase(Locale.ROOT)}"
}

/** Of [tags], the one for [tag] itself, else the language's usual region, else any in the same language. */
private fun pick(tags: List<String>, tag: String, language: String): String? =
    tags.firstOrNull { it.equals(tag, ignoreCase = true) }
        ?: tags.firstOrNull { it.equals(mainTag(language), ignoreCase = true) }
        ?: tags.firstOrNull { Locale.forLanguageTag(it).language == language }

/**
 * What to try, best first, to dictate in the phone's languages ([phone], in the phone's order). For each language:
 * the recognizer's own copy on the phone ([offline]) if it has one, then its online one ([online]). A region it doesn't
 * know ("English (Italy)", en-IT, a common setting) takes the same language in another region (en-US). When nothing is
 * known about the recognizer (Android before 13, or it doesn't say), each language is tried as it is and in its usual
 * region, on the phone first and then online.
 */
fun speechChoices(phone: List<Locale>, offline: List<String> = emptyList(), online: List<String> = emptyList()): List<SpeechChoice> {
    val out = mutableListOf<SpeechChoice>()
    phone.filter { it.language.isNotEmpty() }.forEach { l ->
        val tag = l.toLanguageTag()
        val found = listOfNotNull(
            pick(offline, tag, l.language)?.let { SpeechChoice(it, offline = true) },
            pick(online, tag, l.language)?.let { SpeechChoice(it, offline = false) },
        )
        out += found.ifEmpty {
            listOf(tag, mainTag(l.language)).distinct().flatMap { listOf(SpeechChoice(it, offline = true), SpeechChoice(it, offline = false)) }
        }
    }
    return out.distinct()
}

/** The languages that can be picked for dictation, in order, as language codes ("en", "it"). */
fun speechLanguages(choices: List<SpeechChoice>): List<String> = choices.map { it.language }.distinct()

/** The languages dictation can be in, as codes: the phone's, then English and Italian (Pallino reads both). */
fun dictationLanguages(phone: List<Locale>): List<String> =
    (phone.map { it.language }.filter { it.isNotEmpty() } + listOf("en", "it")).distinct()

/** The language to dictate in: the one [picked] in Profile, or ("") the phone's first. */
fun dictationLanguage(picked: String, phone: List<Locale>): String =
    picked.ifEmpty { phone.firstOrNull()?.language?.ifEmpty { null } ?: "en" }

/** A language's name in itself, to show: "English", "Italiano". */
fun speechLanguageName(language: String): String =
    Locale.forLanguageTag(language).let { it.getDisplayLanguage(it) }.replaceFirstChar { it.titlecase(Locale.forLanguageTag(language)) }

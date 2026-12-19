package eus.christian.myapplication.core.util

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import eus.christian.myapplication.domain.model.AppLanguage

fun applyAppLanguage(language: AppLanguage) {
    val locales = when (language) {
        AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
        AppLanguage.SPANISH -> LocaleListCompat.forLanguageTags("es")
        AppLanguage.BASQUE -> LocaleListCompat.forLanguageTags("eu")
    }
    AppCompatDelegate.setApplicationLocales(locales)
}

fun contentLanguage(localeLanguageTag: String): String =
    if (localeLanguageTag.startsWith("eu", ignoreCase = true)) "eu" else "es"

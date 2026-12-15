package dev.amacomputernerd.smartledger.ui

import android.util.Log
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

internal data class LedgerSettings(
    val theme: ThemePreset = ThemePreset.SYSTEM,
    val transactions: SortOrder = SortOrder.NEWEST,
    val people: PeopleOrder = PeopleOrder.NAME
) {
    fun writeTo(values: MutablePreferences) {
        values[themeKey] = theme.name
        values.remove(legacyAccentKey)
        values[transactionsKey] = transactions.name
        values[peopleKey] = people.name
    }

    companion object {
        private val themeKey = stringPreferencesKey("theme")
        private val legacyAccentKey = stringPreferencesKey("accent")
        private val transactionsKey = stringPreferencesKey("transaction_order")
        private val peopleKey = stringPreferencesKey("people_order")

        fun read(values: Preferences) = LedgerSettings(
            theme = when (values[themeKey]) {
                "LIGHT" -> ThemePreset.SIMPLE_LIGHT
                "DARK" -> if (values[legacyAccentKey] == "OCEAN") ThemePreset.OCEAN else ThemePreset.SIMPLE_DARK
                else -> values.readEnum(themeKey, ThemePreset.SYSTEM)
            },
            transactions = values.readEnum(transactionsKey, SortOrder.NEWEST),
            people = values.readEnum(peopleKey, PeopleOrder.NAME)
        )

        private inline fun <reified T : Enum<T>> Preferences.readEnum(key: Preferences.Key<String>, default: T): T {
            val saved = this[key] ?: return default
            return enumValues<T>().firstOrNull { it.name == saved } ?: run {
                Log.w("SmartLedger", "Unknown value for ${key.name}; using ${default.name}")
                default
            }
        }
    }
}

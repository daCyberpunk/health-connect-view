package de.steppicrew.healthconnectview.settings

import de.steppicrew.healthconnectview.health.MaxRule
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.steppicrew.healthconnectview.health.CalorieTargetRule
import de.steppicrew.healthconnectview.health.MacroInput
import de.steppicrew.healthconnectview.health.MacroMode
import de.steppicrew.healthconnectview.health.MacroTargetResult
import de.steppicrew.healthconnectview.health.Nutrient
import de.steppicrew.healthconnectview.health.NutritionDefaults
import de.steppicrew.healthconnectview.health.ReferenceSex
import de.steppicrew.healthconnectview.health.solveMacroTargets
import de.steppicrew.healthconnectview.registry.GlucoseUnit
import de.steppicrew.healthconnectview.registry.UnitSystem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale
import de.steppicrew.healthconnectview.util.catching

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
)

/** Which colour scheme to use, regardless of the system setting. */
enum class ThemeChoice { SYSTEM, LIGHT, DARK }

/** Which units to show values in; SYSTEM follows the phone's region. */
enum class UnitChoice {
    SYSTEM,
    METRIC,
    IMPERIAL,
    ;

    fun resolve(locale: Locale): UnitSystem = when (this) {
        SYSTEM -> UnitSystem.forLocale(locale)
        METRIC -> UnitSystem.METRIC
        IMPERIAL -> UnitSystem.IMPERIAL
    }
}

/** Which unit to show blood glucose in; SYSTEM follows the phone's region. */
enum class GlucoseChoice {
    SYSTEM,
    MMOL_PER_L,
    MG_PER_DL,
    ;

    fun resolve(locale: Locale): GlucoseUnit = when (this) {
        SYSTEM -> GlucoseUnit.forLocale(locale)
        MMOL_PER_L -> GlucoseUnit.MMOL_PER_L
        MG_PER_DL -> GlucoseUnit.MG_PER_DL
    }
}

data class Settings(
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    /**
     * Material You colours drawn from the wallpaper. On by default because it makes the app
     * feel native, but some people prefer a palette that does not shift.
     */
    val dynamicColor: Boolean = true,
    /**
     * Explanations the user has opened, by key. Every explanation starts closed, so the data is
     * what shows at first glance, and stays open once opened. Per key: wanting the trend
     * explained says nothing about wanting sources explained.
     */
    val expandedExplanations: Set<String> = emptySet(),
    val units: UnitChoice = UnitChoice.SYSTEM,
    val glucose: GlucoseChoice = GlucoseChoice.SYSTEM,
    /** Single nights as dots behind a multi-day HRV line. On until switched off on the chart. */
    val showSingleNights: Boolean = true,
    /**
     * The four-week rolling mean behind a resting heart rate. Off until switched on on the
     * chart: a second line is clutter to anyone not looking for their own level.
     */
    val showRollingMean: Boolean = false,
    /** How the maximum heart rate is found; see [maxHeartRate] in `health/HeartZones.kt`. */
    val maxRule: MaxRule = MaxRule.HIGHER,
    /**
     * The maximum heart rate set by hand, used where [maxRule] is [MaxRule.SET] and kept while
     * another rule is chosen. A number the person chooses, like a tile's bands -- not a reading.
     */
    val maxHeartRate: Int? = null,
    /**
     * The year of birth, for a maximum heart rate by formula where none is set by hand. The
     * year alone: it is all the formula needs.
     */
    val birthYear: Int? = null,
    /** Past days' totals kept in memory while the app is open; see `ReadPolicy.keepPastDays`. */
    val keepPastDays: Boolean = false,
    /** The dashboard leaves out the reads of a year that cost most; see `ReadPolicy.fewerReads`. */
    val fewerReads: Boolean = false,
    /** Biological sex used locally to pick WHO micronutrient reference intakes. */
    val referenceSex: ReferenceSex = ReferenceSex.UNSPECIFIED,
    val calorieTargetRule: CalorieTargetRule = CalorieTargetRule.MANUAL,
    val calorieTargetManualKcal: Int = NutritionDefaults.DEFAULT_CALORIES_KCAL.toInt(),
    val calorieTargetOffsetKcal: Int = 0,
    val proteinMode: MacroMode = MacroMode.PERCENT,
    val proteinTarget: Double = NutritionDefaults.WHO_PROTEIN_PERCENT,
    val carbMode: MacroMode = MacroMode.PERCENT,
    val carbTarget: Double = NutritionDefaults.WHO_CARB_PERCENT,
    val fatMode: MacroMode = MacroMode.PERCENT,
    val fatTarget: Double = NutritionDefaults.WHO_FAT_PERCENT,
    val detailNutrients: Set<String> = Nutrient.DEFAULT_DETAIL_KEYS,
    val hideZeroNutrients: Boolean = true,
) {
    fun macroTargets(caloriesKcal: Double = calorieTargetManualKcal.toDouble()): MacroTargetResult =
        solveMacroTargets(
            caloriesKcal = caloriesKcal,
            protein = MacroInput(proteinMode, proteinTarget),
            carbs = MacroInput(carbMode, carbTarget),
            fat = MacroInput(fatMode, fatTarget),
        )
}

/**
 * App preferences. Display choices and how much is read -- no health data. Two settings change
 * what is read from Health Connect, both to ask it less often: [Settings.keepPastDays] and
 * [Settings.fewerReads].
 *
 * Language is deliberately absent: on Android 13+ it belongs to the platform's per-app
 * language setting, which the settings screen opens rather than duplicating. A private
 * override would disagree with what Android's own settings show.
 */
class SettingsStore(private val context: Context) {

    val settings: Flow<Settings> = context.settingsDataStore.data.map { prefs ->
        Settings(
            theme = prefs[KEY_THEME]
                ?.let { stored -> catching { ThemeChoice.valueOf(stored) }.getOrNull() }
                ?: ThemeChoice.SYSTEM,
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: true,
            expandedExplanations = prefs[KEY_EXPANDED_EXPLANATIONS] ?: emptySet(),
            units = prefs[KEY_UNITS]
                ?.let { stored -> catching { UnitChoice.valueOf(stored) }.getOrNull() }
                ?: UnitChoice.SYSTEM,
            glucose = prefs[KEY_GLUCOSE]
                ?.let { stored -> catching { GlucoseChoice.valueOf(stored) }.getOrNull() }
                ?: GlucoseChoice.SYSTEM,
            showSingleNights = prefs[KEY_SINGLE_NIGHTS] ?: true,
            showRollingMean = prefs[KEY_ROLLING_MEAN] ?: false,
            // Before the rules, a number set meant it was used.
            maxRule = prefs[KEY_MAX_RULE]
                ?.let { stored -> catching { MaxRule.valueOf(stored) }.getOrNull() }
                ?: if (prefs[KEY_MAX_HEART_RATE] != null) MaxRule.SET else MaxRule.HIGHER,
            maxHeartRate = prefs[KEY_MAX_HEART_RATE],
            birthYear = prefs[KEY_BIRTH_YEAR],
            keepPastDays = prefs[KEY_KEEP_PAST_DAYS] ?: false,
            fewerReads = prefs[KEY_FEWER_READS] ?: false,
            referenceSex = prefs[KEY_REFERENCE_SEX]
                ?.let { stored -> catching { ReferenceSex.valueOf(stored) }.getOrNull() }
                ?: ReferenceSex.UNSPECIFIED,
            calorieTargetRule = prefs[KEY_CALORIE_RULE]
                ?.let { stored -> catching { CalorieTargetRule.valueOf(stored) }.getOrNull() }
                ?: CalorieTargetRule.MANUAL,
            calorieTargetManualKcal = prefs[KEY_CALORIE_MANUAL] ?: NutritionDefaults.DEFAULT_CALORIES_KCAL.toInt(),
            calorieTargetOffsetKcal = prefs[KEY_CALORIE_OFFSET] ?: 0,
            proteinMode = prefs[KEY_PROTEIN_MODE]
                ?.let { stored -> catching { MacroMode.valueOf(stored) }.getOrNull() }
                ?: MacroMode.PERCENT,
            proteinTarget = prefs[KEY_PROTEIN_TARGET] ?: NutritionDefaults.WHO_PROTEIN_PERCENT,
            carbMode = prefs[KEY_CARB_MODE]
                ?.let { stored -> catching { MacroMode.valueOf(stored) }.getOrNull() }
                ?: MacroMode.PERCENT,
            carbTarget = prefs[KEY_CARB_TARGET] ?: NutritionDefaults.WHO_CARB_PERCENT,
            fatMode = prefs[KEY_FAT_MODE]
                ?.let { stored -> catching { MacroMode.valueOf(stored) }.getOrNull() }
                ?: MacroMode.PERCENT,
            fatTarget = prefs[KEY_FAT_TARGET] ?: NutritionDefaults.WHO_FAT_PERCENT,
            detailNutrients = prefs[KEY_DETAIL_NUTRIENTS] ?: Nutrient.DEFAULT_DETAIL_KEYS,
            hideZeroNutrients = prefs[KEY_HIDE_ZERO_NUTRIENTS] ?: true,
        )
    }

    suspend fun setMaxHeartRate(bpm: Int?) {
        context.settingsDataStore.edit { prefs ->
            if (bpm == null) prefs.remove(KEY_MAX_HEART_RATE) else prefs[KEY_MAX_HEART_RATE] = bpm
        }
    }

    suspend fun setMaxRule(rule: MaxRule) {
        context.settingsDataStore.edit { it[KEY_MAX_RULE] = rule.name }
    }

    suspend fun setBirthYear(year: Int?) {
        context.settingsDataStore.edit { prefs ->
            if (year == null) prefs.remove(KEY_BIRTH_YEAR) else prefs[KEY_BIRTH_YEAR] = year
        }
    }

    suspend fun setReferenceSex(sex: ReferenceSex) {
        context.settingsDataStore.edit { it[KEY_REFERENCE_SEX] = sex.name }
    }

    suspend fun setNutritionTargets(
        rule: CalorieTargetRule,
        manualKcal: Int,
        offsetKcal: Int,
        protein: MacroInput,
        carbs: MacroInput,
        fat: MacroInput,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_CALORIE_RULE] = rule.name
            prefs[KEY_CALORIE_MANUAL] = manualKcal
            prefs[KEY_CALORIE_OFFSET] = offsetKcal
            prefs[KEY_PROTEIN_MODE] = protein.mode.name
            prefs[KEY_PROTEIN_TARGET] = protein.value
            prefs[KEY_CARB_MODE] = carbs.mode.name
            prefs[KEY_CARB_TARGET] = carbs.value
            prefs[KEY_FAT_MODE] = fat.mode.name
            prefs[KEY_FAT_TARGET] = fat.value
        }
    }

    suspend fun setDetailNutrientSelection(selected: Set<String>, hideZero: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_DETAIL_NUTRIENTS] = selected
            prefs[KEY_HIDE_ZERO_NUTRIENTS] = hideZero
        }
    }

    suspend fun setTheme(theme: ThemeChoice) {
        context.settingsDataStore.edit { it[KEY_THEME] = theme.name }
    }

    suspend fun setUnits(units: UnitChoice) {
        context.settingsDataStore.edit { it[KEY_UNITS] = units.name }
    }

    suspend fun setGlucose(glucose: GlucoseChoice) {
        context.settingsDataStore.edit { it[KEY_GLUCOSE] = glucose.name }
    }

    suspend fun setShowSingleNights(show: Boolean) {
        context.settingsDataStore.edit { it[KEY_SINGLE_NIGHTS] = show }
    }

    suspend fun setShowRollingMean(show: Boolean) {
        context.settingsDataStore.edit { it[KEY_ROLLING_MEAN] = show }
    }

    suspend fun setKeepPastDays(keep: Boolean) {
        context.settingsDataStore.edit { it[KEY_KEEP_PAST_DAYS] = keep }
    }

    suspend fun setFewerReads(fewer: Boolean) {
        context.settingsDataStore.edit { it[KEY_FEWER_READS] = fewer }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setExplanationExpanded(key: String, expanded: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val open = prefs[KEY_EXPANDED_EXPLANATIONS] ?: emptySet()
            prefs[KEY_EXPANDED_EXPLANATIONS] = if (expanded) open + key else open - key
        }
    }

    /** Replaces every setting at once, for restoring a backup. */
    suspend fun restore(settings: Settings) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_THEME] = settings.theme.name
            prefs[KEY_DYNAMIC_COLOR] = settings.dynamicColor
            prefs[KEY_EXPANDED_EXPLANATIONS] = settings.expandedExplanations
            prefs[KEY_UNITS] = settings.units.name
            prefs[KEY_GLUCOSE] = settings.glucose.name
            prefs[KEY_SINGLE_NIGHTS] = settings.showSingleNights
            prefs[KEY_ROLLING_MEAN] = settings.showRollingMean
            prefs[KEY_MAX_RULE] = settings.maxRule.name
            settings.maxHeartRate?.let { prefs[KEY_MAX_HEART_RATE] = it } ?: prefs.remove(KEY_MAX_HEART_RATE)
            settings.birthYear?.let { prefs[KEY_BIRTH_YEAR] = it } ?: prefs.remove(KEY_BIRTH_YEAR)
            prefs[KEY_REFERENCE_SEX] = settings.referenceSex.name
            prefs[KEY_CALORIE_RULE] = settings.calorieTargetRule.name
            prefs[KEY_CALORIE_MANUAL] = settings.calorieTargetManualKcal
            prefs[KEY_CALORIE_OFFSET] = settings.calorieTargetOffsetKcal
            prefs[KEY_PROTEIN_MODE] = settings.proteinMode.name
            prefs[KEY_PROTEIN_TARGET] = settings.proteinTarget
            prefs[KEY_CARB_MODE] = settings.carbMode.name
            prefs[KEY_CARB_TARGET] = settings.carbTarget
            prefs[KEY_FAT_MODE] = settings.fatMode.name
            prefs[KEY_FAT_TARGET] = settings.fatTarget
            prefs[KEY_DETAIL_NUTRIENTS] = settings.detailNutrients
            prefs[KEY_HIDE_ZERO_NUTRIENTS] = settings.hideZeroNutrients
        }
    }

    private companion object {
        val KEY_THEME = stringPreferencesKey("theme")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_EXPANDED_EXPLANATIONS = stringSetPreferencesKey("expanded_explanations")
        val KEY_UNITS = stringPreferencesKey("units")
        val KEY_GLUCOSE = stringPreferencesKey("glucose_unit")
        val KEY_SINGLE_NIGHTS = booleanPreferencesKey("show_single_nights")
        val KEY_ROLLING_MEAN = booleanPreferencesKey("show_rolling_mean")
        val KEY_KEEP_PAST_DAYS = booleanPreferencesKey("keep_past_days")
        val KEY_FEWER_READS = booleanPreferencesKey("fewer_reads")
        val KEY_MAX_HEART_RATE = intPreferencesKey("max_heart_rate")
        val KEY_BIRTH_YEAR = intPreferencesKey("birth_year")
        val KEY_MAX_RULE = stringPreferencesKey("max_heart_rate_rule")
        val KEY_REFERENCE_SEX = stringPreferencesKey("reference_sex")
        val KEY_CALORIE_RULE = stringPreferencesKey("calorie_target_rule")
        val KEY_CALORIE_MANUAL = intPreferencesKey("calorie_target_manual")
        val KEY_CALORIE_OFFSET = intPreferencesKey("calorie_target_offset")
        val KEY_PROTEIN_MODE = stringPreferencesKey("protein_mode")
        val KEY_PROTEIN_TARGET = doublePreferencesKey("protein_target")
        val KEY_CARB_MODE = stringPreferencesKey("carb_mode")
        val KEY_CARB_TARGET = doublePreferencesKey("carb_target")
        val KEY_FAT_MODE = stringPreferencesKey("fat_mode")
        val KEY_FAT_TARGET = doublePreferencesKey("fat_target")
        val KEY_DETAIL_NUTRIENTS = stringSetPreferencesKey("detail_nutrients")
        val KEY_HIDE_ZERO_NUTRIENTS = booleanPreferencesKey("hide_zero_nutrients")
    }
}

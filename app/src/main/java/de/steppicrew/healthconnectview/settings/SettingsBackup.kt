package de.steppicrew.healthconnectview.settings

import de.steppicrew.healthconnectview.health.CalorieTargetRule
import de.steppicrew.healthconnectview.health.MacroMode
import de.steppicrew.healthconnectview.health.MaxRule
import de.steppicrew.healthconnectview.health.Nutrient
import de.steppicrew.healthconnectview.health.NutritionDefaults
import de.steppicrew.healthconnectview.health.ReferenceSex
import de.steppicrew.healthconnectview.dashboard.DashboardConfig
import de.steppicrew.healthconnectview.dashboard.DashboardJson
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import de.steppicrew.healthconnectview.util.catching

/**
 * Everything a phone switch would otherwise lose: the dashboard, the source choices and the
 * display settings. No health data -- none of these hold any -- so a backup file is safe to
 * keep anywhere and needs no premium gate.
 */
data class SettingsBackup(
    val dashboard: DashboardConfig,
    /** Per-type source filter, type name to package name. */
    val sourceSelections: Map<String, String>,
    val preferredSource: String?,
    val settings: Settings,
)

/** Why a file could not be restored; the message to show follows from which. */
sealed class BackupError(message: String) : Exception(message) {
    /** Not JSON, or JSON that is not this app's backup. */
    class NotABackup(cause: Throwable? = null) : BackupError("not a settings backup") {
        init { cause?.let(::initCause) }
    }

    /** Written by a newer version of the app, whose format this one cannot vouch for. */
    class NewerFormat(val format: Int) : BackupError("backup format $format is newer than ${SettingsBackupCodec.FORMAT}")
}

/**
 * The backup file: a small, readable JSON document, versioned so a later app can still read
 * an old file and an old app refuses a newer one rather than half-applying it.
 */
object SettingsBackupCodec {

    fun encode(backup: SettingsBackup, exportedOn: LocalDate): String = JSONObject().apply {
        put(FIELD_KIND, KIND)
        put(FIELD_FORMAT, FORMAT)
        put(FIELD_EXPORTED, exportedOn.toString())
        put(FIELD_DASHBOARD, DashboardJson.encode(backup.dashboard))
        put(
            FIELD_SOURCES,
            JSONObject().apply { backup.sourceSelections.forEach { (type, pkg) -> put(type, pkg) } },
        )
        backup.preferredSource?.let { put(FIELD_PREFERRED, it) }
        put(
            FIELD_SETTINGS,
            JSONObject().apply {
                put(FIELD_THEME, backup.settings.theme.name)
                put(FIELD_DYNAMIC, backup.settings.dynamicColor)
                put(FIELD_UNITS, backup.settings.units.name)
                put(FIELD_GLUCOSE, backup.settings.glucose.name)
                put(FIELD_SINGLE_NIGHTS, backup.settings.showSingleNights)
                put(FIELD_ROLLING_MEAN, backup.settings.showRollingMean)
                put(FIELD_KEEP_PAST_DAYS, backup.settings.keepPastDays)
                put(FIELD_FEWER_READS, backup.settings.fewerReads)
                put(FIELD_MAX_RULE, backup.settings.maxRule.name)
                backup.settings.maxHeartRate?.let { put(FIELD_MAX_HEART_RATE, it) }
                backup.settings.birthYear?.let { put(FIELD_BIRTH_YEAR, it) }
                put(FIELD_REFERENCE_SEX, backup.settings.referenceSex.name)
                put(FIELD_CALORIE_RULE, backup.settings.calorieTargetRule.name)
                put(FIELD_CALORIE_MANUAL, backup.settings.calorieTargetManualKcal)
                put(FIELD_CALORIE_OFFSET, backup.settings.calorieTargetOffsetKcal)
                put(FIELD_PROTEIN_MODE, backup.settings.proteinMode.name)
                put(FIELD_PROTEIN_TARGET, backup.settings.proteinTarget)
                put(FIELD_CARB_MODE, backup.settings.carbMode.name)
                put(FIELD_CARB_TARGET, backup.settings.carbTarget)
                put(FIELD_FAT_MODE, backup.settings.fatMode.name)
                put(FIELD_FAT_TARGET, backup.settings.fatTarget)
                put(FIELD_DETAIL_NUTRIENTS, JSONArray().apply { backup.settings.detailNutrients.sorted().forEach { put(it) } })
                put(FIELD_HIDE_ZERO_NUTRIENTS, backup.settings.hideZeroNutrients)
                put(FIELD_EXPLANATIONS, JSONArray().apply { backup.settings.expandedExplanations.sorted().forEach { put(it) } })
            },
        )
    }.toString(2)

    /**
     * Reads a backup. Rejects anything that is not one outright; within a valid backup a field
     * it cannot read falls back to its default, so one odd value does not cost the rest.
     */
    fun decode(text: String): SettingsBackup {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw BackupError.NotABackup(e)
        }
        if (root.optString(FIELD_KIND) != KIND) throw BackupError.NotABackup()
        val format = root.optInt(FIELD_FORMAT, -1)
        if (format < 1) throw BackupError.NotABackup()
        if (format > FORMAT) throw BackupError.NewerFormat(format)

        val sources = root.optJSONObject(FIELD_SOURCES)
        val settings = root.optJSONObject(FIELD_SETTINGS)
        val explanations = settings?.optJSONArray(FIELD_EXPLANATIONS)
        val detailNutrients = settings?.optJSONArray(FIELD_DETAIL_NUTRIENTS)
        return SettingsBackup(
            dashboard = root.optJSONArray(FIELD_DASHBOARD)?.let(DashboardJson::decode)?.sanitised()
                ?: DashboardConfig.DEFAULT,
            sourceSelections = sources?.keys()?.asSequence()
                ?.mapNotNull { type -> sources.optString(type).takeIf { it.isNotEmpty() }?.let { type to it } }
                ?.toMap()
                .orEmpty(),
            preferredSource = root.optString(FIELD_PREFERRED).takeIf { it.isNotEmpty() },
            settings = Settings(
                theme = settings?.optString(FIELD_THEME)
                    ?.let { catching { ThemeChoice.valueOf(it) }.getOrNull() }
                    ?: ThemeChoice.SYSTEM,
                dynamicColor = settings?.optBoolean(FIELD_DYNAMIC, true) ?: true,
                // Absent from backups made before units existed; those followed the region.
                units = settings?.optString(FIELD_UNITS)
                    ?.let { catching { UnitChoice.valueOf(it) }.getOrNull() }
                    ?: UnitChoice.SYSTEM,
                glucose = settings?.optString(FIELD_GLUCOSE)
                    ?.let { catching { GlucoseChoice.valueOf(it) }.getOrNull() }
                    ?: GlucoseChoice.SYSTEM,
                showSingleNights = settings?.optBoolean(FIELD_SINGLE_NIGHTS, true) ?: true,
                showRollingMean = settings?.optBoolean(FIELD_ROLLING_MEAN, false) ?: false,
                keepPastDays = settings?.optBoolean(FIELD_KEEP_PAST_DAYS, false) ?: false,
                fewerReads = settings?.optBoolean(FIELD_FEWER_READS, false) ?: false,
                // Absent in backups from before the rules, where a number set meant it was used.
                maxRule = settings?.optString(FIELD_MAX_RULE)
                    ?.let { catching { MaxRule.valueOf(it) }.getOrNull() }
                    ?: if (settings?.has(FIELD_MAX_HEART_RATE) == true) MaxRule.SET else MaxRule.HIGHER,
                // Absent where it was left to the data, and in backups from before it existed.
                maxHeartRate = settings?.takeIf { it.has(FIELD_MAX_HEART_RATE) }
                    ?.optInt(FIELD_MAX_HEART_RATE)?.takeIf { it > 0 },
                birthYear = settings?.takeIf { it.has(FIELD_BIRTH_YEAR) }
                    ?.optInt(FIELD_BIRTH_YEAR)?.takeIf { it > 0 },
                referenceSex = settings?.optString(FIELD_REFERENCE_SEX)
                    ?.let { catching { ReferenceSex.valueOf(it) }.getOrNull() }
                    ?: ReferenceSex.UNSPECIFIED,
                calorieTargetRule = settings?.optString(FIELD_CALORIE_RULE)
                    ?.let { catching { CalorieTargetRule.valueOf(it) }.getOrNull() }
                    ?: CalorieTargetRule.MANUAL,
                calorieTargetManualKcal = settings?.takeIf { it.has(FIELD_CALORIE_MANUAL) }
                    ?.optInt(FIELD_CALORIE_MANUAL)?.takeIf { it >= 0 }
                    ?: NutritionDefaults.DEFAULT_CALORIES_KCAL.toInt(),
                calorieTargetOffsetKcal = settings?.optInt(FIELD_CALORIE_OFFSET, 0) ?: 0,
                proteinMode = settings?.optString(FIELD_PROTEIN_MODE)
                    ?.let { catching { MacroMode.valueOf(it) }.getOrNull() }
                    ?: MacroMode.PERCENT,
                proteinTarget = settings?.optDouble(FIELD_PROTEIN_TARGET, NutritionDefaults.WHO_PROTEIN_PERCENT)
                    ?.takeIf { !it.isNaN() } ?: NutritionDefaults.WHO_PROTEIN_PERCENT,
                carbMode = settings?.optString(FIELD_CARB_MODE)
                    ?.let { catching { MacroMode.valueOf(it) }.getOrNull() }
                    ?: MacroMode.PERCENT,
                carbTarget = settings?.optDouble(FIELD_CARB_TARGET, NutritionDefaults.WHO_CARB_PERCENT)
                    ?.takeIf { !it.isNaN() } ?: NutritionDefaults.WHO_CARB_PERCENT,
                fatMode = settings?.optString(FIELD_FAT_MODE)
                    ?.let { catching { MacroMode.valueOf(it) }.getOrNull() }
                    ?: MacroMode.PERCENT,
                fatTarget = settings?.optDouble(FIELD_FAT_TARGET, NutritionDefaults.WHO_FAT_PERCENT)
                    ?.takeIf { !it.isNaN() } ?: NutritionDefaults.WHO_FAT_PERCENT,
                detailNutrients = detailNutrients
                    ?.let { list -> (0 until list.length()).mapNotNull { list.optString(it).takeIf(String::isNotEmpty) } }
                    ?.toSet()
                    ?: Nutrient.DEFAULT_DETAIL_KEYS,
                hideZeroNutrients = settings?.optBoolean(FIELD_HIDE_ZERO_NUTRIENTS, true) ?: true,
                expandedExplanations = explanations
                    ?.let { list -> (0 until list.length()).mapNotNull { list.optString(it).takeIf(String::isNotEmpty) } }
                    ?.toSet()
                    .orEmpty(),
            ),
        )
    }

    /** Marks the file as this app's, so an unrelated JSON file is refused, not misread. */
    const val KIND = "health-connect-view-settings"
    const val FORMAT = 1

    private const val FIELD_KIND = "kind"
    private const val FIELD_FORMAT = "format"
    private const val FIELD_EXPORTED = "exported"
    private const val FIELD_DASHBOARD = "dashboard"
    private const val FIELD_SOURCES = "sources"
    private const val FIELD_PREFERRED = "preferredSource"
    private const val FIELD_SETTINGS = "settings"
    private const val FIELD_THEME = "theme"
    private const val FIELD_DYNAMIC = "dynamicColor"
    private const val FIELD_UNITS = "units"
    private const val FIELD_GLUCOSE = "glucoseUnit"
    private const val FIELD_SINGLE_NIGHTS = "showSingleNights"
    private const val FIELD_ROLLING_MEAN = "showRollingMean"
    private const val FIELD_KEEP_PAST_DAYS = "keepPastDays"
    private const val FIELD_FEWER_READS = "fewerReads"
    private const val FIELD_MAX_HEART_RATE = "maxHeartRate"
    private const val FIELD_BIRTH_YEAR = "birthYear"
    private const val FIELD_MAX_RULE = "maxHeartRateRule"
    private const val FIELD_REFERENCE_SEX = "referenceSex"
    private const val FIELD_CALORIE_RULE = "calorieTargetRule"
    private const val FIELD_CALORIE_MANUAL = "calorieTargetManual"
    private const val FIELD_CALORIE_OFFSET = "calorieTargetOffset"
    private const val FIELD_PROTEIN_MODE = "proteinMode"
    private const val FIELD_PROTEIN_TARGET = "proteinTarget"
    private const val FIELD_CARB_MODE = "carbMode"
    private const val FIELD_CARB_TARGET = "carbTarget"
    private const val FIELD_FAT_MODE = "fatMode"
    private const val FIELD_FAT_TARGET = "fatTarget"
    private const val FIELD_DETAIL_NUTRIENTS = "detailNutrients"
    private const val FIELD_HIDE_ZERO_NUTRIENTS = "hideZeroNutrients"
    private const val FIELD_EXPLANATIONS = "openExplanations"
}

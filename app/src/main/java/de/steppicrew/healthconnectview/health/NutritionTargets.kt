package de.steppicrew.healthconnectview.health

import java.time.LocalDate
import kotlin.math.roundToInt

/** Biological sex used solely as a local lookup key for WHO micronutrient reference intakes. */
enum class ReferenceSex {
    UNSPECIFIED,
    FEMALE,
    MALE,
}

/** Whether a reference value is a target to reach or a ceiling not to exceed. */
enum class TargetKind {
    MINIMUM_OR_GOAL,
    UPPER_LIMIT,
}

/** A daily reference target for one nutrient, in that nutrient's display unit. */
data class NutrientTarget(
    val amount: Double,
    val kind: TargetKind = TargetKind.MINIMUM_OR_GOAL,
)

/** How the daily calorie target is chosen. */
enum class CalorieTargetRule {
    /** Fixed user-specified kcal/day (default 2,000 kcal). */
    MANUAL,

    /** Daily TotalCaloriesBurnedRecord + [offsetKcal], with carry-forward for missing days. */
    BURNED_ENERGY,
}

enum class MacroMode {
    PERCENT,
    GRAMS,
}

data class MacroInput(
    val mode: MacroMode,
    val value: Double,
)

enum class MacroWarning {
    /** Percentage-mode macros do not sum to 100%. */
    PERCENTAGES_NOT_100,

    /** Fixed-gram macros already exceed the daily calorie target; remaining macros clamped to 0 g. */
    GRAMS_EXCEED_CALORIES,

    /** All three macros are set in grams and their energy sum differs from the calorie target. */
    ALL_GRAMS_CALORIE_MISMATCH,
}

data class MacroTargetResult(
    val caloriesKcal: Double,
    val proteinGrams: Double,
    val carbGrams: Double,
    val fatGrams: Double,
    val proteinPercent: Double,
    val carbPercent: Double,
    val fatPercent: Double,
    val macroCaloriesKcal: Double,
    val warnings: Set<MacroWarning>,
)

object NutritionDefaults {
    const val DEFAULT_CALORIES_KCAL = 2_000.0
    const val WHO_PROTEIN_PERCENT = 15.0
    const val WHO_CARB_PERCENT = 55.0
    const val WHO_FAT_PERCENT = 30.0

    const val KCAL_PER_GRAM_PROTEIN = 4.0
    const val KCAL_PER_GRAM_CARB = 4.0
    const val KCAL_PER_GRAM_FAT = 9.0
}

/**
 * Solves daily macro gram targets from [caloriesKcal] and user [protein], [carbs], [fat] inputs.
 *
 * - Macros in [MacroMode.GRAMS] keep their exact gram target.
 * - Remaining calories (`caloriesKcal - fixedKcal`) are distributed across [MacroMode.PERCENT]
 *   macros according to their percentage shares (enforcing a 100% sum when all three are `%`).
 * - If fixed grams exceed [caloriesKcal], remaining `%`-mode macros clamp to `0.0` g with
 *   [MacroWarning.GRAMS_EXCEED_CALORIES].
 * - If all three macros are in [MacroMode.GRAMS] and their energy sum differs from [caloriesKcal]
 *   by more than 1 kcal, [MacroWarning.ALL_GRAMS_CALORIE_MISMATCH] is surfaced while keeping
 *   [caloriesKcal] unchanged.
 */
fun solveMacroTargets(
    caloriesKcal: Double,
    protein: MacroInput,
    carbs: MacroInput,
    fat: MacroInput,
): MacroTargetResult {
    val safeCalories = caloriesKcal.coerceAtLeast(0.0)
    val warnings = mutableSetOf<MacroWarning>()

    val inputs = listOf(protein, carbs, fat)
    val kcalPerGram = listOf(
        NutritionDefaults.KCAL_PER_GRAM_PROTEIN,
        NutritionDefaults.KCAL_PER_GRAM_CARB,
        NutritionDefaults.KCAL_PER_GRAM_FAT,
    )

    val percentIndices = inputs.indices.filter { inputs[it].mode == MacroMode.PERCENT }
    val gramIndices = inputs.indices.filter { inputs[it].mode == MacroMode.GRAMS }

    val grams = DoubleArray(3)
    for (i in gramIndices) {
        grams[i] = inputs[i].value.coerceAtLeast(0.0)
    }

    val fixedCalories = gramIndices.sumOf { i -> grams[i] * kcalPerGram[i] }
    val remainingCalories = safeCalories - fixedCalories

    if (percentIndices.isNotEmpty()) {
        val percentSum = percentIndices.sumOf { inputs[it].value.coerceAtLeast(0.0) }
        // When all three are percentages, they must sum to 100%; when 1-2 are grams, the
        // remaining percentage-mode macros still must sum to 100% of the remaining budget,
        // or if all 3 percentages are kept, we check 100% on the percent-mode sum.
        if (kotlin.math.abs(percentSum - 100.0) > 0.5) {
            warnings += MacroWarning.PERCENTAGES_NOT_100
        }
        if (remainingCalories < -0.5) {
            warnings += MacroWarning.GRAMS_EXCEED_CALORIES
            for (i in percentIndices) grams[i] = 0.0
        } else {
            val budget = remainingCalories.coerceAtLeast(0.0)
            val denom = if (percentSum > 0.0) percentSum else percentIndices.size.toDouble()
            for (i in percentIndices) {
                val share = if (percentSum > 0.0) {
                    inputs[i].value.coerceAtLeast(0.0) / denom
                } else {
                    1.0 / denom
                }
                grams[i] = (budget * share) / kcalPerGram[i]
            }
        }
    } else {
        if (kotlin.math.abs(fixedCalories - safeCalories) > 1.0) {
            warnings += MacroWarning.ALL_GRAMS_CALORIE_MISMATCH
        }
    }

    val pKcal = grams[0] * NutritionDefaults.KCAL_PER_GRAM_PROTEIN
    val cKcal = grams[1] * NutritionDefaults.KCAL_PER_GRAM_CARB
    val fKcal = grams[2] * NutritionDefaults.KCAL_PER_GRAM_FAT
    val macroCalories = pKcal + cKcal + fKcal
    val pctBase = if (safeCalories > 0.0) safeCalories else macroCalories

    fun pct(kcal: Double): Double = if (pctBase > 0.0) (kcal / pctBase) * 100.0 else 0.0

    return MacroTargetResult(
        caloriesKcal = safeCalories,
        proteinGrams = grams[0],
        carbGrams = grams[1],
        fatGrams = grams[2],
        proteinPercent = pct(pKcal),
        carbPercent = pct(cKcal),
        fatPercent = pct(fKcal),
        macroCaloriesKcal = macroCalories,
        warnings = warnings,
    )
}

/**
 * Resolves the daily calorie target for each [date] in [dates], in memory only.
 *
 * When [rule] is [CalorieTargetRule.BURNED_ENERGY], uses [burnedByDay]`[date] + offsetKcal`
 * for completed days, carrying forward the most recent prior day's value when a day is missing,
 * and falling back to [manualKcal] when no prior day exists.
 * For [today] (in progress), uses yesterday's carried-forward completed expenditure so the target
 * does not climb hour-by-hour.
 */
fun resolveDailyCalorieTargets(
    dates: List<LocalDate>,
    rule: CalorieTargetRule,
    manualKcal: Double,
    offsetKcal: Int,
    burnedByDay: Map<LocalDate, Double>,
    today: LocalDate = LocalDate.now(),
): Map<LocalDate, Double> {
    if (rule == CalorieTargetRule.MANUAL) {
        val target = manualKcal.coerceAtLeast(0.0)
        return dates.associateWith { target }
    }
    val sortedBurnedDates = burnedByDay.keys.filter { it < today }.sorted()
    return dates.associateWith { date ->
        val lookupDate = if (date >= today) today.minusDays(1) else date
        val exact = if (lookupDate < today) burnedByDay[lookupDate] else null
        val resolvedBurned = exact ?: sortedBurnedDates.lastOrNull { it <= lookupDate }?.let(burnedByDay::get)
        if (resolvedBurned != null) {
            (resolvedBurned + offsetKcal).coerceAtLeast(0.0)
        } else {
            manualKcal.coerceAtLeast(0.0)
        }
    }
}

/**
 * WHO/FAO daily reference target by nutrient enum name (`Nutrient.name`).
 *
 * Macro targets (Protein, Carbohydrate, Fat, Saturated Fat, Trans Fat, Sugar) depend on
 * [caloriesKcal]; micronutrient RNIs depend on [sex] and optional [birthYear] (WHO/FAO 2004
 * Vitamin & Mineral Requirements, WHO 2012 Sodium/Potassium).
 */
fun whoTargetFor(
    nutrientName: String,
    caloriesKcal: Double,
    sex: ReferenceSex = ReferenceSex.UNSPECIFIED,
    birthYear: Int? = null,
    today: LocalDate = LocalDate.now(),
): NutrientTarget? {
    val age = birthYear?.let { (today.year - it).coerceAtLeast(0) }
    val older51 = age != null && age >= 51
    val older65 = age != null && age >= 65

    return when (nutrientName) {
        "PROTEIN" -> NutrientTarget(
            (caloriesKcal * (NutritionDefaults.WHO_PROTEIN_PERCENT / 100.0)) / NutritionDefaults.KCAL_PER_GRAM_PROTEIN,
        )
        "CARBOHYDRATE" -> NutrientTarget(
            (caloriesKcal * (NutritionDefaults.WHO_CARB_PERCENT / 100.0)) / NutritionDefaults.KCAL_PER_GRAM_CARB,
        )
        "FAT" -> NutrientTarget(
            (caloriesKcal * (NutritionDefaults.WHO_FAT_PERCENT / 100.0)) / NutritionDefaults.KCAL_PER_GRAM_FAT,
        )
        "SATURATED_FAT" -> NutrientTarget(
            (caloriesKcal * 0.10) / NutritionDefaults.KCAL_PER_GRAM_FAT,
            TargetKind.UPPER_LIMIT,
        )
        "TRANS_FAT" -> NutrientTarget(
            (caloriesKcal * 0.01) / NutritionDefaults.KCAL_PER_GRAM_FAT,
            TargetKind.UPPER_LIMIT,
        )
        "SUGAR" -> NutrientTarget(
            (caloriesKcal * 0.10) / NutritionDefaults.KCAL_PER_GRAM_CARB,
            TargetKind.UPPER_LIMIT,
        )
        "FIBER" -> NutrientTarget(25.0)
        "CHOLESTEROL" -> NutrientTarget(300.0, TargetKind.UPPER_LIMIT)

        // Minerals (mg unless noted)
        "SODIUM" -> NutrientTarget(2_000.0, TargetKind.UPPER_LIMIT)
        "POTASSIUM" -> NutrientTarget(3_510.0)
        "CALCIUM" -> NutrientTarget(
            when {
                sex == ReferenceSex.FEMALE && older51 -> 1_300.0
                older65 -> 1_300.0
                else -> 1_000.0
            },
        )
        "MAGNESIUM" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 220.0
                ReferenceSex.MALE -> 260.0
                ReferenceSex.UNSPECIFIED -> 240.0
            },
        )
        "IRON" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> if (older51) 11.3 else 29.4
                ReferenceSex.MALE -> 13.7
                ReferenceSex.UNSPECIFIED -> 20.0
            },
        )
        "ZINC" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 4.9
                ReferenceSex.MALE -> 7.0
                ReferenceSex.UNSPECIFIED -> 6.0
            },
        )
        "PHOSPHORUS" -> NutrientTarget(700.0)
        "CHLORIDE" -> NutrientTarget(2_300.0)
        "IODINE" -> NutrientTarget(150.0) // µg
        "SELENIUM" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 26.0
                ReferenceSex.MALE -> 34.0
                ReferenceSex.UNSPECIFIED -> 30.0
            },
        ) // µg
        "COPPER" -> NutrientTarget(900.0) // µg
        "MANGANESE" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 1_800.0
                ReferenceSex.MALE -> 2_300.0
                ReferenceSex.UNSPECIFIED -> 2_000.0
            },
        ) // µg
        "CHROMIUM" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 25.0
                ReferenceSex.MALE -> 35.0
                ReferenceSex.UNSPECIFIED -> 30.0
            },
        ) // µg
        "MOLYBDENUM" -> NutrientTarget(45.0) // µg

        // Vitamins
        "VITAMIN_A" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 500.0
                ReferenceSex.MALE -> 600.0
                ReferenceSex.UNSPECIFIED -> 550.0
            },
        ) // µg RE
        "VITAMIN_C" -> NutrientTarget(45.0) // mg
        "VITAMIN_D" -> NutrientTarget(
            when {
                older65 -> 15.0
                older51 -> 10.0
                else -> 5.0
            },
        ) // µg
        "VITAMIN_E" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 7.5
                ReferenceSex.MALE -> 10.0
                ReferenceSex.UNSPECIFIED -> 8.8
            },
        ) // mg
        "VITAMIN_K" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 55.0
                ReferenceSex.MALE -> 65.0
                ReferenceSex.UNSPECIFIED -> 60.0
            },
        ) // µg
        "THIAMIN" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 1.1
                ReferenceSex.MALE -> 1.2
                ReferenceSex.UNSPECIFIED -> 1.15
            },
        ) // mg
        "RIBOFLAVIN" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 1.1
                ReferenceSex.MALE -> 1.3
                ReferenceSex.UNSPECIFIED -> 1.2
            },
        ) // mg
        "NIACIN" -> NutrientTarget(
            when (sex) {
                ReferenceSex.FEMALE -> 14.0
                ReferenceSex.MALE -> 16.0
                ReferenceSex.UNSPECIFIED -> 15.0
            },
        ) // mg
        "PANTOTHENIC_ACID" -> NutrientTarget(5.0) // mg
        "VITAMIN_B6" -> NutrientTarget(
            when {
                older51 && sex == ReferenceSex.FEMALE -> 1.5
                older51 && sex == ReferenceSex.MALE -> 1.7
                older51 -> 1.6
                else -> 1.3
            },
        ) // mg
        "BIOTIN" -> NutrientTarget(30.0) // µg
        "FOLATE" -> NutrientTarget(400.0) // µg
        "VITAMIN_B12" -> NutrientTarget(2.4) // µg
        else -> null
    }
}

/** Formats a target percentage as a rounded integer, e.g. 85. */
fun targetPercent(actual: Double, target: Double): Int =
    if (target > 0.0) ((actual / target) * 100.0).roundToInt() else 0

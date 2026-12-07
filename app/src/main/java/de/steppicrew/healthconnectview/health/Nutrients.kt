package de.steppicrew.healthconnectview.health

import androidx.annotation.StringRes
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.units.Mass
import de.steppicrew.healthconnectview.R

enum class NutrientGroup(@param:StringRes val labelRes: Int) {
    MACROS(R.string.nutrients_group_macros),
    FATS(R.string.nutrients_group_fats),
    VITAMINS(R.string.nutrients_group_vitamins),
    MINERALS(R.string.nutrients_group_minerals),
    OTHER(R.string.nutrients_group_other),
}

enum class NutrientUnit(@param:StringRes val labelRes: Int, val symbol: String) {
    GRAMS(R.string.unit_g, "g"),
    MILLIGRAMS(R.string.unit_mg, "mg"),
    MICROGRAMS(R.string.unit_ug, "µg"),
    ;

    fun fromMass(mass: Mass): Double = when (this) {
        GRAMS -> mass.inGrams
        MILLIGRAMS -> mass.inMilligrams
        MICROGRAMS -> mass.inMicrograms
    }
}

/**
 * All mass-based nutrients that Health Connect aggregates on [NutritionRecord], grouped for
 * display and target comparison. Grams for bulk macros, milligrams or micrograms for micros.
 */
enum class Nutrient(
    val metric: AggregateMetric<Mass>,
    @param:StringRes val labelRes: Int,
    val group: NutrientGroup,
    val unit: NutrientUnit = NutrientUnit.GRAMS,
    val isSubItem: Boolean = false,
    val ofRecord: (NutritionRecord) -> Mass?,
) {
    // Macronutrients & primary fat breakdown (preserving FAT < CAFFEINE order)
    PROTEIN(NutritionRecord.PROTEIN_TOTAL, R.string.nutrient_protein, NutrientGroup.MACROS, ofRecord = { it.protein }),
    CARBOHYDRATE(NutritionRecord.TOTAL_CARBOHYDRATE_TOTAL, R.string.nutrient_carbohydrate, NutrientGroup.MACROS, ofRecord = { it.totalCarbohydrate }),
    SUGAR(NutritionRecord.SUGAR_TOTAL, R.string.nutrient_sugar, NutrientGroup.MACROS, isSubItem = true, ofRecord = { it.sugar }),
    FIBER(NutritionRecord.DIETARY_FIBER_TOTAL, R.string.nutrient_fiber, NutrientGroup.MACROS, isSubItem = true, ofRecord = { it.dietaryFiber }),
    FAT(NutritionRecord.TOTAL_FAT_TOTAL, R.string.nutrient_fat, NutrientGroup.MACROS, ofRecord = { it.totalFat }),
    SATURATED_FAT(NutritionRecord.SATURATED_FAT_TOTAL, R.string.nutrient_saturated_fat, NutrientGroup.FATS, isSubItem = true, ofRecord = { it.saturatedFat }),
    MONOUNSATURATED_FAT(NutritionRecord.MONOUNSATURATED_FAT_TOTAL, R.string.nutrient_monounsaturated_fat, NutrientGroup.FATS, isSubItem = true, ofRecord = { it.monounsaturatedFat }),
    POLYUNSATURATED_FAT(NutritionRecord.POLYUNSATURATED_FAT_TOTAL, R.string.nutrient_polyunsaturated_fat, NutrientGroup.FATS, isSubItem = true, ofRecord = { it.polyunsaturatedFat }),
    UNSATURATED_FAT(NutritionRecord.UNSATURATED_FAT_TOTAL, R.string.nutrient_unsaturated_fat, NutrientGroup.FATS, isSubItem = true, ofRecord = { it.unsaturatedFat }),
    TRANS_FAT(NutritionRecord.TRANS_FAT_TOTAL, R.string.nutrient_trans_fat, NutrientGroup.FATS, isSubItem = true, ofRecord = { it.transFat }),
    CHOLESTEROL(NutritionRecord.CHOLESTEROL_TOTAL, R.string.nutrient_cholesterol, NutrientGroup.FATS, NutrientUnit.MILLIGRAMS, ofRecord = { it.cholesterol }),

    // Vitamins
    VITAMIN_A(NutritionRecord.VITAMIN_A_TOTAL, R.string.nutrient_vitamin_a, NutrientGroup.VITAMINS, NutrientUnit.MICROGRAMS, ofRecord = { it.vitaminA }),
    VITAMIN_C(NutritionRecord.VITAMIN_C_TOTAL, R.string.nutrient_vitamin_c, NutrientGroup.VITAMINS, NutrientUnit.MILLIGRAMS, ofRecord = { it.vitaminC }),
    VITAMIN_D(NutritionRecord.VITAMIN_D_TOTAL, R.string.nutrient_vitamin_d, NutrientGroup.VITAMINS, NutrientUnit.MICROGRAMS, ofRecord = { it.vitaminD }),
    VITAMIN_E(NutritionRecord.VITAMIN_E_TOTAL, R.string.nutrient_vitamin_e, NutrientGroup.VITAMINS, NutrientUnit.MILLIGRAMS, ofRecord = { it.vitaminE }),
    VITAMIN_K(NutritionRecord.VITAMIN_K_TOTAL, R.string.nutrient_vitamin_k, NutrientGroup.VITAMINS, NutrientUnit.MICROGRAMS, ofRecord = { it.vitaminK }),
    THIAMIN(NutritionRecord.THIAMIN_TOTAL, R.string.nutrient_thiamin, NutrientGroup.VITAMINS, NutrientUnit.MILLIGRAMS, ofRecord = { it.thiamin }),
    RIBOFLAVIN(NutritionRecord.RIBOFLAVIN_TOTAL, R.string.nutrient_riboflavin, NutrientGroup.VITAMINS, NutrientUnit.MILLIGRAMS, ofRecord = { it.riboflavin }),
    NIACIN(NutritionRecord.NIACIN_TOTAL, R.string.nutrient_niacin, NutrientGroup.VITAMINS, NutrientUnit.MILLIGRAMS, ofRecord = { it.niacin }),
    PANTOTHENIC_ACID(NutritionRecord.PANTOTHENIC_ACID_TOTAL, R.string.nutrient_pantothenic_acid, NutrientGroup.VITAMINS, NutrientUnit.MILLIGRAMS, ofRecord = { it.pantothenicAcid }),
    VITAMIN_B6(NutritionRecord.VITAMIN_B6_TOTAL, R.string.nutrient_vitamin_b6, NutrientGroup.VITAMINS, NutrientUnit.MILLIGRAMS, ofRecord = { it.vitaminB6 }),
    BIOTIN(NutritionRecord.BIOTIN_TOTAL, R.string.nutrient_biotin, NutrientGroup.VITAMINS, NutrientUnit.MICROGRAMS, ofRecord = { it.biotin }),
    FOLATE(NutritionRecord.FOLATE_TOTAL, R.string.nutrient_folate, NutrientGroup.VITAMINS, NutrientUnit.MICROGRAMS, ofRecord = { it.folate }),
    FOLIC_ACID(NutritionRecord.FOLIC_ACID_TOTAL, R.string.nutrient_folic_acid, NutrientGroup.VITAMINS, NutrientUnit.MICROGRAMS, ofRecord = { it.folicAcid }),
    VITAMIN_B12(NutritionRecord.VITAMIN_B12_TOTAL, R.string.nutrient_vitamin_b12, NutrientGroup.VITAMINS, NutrientUnit.MICROGRAMS, ofRecord = { it.vitaminB12 }),

    // Minerals
    SODIUM(NutritionRecord.SODIUM_TOTAL, R.string.nutrient_sodium, NutrientGroup.MINERALS, NutrientUnit.MILLIGRAMS, ofRecord = { it.sodium }),
    POTASSIUM(NutritionRecord.POTASSIUM_TOTAL, R.string.nutrient_potassium, NutrientGroup.MINERALS, NutrientUnit.MILLIGRAMS, ofRecord = { it.potassium }),
    CALCIUM(NutritionRecord.CALCIUM_TOTAL, R.string.nutrient_calcium, NutrientGroup.MINERALS, NutrientUnit.MILLIGRAMS, ofRecord = { it.calcium }),
    MAGNESIUM(NutritionRecord.MAGNESIUM_TOTAL, R.string.nutrient_magnesium, NutrientGroup.MINERALS, NutrientUnit.MILLIGRAMS, ofRecord = { it.magnesium }),
    IRON(NutritionRecord.IRON_TOTAL, R.string.nutrient_iron, NutrientGroup.MINERALS, NutrientUnit.MILLIGRAMS, ofRecord = { it.iron }),
    ZINC(NutritionRecord.ZINC_TOTAL, R.string.nutrient_zinc, NutrientGroup.MINERALS, NutrientUnit.MILLIGRAMS, ofRecord = { it.zinc }),
    PHOSPHORUS(NutritionRecord.PHOSPHORUS_TOTAL, R.string.nutrient_phosphorus, NutrientGroup.MINERALS, NutrientUnit.MILLIGRAMS, ofRecord = { it.phosphorus }),
    CHLORIDE(NutritionRecord.CHLORIDE_TOTAL, R.string.nutrient_chloride, NutrientGroup.MINERALS, NutrientUnit.MILLIGRAMS, ofRecord = { it.chloride }),
    IODINE(NutritionRecord.IODINE_TOTAL, R.string.nutrient_iodine, NutrientGroup.MINERALS, NutrientUnit.MICROGRAMS, ofRecord = { it.iodine }),
    SELENIUM(NutritionRecord.SELENIUM_TOTAL, R.string.nutrient_selenium, NutrientGroup.MINERALS, NutrientUnit.MICROGRAMS, ofRecord = { it.selenium }),
    COPPER(NutritionRecord.COPPER_TOTAL, R.string.nutrient_copper, NutrientGroup.MINERALS, NutrientUnit.MICROGRAMS, ofRecord = { it.copper }),
    MANGANESE(NutritionRecord.MANGANESE_TOTAL, R.string.nutrient_manganese, NutrientGroup.MINERALS, NutrientUnit.MICROGRAMS, ofRecord = { it.manganese }),
    CHROMIUM(NutritionRecord.CHROMIUM_TOTAL, R.string.nutrient_chromium, NutrientGroup.MINERALS, NutrientUnit.MICROGRAMS, ofRecord = { it.chromium }),
    MOLYBDENUM(NutritionRecord.MOLYBDENUM_TOTAL, R.string.nutrient_molybdenum, NutrientGroup.MINERALS, NutrientUnit.MICROGRAMS, ofRecord = { it.molybdenum }),

    // Other
    CAFFEINE(NutritionRecord.CAFFEINE_TOTAL, R.string.nutrient_caffeine, NutrientGroup.OTHER, NutrientUnit.MILLIGRAMS, ofRecord = { it.caffeine }),
    ;

    /** A mass, from an aggregate or a record, in this nutrient's unit. */
    fun of(mass: Mass): Double = unit.fromMass(mass)

    companion object {
        val metrics: Set<AggregateMetric<*>> = entries.map { it.metric }.toSet()

        /** Default macro + key micronutrients shown on a fresh tile before customization. */
        val DEFAULT_TILE_KEYS: List<String> = listOf(PROTEIN.name, CARBOHYDRATE.name, FAT.name)

        /** Default detail selection: macros + primary fats + minerals + vitamins. */
        val DEFAULT_DETAIL_KEYS: Set<String> = entries.mapTo(mutableSetOf()) { it.name }

        fun byNameOrNull(name: String): Nutrient? = entries.firstOrNull { it.name == name }
    }
}

/**
 * One nutrient over the window on screen: the total, and the mean over the [days] on which it
 * was recorded at all. Days without an entry for it are left out of the mean rather than
 * counted as none: a day nobody logged says nothing about what was eaten.
 */
data class NutrientTotal(val nutrient: Nutrient, val total: Double, val days: Int) {
    val perDay: Double get() = total / days
}

/**
 * The window's totals from its deduplicated daily buckets, each a map of the nutrients that
 * day holds (absent where nothing was recorded), in [Nutrient] order. Nutrients recorded on
 * no day are left out; an empty list means none beyond energy was recorded.
 */
fun nutrientTotals(days: List<Map<Nutrient, Double>>): List<NutrientTotal> =
    Nutrient.entries.mapNotNull { nutrient ->
        val values = days.mapNotNull { it[nutrient] }
        if (values.isEmpty()) null else NutrientTotal(nutrient, values.sum(), values.size)
    }

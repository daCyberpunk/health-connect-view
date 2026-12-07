package de.steppicrew.healthconnectview

import de.steppicrew.healthconnectview.health.CalorieTargetRule
import de.steppicrew.healthconnectview.health.MacroInput
import de.steppicrew.healthconnectview.health.MacroMode
import de.steppicrew.healthconnectview.health.MacroWarning
import de.steppicrew.healthconnectview.health.NutritionDefaults
import de.steppicrew.healthconnectview.health.ReferenceSex
import de.steppicrew.healthconnectview.health.TargetKind
import de.steppicrew.healthconnectview.health.resolveDailyCalorieTargets
import de.steppicrew.healthconnectview.health.solveMacroTargets
import de.steppicrew.healthconnectview.health.whoTargetFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NutritionTargetsTest {
    @Test
    fun `WHO percentage split calculates expected grams at 2000 kcal`() {
        val result = solveMacroTargets(
            caloriesKcal = 2_000.0,
            protein = MacroInput(MacroMode.PERCENT, NutritionDefaults.WHO_PROTEIN_PERCENT),
            carbs = MacroInput(MacroMode.PERCENT, NutritionDefaults.WHO_CARB_PERCENT),
            fat = MacroInput(MacroMode.PERCENT, NutritionDefaults.WHO_FAT_PERCENT),
        )
        assertTrue(result.warnings.isEmpty())
        assertEquals(75.0, result.proteinGrams, 1e-6)
        assertEquals(275.0, result.carbGrams, 1e-6)
        assertEquals(66.666666, result.fatGrams, 1e-4)
    }

    @Test
    fun `percentages not summing to 100 emit validation warning`() {
        val result = solveMacroTargets(
            caloriesKcal = 2_000.0,
            protein = MacroInput(MacroMode.PERCENT, 30.0),
            carbs = MacroInput(MacroMode.PERCENT, 40.0),
            fat = MacroInput(MacroMode.PERCENT, 20.0),
        )
        assertTrue(MacroWarning.PERCENTAGES_NOT_100 in result.warnings)
    }

    @Test
    fun `fixed grams distribute remaining calories to percentage macros`() {
        // 150g protein = 600 kcal; 1400 kcal remaining -> 60% carbs (840 kcal = 210g), 40% fat (560 kcal = 62.22g)
        val result = solveMacroTargets(
            caloriesKcal = 2_000.0,
            protein = MacroInput(MacroMode.GRAMS, 150.0),
            carbs = MacroInput(MacroMode.PERCENT, 60.0),
            fat = MacroInput(MacroMode.PERCENT, 40.0),
        )
        assertTrue(result.warnings.isEmpty())
        assertEquals(150.0, result.proteinGrams, 1e-6)
        assertEquals(210.0, result.carbGrams, 1e-6)
        assertEquals(560.0 / 9.0, result.fatGrams, 1e-6)
    }

    @Test
    fun `fixed grams exceeding calories clamp remaining macros to zero with warning`() {
        val result = solveMacroTargets(
            caloriesKcal = 1_500.0,
            protein = MacroInput(MacroMode.GRAMS, 200.0), // 800 kcal
            carbs = MacroInput(MacroMode.PERCENT, 50.0),
            fat = MacroInput(MacroMode.GRAMS, 100.0), // 900 kcal -> 1700 kcal total
        )
        assertTrue(MacroWarning.GRAMS_EXCEED_CALORIES in result.warnings)
        assertEquals(0.0, result.carbGrams, 1e-6)
        assertEquals(1_500.0, result.caloriesKcal, 1e-6)
    }

    @Test
    fun `all grams keeps calorie target unchanged and warns on mismatch`() {
        val result = solveMacroTargets(
            caloriesKcal = 2_000.0,
            protein = MacroInput(MacroMode.GRAMS, 150.0), // 600
            carbs = MacroInput(MacroMode.GRAMS, 200.0),   // 800
            fat = MacroInput(MacroMode.GRAMS, 80.0),      // 720 -> 2120 kcal
        )
        assertEquals(2_000.0, result.caloriesKcal, 1e-6)
        assertEquals(2_120.0, result.macroCaloriesKcal, 1e-6)
        assertTrue(MacroWarning.ALL_GRAMS_CALORIE_MISMATCH in result.warnings)
    }

    @Test
    fun `dynamic calorie target carries forward missing days and uses yesterday for today`() {
        val today = LocalDate.of(2026, 12, 7)
        val burned = mapOf(
            LocalDate.of(2026, 12, 4) to 2_400.0,
            // Dec 5 missing -> should carry forward Dec 4 (2400)
            LocalDate.of(2026, 12, 6) to 2_800.0,
            today to 500.0, // in-progress today must be ignored
        )
        val targets = resolveDailyCalorieTargets(
            dates = listOf(
                LocalDate.of(2026, 12, 3), // before any record -> manual fallback
                LocalDate.of(2026, 12, 4),
                LocalDate.of(2026, 12, 5),
                today,
            ),
            rule = CalorieTargetRule.BURNED_ENERGY,
            manualKcal = 2_000.0,
            offsetKcal = -300,
            burnedByDay = burned,
            today = today,
        )
        assertEquals(2_000.0, targets.getValue(LocalDate.of(2026, 12, 3)), 1e-6)
        assertEquals(2_100.0, targets.getValue(LocalDate.of(2026, 12, 4)), 1e-6)
        assertEquals(2_100.0, targets.getValue(LocalDate.of(2026, 12, 5)), 1e-6)
        assertEquals(2_500.0, targets.getValue(today), 1e-6)
    }

    @Test
    fun `WHO micronutrient lookup reflects sex and birth year`() {
        val today = LocalDate.of(2026, 12, 7)
        val ironYoungFemale = whoTargetFor("IRON", 2_000.0, ReferenceSex.FEMALE, 1995, today)!!
        val ironOlderFemale = whoTargetFor("IRON", 2_000.0, ReferenceSex.FEMALE, 1965, today)!!
        val sodium = whoTargetFor("SODIUM", 2_000.0)!!

        assertEquals(29.4, ironYoungFemale.amount, 1e-6)
        assertEquals(11.3, ironOlderFemale.amount, 1e-6)
        assertEquals(TargetKind.UPPER_LIMIT, sodium.kind)
        assertEquals(2_000.0, sodium.amount, 1e-6)
    }
}

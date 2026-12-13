package com.xt5recipe.app

import com.xt5recipe.app.data.library.CuratedXT5Recipes
import com.xt5recipe.app.data.serialization.RecipeJsonCodec
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeDiffCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeLibraryAndJsonTest {

    @Test
    fun all20XT5FilmSimulationsHaveUniquePtpCodes() {
        assertEquals(20, FilmSimulation.entries.size)
        val uniqueCodes = FilmSimulation.entries.map { it.ptpCode }.toSet()
        assertEquals(20, uniqueCodes.size)
    }

    @Test
    fun curatedLibraryHasAtLeast28ValidXT5Recipes() {
        val recipes = CuratedXT5Recipes.all
        assertTrue("Expected >= 28 curated recipes, got ${recipes.size}", recipes.size >= 28)
        recipes.forEach { r ->
            assertTrue("Blank name", r.name.isNotBlank())
            assertTrue("Highlight out of range: ${r.name}", r.highlightTone in -2.0f..4.0f)
            assertTrue("Shadow out of range: ${r.name}", r.shadowTone in -2.0f..4.0f)
            assertTrue("WB Red out of range: ${r.name}", r.wbShiftRed in -9..9)
            assertTrue("WB Blue out of range: ${r.name}", r.wbShiftBlue in -9..9)
            assertTrue("Color out of range: ${r.name}", r.color in -4..4)
            assertTrue("Sharpness out of range: ${r.name}", r.sharpness in -4..4)
            assertTrue("NR out of range: ${r.name}", r.highIsoNr in -4..4)
            assertTrue("Clarity out of range: ${r.name}", r.clarity in -5..5)
            assertTrue("Slot name <= 16 chars: ${r.name}", r.cameraSlotSafeName().length <= 16)
        }
    }

    @Test
    fun recipeJsonCodecRoundTripPreservesRecipe() {
        val original = CuratedXT5Recipes.all.first()
        val encoded = RecipeJsonCodec.encodeRecipe(original).getOrThrow()
        val decoded = RecipeJsonCodec.decodeRecipe(encoded).getOrThrow()
        assertEquals(original.name, decoded.name)
        assertEquals(original.filmSimulation, decoded.filmSimulation)
        assertEquals(original.wbShiftRed, decoded.wbShiftRed)
        assertEquals(original.wbShiftBlue, decoded.wbShiftBlue)
        assertEquals(original.highlightTone, decoded.highlightTone, 0.001f)
    }

    @Test
    fun recipeDiffCalculatorReportsOnlyChangedFields() {
        val base = Recipe(name = "Base", filmSimulation = FilmSimulation.PROVIA, color = 0, wbShiftRed = 0)
        val updated = base.copy(filmSimulation = FilmSimulation.REALA_ACE, color = 3)
        val diffs = RecipeDiffCalculator.computeDiff(base, updated)
        assertEquals(2, diffs.size)
        assertTrue(diffs.any { it.labelTr == "Film Simülasyonu" })
        assertTrue(diffs.any { it.labelTr == "Renk (Color)" })
    }
}

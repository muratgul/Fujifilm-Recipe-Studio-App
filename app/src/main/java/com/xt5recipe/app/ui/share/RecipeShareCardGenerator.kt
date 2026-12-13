package com.xt5recipe.app.ui.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.xt5recipe.app.domain.model.Recipe
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a crisp 1080×1350 darkroom-styled Fujifilm X-T5 recipe card PNG and opens the Android share sheet.
 */
object RecipeShareCardGenerator {

    fun shareRecipeCard(context: Context, recipe: Recipe): Result<Unit> = runCatching {
        val bitmap = renderCardBitmap(recipe)
        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        val safeName = recipe.cameraSlotSafeName().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "xt5_recipe" }
        val outFile = File(dir, "${safeName}_card.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${recipe.name} • Fujifilm X-T5 Tarifi")
            putExtra(Intent.EXTRA_TEXT, "${recipe.name} (${recipe.filmSimulation.displayName}) — XT5 Recipe Studio")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(shareIntent, "Tarif Kartını Paylaş").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun renderCardBitmap(recipe: Recipe): Bitmap {
        val width = 1080
        val height = 1350
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Background
        canvas.drawColor(Color.parseColor("#111315"))

        // Film simulation top swatch bar (4 color blocks)
        val swatches = recipe.filmSimulation.swatchHexes
        val blockW = width / swatches.size.coerceAtLeast(1).toFloat()
        val swatchPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        swatches.forEachIndexed { idx, hex ->
            swatchPaint.color = hex.toInt()
            canvas.drawRect(idx * blockW, 0f, (idx + 1) * blockW, 24f, swatchPaint)
        }

        val pad = 72f
        val accentColor = recipe.filmSimulation.accentHex.toInt()

        // Header badge
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D2226") }
        val badgeRect = RectF(pad, 78f, pad + 310f, 134f)
        canvas.drawRoundRect(badgeRect, 28f, 28f, badgePaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("FUJIFILM • ${recipe.filmSimulation.shortCode}", pad + 26f, 115f, badgeTextPaint)

        // Recipe Title
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4F1EA")
            textSize = 64f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(recipe.name.take(24), pad, 224f, titlePaint)

        // Subtitle (Film Sim + Author)
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A0A6AC")
            textSize = 32f
        }
        canvas.drawText("${recipe.filmSimulation.displayName}  •  ${recipe.author}", pad, 276f, subPaint)

        // Divider
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2F35")
            strokeWidth = 2f
        }
        canvas.drawLine(pad, 318f, width - pad, 318f, dividerPaint)

        // 2-column Parameter Grid
        val rows = listOf(
            "Film Simülasyonu" to recipe.filmSimulation.displayName,
            "Dinamik Aralık" to "${recipe.dynamicRange.label} (${recipe.dRangePriority.labelTr})",
            "Beyaz Dengesi" to recipe.formattedWhiteBalance(),
            "Gren Efekti" to recipe.formattedGrain(),
            "Color Chrome" to recipe.colorChromeEffect.labelTr,
            "Color Chrome Blue" to recipe.colorChromeFxBlue.labelTr,
            "Parlak Alan (H)" to recipe.formattedTone(recipe.highlightTone),
            "Gölge (S)" to recipe.formattedTone(recipe.shadowTone),
            "Renk (Color)" to recipe.formattedSignedInt(recipe.color),
            "Keskinlik" to recipe.formattedSignedInt(recipe.sharpness),
            "Yüksek ISO NR" to recipe.formattedSignedInt(recipe.highIsoNr),
            "Berraklık (Clarity)" to recipe.formattedSignedInt(recipe.clarity),
            "ISO Önerisi" to recipe.isoNote.take(20),
            "Pozlama Telafisi" to recipe.exposureCompNote.take(20)
        )

        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#181B1F") }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8A9199")
            textSize = 24f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4F1EA")
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val colGap = 28f
        val rowGap = 22f
        val colW = (width - pad * 2 - colGap) / 2f
        val cellH = 104f
        val startY = 356f

        rows.forEachIndexed { idx, (label, value) ->
            val col = idx % 2
            val row = idx / 2
            val left = pad + col * (colW + colGap)
            val top = startY + row * (cellH + rowGap)
            canvas.drawRoundRect(RectF(left, top, left + colW, top + cellH), 20f, 20f, cardBgPaint)
            canvas.drawText(label, left + 24f, top + 40f, labelPaint)
            canvas.drawText(value.take(24), left + 24f, top + 82f, valuePaint)
        }

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B727A")
            textSize = 24f
            typeface = Typeface.MONOSPACE
        }
        canvas.drawText("XT5 RECIPE STUDIO • X-TRANS V", pad, height - 48f, footerPaint)

        return bmp
    }
}

package app.subtrack.widget

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * Debug tool: renders the real widget compositions at many sizes into contact-sheet PNGs
 * (files/lab/sheet-<kind>-<cat>.png). `adb shell am start -n app.subtrack/.widget.WidgetSizeLab --es kinds MONTHLY,NEXT --es cats default,loaf_ginger`.
 */
class WidgetSizeLab : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kinds = (intent.getStringExtra("kinds") ?: WidgetKind.entries.joinToString(",") { it.name }).split(",").map { WidgetKind.valueOf(it) }
        val cats = (intent.getStringExtra("cats") ?: "default").split(",")
        val widths = (intent.getStringExtra("w") ?: "130,170,220,270,322,390").split(",").map { it.toInt() }
        val heights = (intent.getStringExtra("h") ?: "100,150,210,300,430").split(",").map { it.toInt() }
        val bg = intent.getStringExtra("bg")
        PreviewControl.forceSample = intent.getStringExtra("data") != "real"
        val dir = File(getExternalFilesDir(null), "lab").apply { mkdirs() }
        CoroutineScope(Dispatchers.Main).launch {
            for (kind in kinds) for (catId in cats) {
                val cat = if (catId == "default") kind.defaultCat else WidgetCat.fromId(catId)
                val look = WidgetLook(cat, bg?.let { WidgetBg.fromId(it, kind.defaultBg) } ?: kind.defaultBg)
                sheet(kind, look, widths, heights, File(dir, "sheet-${kind.name}-${cat.id}${if (bg != null) "-$bg" else ""}.png"))
            }
            Log.i("WidgetSizeLab", "DONE")
            finish()
        }
    }

    private suspend fun sheet(kind: WidgetKind, look: WidgetLook, widths: List<Int>, heights: List<Int>, out: File) {
        val d = resources.displayMetrics.density
        val k = 1.5f / d // sheet px per device px
        val gap = 14
        val labelH = 14
        val sheetW = ((widths.sum() + gap * (widths.size + 1)) * 1.5f).toInt()
        val sheetH = ((heights.sum() + (gap + labelH) * heights.size + gap) * 1.5f).toInt()
        val bmp = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(200, 190, 215))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 11f * 1.5f }
        var y = gap.toFloat()
        for (h in heights) {
            var x = gap.toFloat()
            for (w in widths) {
                val rv = WidgetPreviews.renderConfigPreview(applicationContext, kind, look, DpSize(w.dp, h.dp))
                canvas.drawText("${kind.name} ${w}x$h", x * 1.5f, (y + 11) * 1.5f, paint)
                if (rv != null) {
                    try {
                        val frame = FrameLayout(this)
                        val v = rv.apply(this, frame)
                        frame.addView(v, FrameLayout.LayoutParams(-1, -1))
                        val pw = (w * d).toInt()
                        val ph = (h * d).toInt()
                        frame.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
                        frame.layout(0, 0, pw, ph)
                        canvas.save()
                        canvas.translate(x * 1.5f, (y + labelH) * 1.5f)
                        canvas.scale(k, k)
                        frame.draw(canvas)
                        canvas.restore()
                    } catch (e: Exception) {
                        Log.w("WidgetSizeLab", "apply failed", e)
                    }
                }
                x += w + gap
            }
            y += h + gap + labelH
        }
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

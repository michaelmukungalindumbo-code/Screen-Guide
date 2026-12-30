package zm.screenguide

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.TimeZone

private const val FILL = ViewGroup.LayoutParams.MATCH_PARENT
private const val HUG = ViewGroup.LayoutParams.WRAP_CONTENT

// v0.152: "My progress", in soft glass cards. The glass is drawn with see-through colours over soft light, not with a real
// blur: a blur needs Android 12 and is slow on cheap phones, and this looks the same from Android 7 up. Everything shown is
// already on this phone; nothing is sent.
class ProgressActivity : Activity() {
    private val dark: Boolean get() = when (Profile.str(this, "theme", "auto")) {
        "light" -> false; "dark" -> true
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
    private val paper: Int get() = if (dark) 0xFF0B0D0F.toInt() else 0xFFF3EFE6.toInt()
    private val ink: Int get() = if (dark) 0xFFF2F4F5.toInt() else 0xFF1F1A14.toInt()
    private val mute: Int get() = if (dark) 0xFFADB5BA.toInt() else 0xFF534C45.toInt()
    private val accent: Int get() = if (dark) 0xFF18C3DA.toInt() else 0xFF145A3D.toInt()
    private val onAccent: Int get() = if (dark) 0xFF06262C.toInt() else Color.WHITE
    private fun soft(alpha: Int) = (accent and 0xFFFFFF) or (alpha shl 24)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun ll(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
    private fun shape(c: Int, r: Int, stroke: Int = 0) = GradientDrawable().apply {
        setColor(c); cornerRadius = dp(r).toFloat(); if (stroke != 0) setStroke(maxOf(1, dp(1)), stroke)
    }
    private fun press(base: GradientDrawable, r: Int) =
        RippleDrawable(ColorStateList.valueOf(if (dark) 0x33FFFFFF else 0x1F000000), base, shape(Color.BLACK, r))
    private fun glass(r: Int = 24) =
        if (dark) shape(0x1FFFFFFF, r, 0x2EFFFFFF) else shape(0xB8FFFFFF.toInt(), r, 0xF2FFFFFF.toInt())
    private fun tv(t: String, sz: Float, c: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = sz; setTextColor(c); if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun card(r: Int = 24) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = glass(r); setPadding(dp(18), dp(18), dp(18), dp(18))
        layoutParams = ll(FILL, HUG).apply { bottomMargin = dp(14) }
    }
    private fun name(g: Guide) = g.title[Guides.lang] ?: g.title["en"] ?: g.id

    override fun onCreate(b: Bundle?) { super.onCreate(b); Guides.load(this) }
    override fun onResume() { super.onResume(); show() }   // the numbers are new after each guide

    private fun openSkill(id: String) {
        startActivity(Intent(this, MainActivity::class.java).putExtra(EXTRA_SKILL, id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    private fun show() {
        val tasks = Skills.lessons(); val learned = Skills.lessonsLearned(this); val stars = Skills.lessonsAlone(this)
        val stats = getSharedPreferences("stats", MODE_PRIVATE)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val side = Wide.side(resources.displayMetrics.widthPixels, resources.displayMetrics.density, 16)
            setPadding(side, dp(8), side, dp(18))
        }
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; layoutParams = ll(FILL, HUG).apply { bottomMargin = dp(12) }
            addView(IconView(context, "back", ink).apply {
                contentDescription = "Back"; isClickable = true; setPadding(dp(13), dp(13), dp(13), dp(13)); background = press(glass(16), 16)
                layoutParams = ll(dp(48), dp(48)).apply { rightMargin = dp(12) }; setOnClickListener { finish() }
            })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; layoutParams = ll(0, HUG, 1f)
                addView(tv("My progress", 24f, ink, true)); addView(tv("Kept only on this phone", 13.5f, mute))
            })
        })

        // The ring: phone skills learned
        col.addView(card().apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(FrameLayout(context).apply {
                contentDescription = "$learned of ${tasks.size} phone skills learned"
                layoutParams = ll(dp(116), dp(116)).apply { rightMargin = dp(18) }
                addView(RingView(context, if (tasks.isEmpty()) 0f else learned / tasks.size.toFloat(), accent, soft(if (dark) 0x40 else 0x26)), FrameLayout.LayoutParams(FILL, FILL))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    addView(big(learned.toString(), 30).apply { gravity = Gravity.CENTER }); addView(tv("of ${tasks.size}", 13.5f, mute).apply { gravity = Gravity.CENTER })
                }, FrameLayout.LayoutParams(FILL, FILL))
            })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; layoutParams = ll(0, HUG, 1f)
                addView(tv("Phone skills learned", 18f, ink, true))
                if (stars > 0) addView(chip("\u2605 $stars done alone", accent, onAccent))
                addView(chip(if (learned >= tasks.size) "All learned" else "${tasks.size - learned} to go", soft(if (dark) 0x33 else 0x1F), accent))
            })
        })

        // What to do next
        Progress.next(Progress.order(tasks) { it.id }, { Skills.has(this, it.id) }, { Skills.alone(this, it.id) || Skills.knew(this, it.id) || Roads.byId(it.id) != null })?.let { g ->
            val again = Skills.done(this, g.id) > 0
            col.addView(card().apply {
                background = shape(accent, 24)
                addView(tv(if (again) "Try it alone" else "Next to learn", 14f, onAccent))
                addView(tv(name(g), 20f, onAccent, true).apply { setPadding(0, dp(4), 0, dp(12)) })
                val tryIt = tv(if (again) "Try" else "Show me", 16f, accent, true).apply {
                    gravity = Gravity.CENTER; minHeight = dp(48); minWidth = dp(120); setPadding(dp(22), 0, dp(22), 0)
                    background = press(shape(onAccent, 24), 24); layoutParams = ll(HUG, HUG); setOnClickListener { openSkill(g.id) }
                }
                addView(tryIt)
                if (!again) addView(tv("I already know this", 15.5f, onAccent, true).apply {   // v0.158: on to the next lesson
                    gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); setPadding(dp(4), 0, dp(12), 0)
                    background = press(shape(Color.TRANSPARENT, 24), 24); layoutParams = ll(HUG, HUG).apply { topMargin = dp(4) }
                    setOnClickListener { Skills.know(this@ProgressActivity, g.id); show() }
                })
            })
        }

        // Totals, two by two
        listOf("Guides finished" to stats.getInt("finished", 0), "Questions asked" to stats.getInt("questions", 0),
            "Guides you taught" to Recipes.kinds(this).count { it.by == Recipes.ME }, "Guides you shared" to stats.getInt("guides_shared", 0))
            .chunked(2).forEach { pair ->
                col.addView(LinearLayout(this).apply {
                    layoutParams = ll(FILL, HUG).apply { bottomMargin = dp(12) }
                    pair.forEachIndexed { i, (what, n) ->
                        addView(card(20).apply {
                            setPadding(dp(16), dp(14), dp(16), dp(14)); layoutParams = ll(0, FILL, 1f).apply { if (i == 0) rightMargin = dp(12) }
                            addView(tv(what, 13.5f, mute)); addView(big(n.toString(), 28))
                        })
                    }
                })
            }

        // This week
        val week = Progress.week(Progress.counts(this), System.currentTimeMillis(), TimeZone.getDefault())
        val sum = week.sumOf { it.count }
        col.addView(card().apply {
            addView(tv("Guides this week", 18f, ink, true))
            addView(tv(if (sum == 0) "Finish a guide and it shows here" else if (sum == 1) "1 guide in 7 days" else "$sum guides in 7 days", 13.5f, mute).apply { setPadding(0, dp(2), 0, dp(10)) })
            val top = maxOf(1, week.maxOf { it.count })
            addView(LinearLayout(context).apply {
                gravity = Gravity.BOTTOM
                contentDescription = week.joinToString(", ") { "${if (it.today) "Today" else it.label} ${it.count}" }
                week.forEachIndexed { i, d ->
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        layoutParams = ll(0, HUG, 1f).apply { if (i > 0) leftMargin = dp(8) }
                        addView(tv(if (d.count > 0) d.count.toString() else "", 13f, accent, true).apply { gravity = Gravity.CENTER })
                        addView(View(context).apply {
                            background = shape(if (d.count == 0) soft(0x24) else if (d.today) accent else soft(0x80), 7)
                            layoutParams = ll(FILL, if (d.count == 0) dp(6) else dp(12) + dp(72) * d.count / top).apply { topMargin = dp(4); bottomMargin = dp(6) }
                        })
                        addView(tv(d.label, 12f, if (d.today) ink else mute, d.today).apply {
                            gravity = Gravity.CENTER; maxLines = 1   // seven in a row: grows with big text only as far as "Mon" still fits
                            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f * minOf(1.1f, resources.configuration.fontScale))
                        })
                    })
                }
            })
        })

        // Every skill: a star, a tick, or not yet
        col.addView(card().apply {
            setPadding(dp(18), dp(18), dp(18), dp(8))
            addView(tv("Your phone skills", 18f, ink, true).apply { setPadding(0, 0, 0, dp(8)) })
            tasks.forEach { g ->
                val star = Skills.alone(this@ProgressActivity, g.id); val knew = Skills.done(this@ProgressActivity, g.id) == 0 && Skills.knew(this@ProgressActivity, g.id)
                val done = Skills.has(this@ProgressActivity, g.id)
                addView(View(context).apply { setBackgroundColor(if (dark) 0x1FFFFFFF else 0x14000000) }, ll(FILL, maxOf(1, dp(1))))
                addView(LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(54); setPadding(0, dp(6), 0, dp(6)); isClickable = true
                    val state = if (star) "Done alone" else if (knew) "You know this" else if (done) "Learned" else "Not yet"
                    contentDescription = "${name(g)}, $state"; background = press(shape(Color.TRANSPARENT, 10), 10); setOnClickListener { openSkill(g.id) }
                    val badge = shape(if (star) accent else if (done) soft(if (dark) 0x33 else 0x24) else if (dark) 0x1FFFFFFF else 0x12000000, 10)
                    addView(if (star || done) IconView(context, if (star) "star" else "check", if (star) onAccent else accent).apply { background = badge; setPadding(dp(7), dp(7), dp(7), dp(7)) }
                        else View(context).apply { background = badge }, ll(dp(32), dp(32)).apply { rightMargin = dp(12) })
                    addView(tv(name(g), 16f, ink), ll(0, HUG, 1f))
                    addView(tv(state, 13.5f, if (done) accent else mute).apply { setPadding(dp(8), 0, 0, 0) })
                })
            }
        })

        val scroll = ScrollView(this).apply { addView(col); isVerticalScrollBarEnabled = false; clipToPadding = false }
        val root = FrameLayout(this).apply {
            setBackgroundColor(paper)
            addView(GlowView(context, dark), FrameLayout.LayoutParams(FILL, FILL)); addView(scroll, FrameLayout.LayoutParams(FILL, FILL))
        }
        window.statusBarColor = paper
        if (dark || Build.VERSION.SDK_INT >= 26) window.navigationBarColor = paper   // Android 7: its white buttons need the dark bar
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val both = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            @Suppress("DEPRECATION")   // the light theme sets dark icons the older way too: cleared, or they stay dark on the dark page
            if (dark) window.decorView.systemUiVisibility = 0
            window.insetsController?.setSystemBarsAppearance(if (dark) 0 else both, both)
            root.setOnApplyWindowInsetsListener { _, ins ->
                val s = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                scroll.setPadding(s.left, s.top, s.right, s.bottom); ins
            }
        } else if (!dark) @Suppress("DEPRECATION") {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        }
        setContentView(root)
    }

    private fun big(t: String, sz: Int) = tv(t, sz.toFloat(), ink, true)
    private fun chip(t: String, fill: Int, fg: Int) = tv(t, 13.5f, fg, true).apply {
        background = shape(fill, 14); setPadding(dp(11), dp(5), dp(11), dp(5)); layoutParams = ll(HUG, HUG).apply { topMargin = dp(8) }
    }

    class RingView(c: Context, val part: Float, val on: Int, val off: Int) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val r = RectF()
        override fun onDraw(cv: Canvas) {
            val t = width * 0.1f; p.strokeWidth = t; r.set(t, t, width - t, height - t)
            p.color = off; cv.drawArc(r, 0f, 360f, false, p)
            if (part > 0f) { p.color = on; cv.drawArc(r, -90f, 360f * minOf(1f, part), false, p) }
        }
    }

    companion object { const val EXTRA_SKILL = "progress_skill" }
}

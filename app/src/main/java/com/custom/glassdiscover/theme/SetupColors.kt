package com.custom.glassdiscover.theme

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.custom.glassdiscover.R

/**
 * Gives the settings the colors of the chosen look. Its layout comes with fixed colors for light and dark, so the
 * first pass notes what each one stands for, and every pass then puts the look's color there.
 */
object SetupColors {
    private enum class Role { PAGE, CARD, PILL, INK, SOFT, GOOD }

    fun paint(root: View, look: Palette) {
        paintOne(root, look)
        if (root is ViewGroup) for (i in 0 until root.childCount) paint(root.getChildAt(i), look)
    }

    @Suppress("UNCHECKED_CAST")
    private fun paintOne(view: View, look: Palette) {
        val roles = view.getTag(R.id.color_role) as? Pair<Role?, Role?> ?: rolesOf(view).also { view.setTag(R.id.color_role, it) }
        when (roles.first) {
            Role.PAGE -> view.setBackgroundColor(look.page)
            Role.CARD -> card(view, look)
            Role.PILL -> pill(view, look, selected = false)
            else -> Unit
        }
        when (roles.second) {
            Role.INK -> (view as TextView).setTextColor(look.ink)
            Role.SOFT -> (view as TextView).setTextColor(look.soft)
            Role.GOOD -> (view as TextView).setTextColor(good(look))
            else -> Unit
        }
    }

    private fun good(look: Palette) = Tones.readable(if (look.dark) 0xFF34C759.toInt() else 0xFF188038.toInt(), listOf(look.page, look.card), 4.5, look.dark)

    fun card(view: View, look: Palette) {
        val density = view.resources.displayMetrics.density
        view.background = GradientDrawable().apply {
            cornerRadius = 22 * density
            setColor(look.card)
            setStroke(density.toInt().coerceAtLeast(1), look.line)
        }
    }

    fun pillColor(look: Palette): Int = Tones.mix(look.card, look.ink, 0.08)

    fun pill(view: View, look: Palette, selected: Boolean) {
        val density = view.resources.displayMetrics.density
        val shape = GradientDrawable().apply {
            cornerRadius = 999 * density
            setColor(if (selected) look.accent else pillColor(look))
            setStroke(density.toInt().coerceAtLeast(1), if (selected) look.accent else Tones.mix(look.card, look.ink, 0.25))
        }
        val ripple = ColorStateList.valueOf(Color.parseColor(if (look.dark) "#33FFFFFF" else "#1F000000"))
        view.background = RippleDrawable(ripple, shape, null)
    }

    private fun rolesOf(view: View): Pair<Role?, Role?> {
        val c: Context = view.context
        val back = when (val b = view.background) {
            is ColorDrawable -> if (b.color == c.getColor(R.color.app_background) || b.color == c.getColor(R.color.toolbar_background)) Role.PAGE else null
            is RippleDrawable -> if (view is TextView) Role.PILL else null
            is GradientDrawable -> if (b.color?.defaultColor == c.getColor(R.color.card_surface)) Role.CARD else null
            else -> null
        }
        val words = if (view !is TextView) null else when (view.currentTextColor) {
            c.getColor(R.color.glass_text_primary) -> Role.INK
            c.getColor(R.color.glass_text_secondary) -> Role.SOFT
            c.getColor(R.color.status_ready) -> Role.GOOD
            else -> null
        }
        return back to words
    }
}

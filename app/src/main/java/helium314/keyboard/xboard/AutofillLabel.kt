// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

import android.content.Context
import android.content.pm.PackageManager
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings

/** Shows icon and name of the app next to the autofill suggestions, so it's clear what the accounts are for. */
object AutofillLabel {
    @JvmStatic
    fun addTo(suggestions: View, editorInfo: EditorInfo?, context: Context): View {
        // for websites this would only show the name of the browser
        if (editorInfo?.packageName == null || isWebField(editorInfo.inputType)) return suggestions
        val packageManager = context.packageManager
        val app = try {
            packageManager.getApplicationInfo(editorInfo.packageName, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            return suggestions
        }
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val icon = ImageView(context).apply { setImageDrawable(packageManager.getApplicationIcon(app)) }
        val name = TextView(context).apply {
            text = packageManager.getApplicationLabel(app)
            textSize = 12f
            maxWidth = dp(76)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Settings.getValues().mColors.get(ColorType.KEY_TEXT))
            KeyboardTypeface.applyToTextView(this)
        }
        return LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
            addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginStart = dp(10); marginEnd = dp(6) })
            addView(name, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { marginEnd = dp(6) })
            addView(suggestions, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    private fun isWebField(inputType: Int): Boolean {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        return when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> true
            else -> false
        }
    }
}

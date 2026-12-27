// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.widget.TextView
import androidx.compose.ui.text.font.FontFamily
import helium314.keyboard.latin.common.isEmoji
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

object KeyboardTypeface {
    private val lock = Any()

    private var selectedWeight: Int? = null
    private val weightedTypefaces = HashMap<Boolean, Typeface>() // key is whether the original is bold

    private var cachedCustomTypeface: Typeface? = null
    private var cachedCustomFontFamily: FontFamily? = null
    @Volatile
    private var customTypefaceLoaded = false

    private var cachedEmojiTypeface: Typeface? = null
    @Volatile
    private var emojiTypefaceLoaded = false

    private fun loadCustomTypeface(context: Context): Typeface? {
        return runCatching {
            Typeface.createFromFile(Settings.getCustomFontFile(context))
        }.getOrNull()
    }

    private fun loadCustomEmojiTypeface(context: Context): Typeface? {
        return runCatching {
            Typeface.createFromFile(Settings.getCustomEmojiFontFile(context))
        }.getOrNull()
    }

    @JvmStatic
    fun customTypeface(): Typeface? {
        if (customTypefaceLoaded) return cachedCustomTypeface
        val context = Settings.getCurrentContext() ?: return null
        synchronized(lock) {
            if (!customTypefaceLoaded) {
                cachedCustomTypeface = loadCustomTypeface(context)
                cachedCustomFontFamily = cachedCustomTypeface?.let(::FontFamily)
                customTypefaceLoaded = true
            }
            return cachedCustomTypeface
        }
    }

    @JvmStatic
    fun emojiTypeface(): Typeface? {
        if (emojiTypefaceLoaded) return cachedEmojiTypeface
        val context = Settings.getCurrentContext() ?: return null
        synchronized(lock) {
            if (!emojiTypefaceLoaded) {
                cachedEmojiTypeface = loadCustomEmojiTypeface(context)
                emojiTypefaceLoaded = true
            }
            return cachedEmojiTypeface
        }
    }

    @JvmStatic
    fun customFontFamily(): FontFamily? {
        if (!customTypefaceLoaded) customTypeface()
        return cachedCustomFontFamily
    }

    @JvmStatic
    fun resolve(
        text: CharSequence?,
        defaultTypeface: Typeface = Typeface.DEFAULT,
    ): Typeface {
        val emojiTypeface = emojiTypeface()
        return if (emojiTypeface != null && text != null && isEmoji(text)) {
            emojiTypeface
        } else {
            customTypeface() ?: applyWeight(defaultTypeface)
        }
    }

    /** replaces the system font with a variant in the weight chosen by the user, other fonts are not changed */
    private fun applyWeight(typeface: Typeface): Typeface {
        val isBold = typeface == Typeface.DEFAULT_BOLD
        if (!isBold && typeface != Typeface.DEFAULT) return typeface
        val context = Settings.getCurrentContext() ?: return typeface
        synchronized(lock) {
            val weight = selectedWeight
                ?: context.prefs().getInt(Settings.PREF_FONT_WEIGHT, Defaults.PREF_FONT_WEIGHT).also { selectedWeight = it }
            if (weight == 400) return typeface
            return weightedTypefaces.getOrPut(isBold) {
                // bold is used for small hint letters, which need to stay readable
                val actualWeight = if (isBold) weight + 200 else weight
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                    Typeface.create(Typeface.DEFAULT, actualWeight, false)
                else Typeface.create(when {
                    actualWeight < 300 -> "sans-serif-thin"
                    actualWeight < 400 -> "sans-serif-light"
                    actualWeight < 500 -> "sans-serif"
                    else -> "sans-serif-medium"
                }, Typeface.NORMAL)
            }
        }
    }

    @JvmStatic
    fun applyToTextView(textView: TextView) {
        applyToTextView(textView, textView.text, Typeface.DEFAULT)
    }

    @JvmStatic
    fun applyToTextView(textView: TextView, text: CharSequence?, defaultTypeface: Typeface) {
        textView.typeface = resolve(text, defaultTypeface = defaultTypeface)
    }

    @JvmStatic
    fun clearCache() {
        synchronized(lock) {
            cachedCustomTypeface = null
            cachedCustomFontFamily = null
            customTypefaceLoaded = false
            cachedEmojiTypeface = null
            emojiTypefaceLoaded = false
            selectedWeight = null
            weightedTypefaces.clear()
        }
    }
}

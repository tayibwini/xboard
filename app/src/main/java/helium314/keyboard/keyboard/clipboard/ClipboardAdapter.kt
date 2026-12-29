// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.recyclerview.widget.RecyclerView
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.ClipboardHistoryEntry
import helium314.keyboard.latin.ClipboardHistoryManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import kotlin.math.roundToInt

class ClipboardAdapter(
       val clipboardLayoutParams: ClipboardLayoutParams,
       val keyEventListener: OnKeyEventListener
) : RecyclerView.Adapter<ClipboardAdapter.ViewHolder>() {

    var clipboardHistoryManager: ClipboardHistoryManager? = null

    var pinnedIconResId = 0
    var itemBackgroundId = 0
    var itemTypeFace: Typeface? = null
    var itemTextColor = 0
    var itemTextSize = 0f

    /** the entry showing buttons for pinning and deleting after long press */
    private var actionsId: Long? = null
    private var actionsHolder: ViewHolder? = null

    fun hideActions() {
        actionsId = null
        actionsHolder?.showActions(false)
        actionsHolder = null
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.clipboard_entry_key, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.setContent(getItem(position))
    }

    private fun getItem(position: Int) = clipboardHistoryManager?.getHistoryEntry(position)

    /** outlined card, so entries can be told apart even if key borders are disabled */
    private fun createCardBackground(context: Context): Drawable {
        val colors = Settings.getValues().mColors
        val density = context.resources.displayMetrics.density
        val textColor = colors.get(ColorType.KEY_TEXT)
        val card = GradientDrawable().apply {
            cornerRadius = 12 * density
            setColor(colors.get(ColorType.KEY_BACKGROUND))
            setStroke(density.roundToInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(textColor, 50))
        }
        return RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(textColor, 40)), card, null)
    }

    override fun getItemCount() = clipboardHistoryManager?.getHistorySize() ?: 0

    inner class ViewHolder(
            view: View
    ) : RecyclerView.ViewHolder(view), View.OnClickListener, View.OnTouchListener, View.OnLongClickListener {

        private val pinnedIconView: ImageView
        private val contentTextView: TextView
        private val contentImageView: ImageView
        private val contentView: View
        private val actionsView: View
        private val pinButton: ImageButton

        init {
            view.apply {
                setOnClickListener(this@ViewHolder)
                setOnTouchListener(this@ViewHolder)
                setOnLongClickListener(this@ViewHolder)
                background = createCardBackground(context)
                isHapticFeedbackEnabled = false
            }
            pinnedIconView = view.findViewById<ImageView>(R.id.clipboard_entry_pinned_icon).apply {
                visibility = View.GONE
                setImageResource(pinnedIconResId)
            }
            contentTextView = view.findViewById<TextView>(R.id.clipboard_entry_text_content).apply {
                typeface = itemTypeFace
                setTextColor(itemTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, itemTextSize)
            }
            contentImageView = view.findViewById(R.id.clipboard_entry_image_content)
            contentView = view.findViewById(R.id.clipboard_entry_content)
            actionsView = view.findViewById(R.id.clipboard_entry_actions)
            clipboardLayoutParams.setItemProperties(view)
            val colors = Settings.getValues().mColors
            val iconSize = (24 * view.resources.displayMetrics.density).roundToInt()
            fun getIcon(drawable: Drawable?) = drawable?.toBitmap(iconSize, iconSize)?.toDrawable(view.resources)
            pinButton = view.findViewById<ImageButton>(R.id.clipboard_entry_pin).apply {
                setImageDrawable(getIcon(ContextCompat.getDrawable(context, pinnedIconResId)))
                setOnClickListener { onAction { manager, id -> manager.toggleClipPinned(id) } }
            }
            view.findViewById<ImageButton>(R.id.clipboard_entry_delete).apply {
                setImageDrawable(getIcon(KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context)))
                setColorFilter(colors.get(ColorType.KEY_TEXT))
                setOnClickListener { onAction { manager, id -> manager.removeEntryWithId(id) } }
            }
            colors.setColor(pinnedIconView, ColorType.CLIPBOARD_PIN)
        }

        fun setContent(historyEntry: ClipboardHistoryEntry?) {
            if (historyEntry == null) return
            itemView.tag = historyEntry.id
            if (actionsHolder === this) actionsHolder = null // view is used for a different entry now
            showActions(historyEntry.id == actionsId)
            if (historyEntry.id == actionsId) actionsHolder = this
            pinButton.setColorFilter(Settings.getValues().mColors.get(if (historyEntry.isPinned) ColorType.CLIPBOARD_PIN else ColorType.KEY_TEXT))
            pinButton.contentDescription = itemView.context.getString(
                if (historyEntry.isPinned) R.string.clipboard_entry_unpin else R.string.clipboard_entry_pin)
            if (historyEntry.filename != null) {
                historyEntry.setImageAndDescription(contentImageView, contentTextView)
            } else {
                contentTextView.text = historyEntry.text?.take(1000) // truncate displayed text for performance reasons
            }
            pinnedIconView.visibility = if (historyEntry.isPinned) View.VISIBLE else View.GONE
            contentImageView.visibility = if (historyEntry.filename != null) View.VISIBLE else View.GONE
            contentTextView.visibility = if (contentTextView.text.isNullOrEmpty()) View.GONE else View.VISIBLE
        }

        fun showActions(show: Boolean) {
            actionsView.visibility = if (show) View.VISIBLE else View.GONE
            contentView.alpha = if (show) 0.15f else 1f
        }

        private fun onAction(action: (ClipboardHistoryManager, Long) -> Unit) {
            val id = itemView.tag as? Long ?: return
            AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(itemView, HapticEvent.KEY_PRESS)
            hideActions()
            clipboardHistoryManager?.let { action(it, id) }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(view: View, event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                keyEventListener.onKeyDown(view.tag as Long)
            }
            return false
        }

        override fun onClick(view: View) {
            if (actionsId != null) hideActions() // only close the buttons, inserting the text would be unexpected
            else keyEventListener.onKeyUp(view.tag as Long)
        }

        override fun onLongClick(view: View): Boolean {
            hideActions()
            AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(view, HapticEvent.KEY_LONG_PRESS)
            actionsId = view.tag as Long
            actionsHolder = this
            showActions(true)
            return true
        }
    }
}

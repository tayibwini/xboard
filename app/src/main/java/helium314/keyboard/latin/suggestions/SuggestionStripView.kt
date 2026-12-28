/*
 * Copyright (C) 2011 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package helium314.keyboard.latin.suggestions

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.SharedPreferences.OnSharedPreferenceChangeListener
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.View.OnLongClickListener
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.define.DebugFlags
import helium314.keyboard.latin.settings.DebugSettings
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.addPinnedKey
import helium314.keyboard.latin.utils.createToolbarKey
import helium314.keyboard.latin.utils.dpToPx
import helium314.keyboard.latin.utils.getEnabledToolbarKeys
import helium314.keyboard.latin.utils.getPinnedToolbarKeys
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.removeFirst
import helium314.keyboard.latin.utils.removePinnedKey
import helium314.keyboard.latin.utils.setToolbarButtonsActivatedStateOnPrefChange
import kotlin.math.abs
import kotlin.math.min
import androidx.core.view.isGone
import helium314.keyboard.latin.utils.onClickToolbarKey
import helium314.keyboard.latin.utils.onLongClickToolbarKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@SuppressLint("InflateParams")
class SuggestionStripView(context: Context, attrs: AttributeSet?, defStyle: Int) :
    RelativeLayout(context, attrs, defStyle), View.OnClickListener, OnLongClickListener, OnSharedPreferenceChangeListener {

    /** Construct a [SuggestionStripView] for showing suggestions to be picked by the user. */
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, R.attr.suggestionStripViewStyle)

    interface Listener {
        fun pickSuggestionManually(word: SuggestedWordInfo?)
        fun onCodeInput(primaryCode: Int, x: Int, y: Int, isKeyRepeat: Boolean)
        fun removeSuggestion(word: String?)
        fun removeExternalSuggestions()
        fun onSwipeDownOnToolbar()
    }

    private val moreSuggestionsContainer: View
    private val wordViews = ArrayList<TextView>()
    private val debugInfoViews = ArrayList<TextView>()
    private val dividerViews = ArrayList<View>()

    init {
        val inflater = LayoutInflater.from(context)
        inflater.inflate(R.layout.suggestions_strip, this)
        moreSuggestionsContainer = inflater.inflate(R.layout.more_suggestions, null)

        val colors = Settings.getValues().mColors
        colors.setBackground(this, ColorType.STRIP_BACKGROUND)
        repeat(SuggestedWords.MAX_SUGGESTIONS) {
            val word = TextView(context, null, R.attr.suggestionWordStyle)
            word.contentDescription = resources.getString(R.string.spoken_empty_suggestion)
            word.setOnClickListener(this)
            word.setOnLongClickListener(this)
            colors.setBackground(word, ColorType.STRIP_BACKGROUND)
            wordViews.add(word)
            val divider = inflater.inflate(R.layout.suggestion_divider, null)
            dividerViews.add(divider)
            val info = TextView(context, null, R.attr.suggestionWordStyle)
            info.setTextColor(colors.get(ColorType.KEY_TEXT))
            info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, DEBUG_INFO_TEXT_SIZE_IN_DIP)
            debugInfoViews.add(info)
        }

        DEBUG_SUGGESTIONS = context.prefs().getBoolean(DebugSettings.PREF_SHOW_SUGGESTION_INFOS, Defaults.PREF_SHOW_SUGGESTION_INFOS)
    }

    // toolbar views, drawables and setup
    private val toolbar: ViewGroup = findViewById(R.id.toolbar)
    private val toolbarContainer: View = findViewById(R.id.toolbar_container)
    private val pinnedKeys: ViewGroup = findViewById(R.id.pinned_keys)
    private val suggestionsStrip: ViewGroup = findViewById(R.id.suggestions_strip)
    private val suggestionsGroup: ViewGroup = findViewById(R.id.suggestions_group) // everything that is replaced by the toolbar
    private val moreSuggestionsKey: ImageButton = findViewById(R.id.suggestions_more_key)
    private val toolbarExpandKey = findViewById<ImageButton>(R.id.suggestions_strip_toolbar_key)
    private val incognitoIcon = KeyboardIconsSet.instance.getNewDrawable(ToolbarKey.INCOGNITO.name, context)
    private val toolbarArrowIcon = KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_TOOLBAR_KEY, context)
    private val defaultToolbarBackground: Drawable = toolbarExpandKey.background
    private val enabledToolKeyBackground = GradientDrawable()
    private var direction = 1 // 1 if LTR, -1 if RTL
    private val moreSuggestionsIcon = ContextCompat.getDrawable(context, R.drawable.ic_more_vert)!!.mutate()
    private val closeMoreSuggestionsIcon = ContextCompat.getDrawable(context, R.drawable.ic_close_rounded)!!.mutate()

    /** whether the toolbar is shown, or will be when the animation has finished */
    private var isToolbarShown = false
    /** 0 if suggestions are shown, 1 if toolbar is shown */
    private var toolbarProgress = 0f
    private var toolbarAnimator: ValueAnimator? = null
    private val showToolbarRunnable = Runnable { setToolbarVisibility(true) }

    private val toolbarKeyLayoutParams = LinearLayout.LayoutParams(
        resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_edge_key_width),
        LinearLayout.LayoutParams.MATCH_PARENT
    )

    init {
        val colors = Settings.getValues().mColors

        // expand key
        // weird way of setting size (default is config_suggestions_strip_edge_key_width)
        // but better not change it or people will complain
        val toolbarHeight = min(toolbarExpandKey.layoutParams.height, resources.getDimension(R.dimen.config_suggestions_strip_height).toInt())
        toolbarExpandKey.layoutParams.height = toolbarHeight
        toolbarExpandKey.layoutParams.width = toolbarHeight // we want it square
        colors.setBackground(toolbarExpandKey, ColorType.STRIP_BACKGROUND) // necessary because background is re-used for defaultToolbarBackground
        colors.setColor(toolbarExpandKey, ColorType.TOOL_BAR_EXPAND_KEY)
        colors.setColor(toolbarExpandKey.background, ColorType.TOOL_BAR_EXPAND_KEY_BACKGROUND)

        // key for opening and closing more suggestions
        colors.setColor(moreSuggestionsIcon, ColorType.TOOL_BAR_KEY)
        colors.setColor(closeMoreSuggestionsIcon, ColorType.TOOL_BAR_KEY)
        colors.setBackground(moreSuggestionsKey, ColorType.STRIP_BACKGROUND)
        moreSuggestionsKey.setOnClickListener(this)
        setMoreSuggestionsKeyIcon(false)

        // background indicator for pinned keys
        val color = colors.get(ColorType.TOOL_BAR_KEY_ENABLED_BACKGROUND) or -0x1000000 // ignore alpha (in Java this is more readable 0xFF000000)
        enabledToolKeyBackground.colors = intArrayOf(color, Color.TRANSPARENT)
        enabledToolKeyBackground.gradientType = GradientDrawable.RADIAL_GRADIENT
        enabledToolKeyBackground.gradientRadius = resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_height) / 2.1f

        val mToolbarMode = if (isGone) ToolbarMode.HIDDEN else Settings.getValues().mToolbarMode
        if (mToolbarMode == ToolbarMode.TOOLBAR_KEYS) {
            // not using setToolbarVisibility, because not everything is initialized
            isToolbarShown = true
            finishToolbarChange()
        }

        // toolbar keys setup (no need to hide them any more when locked, because then suggestion strip is gone anyway
        for (key in getEnabledToolbarKeys(context.prefs())) {
            val button = createToolbarKey(context, key)
            button.layoutParams = toolbarKeyLayoutParams
            setupKey(button, colors)
            toolbar.addView(button)
        }
        for (pinnedKey in getPinnedToolbarKeys(context.prefs())) {
            val button = createToolbarKey(context, pinnedKey)
            button.layoutParams = toolbarKeyLayoutParams
            setupKey(button, colors)
            pinnedKeys.addView(button)
            val pinnedKeyInToolbar = toolbar.findViewWithTag<View>(pinnedKey)
            if (pinnedKeyInToolbar != null && Settings.getValues().mQuickPinToolbarKeys)
                pinnedKeyInToolbar.background = enabledToolKeyBackground
        }
        toolbarContainer.doOnNextLayout {
            // set min with of the toolbar so the weight of the toolbar keys actually does something
            // todo: results in requestLayout() improperly called by android.widget.LinearLayout during layout: running second layout pass
            toolbar.minimumWidth = toolbarContainer.width
        }

        updateKeys()
    }

    private lateinit var listener: Listener
    private var suggestedWords = SuggestedWords.emptyInstance
    private var startIndexOfMoreSuggestions = 0
    private var isShowingMessage = false // see showStripMessage
    private var pendingRemoval: String? = null
    private val finishRemovalRunnable = Runnable { restoreSuggestions() }
    private var isExternalSuggestionVisible = false // Required to disable the more suggestions if other suggestions are visible
    private val layoutHelper = SuggestionStripLayoutHelper(context, attrs, defStyle, wordViews, dividerViews, debugInfoViews)
    private val moreSuggestionsView = moreSuggestionsContainer.findViewById<MoreSuggestionsView>(R.id.more_suggestions_view).apply {
        val slidingListener = object : SimpleOnGestureListener() {
            override fun onScroll(down: MotionEvent?, me: MotionEvent, deltaX: Float, deltaY: Float): Boolean {
                if (down == null) return false
                val dy = me.y - down.y
                val dx = me.x - down.x

                if (Settings.getValues().mToolbarSwipeDownToHide && dy > 50.dpToPx(resources) && abs(dy) > abs(dx)) {
                    listener.onSwipeDownOnToolbar()
                    return true
                }

                return if (!isExternalSuggestionVisible && !isShowingMessage && !isToolbarShown && deltaY > 0 && dy < (-10).dpToPx(resources)) showMoreSuggestions()
                else false
            }
        }
        gestureDetector = GestureDetector(context, slidingListener)
        onDismissed = { setMoreSuggestionsKeyIcon(false) }
        onLongPress = {
            AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(this@SuggestionStripView, HapticEvent.KEY_LONG_PRESS)
            askForRemoval(it)
        }
    }

    // public stuff

    val isShowingMoreSuggestionPanel get() = moreSuggestionsView.isShowingInParent

    /** A connection back to the input method. */
    fun setListener(newListener: Listener, inputView: View) {
        listener = newListener
        moreSuggestionsView.listener = newListener
        moreSuggestionsView.mainKeyboardView = inputView.findViewById(R.id.keyboard_view)
    }

    fun setRtl(isRtlLanguage: Boolean) {
        val newLayoutDirection: Int
        if (!Settings.getValues().mVarToolbarDirection)
            newLayoutDirection = LAYOUT_DIRECTION_LOCALE
        else {
            newLayoutDirection = if (isRtlLanguage) LAYOUT_DIRECTION_RTL else LAYOUT_DIRECTION_LTR
            direction = if (isRtlLanguage) -1 else 1
            applyToolbarProgress(toolbarProgress)
        }
        layoutDirection = newLayoutDirection
        suggestionsStrip.layoutDirection = newLayoutDirection
    }

    /** shows toolbar or suggestions, opening and closing the toolbar use the same animation in opposite directions */
    @JvmOverloads
    fun setToolbarVisibility(toolbarVisible: Boolean, animate: Boolean = true) {
        removeCallbacks(showToolbarRunnable)
        if (toolbarVisible) {
            dismissMoreSuggestionsPanel()
            if (isShowingMessage) restoreSuggestions()
        }
        if (isToolbarShown == toolbarVisible && toolbarAnimator != null && animate) return // already on the way
        isToolbarShown = toolbarVisible
        toolbarAnimator?.let {
            toolbarAnimator = null // so the listener does nothing
            it.cancel()
        }
        val target = if (toolbarVisible) 1f else 0f
        if (!animate || !isShown || !isLaidOut || toolbarProgress == target) {
            finishToolbarChange()
            return
        }

        // both are visible during the animation
        suggestionsGroup.isVisible = true
        suggestionsStrip.isVisible = true
        pinnedKeys.isVisible = true
        toolbarContainer.isVisible = true
        applyToolbarProgress(toolbarProgress)
        val animator = ValueAnimator.ofFloat(toolbarProgress, target)
        animator.duration = (TOOLBAR_ANIMATION_DURATION * abs(target - toolbarProgress)).toLong()
        animator.interpolator = AccelerateDecelerateInterpolator()
        animator.addUpdateListener { if (toolbarAnimator === it) applyToolbarProgress(it.animatedValue as Float) }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (toolbarAnimator !== animation) return
                toolbarAnimator = null
                finishToolbarChange()
            }
        })
        toolbarAnimator = animator
        animator.start()
    }

    private fun finishToolbarChange() {
        toolbarContainer.isVisible = isToolbarShown
        // Not gone, because the width is necessary for layout of suggestions.
        // External suggestions may use a surface that is only hidden reliably when gone.
        val visibility = if (!isToolbarShown) VISIBLE else if (isExternalSuggestionVisible) GONE else INVISIBLE
        suggestionsStrip.visibility = visibility
        pinnedKeys.visibility = visibility
        suggestionsGroup.visibility = if (isToolbarShown) INVISIBLE else VISIBLE
        applyToolbarProgress(if (isToolbarShown) 1f else 0f)
        if (DEBUG_SUGGESTIONS) {
            for (view in debugInfoViews) {
                view.visibility = visibility
            }
        }
    }

    private fun applyToolbarProgress(progress: Float) {
        toolbarProgress = progress
        // toolbar is revealed starting at the expand key, and suggestions make room for it
        val width = toolbarContainer.width
        val revealed = (width * progress).toInt()
        toolbarContainer.clipBounds = when {
            progress == 1f || width == 0 -> null
            direction == 1 -> Rect(0, 0, revealed, toolbarContainer.height)
            else -> Rect(width - revealed, 0, width, toolbarContainer.height)
        }
        toolbarContainer.alpha = progress
        suggestionsGroup.alpha = 1f - progress
        suggestionsGroup.translationX = progress * direction * 24.dpToPx(resources)
        toolbarExpandKey.scaleX = direction.toFloat()
        toolbarExpandKey.rotation = if (toolbarExpandKey.drawable === incognitoIcon) 0f else 180f * progress
    }

    private fun setMoreSuggestionsKeyIcon(isShowing: Boolean) {
        moreSuggestionsKey.setImageDrawable(if (isShowing) closeMoreSuggestionsIcon else moreSuggestionsIcon)
        moreSuggestionsKey.contentDescription = resources.getString(
            if (isShowing) R.string.spoken_close_more_suggestions else R.string.spoken_open_more_suggestions
        )
    }

    private fun updateMoreSuggestionsKey() {
        moreSuggestionsKey.visibility = when {
            isExternalSuggestionVisible -> GONE
            suggestedWords !is PunctuationSuggestions && suggestedWords.size > startIndexOfMoreSuggestions -> VISIBLE
            else -> INVISIBLE // keep the space, so suggestions don't move while typing
        }
    }

    fun setSuggestions(newSuggestions: SuggestedWords, isRtlLanguage: Boolean) {
        val suggestions = finishRemoval(newSuggestions)
        isShowingMessage = false
        clear()
        setRtl(isRtlLanguage)
        suggestedWords = suggestions
        startIndexOfMoreSuggestions = layoutHelper.layoutAndReturnStartIndexOfMoreSuggestions(
            context, suggestedWords, suggestionsStrip, this
        )
        isExternalSuggestionVisible = false
        // toolbar may have been hidden for showing autofill suggestions
        if (Settings.getValues().mToolbarMode == ToolbarMode.TOOLBAR_KEYS && !isToolbarShown)
            setToolbarVisibility(true)
        updateKeys()
        updateMoreSuggestionsKey()
        // The toolbar is more useful than an empty strip. Wait a little, because usually new suggestions arrive soon.
        if (suggestions.isEmpty() && Settings.getValues().mAutoShowToolbar && !isToolbarShown)
            postDelayed(showToolbarRunnable, EMPTY_STRIP_TIMEOUT)
    }

    fun setExternalSuggestionView(view: View?, addCloseButton: Boolean) {
        finishRemoval(suggestedWords)
        if (isShowingMessage) {
            isShowingMessage = false
            updateKeys()
        }
        clear()
        isExternalSuggestionVisible = true
        updateMoreSuggestionsKey()
        if (isToolbarShown && toolbarAnimator == null) suggestionsStrip.visibility = GONE

        if (addCloseButton) {
            val wrapper = LinearLayout(context)
            suggestionsStrip.doOnNextLayout {
                wrapper.layoutParams = LinearLayout.LayoutParams(suggestionsStrip.width - 30.dpToPx(resources), LayoutParams.MATCH_PARENT)
            }
            wrapper.addView(view)
            suggestionsStrip.addView(wrapper)

            val closeButton = createToolbarKey(context, ToolbarKey.CLOSE_HISTORY)
            closeButton.layoutParams = toolbarKeyLayoutParams
            setupKey(closeButton, Settings.getValues().mColors)
            closeButton.setOnClickListener {
                listener.removeExternalSuggestions()
            }
            suggestionsStrip.addView(closeButton)
        } else {
            suggestionsStrip.addView(view)
        }

        if (Settings.getValues().mAutoHideToolbar) setToolbarVisibility(false)
    }

    fun setMoreSuggestionsHeight(remainingHeight: Int) {
        layoutHelper.setMoreSuggestionsHeight(remainingHeight)
    }

    fun dismissMoreSuggestionsPanel() {
        moreSuggestionsView.dismissPopupKeysPanel()
    }

    // overrides: necessarily public, but not used from outside

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        setToolbarButtonsActivatedStateOnPrefChange(pinnedKeys, key)
        setToolbarButtonsActivatedStateOnPrefChange(toolbar, key)
        if (key == Settings.PREF_ALWAYS_INCOGNITO_MODE)
            GlobalScope.launch { delay(10); withContext(Dispatchers.Main) { updateKeys() } }
    }

    override fun onVisibilityChanged(view: View, visibility: Int) {
        super.onVisibilityChanged(view, visibility)
        // workaround for a bug with inline suggestions views that just keep showing up otherwise, https://github.com/HeliBorg/HeliBoard/pull/386
        if (view === this)
            suggestionsStrip.visibility = if (visibility == VISIBLE && isToolbarShown) INVISIBLE else visibility
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(showToolbarRunnable)
        if (pendingRemoval != null) finishRemoval(suggestedWords)
        toolbarAnimator?.end()
        dismissMoreSuggestionsPanel()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // Called by the framework when the size is known. Show the important notice if applicable.
        // This may be overridden by showing suggestions later, if applicable.
    }

    override fun dispatchPopulateAccessibilityEvent(event: AccessibilityEvent): Boolean {
        // Don't populate accessibility event with suggested words and voice key.
        return true
    }

    override fun onInterceptTouchEvent(motionEvent: MotionEvent): Boolean {
        // Detecting sliding up finger to show MoreSuggestionsView.
        return moreSuggestionsView.shouldInterceptTouchEvent(motionEvent)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(motionEvent: MotionEvent): Boolean {
        moreSuggestionsView.touchEvent(motionEvent)
        return true
    }

    override fun onClick(view: View) {
        val tag = view.tag
        if (tag is ToolbarKey) {
            onClickToolbarKey(view) { listener.onCodeInput(it, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false) }
            return
        }
        AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, this, HapticEvent.KEY_PRESS)
        if (view === toolbarExpandKey) {
            setToolbarVisibility(!isToolbarShown)
        } else if (view === moreSuggestionsKey) {
            if (isShowingMoreSuggestionPanel) dismissMoreSuggestionsPanel()
            else if (showMoreSuggestions()) moreSuggestionsView.setModalMode() // panel stays open until something is chosen
            return
        }

        // tag for word views is set in SuggestionStripLayoutHelper (setupWordViewsTextAndColor, layoutPunctuationSuggestions)
        if (tag is Int) {
            if (tag >= suggestedWords.size) {
                return
            }
            val wordInfo = suggestedWords.getInfo(tag)
            listener.pickSuggestionManually(wordInfo)
        }
    }

    override fun onLongClick(view: View): Boolean {
        if (view.tag is ToolbarKey) {
            onLongClickToolbarKey(view)
            return true
        }
        AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(this, HapticEvent.KEY_LONG_PRESS)
        return if (view is TextView && wordViews.contains(view)) {
            onLongClickSuggestion(view)
        } else {
            showMoreSuggestions()
        }
    }

    // actually private stuff

    private fun onLongClickToolbarKey(view: View) {
        val tag = view.tag as? ToolbarKey ?: return
        if (!Settings.getValues().mQuickPinToolbarKeys || view.parent === pinnedKeys) {
            onLongClickToolbarKey(view) { code, isRepeat -> listener.onCodeInput(code, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, isRepeat) }
        } else if (view.parent === toolbar) {
            AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(this, HapticEvent.KEY_LONG_PRESS)
            val pinnedKeyView = pinnedKeys.findViewWithTag<View>(tag)
            if (pinnedKeyView == null) {
                addKeyToPinnedKeys(tag)
                toolbar.findViewWithTag<View>(tag).background = enabledToolKeyBackground
                addPinnedKey(context.prefs(), tag)
            } else {
                removePinnedKey(context.prefs(), tag)
                toolbar.findViewWithTag<View>(tag).background = defaultToolbarBackground.constantState?.newDrawable(resources)
                pinnedKeys.removeView(pinnedKeyView)
            }
        }
    }

    /** asks whether the word should be removed, more suggestions are opened with a separate key */
    private fun onLongClickSuggestion(wordView: TextView): Boolean {
        if (DebugFlags.DEBUG_ENABLED)
            showSourceDict(wordView)
        val info = (wordView.tag as? Int)?.let { suggestedWords.suggestedWordInfoList.getOrNull(it) } ?: return true
        askForRemoval(info)
        return true
    }

    private fun askForRemoval(info: SuggestedWordInfo) {
        // these are not in any dictionary, so there is nothing to remove
        if (info.sourceDict == Dictionary.DICTIONARY_USER_TYPED || info.sourceDict == Dictionary.DICTIONARY_HARDCODED) return
        showStripMessage(
            resources.getString(R.string.xboard_remove_suggestion, info.word),
            createMessageButton(resources.getString(android.R.string.cancel), false) { restoreSuggestions() },
            createMessageButton(resources.getString(R.string.delete), true) { removeWithUndo(info.word) }
        )
    }

    /** the word is removed after some time, because words learned from the user could not be restored completely */
    private fun removeWithUndo(word: String) {
        showStripMessage(
            resources.getString(R.string.xboard_suggestion_removed, word),
            createMessageButton(resources.getString(R.string.xboard_undo), false) {
                pendingRemoval = null
                restoreSuggestions()
            }
        )
        pendingRemoval = word
        postDelayed(finishRemovalRunnable, UNDO_TIMEOUT)
    }

    /** suggestions without the word that was removed, if there is one */
    private fun finishRemoval(suggestions: SuggestedWords): SuggestedWords {
        removeCallbacks(finishRemovalRunnable)
        val word = pendingRemoval ?: return suggestions
        pendingRemoval = null
        listener.removeSuggestion(word)
        return SuggestedWords(
            suggestions.filter { it.word != word },
            suggestions.rawSuggestions?.filter { it.word != word },
            suggestions.typedWordInfo, suggestions.typedWordValid, suggestions.willAutoCorrect,
            suggestions.isObsoleteSuggestions, suggestions.inputStyle, suggestions.sequenceNumber
        )
    }

    private fun restoreSuggestions() = setSuggestions(suggestedWords, direction != 1)

    /** shows a text and buttons instead of suggestions, until [setSuggestions] is called */
    private fun showStripMessage(text: String, vararg buttons: View) {
        clear()
        isShowingMessage = true
        toolbarExpandKey.isVisible = false
        pinnedKeys.isVisible = false
        moreSuggestionsKey.isVisible = false
        val textView = TextView(context, null, R.attr.suggestionWordStyle)
        textView.text = text
        textView.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        textView.ellipsize = TextUtils.TruncateAt.MIDDLE
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, MESSAGE_TEXT_SIZE_IN_DIP)
        textView.setTextColor(Settings.getValues().mColors.get(ColorType.KEY_TEXT))
        textView.setPadding(12.dpToPx(resources), 0, 4.dpToPx(resources), 0)
        KeyboardTypeface.applyToTextView(textView)
        suggestionsStrip.addView(textView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        for (button in buttons) suggestionsStrip.addView(button)
        textView.announceForAccessibility(text)
    }

    private fun createMessageButton(text: String, isFilled: Boolean, onClick: () -> Unit): View {
        val textColor = Settings.getValues().mColors.get(ColorType.KEY_TEXT) or -0x1000000
        val button = TextView(context, null, R.attr.suggestionWordStyle)
        button.text = text
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, MESSAGE_TEXT_SIZE_IN_DIP)
        button.setPadding(14.dpToPx(resources), 0, 14.dpToPx(resources), 0)
        KeyboardTypeface.applyToTextView(button)
        if (isFilled) {
            button.background = GradientDrawable().apply {
                cornerRadius = 100.dpToPx(resources).toFloat()
                setColor(textColor)
            }
            button.setTextColor(if (ColorUtils.calculateLuminance(textColor) > 0.5) Color.BLACK else Color.WHITE)
        } else {
            button.background = null
            button.setTextColor(textColor)
        }
        button.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 32.dpToPx(resources)).apply {
            gravity = Gravity.CENTER_VERTICAL
            marginEnd = 6.dpToPx(resources)
        }
        button.setOnClickListener {
            AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, this, HapticEvent.KEY_PRESS)
            onClick()
        }
        return button
    }

    private fun showMoreSuggestions(): Boolean {
        if (suggestedWords.size <= startIndexOfMoreSuggestions) {
            return false
        }
        if (!moreSuggestionsView.show(
                suggestedWords, startIndexOfMoreSuggestions, moreSuggestionsContainer, layoutHelper, this
        ))
            return false
        for (i in 0..<startIndexOfMoreSuggestions) {
            wordViews[i].isPressed = false
        }
        setMoreSuggestionsKeyIcon(true)
        return true
    }

    private fun showSourceDict(wordView: TextView) {
        val word = wordView.text.toString()
        val index = wordView.tag as? Int ?: return
        val suggestedWords = suggestedWords
        if (index >= suggestedWords.size) return
        val info = suggestedWords.getInfo(index)
        if (info.word != word) return

        if (isShowingMoreSuggestionPanel) {
            moreSuggestionsView.dismissPopupKeysPanel()
        }
        var text = info.sourceDict.mDictType + ":" + info.sourceDict.mLocale
        if (index == 1 && suggestedWords.typedWordInfo != null && suggestedWords.typedWordInfo.sourceDict.mDictType != Dictionary.TYPE_USER_TYPED) {
            val dict = suggestedWords.typedWordInfo.sourceDict
            text += "\n${suggestedWords.typedWordInfo.word}: ${dict.mDictType}:${dict.mLocale}"
        }
        KeyboardSwitcher.getInstance().showToast(text, true)
    }

    private fun clear() {
        removeCallbacks(showToolbarRunnable)
        suggestionsStrip.removeAllViews()
        if (DEBUG_SUGGESTIONS) removeAllDebugInfoViews()
        if (!isToolbarShown)
            suggestionsStrip.isVisible = true
        dismissMoreSuggestionsPanel()
    }

    private fun removeAllDebugInfoViews() {
        for (debugInfoView in debugInfoViews) {
            val parent = debugInfoView.parent
            if (parent is ViewGroup) {
                parent.removeView(debugInfoView)
            }
        }
    }

    fun updateVoiceKey() {
        val show = Settings.getValues().mShowsVoiceInputKey
        toolbar.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
        pinnedKeys.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
    }

    private fun updateKeys() {
        updateVoiceKey()
        val settingsValues = Settings.getValues()

        val toolbarIsExpandable = settingsValues.mToolbarMode == ToolbarMode.EXPANDABLE
        if (settingsValues.mIncognitoModeEnabled) {
            toolbarExpandKey.setImageDrawable(incognitoIcon)
            toolbarExpandKey.isVisible = true
        } else {
            toolbarExpandKey.setImageDrawable(toolbarArrowIcon)
            toolbarExpandKey.isVisible = toolbarIsExpandable
        }
        applyToolbarProgress(toolbarProgress) // depends on the icon

        toolbarExpandKey.setOnClickListener(if (!toolbarIsExpandable) null else this)
        pinnedKeys.visibility = suggestionsStrip.visibility
        isExternalSuggestionVisible = false
    }

    private fun addKeyToPinnedKeys(pinnedKey: ToolbarKey) {
        val original = toolbar.findViewWithTag<ImageButton>(pinnedKey) ?: return
        // copy the original key to a new ImageButton
        val copy = ImageButton(context, null, R.attr.suggestionWordStyle)
        copy.tag = pinnedKey
        copy.scaleType = original.scaleType
        copy.scaleX = original.scaleX
        copy.scaleY = original.scaleY
        copy.contentDescription = original.contentDescription
        copy.setImageDrawable(original.drawable)
        copy.layoutParams = original.layoutParams
        copy.isActivated = original.isActivated
        setupKey(copy, Settings.getValues().mColors)
        pinnedKeys.addView(copy)
    }

    private fun setupKey(view: ImageButton, colors: Colors) {
        view.setOnClickListener(this)
        view.setOnLongClickListener(this)
        (view.layoutParams as LinearLayout.LayoutParams).weight = 1f
        colors.setColor(view, ColorType.TOOL_BAR_KEY)
        colors.setBackground(view, ColorType.STRIP_BACKGROUND)
    }

    companion object {
        @JvmField
        var DEBUG_SUGGESTIONS = false
        private const val DEBUG_INFO_TEXT_SIZE_IN_DIP = 6.5f
        private const val TOOLBAR_ANIMATION_DURATION = 220L
        private const val EMPTY_STRIP_TIMEOUT = 300L
        private const val UNDO_TIMEOUT = 4000L
        private const val MESSAGE_TEXT_SIZE_IN_DIP = 15f
        private val TAG = SuggestionStripView::class.java.simpleName
    }
}

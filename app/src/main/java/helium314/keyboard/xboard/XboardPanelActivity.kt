// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.emoji.EmojiSearchActivity
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SettingsActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

/**
 * GIF search and translation panels. Like [EmojiSearchActivity], this is shown in a gap between keyboard and host app,
 * so the text field in the panel can be used with this keyboard. The result is sent to the keyboard when closing.
 */
class XboardPanelActivity : ComponentActivity() {
    private val colors = Settings.getValues().mColors
    private val background = Color(colors.get(ColorType.MAIN_BACKGROUND))
    private val fieldBackground = Color(colors.get(ColorType.EMOJI_SEARCH_BACKGROUND))
    private val textColor = Color(colors.get(ColorType.EMOJI_KEY_TEXT))
    private val hintColor = textColor.copy(alpha = 0.6f)
    private val accent = Color(colors.get(ColorType.ACTION_KEY_BACKGROUND))
    private val onAccent = if (accent.red * 0.3f + accent.green * 0.59f + accent.blue * 0.11f > 0.6f) Color.Black else Color.White

    private var screenHeight = 0
    private var entered = false
    private var imeOpened = false
    private var imeVisible = false
    private var imeClosed = false
    private var resultText: String? = null
    private var resultGif: String? = null

    private val closer = Runnable {
        if (!imeVisible) {
            imeClosed = true
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updateScreenHeight()
        KeyboardSwitcher.getInstance().resetKeyboardStateToAlphabet()
        enableEdgeToEdge()
        val isGif = intent.getStringExtra(MODE_KEY) == MODE_GIF
        // translated text may be private, keep it out of screenshots and the recent apps list
        if (!isGif) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        val initialText = intent.getStringExtra(TEXT_KEY).orEmpty()
        setContent {
            LocalContext.current.setTheme(KeyboardTheme.getKeyboardTheme(this).mStyleId)
            Surface(modifier = Modifier.fillMaxSize(), color = Color(0x80000000)) {
                var heightPx by remember { mutableIntStateOf(0) }
                val heightDp = with(LocalDensity.current) { heightPx.toDp() }
                Column(
                    modifier = Modifier.fillMaxSize().clickable { finish() }
                        .windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets(bottom = heightDp))),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().background(background).clickable(false) { }
                            .onGloballyPositioned {
                                heightPx = it.size.height
                                onPanelMoved(it.localToScreen(Offset(0f, it.size.height.toFloat())).y.toInt())
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isGif) GifPanel(heightPx) else TranslatePanel(heightPx, initialText)
                    }
                }
            }
        }
    }

    private fun onPanelMoved(bottom: Int) {
        imeVisible = bottom < screenHeight - 100
        val handler = Handler(mainLooper)
        if (imeOpened && !imeVisible) handler.postDelayed(closer, 200)
        if (imeOpened && !isAlphaKeyboard()) {
            finish()
            return
        }
        if (imeVisible && entered && isAlphaKeyboard()) {
            imeOpened = true
            handler.removeCallbacks(closer)
        }
    }

    private fun isAlphaKeyboard() = KeyboardSwitcher.getInstance().keyboardSwitchState !in
        setOf(KeyboardSwitcher.KeyboardSwitchState.EMOJI, KeyboardSwitcher.KeyboardSwitchState.CLIPBOARD)

    override fun onEnterAnimationComplete() {
        entered = true
        if (imeVisible) imeOpened = true
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateScreenHeight()
        imeVisible = false
        imeOpened = false
    }

    private fun updateScreenHeight() {
        @Suppress("DEPRECATION")
        screenHeight = windowManager.defaultDisplay.height
    }

    override fun onStop() {
        sendBroadcast(Intent(DONE_ACTION).setPackage(packageName)
            .putExtra(IME_CLOSED_KEY, imeClosed)
            .putExtra(TEXT_KEY, resultText)
            .putExtra(GIF_KEY, resultGif))
        resultText = null
        resultGif = null
        super.onStop()
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    @Composable
    private fun GifPanel(heightPx: Int) {
        val prefs = prefs()
        val scope = rememberCoroutineScope()
        val key = remember { OnlinePrefs.klipyKey(prefs) }
        var enabled by remember { mutableStateOf(prefs.getBoolean(OnlinePrefs.GIF_ENABLED, false)) }
        var query by remember { mutableStateOf(TextFieldValue()) }
        var gifs by remember { mutableStateOf<List<Gif>?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        var sending by remember { mutableStateOf(false) }

        Header(stringResource(R.string.gif), stringResource(R.string.xboard_powered_by_klipy))
        Content {
            when {
                !enabled -> Notice(stringResource(R.string.xboard_gif_consent), stringResource(R.string.xboard_enable)) {
                    prefs.edit { putBoolean(OnlinePrefs.GIF_ENABLED, true) }
                    enabled = true
                }
                key.isEmpty() -> Notice(stringResource(R.string.xboard_gif_no_key), stringResource(R.string.settings)) { openSettings() }
                error != null -> Notice(error!!)
                gifs == null || sending -> CircularProgressIndicator(color = accent)
                gifs!!.isEmpty() -> Notice(stringResource(R.string.xboard_no_results))
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(gifs!!) { gif ->
                        GifPreview(gif) {
                            if (sending) return@GifPreview
                            sending = true
                            scope.launch {
                                try {
                                    resultGif = withContext(Dispatchers.IO) { GifService.download(this@XboardPanelActivity, gif) }.name
                                    finish()
                                } catch (e: Exception) {
                                    if (e is CancellationException) throw e
                                    error = errorText(e)
                                    sending = false
                                }
                            }
                        }
                    }
                }
            }
        }
        PanelTextField(query, { query = it }, stringResource(R.string.xboard_search_klipy), ImeAction.Search, heightPx) { }

        // nothing is requested before the user enabled the feature
        LaunchedEffect(enabled, query.text) {
            if (!enabled || key.isEmpty()) return@LaunchedEffect
            if (query.text.isNotEmpty()) delay(400) // wait until the user stops typing
            gifs = null
            error = null
            try {
                gifs = withContext(Dispatchers.IO) { GifService.search(key, query.text) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = errorText(e)
            }
        }
    }

    @Composable
    private fun GifPreview(gif: Gif, onClick: () -> Unit) {
        val drawable by produceState<Drawable?>(null, gif) {
            value = withContext(Dispatchers.IO) {
                try {
                    decode(this@XboardPanelActivity, GifService.loadPreview(gif))
                } catch (e: Exception) {
                    Log.w(TAG, "could not load preview: ${e.javaClass.simpleName}")
                    null
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(12.dp)).background(fieldBackground).clickable(onClick = onClick)) {
            AndroidView(
                factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
                modifier = Modifier.fillMaxSize(),
                update = {
                    it.contentDescription = gif.title
                    it.setImageDrawable(drawable)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                        (drawable as? AnimatedImageDrawable)?.start()
                }
            )
        }
    }

    @Composable
    private fun TranslatePanel(heightPx: Int, initialText: String) {
        val prefs = prefs()
        val scope = rememberCoroutineScope()
        var enabled by remember { mutableStateOf(prefs.getBoolean(OnlinePrefs.TRANSLATE_ENABLED, false)) }
        var target by remember {
            mutableStateOf(prefs.getString(OnlinePrefs.TRANSLATE_TARGET, OnlinePrefs.DEFAULT_TRANSLATE_TARGET)!!)
        }
        var text by remember { mutableStateOf(TextFieldValue(initialText, TextRange(initialText.length))) }
        var result by remember { mutableStateOf<String?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        var loading by remember { mutableStateOf(false) }

        // text is only sent when the user asks for it, not while typing
        fun translate() {
            if (!enabled || loading || text.text.isBlank()) return
            loading = true
            error = null
            result = null
            val source = text.text
            val language = target
            scope.launch {
                try {
                    result = withContext(Dispatchers.IO) {
                        TranslateService.translate(OnlinePrefs.translateUrl(prefs),
                            prefs.getString(OnlinePrefs.TRANSLATE_KEY, "").orEmpty(), source, language)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    error = errorText(e)
                } finally {
                    loading = false
                }
            }
        }

        Header(stringResource(R.string.translate), OnlinePrefs.translateUrl(prefs).removePrefix("https://"))
        if (enabled) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LANGUAGES.forEach { (code, name) ->
                    Pill(name, code == target) {
                        target = code
                        result = null
                        prefs.edit { putString(OnlinePrefs.TRANSLATE_TARGET, code) }
                    }
                }
            }
        }
        Content(if (enabled) 110 else 150) {
            when {
                !enabled -> Notice(stringResource(R.string.xboard_translate_consent, OnlinePrefs.translateUrl(prefs)), stringResource(R.string.xboard_enable)) {
                    prefs.edit { putBoolean(OnlinePrefs.TRANSLATE_ENABLED, true) }
                    enabled = true
                }
                error != null -> Notice(error!!, stringResource(R.string.settings)) { openSettings() }
                loading -> CircularProgressIndicator(color = accent)
                result != null -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(result!!, color = textColor, fontSize = 17.sp,
                        modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Pill(stringResource(R.string.xboard_insert), true) {
                            resultText = result
                            finish()
                        }
                    }
                }
                else -> Pill(stringResource(R.string.translate), text.text.isNotBlank()) { translate() }
            }
        }
        PanelTextField(text, {
            if (it.text != text.text) result = null
            text = it
        }, stringResource(R.string.xboard_translate_hint), ImeAction.Done, heightPx) { translate() }
    }

    @Composable
    private fun Header(title: String, info: String) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { finish() }, modifier = Modifier.size(36.dp)) {
                Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.spoken_description_action_previous), tint = textColor)
            }
            Text(title, color = textColor, fontSize = 18.sp, modifier = Modifier.weight(1f).padding(start = 4.dp))
            Text(info, color = hintColor, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(end = 4.dp))
        }
    }

    /** fixed height, so the panel (and thus the keyboard) does not jump when the content changes */
    @Composable
    private fun Content(portraitHeight: Int = 200, content: @Composable () -> Unit) {
        val height = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 100 else portraitHeight
        Box(Modifier.fillMaxWidth().height(height.dp), contentAlignment = Alignment.Center) { content() }
    }

    @Composable
    private fun Notice(text: String, button: String? = null, onClick: () -> Unit = { }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text, color = textColor, fontSize = 14.sp)
            if (button != null) Pill(button, true, onClick)
        }
    }

    @Composable
    private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
        Text(text, color = if (selected) onAccent else textColor, fontSize = 14.sp, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) accent else fieldBackground)
                .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp))
    }

    @Composable
    private fun PanelTextField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, hint: String, action: ImeAction,
                               heightPx: Int, onAction: () -> Unit) {
        val focusRequester = remember { FocusRequester() }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = textColor, fontSize = 16.sp),
            cursorBrush = SolidColor(accent),
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            keyboardOptions = KeyboardOptions(imeAction = action, platformImeOptions = PlatformImeOptions(
                EmojiSearchActivity.encodePrivateImeOptions(EmojiSearchActivity.PrivateImeOptions(heightPx)))),
            keyboardActions = KeyboardActions { onAction() },
            decorationBox = { field ->
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(fieldBackground)
                    .padding(horizontal = 16.dp, vertical = 10.dp)) {
                    if (value.text.isEmpty()) Text(hint, color = hintColor, fontSize = 16.sp, maxLines = 1)
                    field()
                }
            }
        )
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
    }

    private fun errorText(e: Exception): String {
        Log.w(TAG, "online request failed: ${e.javaClass.simpleName}") // no details, urls contain the API key
        return when ((e as? HttpException)?.code) {
            400, 401, 403 -> getString(R.string.xboard_error_key)
            429 -> getString(R.string.xboard_error_limit)
            else -> getString(R.string.xboard_error_connection)
        }
    }

    companion object {
        private const val TAG = "XboardPanel"
        const val DONE_ACTION = "XBOARD_PANEL_DONE"
        const val IME_CLOSED_KEY = "IME_CLOSED"
        const val MODE_KEY = "MODE"
        const val MODE_GIF = "gif"
        const val MODE_TRANSLATE = "translate"
        const val TEXT_KEY = "TEXT"
        const val GIF_KEY = "GIF"

        private val LANGUAGES = listOf("en" to "English", "id" to "Indonesia", "ar" to "العربية", "zh" to "中文", "ja" to "日本語",
            "ko" to "한국어", "ms" to "Melayu", "nl" to "Nederlands", "fr" to "Français", "de" to "Deutsch", "es" to "Español")

        @JvmStatic
        fun launch(context: Context, mode: String, text: String?) {
            if (Settings.getValues().mInputAttributes.mIsPasswordField) {
                Toast.makeText(context, R.string.xboard_blocked_in_password, Toast.LENGTH_SHORT).show()
                return
            }
            context.startActivity(Intent(context, XboardPanelActivity::class.java)
                .putExtra(MODE_KEY, mode).putExtra(TEXT_KEY, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK))
        }

        private fun decode(context: Context, bytes: ByteArray): Drawable? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
            else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { BitmapDrawable(context.resources, it) }
    }
}

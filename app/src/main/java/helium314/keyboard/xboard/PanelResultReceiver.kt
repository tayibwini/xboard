// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

import android.content.BroadcastReceiver
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import java.io.File

/** Puts the result of [XboardPanelActivity] into the text field of the host app. */
class PanelResultReceiver(private val latinIME: LatinIME) : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != XboardPanelActivity.DONE_ACTION) return
        if (intent.getBooleanExtra(XboardPanelActivity.IME_CLOSED_KEY, false)) {
            latinIME.requestHideSelf(0)
            return
        }
        val text = intent.getStringExtra(XboardPanelActivity.TEXT_KEY)
        val gif = intent.getStringExtra(XboardPanelActivity.GIF_KEY)
        if (text != null || gif != null) deliver(text, gif, 10)
    }

    private fun deliver(text: String?, gif: String?, tries: Int) {
        if (latinIME.isEmojiSearch || latinIME.currentInputEditorInfo == null) {
            // keyboard is still connected to the panel, wait for the host app
            if (tries > 0) latinIME.mHandler.postDelayed({ deliver(text, gif, tries - 1) }, 100)
            return
        }
        if (text != null) latinIME.onTextInput(text)
        if (gif != null) sendGif(gif)
    }

    private fun sendGif(name: String) {
        val description = ClipDescription("GIF", arrayOf("image/gif"))
        val accepted = EditorInfoCompat.getContentMimeTypes(latinIME.currentInputEditorInfo)
        if (accepted.none { description.hasMimeType(it) }) {
            Toast.makeText(latinIME, R.string.xboard_gif_not_supported, Toast.LENGTH_LONG).show()
            return
        }
        val uri = FileProvider.getUriForFile(latinIME, latinIME.getString(R.string.clipboard_provider_authority),
            File(File(latinIME.cacheDir, "gif"), name))
        latinIME.mKeyboardActionListener.onContent(InputContentInfoCompat(uri, description, null))
    }
}

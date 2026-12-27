// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import helium314.keyboard.latin.R

/**
 * Opens Google Password Manager. The keyboard never gets access to the saved passwords, filling them in is done
 * by the autofill service using inline suggestions, see LatinIME.onInlineSuggestionsResponse.
 */
object PasswordManager {
    private const val URL = "https://passwords.google.com"

    @JvmStatic
    fun open(context: Context) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, URL.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.xboard_no_browser, Toast.LENGTH_SHORT).show()
        }
    }
}

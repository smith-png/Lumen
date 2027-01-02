package com.example.share

import android.content.ClipData
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat

/** "Share with Lumen" in other apps' share sheets: picks the files and opens the Share page. */
class ShareReceiveActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = when (intent.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }.filter {
            // Only other apps' content: never file paths or Lumen's own private files.
            it.scheme == ContentResolver.SCHEME_CONTENT && it.authority?.startsWith(packageName) != true
        }

        when {
            !ShareActivity.supported -> toast("Sharing needs Android 10 or newer")
            uris.isEmpty() -> toast("Nothing here Lumen can send")
            ShareState.session.active -> toast("Finish the current transfer first")
            else -> {
                ShareActivity.prepare(this, uris)
                // Pass the read permission on, or it ends when this screen closes.
                val clip = ClipData.newRawUri(null, uris.first())
                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                startActivity(
                    Intent(this, com.example.MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        .putExtra("module", "SHARE")
                        .apply { clipData = clip },
                )
            }
        }
        finish()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}

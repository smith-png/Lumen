package com.example.share

import com.example.ui.components.LumenPage
import com.example.ui.screens.HomeModule
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.ui.theme.LumenTheme

class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < 29) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            LumenTheme {
                LumenPage(HomeModule.SHARE) { Surface(Modifier.fillMaxSize()) { ShareScreen(onBack = ::finish) } }
            }
        }
    }

    override fun onDestroy() {
        // Leaving while the code is still up removes the group. A transfer carries on.
        val phase = ShareState.session.phase
        if (Build.VERSION.SDK_INT >= 29 && isFinishing && (phase == Phase.STARTING || phase == Phase.SHOWING_CODE)) {
            ShareService.cancel(this)
        }
        super.onDestroy()
    }

    companion object {
        val supported get() = Build.VERSION.SDK_INT >= 29

        /** Opens the Share page, optionally with files already picked. */
        fun open(context: Context, uris: List<Uri> = emptyList()) {
            prepare(context, uris)
            context.startActivity(Intent(context, ShareActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        /** Starts a fresh session with these files already picked. */
        fun prepare(context: Context, uris: List<Uri>) {
            if (uris.isNotEmpty() && !ShareState.session.active) {
                ShareState.session = Session()
                ShareState.picked = emptyList()
                ShareState.add(context, uris)
            }
        }
    }
}

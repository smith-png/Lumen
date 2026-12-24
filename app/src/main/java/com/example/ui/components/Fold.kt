package com.example.ui.components

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

/** The fold or hinge crossing this window, or null. */
@Composable
fun rememberFold(): FoldingFeature? {
    val activity = LocalContext.current as? Activity
    val fold by produceState<FoldingFeature?>(null, activity) {
        if (activity != null) {
            WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
                value = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
            }
        }
    }
    return fold
}

/** A vertical hinge that divides the window into two usable halves. */
val FoldingFeature?.splitsColumns: Boolean
    get() = this != null && isSeparating && orientation == FoldingFeature.Orientation.VERTICAL

/** Half open with a horizontal hinge, standing on a table. */
val FoldingFeature?.isTabletop: Boolean
    get() = this != null && state == FoldingFeature.State.HALF_OPENED &&
        orientation == FoldingFeature.Orientation.HORIZONTAL

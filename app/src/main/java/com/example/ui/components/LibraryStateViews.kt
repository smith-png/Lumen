package com.example.ui.components

import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.imePadding
import com.example.share.ShareName
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import android.os.Environment
import android.os.Build
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.border
import com.example.ui.icons.Ph
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.LibraryTab
import com.example.model.PermissionStatus
import com.example.ui.theme.LumenCharcoal

@Composable
fun PermissionGateScreen(
    permissionStatus: PermissionStatus,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    extra: List<com.example.ui.screens.Access> = emptyList(),
    canSkip: Boolean = false,
) {
    val haptics = rememberLumenHaptics()
    val context = LocalContext.current
    val media = permissionStatus == PermissionStatus.GRANTED || permissionStatus == PermissionStatus.PARTIAL
    val denied = permissionStatus == PermissionStatus.DENIED_PERMANENTLY
    fun manages() = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()
    var files by remember { mutableStateOf(manages()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { files = manages() }
    val seen = remember { context.getSharedPreferences("lumen_onboarding", android.content.Context.MODE_PRIVATE) }
    var askName by remember {
        mutableStateOf(!seen.getBoolean("named", false) && ShareName.saved(context).isBlank())
    }
    if (askName) {
        NameStep(modifier) { name ->
            if (name.isNotBlank()) ShareName.set(context, name.trim())
            seen.edit().putBoolean("named", true).apply()
            askName = false
        }
        return
    }

    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            LumenLogoLockup(emblemHeight = 32.dp, contentDescription = stringResource(R.string.cd_lumen_logo))
            Spacer(Modifier.height(32.dp))
            val name = ShareName.saved(context).trim()
            if (name.isNotEmpty()) {
                Text("Hi $name", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(16.dp))
            }
            AccessRow(
                "Media", if (denied) "Turn on in Settings" else "Required", media,
                if (denied) "Settings" else "Allow", "grant_media_access_button",
            ) {
                haptics.click()
                if (denied) onOpenSettings() else onRequestPermission()
            }
            if (Build.VERSION.SDK_INT >= 30) {
                Spacer(Modifier.height(10.dp))
                AccessRow("Manage files", "Optional: delete and rename", files, "Allow", "manage_files_button") {
                    haptics.click()
                    openManageFiles(context)
                }
            }
            extra.forEach { access ->
                Spacer(Modifier.height(10.dp))
                AccessRow(access.title, access.why, false, "Allow", "access_row") {
                    haptics.click()
                    access.fix()
                }
            }
            Spacer(Modifier.height(28.dp))
            PillAction(
                "Continue", onContinue, Modifier.fillMaxWidth(), primary = true, enabled = media || canSkip,
            )
        }
    }
}

/** Asks what to call the user. An empty result means they skipped. */
@Composable
private fun NameStep(modifier: Modifier, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            LumenLogoLockup(emblemHeight = 32.dp, contentDescription = stringResource(R.string.cd_lumen_logo))
            Spacer(Modifier.height(32.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text("What should we call you?") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            PillAction("Continue", { onDone(name) }, Modifier.fillMaxWidth(), primary = true, enabled = name.isNotBlank())
            TextButton({ onDone("") }) { Text("Skip") }
        }
    }
}

@Composable
private fun AccessRow(title: String, detail: String, done: Boolean, action: String, tag: String, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (done) Icon(Ph.CheckCircleFill, "Allowed", tint = MaterialTheme.colorScheme.primary)
            else PillAction(action, onClick, Modifier.testTag(tag), primary = true)
        }
    }
}

@Composable
fun PartialAccessBanner(
    onAllowAllClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberLumenHaptics()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.partial_access_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            PillAction(
                stringResource(R.string.action_allow_full_access),
                {
                    haptics.tick()
                    onAllowAllClick()
                },
                Modifier.testTag("allow_full_access_button"),
            )
        }
    }
}

@Composable
fun LibraryLoadingState(
    isTablet: Boolean,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "loading_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.4.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = stringResource(R.string.loading_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.loading_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = if (isTablet) 216.dp else 164.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count = if (isTablet) 12 else 8) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = pulseAlpha)),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = pulseAlpha)),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = pulseAlpha)),
                    )
                }
            }
        }
    }
}

@Composable
fun LibraryEmptyState(
    tab: LibraryTab,
    isSearchEmpty: Boolean,
    isFolderDetail: Boolean,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberLumenHaptics()
    val icon: ImageVector
    val titleRes: Int
    val subtitleRes: Int
    val actionLabelRes: Int

    when {
        isSearchEmpty -> {
            icon = Ph.MagnifyingGlassMinus
            titleRes = R.string.empty_search_title
            subtitleRes = R.string.empty_search_subtitle
            actionLabelRes = R.string.action_clear_search
        }
        isFolderDetail -> {
            icon = Ph.FolderOpen
            titleRes = R.string.empty_folder_detail_title
            subtitleRes = R.string.empty_folder_detail_subtitle
            actionLabelRes = R.string.action_rescan
        }
        tab == LibraryTab.VIDEOS -> {
            icon = Ph.FilmStrip
            titleRes = R.string.empty_videos_title
            subtitleRes = R.string.empty_videos_subtitle
            actionLabelRes = R.string.action_rescan
        }
        tab == LibraryTab.MUSIC -> {
            icon = Ph.MusicNote
            titleRes = R.string.empty_music_title
            subtitleRes = R.string.empty_music_subtitle
            actionLabelRes = R.string.action_rescan
        }
        else -> {
            icon = Ph.FolderOpen
            titleRes = R.string.empty_folders_title
            subtitleRes = R.string.empty_folders_subtitle
            actionLabelRes = R.string.action_rescan
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                modifier = Modifier.size(68.dp),
                shape = RoundedCornerShape(24.dp),
                color = coverTint(),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(subtitleRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(24.dp))

            PillAction(
                stringResource(actionLabelRes),
                {
                    haptics.tick()
                    onActionClick()
                },
                Modifier.testTag("empty_state_action_button"),
                icon = if (isSearchEmpty) Ph.MagnifyingGlassMinus else Ph.ArrowsClockwise,
            )
        }
    }
}

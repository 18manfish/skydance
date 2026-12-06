package org.skydance.wallpaper

import android.animation.ValueAnimator
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.skydance.wallpaper.sky.Skies
import org.skydance.wallpaper.sky.SkyImage

class SettingsActivity : ComponentActivity() {

    private lateinit var settings: SkySettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SkySettings(this)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsScreen()
                }
            }
        }
    }

    @Composable
    private fun SettingsScreen() {
        var mode by remember { mutableStateOf(settings.mode) }
        var moving by remember { mutableStateOf(settings.movingSwirls) }
        var sky by remember { mutableStateOf(settings.fixedSky) }
        var grain by remember { mutableStateOf(settings.grain) }

        fun changed() {
            if (settings.mode == Mode.PICTURE) PictureWorker.refresh(this@SettingsActivity)
        }

        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)

            Preview(sky = sky, grain = grain)

            Text(stringResource(R.string.mode), style = MaterialTheme.typography.titleMedium)
            ChoiceRow(stringResource(R.string.mode_live), mode == Mode.LIVE) {
                mode = Mode.LIVE
                settings.mode = Mode.LIVE
                PictureWorker.apply(this@SettingsActivity, Mode.LIVE)
            }
            ChoiceRow(stringResource(R.string.mode_picture), mode == Mode.PICTURE) {
                mode = Mode.PICTURE
                settings.mode = Mode.PICTURE
                PictureWorker.apply(this@SettingsActivity, Mode.PICTURE)
            }
            if (mode == Mode.PICTURE) {
                Text(stringResource(R.string.mode_picture_hint), style = MaterialTheme.typography.bodySmall)
            }

            SwitchRow(stringResource(R.string.moving_swirls), moving, enabled = mode == Mode.LIVE) {
                moving = it
                settings.movingSwirls = it
            }
            if (mode == Mode.LIVE && moving && motionBlocked()) {
                Text(stringResource(R.string.motion_blocked), style = MaterialTheme.typography.bodySmall)
            }

            SkyChooser(sky) {
                sky = it
                settings.fixedSky = it
                changed()
            }

            SwitchRow(stringResource(R.string.grain), grain) {
                grain = it
                settings.grain = it
                changed()
            }

            Spacer(Modifier.padding(4.dp))
            Button(onClick = ::openLiveWallpaperPicker, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.set_live_wallpaper))
            }
        }
    }

    @Composable
    private fun Preview(sky: Int, grain: Boolean) {
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)
        val previewW = 360
        val previewH = (previewW.toLong() * screenH / screenW).toInt()
        var bitmap by remember { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(sky, grain) {
            while (true) {
                val pixels = withContext(Dispatchers.Default) {
                    SkyImage.render(
                        width = previewW,
                        height = previewH,
                        // Scale the blur with the preview so it looks like the screen.
                        density = metrics.density.toDouble() * previewW / screenW,
                        colours = settings.colours(System.currentTimeMillis()),
                        swirlTimeMillis = 0L,
                        grain = grain,
                    )
                }
                bitmap = Bitmap.createBitmap(pixels, previewW, previewH, Bitmap.Config.ARGB_8888)
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val b = bitmap
            if (b != null) {
                Image(
                    bitmap = b.asImageBitmap(),
                    contentDescription = stringResource(R.string.preview),
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .width(180.dp)
                        .aspectRatio(previewW.toFloat() / previewH)
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
        }
    }

    @Composable
    private fun SkyChooser(selected: Int, onSelect: (Int) -> Unit) {
        var open by remember { mutableStateOf(false) }
        val follow = stringResource(R.string.sky_follow)
        val label = if (selected < 0) follow else Skies.all[selected].name
        Column {
            Text(stringResource(R.string.sky), style = MaterialTheme.typography.titleMedium)
            Box {
                OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    DropdownMenuItem(text = { Text(follow) }, onClick = { open = false; onSelect(-1) })
                    Skies.all.forEachIndexed { i, s ->
                        DropdownMenuItem(
                            text = { Text("${s.name}  (${s.time})") },
                            onClick = { open = false; onSelect(i) },
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun ChoiceRow(text: String, selected: Boolean, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Text(text, Modifier.padding(start = 12.dp))
        }
    }

    @Composable
    private fun SwitchRow(text: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }

    private fun motionBlocked(): Boolean =
        getSystemService(PowerManager::class.java)?.isPowerSaveMode == true || !ValueAnimator.areAnimatorsEnabled()

    private fun openLiveWallpaperPicker() {
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, SkyWallpaperService::class.java))
        try {
            startActivity(direct)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            } catch (_: ActivityNotFoundException) {
                // Nothing on this system can set a live wallpaper; the
                // "Changing picture" mode still works.
            }
        }
    }
}

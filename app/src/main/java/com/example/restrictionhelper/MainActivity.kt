package com.example.restrictionhelper

import android.app.Activity
import android.app.WallpaperManager
import android.app.admin.DevicePolicyManager
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.UserManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val ctx = LocalContext.current
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) { HelperScreen() }
            }
        }
    }
}

private const val ADB_COMMAND =
    "adb shell dpm set-device-owner com.example.restrictionhelper/.AdminReceiver"

// Restrictions behind the three things you asked about.
private val WALLPAPER_KEYS = listOf(UserManager.DISALLOW_SET_WALLPAPER)
private val VOLUME_KEYS = listOf(UserManager.DISALLOW_ADJUST_VOLUME, UserManager.DISALLOW_UNMUTE_DEVICE)

@Composable
fun HelperScreen() {
    val context = LocalContext.current
    val dpm = remember { context.getSystemService(DevicePolicyManager::class.java) }
    val um = remember { context.getSystemService(UserManager::class.java) }
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val admin = remember { ComponentName(context, AdminReceiver::class.java) }

    var tick by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    val isOwner = remember(tick) {
        dpm.isDeviceOwnerApp(context.packageName) || dpm.isProfileOwnerApp(context.packageName)
    }
    val active: List<String> = remember(tick) {
        val b = um.userRestrictions
        b.keySet().filter { b.getBoolean(it) }.sorted()
    }

    val managed = remember(tick) { dpm.isDeviceManaged }
    val otherAdmins: List<String> = remember(tick) {
        (dpm.activeAdmins ?: emptyList()).map { it.packageName }.filter { it != context.packageName }
    }

    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            message = try {
                context.contentResolver.openInputStream(uri)?.use {
                    WallpaperManager.getInstance(context).setStream(it)
                }
                "Wallpaper changed."
            } catch (e: Exception) {
                "Wallpaper change refused: ${e.message ?: "blocked by a restriction"}"
            }
        }
    }

    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) {
                if (Settings.System.canWrite(context)) {
                    message = try {
                        RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
                        "Ringtone changed."
                    } catch (e: Exception) {
                        "Ringtone change refused: ${e.message ?: "blocked by a restriction"}"
                    }
                } else {
                    message = "Allow \"Modify system settings\" for this app on the next screen, then pick the ringtone again."
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                    )
                }
            }
        }
    }

    fun setAllowed(keys: List<String>, allowed: Boolean) {
        try {
            keys.forEach {
                if (allowed) dpm.clearUserRestriction(admin, it) else dpm.addUserRestriction(admin, it)
            }
            message = null
        } catch (e: SecurityException) {
            message = "Not allowed: this app is not the device/profile owner yet."
        }
        tick++
    }

    fun launch(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            message = "Couldn't open that screen on this device."
        } catch (e: SecurityException) {
            message = "That screen is blocked by a restriction."
        }
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 720.dp) // keeps the layout tidy on a tablet
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Restriction Helper", style = MaterialTheme.typography.headlineMedium)

            // --- Status ---
            SectionCard("Status") {
                Text(
                    if (isOwner) "This app is the admin (device/profile owner). It can change restrictions."
                    else "This app is NOT the admin yet, so it can only show restrictions, not change them."
                )
                if (!isOwner) {
                    Text(
                        "One-time setup from a computer with USB debugging on:",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(ADB_COMMAND, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "Device managed by an admin app: ${if (managed) "yes" else "no"}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (otherAdmins.isNotEmpty()) {
                    Text(
                        "Other active admin apps: ${otherAdmins.joinToString()}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (managed && !isOwner) {
                    Text(
                        "Another app is the device owner, so it set the restrictions. Only that app can " +
                            "remove them (open it and clear wallpaper / volume), or it must be removed as " +
                            "owner first.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
                message?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary)
                }
            }

            // --- The three things ---
            SectionCard("Quick switches (on = allowed)") {
                SwitchRow(
                    "Change wallpaper",
                    allowed = WALLPAPER_KEYS.none { it in active },
                    enabled = isOwner
                ) { setAllowed(WALLPAPER_KEYS, it) }
                SwitchRow(
                    "Change volume / unmute (ringer and media)",
                    allowed = VOLUME_KEYS.none { it in active },
                    enabled = isOwner
                ) { setAllowed(VOLUME_KEYS, it) }
                Text(
                    "Android has no separate \"ringtone\" restriction. If you still can't change the ringtone " +
                        "after this, it is blocked some other way (for example the Settings app is hidden " +
                        "or suspended by your admin app).",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // --- Tools ---
            SectionCard("Do it from here") {
                VolumeSlider("Ringer volume", AudioManager.STREAM_RING, audio, tick) { message = it }
                VolumeSlider("Media volume", AudioManager.STREAM_MUSIC, audio, tick) { message = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { wallpaperPicker.launch("image/*") }) { Text("Pick wallpaper") }
                    Button(onClick = {
                        ringtonePicker.launch(
                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            }
                        )
                    }) { Text("Pick ringtone") }
                }
                Button(onClick = { launch(Intent(Settings.ACTION_SOUND_SETTINGS)) }) {
                    Text("Open sound settings")
                }
            }

            // --- Everything active ---
            SectionCard("All active restrictions (${active.size})") {
                if (active.isEmpty()) {
                    Text("None.")
                } else {
                    active.forEach { key ->
                        SwitchRow(key, allowed = false, enabled = isOwner, offLabel = "blocked") {
                            setAllowed(listOf(key), true)
                        }
                    }
                    Text(
                        "Only restrictions set by this app can be removed here. If another admin app " +
                            "set a restriction, it has to be removed from that app.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    allowed: Boolean,
    enabled: Boolean,
    offLabel: String = "blocked",
    onChange: (Boolean) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label)
            Text(
                if (allowed) "allowed" else offLabel,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Switch(checked = allowed, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun VolumeSlider(
    label: String,
    stream: Int,
    audio: AudioManager,
    refreshKey: Int,
    onError: (String) -> Unit
) {
    val max = audio.getStreamMaxVolume(stream)
    var value by remember(refreshKey) { mutableFloatStateOf(audio.getStreamVolume(stream).toFloat()) }
    Column {
        Text("$label: ${value.toInt()} / $max")
        Slider(
            value = value,
            onValueChange = {
                value = it
                try {
                    audio.setStreamVolume(stream, it.toInt(), 0)
                } catch (e: SecurityException) {
                    onError("Volume change refused (blocked by a restriction or Do Not Disturb).")
                }
            },
            valueRange = 0f..max.toFloat(),
            steps = (max - 1).coerceAtLeast(0)
        )
    }
}

package com.cuteeyes.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuteeyes.app.BambuWatcher
import com.cuteeyes.app.IconSwitcher
import com.cuteeyes.app.Iris
import com.cuteeyes.app.IrisNotificationListener
import com.cuteeyes.app.Updater
import kotlinx.coroutines.delay
import kotlin.math.sin

internal fun ignoringBatteryOptimizations(ctx: Context): Boolean =
    ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

/**
 * Settings: a short list of sections; each opens its own page.
 * The path ("hub/personalize/clock") is the back stack.
 */
@Composable
fun SettingsScreen() {
    var path by rememberSaveable { mutableStateOf("hub") }
    val set by Iris.settings.collectAsState()
    val page = path.substringAfterLast('/')
    fun open(p: String) {
        path = "$path/$p"
    }
    fun back() {
        path = if (path.contains('/')) path.substringBeforeLast('/') else "hub"
    }
    BackHandler(enabled = page != "hub") { back() }

    AnimatedContent(
        targetState = page,
        transitionSpec = {
            val forward = initialState == "hub" || targetState != "hub" && path.endsWith(targetState)
            (slideInHorizontally(tween(220)) { w -> if (forward) w / 5 else -w / 5 } + fadeIn(tween(220))) togetherWith fadeOut(tween(120))
        },
        label = "settings",
    ) { p ->
        when (p) {
            "hub" -> Hub(::open)
            "personalize" -> PersonalizePage(::open, ::back)
            "theme" -> ThemePage(::back)
            "greeting" -> PageList("Greeting & location", ::back) {
                item { GreetingCard() }
                item { LocationCard() }
            }
            "media" -> PageList("Photo & GIF", ::back, "Your own picture or animation on IRIS. A video works too: the app turns it into an animation.") {
                item { PhotoCard(set) }
            }
            "eyes" -> PageBox("Eye expressions", ::back) { EyesScreen() }
            "clock" -> PageList("Clock styles", ::back) { item { ClockStyleCard(set) } }
            "aod" -> PageList("Always-on display", ::back) { item { AlwaysOnCard(set) } }
            "wifi" -> PageBox("Wi-Fi", ::back) { WifiScreen() }
            "notifications" -> NotificationsPage(::back)
            "bambu" -> PageList("Bambu monitor", ::back) { item { BambuCard() } }
            "screen" -> ScreenPage(::back)
            "motion" -> MotionPage(::back)
            "music" -> PageList("Music", ::back) { item { MusicHero() }; item { MusicCard() } }
            "tour" -> TourScreen(onOpen = { open(it) }, onClose = ::back)
            "about" -> AboutPage(::open, ::back)
            "permissions" -> PermissionsPage(::back)
            "developer" -> PageBox("Developer", ::back) { DevScreen() }
            else -> Hub(::open)
        }
    }
}

// ====================================================================== page frames

@Composable
private fun PageHeader(title: String, onBack: () -> Unit, subtitle: String? = null) {
    val th = LocalAppTheme.current
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(th.card).clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) { Text("‹", fontSize = 26.sp, color = th.text) }
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall)
        }
        if (subtitle != null) Text(subtitle, color = th.dim, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

/** A page made of cards. */
@Composable
internal fun PageList(title: String, onBack: () -> Unit, subtitle: String? = null, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeader(title, onBack, subtitle) }
        content()
    }
}

/** A page whose content scrolls by itself (Wi-Fi, eyes, developer). */
@Composable
internal fun PageBox(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) { PageHeader(title, onBack) }
        Box(Modifier.weight(1f)) { content() }
    }
}

/** One row of the hub: tinted icon, title, live subtitle, chevron. */
@Composable
private fun NavRow(emoji: String, tint: Color, title: String, sub: String, badge: String? = null, onClick: () -> Unit) {
    val th = LocalAppTheme.current
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 20.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(sub, color = th.dim, fontSize = 12.sp, maxLines = 1)
        }
        if (badge != null) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(th.accent).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(badge, color = th.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
        }
        Text("›", color = th.dim, fontSize = 22.sp)
    }
}

@Composable
private fun NavGroup(title: String, rows: @Composable () -> Unit) {
    val th = LocalAppTheme.current
    Column {
        SectionTitle(title)
        Spacer(Modifier.height(6.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(th.radius)).background(th.card)) { rows() }
    }
}

// ====================================================================== the hub

@Composable
private fun Hub(open: (String) -> Unit) {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    val s by Iris.status.collectAsState()
    val set by Iris.settings.collectAsState()
    val printers by BambuWatcher.printers.collectAsState()
    val fwLatest by Updater.fwLatest.collectAsState()
    val appLatest by Updater.appLatest.collectAsState()
    var notifAccess by remember { mutableStateOf(IrisNotificationListener.isEnabled(ctx)) }
    LaunchedEffect(Unit) {
        while (true) {
            notifAccess = IrisNotificationListener.isEnabled(ctx)
            delay(2000)
        }
    }
    val st = s
    val updates = (if (Updater.appUpdateAvailable()) 1 else 0) + (if (Updater.fwUpdateAvailable(st?.firmware)) 1 else 0)
    @Suppress("UNUSED_VARIABLE") val watch = fwLatest to appLatest      // recompose when the update check finishes

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Text("Settings", style = MaterialTheme.typography.headlineMedium) }

        // ---- IRIS at a glance
        item {
            IrisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IrisMini(84.dp, th.accent, st?.takeIf { it.batteryState != "none" }?.battery, st?.batteryState == "charging")
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(st?.name ?: "IRIS", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (st != null) {
                                MiniChip(batteryEmoji(st.batteryState, st.battery) + " " + batteryText(st.batteryState, st.battery))
                                MiniChip(if (st.online) "📶 Wi-Fi" else if (st.wifiOff) "📴 Wi-Fi off" else "📶 offline")
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("IRIS v${st?.firmware ?: "-"} · App v${Updater.appVersion}", color = th.dim, fontSize = 12.sp)
                    }
                }
            }
        }

        // ---- new here?
        item {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(th.radius))
                    .background(Brush.horizontalGradient(listOf(th.accent.copy(alpha = 0.9f), th.accent2.copy(alpha = 0.9f))))
                    .clickable { open("tour") }.padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Learn to use IRIS", color = th.onAccent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("A 2-minute tour around a 3D IRIS: the ring, the button, flicks and more.", color = th.onAccent.copy(alpha = 0.85f), fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    EyesLogo(54.dp, th.onAccent)
                }
            }
        }

        item {
            NavGroup("Make it yours") {
                NavRow("🎨", Color(0xFFB57CFF), "Personalize", "Theme, greeting, photo & GIF, eyes, clocks, always-on") { open("personalize") }
            }
        }
        item {
            NavGroup("Connections") {
                NavRow(
                    "📶", Color(0xFF46A8FF), "Wi-Fi",
                    when {
                        st == null -> "-"
                        st.online -> "${st.ssid} · ${signalBars(st.rssi).trim()}"
                        st.wifiOff -> "Off · the phone sends time and weather"
                        st.wifi == "connecting" -> "Connecting..."
                        else -> "Not connected"
                    },
                ) { open("wifi") }
                NavRow("🔔", Color(0xFFFF8A3D), "Notifications & calls", if (!notifAccess) "Needs notification access" else if (set?.notifyOn == false) "Off" else "On") { open("notifications") }
                NavRow("🖨️", Color(0xFF28C864), "Bambu monitor", if (printers.isEmpty()) "Add your 3D printers" else "${printers.size} printer" + (if (printers.size > 1) "s" else "")) { open("bambu") }
            }
        }
        item {
            NavGroup("IRIS") {
                NavRow("🔋", Color(0xFF3DDCB0), "Screen & battery", "Brightness, sleep, battery ring, power") { open("screen") }
                NavRow("🫨", Color(0xFFFFC94A), "Motion & menu", "Shake, flick direction, BOOT button") { open("motion") }
                NavRow("🎧", Color(0xFFFF5A8C), "Music", "Headphones when music plays") { open("music") }
            }
        }
        item {
            NavGroup("Help & info") {
                NavRow("🧭", th.accent, "Learn to use IRIS", "Guided tour") { open("tour") }
                NavRow("ℹ️", Color(0xFF8A93A6), "About", "Versions, updates, permissions", if (updates > 0) "$updates" else null) { open("about") }
            }
        }
    }
}

@Composable
private fun MiniChip(text: String) {
    val th = LocalAppTheme.current
    Box(Modifier.clip(RoundedCornerShape(50)).background(th.card2).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(text, fontSize = 11.sp)
    }
}

// ====================================================================== personalize

@Composable
private fun PersonalizePage(open: (String) -> Unit, back: () -> Unit) {
    val th = LocalAppTheme.current
    val t = rememberInfiniteTransition(label = "tiles")
    val time by t.animateFloat(0f, 60f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "time")
    val photo by Iris.photoPreview.collectAsState()
    data class Tile(val id: String, val title: String, val sub: String)
    val tiles = listOf(
        Tile("theme", "App theme", "Colours and fonts"),
        Tile("greeting", "Greeting & location", "Hello, name, city"),
        Tile("media", "Photo & GIF", "Or a video"),
        Tile("eyes", "Eye expressions", "Styles and moods"),
        Tile("clock", "Clock styles", "12 faces"),
        Tile("aod", "Always-on", "What stays on"),
    )
    PageList("Personalize", back) {
        tiles.chunked(2).forEach { pair ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { tile ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(th.radius)).background(th.card)
                                .clickable { open(tile.id) }.padding(14.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(th.radius.coerceAtMost(14.dp))).background(Color(0xFF0B0C10)), contentAlignment = Alignment.Center) {
                                when (tile.id) {
                                    "photo", "media" -> if (photo != null) {
                                        androidx.compose.foundation.Image(
                                            photo!!.asImageBitmap(), null,
                                            Modifier.size(64.dp).clip(CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        )
                                    } else Text("🖼️  🎞️", fontSize = 26.sp)
                                    else -> Canvas(Modifier.fillMaxSize()) {
                                        val c = center
                                        val r = size.height * 0.36f
                                        when (tile.id) {
                                            "theme" -> listOf(th.accent, th.accent2, th.text, th.card2).forEachIndexed { i, col ->
                                                drawCircle(col, r * 0.42f, Offset(c.x + (i - 1.5f) * r * 0.75f, c.y))
                                            }
                                            "greeting" -> {
                                                drawCircle(Color.Black, r, c)
                                                drawEyes(c, r, th.accent, 0f, 1f)
                                                drawArc(th.accent, 20f, 140f, false, Offset(c.x - r * 0.4f, c.y + r * 0.05f), androidx.compose.ui.geometry.Size(r * 0.8f, r * 0.6f), style = Stroke(r * 0.08f, cap = StrokeCap.Round))
                                            }
                                            "eyes" -> {
                                                drawCircle(Color.Black, r, c)
                                                drawEyes(c, r, th.accent, sin(time * 2f), if ((time % 4f) > 3.85f) 0.1f else 1f)
                                            }
                                            "clock" -> miniClock(c, r, th.accent, time / 12f)
                                            "aod" -> {
                                                drawCircle(Color.Black, r, c)
                                                drawEyes(c, r, th.accent.copy(alpha = 0.35f), 0f, 0.5f)
                                                drawCircle(Color(0xFFFFD45A).copy(alpha = 0.8f), r * 0.16f, Offset(c.x + r * 0.55f, c.y - r * 0.55f))
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(tile.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(tile.sub, color = th.dim, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePage(back: () -> Unit) {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    val appThemeId by Iris.appThemeId.collectAsState()
    PageList("App theme", back, "Colours and fonts for this app. The home-screen icon changes colour too (it can take a few seconds).") {
        AppThemes.all.chunked(2).forEach { pair ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { t ->
                        Box(Modifier.weight(1f)) {
                            ThemeCard(t, selected = t.id == appThemeId) {
                                if (t.id != appThemeId) {
                                    Iris.setAppTheme(t.id)
                                    IconSwitcher.apply(ctx, t.id)
                                }
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item { Text("Only one theme is used at a time.", color = th.dim, fontSize = 12.sp) }
    }
}

/** A small preview card drawn in the theme's own colours and fonts. */
@Composable
private fun ThemeCard(t: AppTheme, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(t.radius.coerceAtMost(22.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(t.bg)
            .border(if (selected) 2.dp else 1.dp, if (selected) t.accent else t.dim.copy(alpha = 0.3f), shape)
            .clickable { onClick() }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EyesLogo(52.dp, t.accent)
        Spacer(Modifier.height(8.dp))
        Text(t.name, color = t.text, fontFamily = t.display, fontSize = 15.sp, maxLines = 1)
        Text(t.tagline, color = t.dim, fontFamily = t.body, fontSize = 10.sp, maxLines = 2, lineHeight = 13.sp)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().height(26.dp)
                .clip(RoundedCornerShape(t.radius.coerceAtMost(13.dp)))
                .background(Brush.horizontalGradient(listOf(t.accent, t.accent2))),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (selected) "✓ In use" else "Use", color = t.onAccent, fontFamily = t.body, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LocationCard() {
    val th = LocalAppTheme.current
    val set by Iris.settings.collectAsState()
    var cityField by remember { mutableStateOf<String?>(null) }
    val city = cityField ?: set?.city.orEmpty()
    IrisCard {
        Text("📍  Where is IRIS?", fontWeight = FontWeight.SemiBold)
        Text("Leave empty to detect it automatically. Used for weather, time and the greeting.", color = th.dim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = city,
            onValueChange = { cityField = it.take(40) },
            singleLine = true,
            placeholder = { Text("Automatic", color = th.dim) },
            shape = RoundedCornerShape(th.radius.coerceAtMost(16.dp)),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = th.accent, unfocusedBorderColor = th.dim.copy(alpha = 0.5f), cursorColor = th.accent),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Save location") {
            Iris.set("city", city.trim())
            cityField = null
            Iris.say("Location saved")
        }
    }
}

// ====================================================================== notifications & calls

@Composable
private fun NotificationsPage(back: () -> Unit) {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    val set by Iris.settings.collectAsState()
    var notifAccess by remember { mutableStateOf(IrisNotificationListener.isEnabled(ctx)) }
    var forward by remember { mutableStateOf(Iris.forwardNotifications) }
    var showText by remember { mutableStateOf(Iris.showMessageText) }
    var appsDialog by remember { mutableStateOf(false) }
    var restrictedHelp by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            notifAccess = IrisNotificationListener.isEnabled(ctx)
            delay(1500)
        }
    }
    val cur = set
    PageList("Notifications & calls", back, "Messages pop up on IRIS; calls show who's calling and clear when you answer.") {
        item { NotificationHero() }
        item {
            IrisCard {
                if (!notifAccess) {
                    Text("🔔  Allow notification access", fontWeight = FontWeight.Bold)
                    Text("IRIS needs this to show messages, calls and music. Turn on IRIS on the next screen.", color = th.dim, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Open notification access") {
                        ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                    Text(
                        "Greyed out or \"Restricted setting\"? Tap here",
                        color = th.accent, fontSize = 13.sp,
                        modifier = Modifier.clickable { restrictedHelp = true }.padding(vertical = 8.dp),
                    )
                } else {
                    ToggleRow("Show notifications", "Phone notifications and calls appear on IRIS", "🔔", forward && (cur?.notifyOn ?: true)) {
                        forward = it
                        Iris.forwardNotifications = it
                        Iris.set("notifyOn", it)
                    }
                    ToggleRow("Show message text", "Off = only the app and sender", "💬", showText) {
                        showText = it
                        Iris.showMessageText = it
                    }
                    SelectRow(
                        "Time on screen", null,
                        listOf(5 to "5 seconds", 8 to "8 seconds", 12 to "12 seconds", 20 to "20 seconds"),
                        cur?.notifySecs ?: 8,
                    ) { Iris.set("notifySecs", it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                        SoftButton("Choose apps", Modifier.weight(1f)) { appsDialog = true }
                        SoftButton("Send a test", Modifier.weight(1f)) { Iris.sendTestNotification() }
                    }
                    SoftButton("📞  Show a test call", Modifier.fillMaxWidth().padding(top = 8.dp)) { Iris.demoCall() }
                }
            }
        }
    }
    if (appsDialog) AppsDialog { appsDialog = false }
    if (restrictedHelp) RestrictedHelp { restrictedHelp = false }
}

@Composable
private fun NotificationHero() {
    val th = LocalAppTheme.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(150.dp)) {
            val r = size.minDimension / 2
            drawCircle(Color(0xFF1A1C22), r)
            drawCircle(Color.Black, r * 0.9f)
            drawRoundRect(Color(0xFF1E2230), Offset(center.x - r * 0.62f, center.y - r * 0.28f), androidx.compose.ui.geometry.Size(r * 1.24f, r * 0.56f), androidx.compose.ui.geometry.CornerRadius(r * 0.1f, r * 0.1f))
            drawCircle(th.accent, r * 0.11f, Offset(center.x - r * 0.4f, center.y))
            drawRoundRect(Color.White.copy(alpha = 0.8f), Offset(center.x - r * 0.18f, center.y - r * 0.1f), androidx.compose.ui.geometry.Size(r * 0.6f, r * 0.08f), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
            drawRoundRect(Color.White.copy(alpha = 0.4f), Offset(center.x - r * 0.18f, center.y + r * 0.05f), androidx.compose.ui.geometry.Size(r * 0.45f, r * 0.07f), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
        }
    }
}

@Composable
internal fun RestrictedHelp(onClose: () -> Unit) {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = th.card,
        title = { Text("Unlock notification access") },
        text = {
            Text(
                "Android protects this setting for apps installed outside the Play Store.\n\n" +
                    "1. Tap \"Open app info\" below\n" +
                    "2. Tap ⋮ (top-right corner)\n" +
                    "3. Tap \"Allow restricted settings\" and confirm\n" +
                    "4. Come back and tap \"Open notification access\" again"
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onClose()
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            }) { Text("Open app info", color = th.accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close", color = th.dim) } },
    )
}

/** Choose which apps may show notifications on IRIS. */
@Composable
private fun AppsDialog(onClose: () -> Unit) {
    val th = LocalAppTheme.current
    val apps = remember { Iris.seenApps() }
    var tick by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = th.card,
        title = { Text("Apps on IRIS") },
        text = {
            if (apps.isEmpty()) {
                Text("Apps appear here after they send you a notification.", color = th.dim)
            } else {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    apps.forEach { a ->
                        key(tick, a.pkg) {
                            ToggleRow(a.label, null, null, !Iris.isAppBlocked(a.pkg)) {
                                Iris.setAppBlocked(a.pkg, !it)
                                tick++
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done", color = th.accent, fontWeight = FontWeight.Bold) } },
    )
}

// ====================================================================== screen & battery

@Composable
private fun ScreenPage(back: () -> Unit) {
    val th = LocalAppTheme.current
    val set by Iris.settings.collectAsState()
    val s by Iris.status.collectAsState()
    val cur = set
    PageList("Screen & battery", back) {
        item {
            IrisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val st = s
                    IrisMini(96.dp, th.accent, st?.takeIf { it.batteryState != "none" }?.battery, st?.batteryState == "charging")
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(st?.let { batteryText(it.batteryState, it.battery) } ?: "-", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("This ring is what IRIS shows round its screen.", color = th.dim, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                }
            }
        }
        item {
            IrisCard {
                Text("🖥️  Screen", fontWeight = FontWeight.SemiBold)
                SliderRow("Brightness", cur?.brightness ?: 200, 10..255, { "${(it / 2.55f).toInt()}%" }) { Iris.set("brightness", it) }
                ToggleRow("Show expression name", checked = cur?.labels ?: true) { Iris.set("labels", it) }
                SelectRow(
                    "Clock appears after", "when IRIS is left alone",
                    listOf(15 to "15 seconds", 30 to "30 seconds", 60 to "1 minute", 120 to "2 minutes", 300 to "5 minutes", 600 to "10 minutes", 0 to "Never"),
                    cur?.clockAfter ?: 60,
                ) { Iris.set("clockAfter", it) }
                SelectRow(
                    "Screen sleeps after", "shake to wake",
                    listOf(30 to "30 seconds", 60 to "1 minute", 120 to "2 minutes", 300 to "5 minutes", 600 to "10 minutes", 1800 to "30 minutes", 0 to "Never"),
                    cur?.screenTimeout ?: 300,
                ) { Iris.set("screenTimeout", it) }
            }
        }
        item { PowerCard(cur) }
    }
}

// ====================================================================== motion & menu

@Composable
private fun MotionPage(back: () -> Unit) {
    val set by Iris.settings.collectAsState()
    val cur = set
    PageList("Motion & menu", back) {
        item { MotionHero() }
        item {
            IrisCard {
                Text("🫨  Shake", fontWeight = FontWeight.SemiBold)
                ToggleRow("Shake to change", checked = cur?.shake ?: true) { Iris.set("shake", it) }
                SelectRow("When shaken", null, listOf(false to "Next expression", true to "Surprise me"), cur?.shakeRandom ?: false) {
                    Iris.set("shakeRandom", it)
                }
                SliderRow("Sensitivity", cur?.sens ?: 5, 1..10, { if (it <= 3) "Strong shake" else if (it >= 8) "Gentle shake" else "Normal" }) {
                    Iris.set("sens", it)
                }
            }
        }
        item { MenuCard(cur) }
    }
}

/** IRIS rocking left and right (a flick) and then shaking. */
@Composable
private fun MotionHero() {
    val th = LocalAppTheme.current
    val t = rememberInfiniteTransition(label = "motion")
    val time by t.animateFloat(0f, 6f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "t")
    Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
        val flick = if (time < 3f) {
            val ph = time % 1.5f
            val dir = if (time < 1.5f) 1f else -1f
            if (ph < 0.4f) dir * sin(ph / 0.4f * Math.PI.toFloat()) * 0.5f else 0f
        } else 0f
        val shake = if (time > 3.6f && time < 4.6f) sin(time * 70f) * 10f else 0f
        IrisDevice3D(Modifier.fillMaxSize(), yaw = flick, pitch = 0.08f, shake = shake, accent = th.accent) { r ->
            drawEyes(Offset.Zero, r, th.accent, -flick * 1.6f, 1f)
        }
        Text(
            if (time < 3f) "flick → moves through the menu" else "shake → new expression",
            color = th.dim, fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun MusicHero() {
    val th = LocalAppTheme.current
    val t = rememberInfiniteTransition(label = "music")
    val time by t.animateFloat(0f, 10f, infiniteRepeatable(tween(10_000, easing = LinearEasing)), label = "t")
    Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(140.dp)) {
            val r = size.minDimension / 2
            drawCircle(Color(0xFF1A1C22), r)
            drawCircle(Color.Black, r * 0.9f)
            val bob = kotlin.math.abs(sin(time * 3.6f)) * r * 0.06f
            val c = Offset(center.x + sin(time * 1.8f) * r * 0.05f, center.y - bob)
            drawEyes(c, r * 0.9f, th.accent)
            headphones(c, r * 0.82f, Color(0xFFFF5A8C))
        }
    }
}

// ====================================================================== about

@Composable
private fun AboutPage(open: (String) -> Unit, back: () -> Unit) {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    val s by Iris.status.collectAsState()
    val appLatest by Updater.appLatest.collectAsState()
    val fwLatest by Updater.fwLatest.collectAsState()
    val checking by Updater.checking.collectAsState()
    val problem by Updater.problem.collectAsState()
    val auto by Updater.auto.collectAsState()
    val appDl by Updater.appDownload.collectAsState()
    val fwDl by Updater.fwDownload.collectAsState()
    val fwUp by Iris.fwProgress.collectAsState()
    val last by Updater.lastCheck.collectAsState()
    var forgetDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (System.currentTimeMillis() - Updater.lastCheck.value > 30 * 60_000L) Updater.checkNow() }
    val st = s
    PageList("About", back) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                EyesLogo(88.dp)
                Spacer(Modifier.height(8.dp))
                Text("IRIS", fontWeight = FontWeight.Bold, fontSize = 24.sp)
                Text("The only desk buddy you need", color = th.dim, fontSize = 13.sp)
            }
        }
        item {
            IrisCard {
                InfoRow("Device", st?.name ?: Iris.ble.deviceName)
                InfoRow("IRIS firmware", st?.let { "v${it.firmware}" } ?: "-")
                InfoRow("App", "v${Updater.appVersion}")
            }
        }
        // ---- updates
        item {
            IrisCard {
                Text("⬆️  Updates", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                val appNew = appLatest != null && Updater.appUpdateAvailable()
                val fwNew = fwLatest != null && Updater.fwUpdateAvailable(st?.firmware)
                UpdateLine("App", if (appLatest == null) "Not checked" else if (appNew) "v${appLatest?.name} available" else "Up to date", appNew)
                UpdateLine("IRIS", if (fwLatest == null) "Not checked" else if (fwNew) "v${fwLatest?.version} available" else "Up to date", fwNew)
                val dl = appDl ?: fwDl
                val up = fwUp
                when {
                    dl != null -> {
                        androidx.compose.material3.LinearProgressIndicator(progress = { dl }, color = th.accent, trackColor = th.card2, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                        Text("Downloading... ${(dl * 100).toInt()}%", color = th.dim, fontSize = 12.sp)
                    }
                    up != null -> {
                        androidx.compose.material3.LinearProgressIndicator(progress = { up }, color = th.accent, trackColor = th.card2, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                        Text("Sending to IRIS over Bluetooth... ${(up * 100).toInt()}%  · keep the phone close", color = th.dim, fontSize = 12.sp)
                    }
                    else -> {
                        if (fwNew) PrimaryButton("Update IRIS to v${fwLatest?.version}", Modifier.padding(top = 8.dp)) { Updater.updateIris() }
                        if (appNew) PrimaryButton("Update the app to v${appLatest?.name}", Modifier.padding(top = 8.dp)) { Updater.updateApp() }
                        SoftButton(if (checking) "Checking..." else "🔄  Check for updates", Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !checking) { Updater.checkNow() }
                    }
                }
                ToggleRow("Update automatically", "IRIS updates itself in the background when it has battery; the app asks before installing.", null, auto) { Updater.setAuto(it) }
                if (last > 0) Text("Last checked " + android.text.format.DateUtils.getRelativeTimeSpanString(last), color = th.dim, fontSize = 11.sp)
                problem?.let { Text(it, color = th.dim, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
        item {
            NavGroup("More") {
                val granted = permissionSummary(ctx)
                NavRow("🛡️", Color(0xFF3DDCB0), "Permissions", "${granted.first} of ${granted.second} allowed") { open("permissions") }
                NavRow("🧭", th.accent, "Learn to use IRIS", "Guided tour") { open("tour") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton("Disconnect", Modifier.weight(1f)) { Iris.disconnect() }
                SoftButton("Forget IRIS", Modifier.weight(1f), danger = true) { forgetDialog = true }
            }
        }
        // ---- developer: deliberately quiet
        item {
            Box(Modifier.fillMaxWidth().padding(top = 28.dp), contentAlignment = Alignment.Center) {
                Text(
                    "developer",
                    color = th.dim, fontSize = 11.sp, letterSpacing = 2.sp,
                    modifier = Modifier.alpha(0.28f).clickable { open("developer") }.padding(10.dp),
                )
            }
        }
    }
    if (forgetDialog) {
        AlertDialog(
            onDismissRequest = { forgetDialog = false },
            containerColor = th.card,
            title = { Text("Forget this IRIS?") },
            text = { Text("The phone and IRIS forget each other. You'll need the pairing code to connect again.") },
            confirmButton = { TextButton(onClick = { forgetDialog = false; Iris.forgetDevice() }) { Text("Forget", color = th.bad) } },
            dismissButton = { TextButton(onClick = { forgetDialog = false }) { Text("Cancel", color = th.dim) } },
        )
    }
}

@Composable
private fun UpdateLine(what: String, text: String, isNew: Boolean) {
    val th = LocalAppTheme.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(what, color = th.dim, modifier = Modifier.weight(1f))
        Text(text, color = if (isNew) th.accent else th.text, fontWeight = if (isNew) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp)
    }
}

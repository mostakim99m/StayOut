@file:OptIn(ExperimentalMaterial3Api::class)

package com.stayout.app

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

// ------------------------------------------------------------------ "Midnight" theme

/** Shown once, the first time the app opens: what it is, its version and who made it. */
@Composable
private fun FirstRunAbout() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("about", Context.MODE_PRIVATE) }
    var show by remember { mutableStateOf(!prefs.getBoolean("shown", false)) }
    if (!show) return
    val close = { prefs.edit().putBoolean("shown", true).apply(); show = false }
    val icon = remember {
        val d = context.packageManager.getApplicationIcon(context.packageName)
        val b = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 192, 192); d.draw(android.graphics.Canvas(b))
        b.asImageBitmap()
    }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    androidx.compose.ui.window.Dialog(onDismissRequest = close) {
        Column(
            Modifier
                .padding(16.dp)
                .background(Card1, RoundedCornerShape(28.dp))
                .border(1.dp, Outline, RoundedCornerShape(28.dp))
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(icon, null, Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)))
            Text("StayOut", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
            Text("Version $version", color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            Text(
                "Lock your phone for a while, block apps and websites, set daily limits and hide Shorts and Reels.",
                color = TextMain, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp),
            )
            Text("Developed by Mostakim Alam", color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
            Button(
                onClick = close,
                colors = ButtonDefaults.buttonColors(containerColor = Indigo, contentColor = Ink),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.padding(top = 20.dp).fillMaxWidth().height(50.dp),
            ) { Text("Get started", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

private val Bg = Color(0xFF0F1226)
private val Card1 = Color(0xFF181C3D)
private val Card2 = Color(0xFF232958)
private val Outline = Color(0xFF3B4185)
private val TextMain = Color(0xFFE8EAFF)
private val TextDim = Color(0xFFA2A8D6)
private val Indigo = Color(0xFF8C9EFF)
private val Mint = Color(0xFF64FFDA)
private val Warn = Color(0xFFFFB86C)
private val Danger = Color(0xFFFF7A85)
private val Ink = Color(0xFF0B0D1F)
private val Display = FontFamily.SansSerif

private val AppColors = darkColorScheme(
    primary = Indigo,
    onPrimary = Ink,
    primaryContainer = Card2,
    onPrimaryContainer = Color.White,
    secondary = Mint,
    onSecondary = Ink,
    background = Bg,
    onBackground = TextMain,
    surface = Bg,
    onSurface = TextMain,
    surfaceVariant = Card2,
    onSurfaceVariant = TextDim,
    surfaceContainer = Card1,
    surfaceContainerHigh = Card1,
    surfaceContainerHighest = Card2,
    outline = Outline,
    error = Danger,
)

private const val MAX_LOCK_MINUTES = 72 * 60

private const val AUTHENTICATORS =
    BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

/** How long StayOut may stay in the background before it asks for the fingerprint again. */
private const val RELOCK_AFTER_MS = 30_000L

class MainActivity : FragmentActivity() {
    private val resumeTick = mutableIntStateOf(0)
    private val unlocked = mutableStateOf(true)
    private var stoppedAt = 0L
    private var prompting = false
    private var autoPrompted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        unlocked.value = !Prefs.appLock(this)
        setContent {
            MaterialTheme(colorScheme = AppColors) {
                if (unlocked.value) { App(resumeTick.intValue); FirstRunAbout() } else AppLockScreen { authenticate() }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val away = SystemClock.elapsedRealtime() - stoppedAt
        if (Prefs.appLock(this) && stoppedAt > 0 && away > RELOCK_AFTER_MS) {
            unlocked.value = false
            autoPrompted = false
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++ // re-check permissions and usage when coming back
        if (!unlocked.value && !autoPrompted) {
            autoPrompted = true
            authenticate()
        }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    /** True when this phone has a fingerprint, face or screen lock StayOut can use. */
    fun canUseAppLock(): Boolean =
        BiometricManager.from(this).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    /** Shows the fingerprint prompt; [onOk] runs only after a successful scan. */
    fun authenticate(onOk: () -> Unit = {}) {
        if (prompting) return
        if (!canUseAppLock()) {
            // No fingerprint or screen lock left on the phone: don't lock the person out.
            unlocked.value = true
            onOk()
            return
        }
        prompting = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    prompting = false
                    unlocked.value = true
                    onOk()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    prompting = false
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock StayOut")
            .setSubtitle("Use your fingerprint or screen lock")
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun AppLockScreen(onUnlock: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(Card1),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_fingerprint), null, tint = Mint, modifier = Modifier.size(52.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("StayOut is locked", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
        Spacer(Modifier.height(8.dp))
        Text(
            "Use your fingerprint to open StayOut.",
            color = TextDim, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(36.dp))
        PrimaryButton("Unlock", onClick = onUnlock)
    }
}

@Composable
private fun App(tick: Int) {
    val ctx = LocalContext.current
    val usageOk = remember(tick) { Permissions.hasUsageAccess(ctx) }
    val a11yOk = remember(tick) { Permissions.hasAccessibility(ctx) }
    val adminOk = remember(tick) { Admin.isActive(ctx) }
    val batteryOk = remember(tick) { Permissions.ignoresBattery(ctx) }
    val phoneOk = remember(tick) {
        ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    }
    val notifOk = remember(tick) {
        Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { AppList.launchable(ctx) }
        loading = false
    }

    var usage by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    LaunchedEffect(tick, usageOk) {
        if (usageOk) usage = withContext(Dispatchers.IO) { UsageHelper.todayUsage(ctx) }
    }

    var version by remember { mutableIntStateOf(0) }
    val blocked = remember(version, tick) { Prefs.blockedApps(ctx) }
    val limits = remember(version, tick) { Prefs.limits(ctx) }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        "Lock" to R.drawable.ic_lock,
        "Block" to R.drawable.ic_block,
        "Limits" to R.drawable.ic_hourglass,
        "Stats" to R.drawable.ic_stats,
        "Settings" to R.drawable.ic_settings,
    )

    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Card1) {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(22.dp)) },
                        label = { Text(label, fontSize = 11.sp, fontWeight = if (tab == i) FontWeight.SemiBold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Ink,
                            indicatorColor = Indigo,
                            unselectedIconColor = TextDim,
                            unselectedTextColor = TextDim,
                            selectedTextColor = Indigo,
                        )
                    )
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Header(tabs[tab].first)
            if ((!usageOk || !a11yOk) && tab != 4) SetupBanner { tab = 4 }
            when (tab) {
                0 -> LockTab(a11yOk)
                1 -> BlockTab(apps, loading, blocked, usage) { pkg, on ->
                    if (on || !strictDenied(ctx)) {
                        Prefs.setBlocked(ctx, pkg, on); version++
                    }
                }
                2 -> LimitTab(apps, loading, limits, usage) { pkg, mins ->
                    val old = limits[pkg]
                    val loosens = old != null && (mins == null || mins > old)
                    if (!loosens || !strictDenied(ctx)) {
                        Prefs.setLimit(ctx, pkg, mins); version++
                    }
                }
                3 -> StatsTab(apps, usage, usageOk, tick)
                else -> SettingsTab(apps, usageOk, a11yOk, adminOk, batteryOk, phoneOk, notifOk)
            }
        }
    }
}

// ---------------------------------------------------------------- shared pieces

@Composable
private fun Header(title: String) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)) {
        Text("STAYOUT", color = Indigo, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text(title, color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
    }
}

@Composable
private fun SetupBanner(onFix: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF3A1626))
            .clickable(onClick = onFix)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_warn_circle), null, tint = Danger, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text("Setup not finished. Tap to open Settings.", color = Color(0xFFFFDADF), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), color = Indigo, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp, modifier = modifier.padding(start = 4.dp, top = 6.dp)
    )
}

private fun Modifier.card(radius: Dp = 14.dp, color: Color = Card1): Modifier =
    this.fillMaxWidth().clip(RoundedCornerShape(radius)).background(color)

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(if (selected) Indigo else Card2)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (selected) Ink else TextMain, fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean = true, color: Color = Indigo, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) color else Card2)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (enabled) Ink else TextDim, fontWeight = FontWeight.Bold,
            fontSize = 18.sp, fontFamily = Display
        )
    }
}

@Composable
private fun MSwitch(checked: Boolean, mint: Boolean = false, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Ink,
            checkedTrackColor = if (mint) Mint else Indigo,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = TextDim,
            uncheckedTrackColor = Card2,
            uncheckedBorderColor = Outline,
        )
    )
}

@Composable
private fun AppIcon(app: AppInfo, size: Dp) {
    if (app.icon != null) {
        Image(app.icon, contentDescription = null, modifier = Modifier.size(size))
    } else {
        Box(Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(Card2), contentAlignment = Alignment.Center) {
            Text(app.label.take(1), color = TextMain, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SearchBox(query: String, onChange: (String) -> Unit) {
    BasicTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = TextMain, fontSize = 15.sp),
        cursorBrush = SolidColor(Indigo),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .border(1.dp, Outline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.ic_search), null, tint = TextDim, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search apps", color = TextDim, fontSize = 15.sp)
                    inner()
                }
            }
        }
    )
}

@Composable
private fun NumberBox(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier,
    keyboard: KeyboardType = KeyboardType.Number,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = TextDim, fontSize = 12.sp)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = TextMain, fontSize = 20.sp),
            cursorBrush = SolidColor(Indigo),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Card1)
                        .border(1.dp, Outline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) { inner() }
            }
        )
    }
}

@Composable
private fun Ring(progress: Float, stroke: Dp, modifier: Modifier) {
    Canvas(modifier) {
        val w = stroke.toPx()
        val half = w / 2
        val arcSize = Size(size.width - w, size.height - w)
        drawArc(Card2, -90f, 360f, false, Offset(half, half), arcSize, style = Stroke(w))
        drawArc(
            Indigo, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(half, half), arcSize,
            style = Stroke(w, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Card2)) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
    }
}

/** Shows a message and returns true when strict mode forbids loosening something. */
private fun strictDenied(ctx: Context): Boolean {
    if (!Prefs.isStrict(ctx)) return false
    val until = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(Prefs.strictEndTime(ctx)))
    Toast.makeText(ctx, "Strict mode is on until $until", Toast.LENGTH_LONG).show()
    return true
}

// ---------------------------------------------------------------- Lock

@Composable
private fun LockTab(serviceOn: Boolean) {
    val ctx = LocalContext.current
    var lockStart by remember { mutableLongStateOf(Prefs.lockStartTime(ctx)) }
    var lockEnd by remember { mutableLongStateOf(Prefs.lockEndTime(ctx)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lockEnd) {
        while (true) {
            now = System.currentTimeMillis()
            if (now >= lockEnd) break
            delay(1000)
        }
    }

    var hours by rememberSaveable { mutableStateOf("0") }
    var mins by rememberSaveable { mutableStateOf("30") }
    val total = (hours.toIntOrNull() ?: 0) * 60 + (mins.toIntOrNull() ?: 0)
    var confirm by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    val locked = now < lockEnd
    val timeFmt = DateFormat.getTimeInstance(DateFormat.SHORT)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(196.dp), contentAlignment = Alignment.Center) {
            val progress = if (locked) {
                (lockEnd - now).toFloat() / (lockEnd - lockStart).coerceAtLeast(1L).toFloat()
            } else {
                total / (8f * 60f)
            }
            Ring(progress, 14.dp, Modifier.fillMaxSize())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (locked) "LOCKED" else "KEEP ME OUT FOR",
                    color = Mint, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    if (locked) formatClock(lockEnd - now) else formatMinutes(total * 60_000L),
                    color = TextMain, fontSize = 38.sp, fontWeight = FontWeight.Medium, fontFamily = Display
                )
                val endAt = if (locked) lockEnd else System.currentTimeMillis() + total * 60_000L
                Text("until " + timeFmt.format(Date(endAt)), color = TextDim, fontSize = 13.sp)
            }
        }

        if (locked) {
            Box(Modifier.card().padding(16.dp)) {
                Text(
                    "Everything except calls and your allowed apps is blocked. Restarting the phone won't end it.",
                    color = TextDim
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberBox("Hours", hours, { hours = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f))
                NumberBox("Minutes", mins, { mins = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(30, 60, 90, 120, 240, 480).forEach { m ->
                    Chip(formatMinutes(m * 60_000L).replace(" 0m", ""), selected = total == m) {
                        hours = (m / 60).toString()
                        mins = (m % 60).toString()
                    }
                }
            }
            Row(
                Modifier
                    .card()
                    .height(52.dp)
                    .clickable { picker = true }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.ic_clock), null, tint = Indigo, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text("Lock until a specific time…", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            PrimaryButton("Start lock", enabled = serviceOn && total in 1..MAX_LOCK_MINUTES) { confirm = true }
            if (!serviceOn) Text("Turn on Accessibility in the Settings tab first.", color = Danger)
            if (total > MAX_LOCK_MINUTES) Text("Maximum is 72 hours.", color = Danger)
        }
        SchedulesSection(serviceOn)
        Spacer(Modifier.height(8.dp))
    }

    if (picker) {
        val cal = Calendar.getInstance()
        TimePickDialog("Lock until", cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE), onPick = { m ->
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, m / 60)
                set(Calendar.MINUTE, m % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
            }
            val diff = ((target.timeInMillis - System.currentTimeMillis()) / 60_000L).toInt().coerceAtLeast(1)
            hours = (diff / 60).toString()
            mins = (diff % 60).toString()
            picker = false
        }, onDismiss = { picker = false })
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Lock for ${formatMinutes(total * 60_000L)}?") },
            text = {
                Text(
                    "Your phone will be unusable until " +
                        timeFmt.format(Date(System.currentTimeMillis() + total * 60_000L)) +
                        ". Only calls and apps you allowed will work. This can't be cancelled."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Prefs.startLock(ctx, total)
                    lockStart = Prefs.lockStartTime(ctx)
                    lockEnd = Prefs.lockEndTime(ctx)
                    confirm = false
                    if (Prefs.screenOff(ctx)) Admin.lockNow(ctx)
                }) { Text("Lock now", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SchedulesSection(serviceOn: Boolean) {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(Schedules.all(ctx)) }
    var editing by remember { mutableStateOf<Schedule?>(null) }
    val warn = Schedules.notifyBefore(ctx)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Scheduled locks")
        list.forEach { s ->
            Row(
                Modifier
                    .card()
                    .clickable { if (!strictDenied(ctx)) editing = s }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.ic_moon), null, tint = if (s.enabled) Mint else TextDim, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${formatMinOfDay(s.startMin)} – ${formatMinOfDay(s.endMin)}",
                        color = if (s.enabled) TextMain else TextDim,
                        fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = Display
                    )
                    val warnText = if (warn > 0) " · warns $warn min before" else ""
                    Text(
                        Schedules.daysLabel(s.days) + " · " + formatMinutes(s.durationMin() * 60_000L) + warnText,
                        color = TextDim, fontSize = 13.sp
                    )
                }
                MSwitch(s.enabled, mint = true) {
                    if (it || !strictDenied(ctx)) {
                        Schedules.save(ctx, s.copy(enabled = it))
                        list = Schedules.all(ctx)
                    }
                }
            }
        }
        Row(
            Modifier
                .card(color = Card2)
                .height(48.dp)
                .clickable {
                    editing = Schedule(System.currentTimeMillis(), 23 * 60, 6 * 60, Schedules.EVERY_DAY, true)
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(painterResource(R.drawable.ic_plus), null, tint = Indigo, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add schedule", color = Indigo, fontWeight = FontWeight.Bold)
        }
        if (!serviceOn && list.isNotEmpty()) {
            Text("Schedules only work while the Accessibility service is on.", color = Danger, fontSize = 13.sp)
        }
    }

    editing?.let { s ->
        val isNew = list.none { it.id == s.id }
        ScheduleDialog(
            initial = s,
            isNew = isNew,
            onSave = {
                Schedules.save(ctx, it)
                list = Schedules.all(ctx)
                editing = null
            },
            onDelete = {
                Schedules.delete(ctx, s.id)
                list = Schedules.all(ctx)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun TimeBox(label: String, minutes: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Card2)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(label, color = TextDim, fontSize = 12.sp)
        Text(formatMinOfDay(minutes), color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TimePickDialog(title: String, initialMin: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(
        initialHour = initialMin / 60,
        initialMinute = initialMin % 60,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ScheduleDialog(
    initial: Schedule,
    isNew: Boolean,
    onSave: (Schedule) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var start by remember { mutableIntStateOf(initial.startMin) }
    var end by remember { mutableIntStateOf(initial.endMin) }
    var days by remember { mutableIntStateOf(initial.days) }
    var picking by remember { mutableIntStateOf(0) } // 0 none, 1 start, 2 end
    val preview = initial.copy(startMin = start, endMin = end, days = days)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New schedule" else "Edit schedule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeBox("Starts", start, Modifier.weight(1f)) { picking = 1 }
                    TimeBox("Ends", end, Modifier.weight(1f)) { picking = 2 }
                }
                Text("Repeat on", color = TextDim, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Schedules.DAYS.forEach { (dow, name) ->
                        val bit = 1 shl (dow - 1)
                        val on = (days and bit) != 0
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (on) Indigo else Card2)
                                .clickable { days = days xor bit },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(name, fontSize = 11.sp, color = if (on) Ink else TextMain)
                        }
                    }
                }
                Text(
                    "Locks for ${formatMinutes(preview.durationMin() * 60_000L)}. " +
                        "If it's already inside this time, the phone locks right away.",
                    color = TextDim, fontSize = 12.sp
                )
                if (!isNew) {
                    TextButton(onClick = onDelete) { Text("Delete schedule", color = Danger) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = days != 0 && start != end, onClick = { onSave(preview) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (picking != 0) {
        TimePickDialog(
            title = if (picking == 1) "Starts at" else "Ends at",
            initialMin = if (picking == 1) start else end,
            onPick = {
                if (picking == 1) start = it else end = it
                picking = 0
            },
            onDismiss = { picking = 0 }
        )
    }
}

// ---------------------------------------------------------------- Block

@Composable
private fun StrictCard() {
    val ctx = LocalContext.current
    var end by remember { mutableLongStateOf(Prefs.strictEndTime(ctx)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(end) {
        while (true) {
            now = System.currentTimeMillis()
            if (now >= end) break
            delay(1000)
        }
    }
    var choose by remember { mutableStateOf<Int?>(null) }
    val active = now < end
    val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    Column(
        Modifier
            .card(18.dp, if (active) Color(0xFF123A3A) else Card1)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_shield), null, tint = Mint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                if (active) "Strict mode ON" else "Strict mode",
                color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp, fontFamily = Display
            )
        }
        if (active) {
            Text("${formatClock(end - now)} left · until ${fmt.format(Date(end))}", color = Mint, fontSize = 13.sp)
            Text(
                "You can block more, but you can't unblock, raise limits, turn off schedules or Shorts blocking, or remove StayOut.",
                color = TextDim, fontSize = 13.sp
            )
        } else {
            Text("Lock your blocks so you can't undo them in a weak moment.", color = TextDim, fontSize = 13.sp)
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(1 to "1h", 6 to "6h", 24 to "1 day", 168 to "7 days", 720 to "30 days").forEach { (h, label) ->
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(Card2)
                        .clickable { choose = h }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (active) "+$label" else label, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    choose?.let { h ->
        val until = maxOf(end, System.currentTimeMillis() + h * 3_600_000L)
        AlertDialog(
            onDismissRequest = { choose = null },
            title = { Text(if (active) "Extend strict mode?" else "Turn on strict mode?") },
            text = {
                Text(
                    "Until ${fmt.format(Date(until))}:\n\n" +
                        "• Blocked apps can't be unblocked\n" +
                        "• Limits can't be removed or raised\n" +
                        "• Schedules can't be turned off or changed\n" +
                        "• Shorts / Reels blocking can't be turned off\n" +
                        "• StayOut's pages in Settings and its uninstall screen are blocked\n\n" +
                        "This can't be cancelled."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Prefs.startStrict(ctx, h)
                    end = Prefs.strictEndTime(ctx)
                    choose = null
                    if (!Admin.isActive(ctx)) {
                        try {
                            ctx.startActivity(Admin.requestIntent(ctx))
                        } catch (e: Exception) {
                            // ignore
                        }
                    }
                }) { Text("Turn on", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { choose = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun BlockTab(
    apps: List<AppInfo>,
    loading: Boolean,
    blocked: Set<String>,
    usage: Map<String, Long>,
    onToggle: (String, Boolean) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val sorted = remember(apps) { apps.sortedByDescending { it.pkg in blocked } }
    val shown = remember(sorted, query) {
        if (query.isBlank()) sorted else sorted.filter { it.label.contains(query, ignoreCase = true) }
    }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { StrictCard() }
        item { Box(Modifier.padding(vertical = 4.dp)) { SearchBox(query) { query = it } } }
        if (loading) item { Loading() }
        items(shown, key = { it.pkg }) { app ->
            val on = app.pkg in blocked
            Row(
                Modifier
                    .card()
                    .clickable { onToggle(app.pkg, !on) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon(app, 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, color = TextMain, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (on) "Blocked" else "Used ${formatMinutes(usage[app.pkg] ?: 0L)} today",
                        color = if (on) Mint else TextDim, fontSize = 13.sp
                    )
                }
                MSwitch(on) { onToggle(app.pkg, it) }
            }
        }
    }
}

// ---------------------------------------------------------------- Limits

@Composable
private fun LimitTab(
    apps: List<AppInfo>,
    loading: Boolean,
    limits: Map<String, Int>,
    usage: Map<String, Long>,
    onSet: (String, Int?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<AppInfo?>(null) }
    val sorted = remember(apps) { apps.sortedByDescending { it.pkg in limits } }
    val shown = remember(sorted, query) {
        if (query.isBlank()) sorted else sorted.filter { it.label.contains(query, ignoreCase = true) }
    }
    val usedUp = limits.count { (pkg, m) -> (usage[pkg] ?: 0L) >= m * 60_000L }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Card1).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text("Apps with a limit", color = TextDim, fontSize = 12.sp)
                    Text(limits.size.toString(), color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
                }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Card1).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text("Used up today", color = TextDim, fontSize = 12.sp)
                    Text(
                        usedUp.toString(), color = if (usedUp > 0) Danger else TextMain,
                        fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Display
                    )
                }
            }
        }
        item { Box(Modifier.padding(vertical = 4.dp)) { SearchBox(query) { query = it } } }
        if (loading) item { Loading() }
        items(shown, key = { it.pkg }) { app ->
            val limit = limits[app.pkg]
            val usedMs = usage[app.pkg] ?: 0L
            val frac = if (limit != null) usedMs.toFloat() / (limit * 60_000f) else 0f
            val sub = when {
                limit == null -> "Used ${formatMinutes(usedMs)} today"
                frac >= 1f -> "${formatMinutes(limit * 60_000L)} used · blocked till midnight"
                else -> "${formatMinutes(usedMs)} of ${formatMinutes(limit * 60_000L)} today"
            }
            Column(
                Modifier
                    .card()
                    .clickable { editing = app }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, color = TextMain, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(sub, color = TextDim, fontSize = 13.sp)
                    }
                    Box(
                        Modifier.height(34.dp).clip(RoundedCornerShape(10.dp)).background(Card2).padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (limit != null) formatMinutes(limit * 60_000L) else "Set",
                            color = if (limit != null) Mint else Indigo, fontWeight = FontWeight.Bold, fontSize = 14.sp
                        )
                    }
                }
                if (limit != null) {
                    val color = when {
                        frac >= 1f -> Danger
                        frac >= 0.8f -> Warn
                        else -> Indigo
                    }
                    Bar(frac, color, Modifier.padding(top = 8.dp))
                }
            }
        }
        item {
            Text(
                "Tap an app to set its limit. Limits reset every midnight.",
                color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }

    editing?.let { app ->
        var text by remember(app.pkg) { mutableStateOf((limits[app.pkg] ?: 30).toString()) }
        val value = text.toIntOrNull() ?: 0
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Daily limit: ${app.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberBox("Minutes per day", text, { text = it.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth())
                    Slider(
                        value = value.coerceIn(5, 480).toFloat(),
                        onValueChange = { text = ((it / 5).roundToInt() * 5).toString() },
                        valueRange = 5f..480f
                    )
                    if (app.pkg in limits) {
                        TextButton(onClick = { onSet(app.pkg, null); editing = null }) {
                            Text("Remove limit", color = Danger)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = value in 1..1440,
                    onClick = { onSet(app.pkg, value); editing = null }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

// ---------------------------------------------------------------- Stats

@Composable
private fun StatsTab(apps: List<AppInfo>, usage: Map<String, Long>, usageOk: Boolean, tick: Int) {
    val ctx = LocalContext.current
    if (!usageOk) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Allow Usage access (Settings tab) to see your screen time.", color = TextDim, textAlign = TextAlign.Center)
        }
        return
    }
    val byPkg = remember(apps) { apps.associateBy { it.pkg } }
    val rows = remember(usage, byPkg) {
        usage.filter { it.key in byPkg && it.value >= 60_000 }.toList().sortedByDescending { it.second }
    }
    val total = rows.sumOf { it.second }
    val max = rows.firstOrNull()?.second ?: 1L

    var week by remember { mutableStateOf<List<Stats.Day>>(emptyList()) }
    var unlocks by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(tick, apps) {
        if (apps.isNotEmpty()) {
            val keep = apps.map { it.pkg }.toSet()
            week = withContext(Dispatchers.IO) { Stats.week(ctx, keep) }
            unlocks = withContext(Dispatchers.IO) { Stats.unlocksToday(ctx) }
        }
    }
    val lockedToday = remember(tick) { Stats.lockedToday(ctx) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(Modifier.card(20.dp).padding(horizontal = 18.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("Today's screen time", color = TextDim, fontSize = 13.sp)
                        Text(formatMinutes(total), color = TextMain, fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
                    }
                    val prev = week.dropLast(1).map { it.ms }.filter { it > 0 }
                    if (prev.isNotEmpty() && total > 0) {
                        val avg = prev.average()
                        val pct = ((total - avg) / avg * 100).roundToInt()
                        Text(
                            (if (pct <= 0) "↓ " else "↑ ") + "${abs(pct)}% vs avg",
                            color = if (pct <= 0) Mint else Warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }
                if (week.isNotEmpty()) {
                    val top = week.maxOf { it.ms }.coerceAtLeast(1L)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        week.forEach { d ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier
                                        .width(22.dp)
                                        .height((80f * d.ms / top).coerceAtLeast(4f).dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (d.isToday) Indigo else Outline)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(d.label, color = TextDim, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Card1).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("Phone unlocks", color = TextDim, fontSize = 12.sp)
                    Text(unlocks?.toString() ?: "—", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
                }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Card1).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("Locked today", color = TextDim, fontSize = 12.sp)
                    Text(formatMinutes(lockedToday), color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
                }
            }
        }
        item { SectionLabel("Most used") }
        if (rows.isEmpty()) item { Text("No usage yet today.", color = TextDim, modifier = Modifier.padding(8.dp)) }
        items(rows, key = { it.first }) { (pkg, ms) ->
            val app = byPkg.getValue(pkg)
            Column(Modifier.card().padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app, 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(app.label, Modifier.weight(1f), color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatMinutes(ms), color = Mint, fontWeight = FontWeight.Bold)
                }
                Bar(ms.toFloat() / max.toFloat(), Indigo, Modifier.padding(top = 10.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- Settings

@Composable
private fun PermRow(title: String, ok: Boolean, action: String, onAction: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !ok, onClick = onAction)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(if (ok) R.drawable.ic_check_circle else R.drawable.ic_warn_circle), null,
            tint = if (ok) Mint else Danger, modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(title, color = TextMain, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(
            if (ok) "On" else action,
            color = if (ok) Mint else Indigo, fontSize = if (ok) 12.sp else 14.sp,
            fontWeight = if (ok) FontWeight.Normal else FontWeight.Bold
        )
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .card()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) TextMain else TextDim, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextDim, fontSize = 13.sp)
        }
        MSwitch(checked, enabled = enabled, onChange = onChange)
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier
            .card()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextMain, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Text(action, color = Indigo, fontWeight = FontWeight.Bold)
    }
}

@SuppressLint("BatteryLife")
@Composable
private fun SettingsTab(
    apps: List<AppInfo>,
    usageOk: Boolean,
    a11yOk: Boolean,
    adminOk: Boolean,
    batteryOk: Boolean,
    phoneOk: Boolean,
    notifOk: Boolean,
) {
    val ctx = LocalContext.current
    var allowCalls by remember { mutableStateOf(Prefs.allowCalls(ctx)) }
    var blockShade by remember { mutableStateOf(Prefs.blockShade(ctx)) }
    var screenOff by remember { mutableStateOf(Prefs.screenOff(ctx)) }
    var allowed by remember { mutableStateOf(Prefs.allowedApps(ctx)) }
    var pickAllowed by remember { mutableStateOf(false) }
    var editContacts by remember { mutableStateOf(false) }
    var contacts by remember { mutableStateOf(Prefs.quickContacts(ctx)) }
    var notifyBefore by remember { mutableIntStateOf(Schedules.notifyBefore(ctx)) }
    var blockShorts by remember { mutableStateOf(Prefs.blockShorts(ctx)) }
    var blockReels by remember { mutableStateOf(Prefs.blockReels(ctx)) }
    var blockFbReels by remember { mutableStateOf(Prefs.blockFbReels(ctx)) }
    var appLock by remember { mutableStateOf(Prefs.appLock(ctx)) }
    var sites by remember { mutableStateOf(Prefs.blockedSites(ctx).sorted()) }
    var editSites by remember { mutableStateOf(false) }
    val activity = ctx as? MainActivity

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data ?: return@rememberLauncherForActivityResult
        try {
            ctx.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0) ?: ""
                    val num = c.getString(1) ?: ""
                    if (num.isNotBlank()) {
                        Prefs.addQuickContact(ctx, name.ifBlank { num }, num)
                        contacts = Prefs.quickContacts(ctx)
                    }
                }
            }
        } catch (e: Exception) {
            // couldn't read the contact
        }
    }

    fun open(intent: Intent) {
        try {
            ctx.startActivity(intent)
        } catch (e: Exception) {
            ctx.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionLabel("Permissions")
        Column(Modifier.card().padding(horizontal = 14.dp, vertical = 4.dp)) {
            PermRow("Accessibility service", a11yOk, "Turn on") { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            PermRow("Usage access", usageOk, "Allow") { open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            PermRow("Uninstall protection", adminOk, "Activate") { open(Admin.requestIntent(ctx)) }
            PermRow("Phone & notifications", phoneOk && notifOk, "Allow") {
                val list = mutableListOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)
                if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
                permLauncher.launch(list.toTypedArray())
            }
            PermRow("Unrestricted battery", batteryOk, "Allow") {
                open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
            }
        }
        if (!a11yOk) {
            Column(Modifier.card(color = Color(0xFF3A1626)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Accessibility greyed out? (Android 13+)", color = TextMain, fontWeight = FontWeight.Medium)
                Text("Open App info → ⋮ menu (top right) → Allow restricted settings, then try again.", color = Color(0xFFFFDADF), fontSize = 13.sp)
                TextButton(onClick = {
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }) { Text("Open App info") }
            }
        }

        SectionLabel("App lock")
        ToggleRow(
            "Fingerprint lock",
            "Fingerprint or screen lock needed to open StayOut",
            appLock
        ) { on ->
            if (activity == null) return@ToggleRow
            if (on) {
                if (!activity.canUseAppLock()) {
                    Toast.makeText(ctx, "Set up a fingerprint or screen lock in phone Settings first", Toast.LENGTH_LONG).show()
                } else {
                    activity.authenticate {
                        appLock = true
                        Prefs.setAppLock(ctx, true)
                    }
                }
            } else if (!strictDenied(ctx)) {
                activity.authenticate {
                    appLock = false
                    Prefs.setAppLock(ctx, false)
                }
            }
        }

        SectionLabel("Websites")
        LinkRow(
            "Blocked websites",
            if (sites.isEmpty()) "Sites of blocked apps are blocked too (Chrome, Samsung, Firefox…)"
            else sites.joinToString(" · "),
            "Edit"
        ) { editSites = true }

        SectionLabel("Short videos")
        ToggleRow("Block YouTube Shorts", "Also Morphe / ReVanced YouTube. Normal videos still work", blockShorts) {
            if (it || !strictDenied(ctx)) {
                blockShorts = it; Prefs.setBlockShorts(ctx, it)
            }
        }
        ToggleRow("Block Instagram Reels", "Feed, stories and messages still work", blockReels) {
            if (it || !strictDenied(ctx)) {
                blockReels = it; Prefs.setBlockReels(ctx, it)
            }
        }
        ToggleRow("Block Facebook Reels", "Feed, messages and Marketplace still work", blockFbReels) {
            if (it || !strictDenied(ctx)) {
                blockFbReels = it; Prefs.setBlockFbReels(ctx, it)
            }
        }

        SectionLabel("During a lock")
        ToggleRow("Allow phone calls", "Built-in dialer + incoming calls", allowCalls) {
            allowCalls = it; Prefs.setAllowCalls(ctx, it)
        }
        ToggleRow("Block notification panel", "Closes it as soon as it's pulled down", blockShade) {
            if (it || !strictDenied(ctx)) {
                blockShade = it; Prefs.setBlockShade(ctx, it)
            }
        }
        ToggleRow(
            "Turn screen off when lock starts",
            if (adminOk) "Feels like a real lock" else "Needs uninstall protection",
            screenOff && adminOk, enabled = adminOk
        ) { screenOff = it; Prefs.setScreenOff(ctx, it) }
        val names = apps.filter { it.pkg in allowed }.joinToString(" · ") { it.label }
        LinkRow("Allowed apps", if (names.isEmpty()) "None – everything is blocked" else names, "Edit") {
            if (!strictDenied(ctx)) pickAllowed = true
        }
        LinkRow(
            "Quick-call contacts",
            if (contacts.isEmpty()) "One-tap buttons in the lock-screen dialer" else contacts.joinToString(" · ") { it.first },
            "Edit"
        ) { editContacts = true }
        Row(
            Modifier.card().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Warn before scheduled lock", color = TextMain, fontWeight = FontWeight.Medium)
                Text("Notification before it starts", color = TextDim, fontSize = 13.sp)
            }
            val steps = listOf(0, 5, 10, 15, 30)
            Box(
                Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (notifyBefore > 0) Indigo else Card2)
                    .clickable {
                        val next = steps[(steps.indexOf(notifyBefore).coerceAtLeast(0) + 1) % steps.size]
                        notifyBefore = next
                        Schedules.setNotifyBefore(ctx, next)
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (notifyBefore == 0) "Off" else "$notifyBefore min",
                    color = if (notifyBefore > 0) Ink else TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }

        SectionLabel("How strong is it?")
        Box(Modifier.card().padding(14.dp)) {
            Text(
                "During a lock a full-screen cover sits above every app, the status bar and the navigation bar. " +
                    "Calls only get through while a call is ringing or active, or from the built-in dialer. " +
                    "After a restart the lock is back before you even unlock the phone. " +
                    "Only Safe Mode (a special boot) can get around it.",
                color = TextDim, fontSize = 13.sp
            )
        }
        val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() }
        Column(
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("StayOut $version", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Developed by Mostakim Alam", color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }

    if (pickAllowed) {
        AlertDialog(
            onDismissRequest = { pickAllowed = false },
            title = { Text("Allowed during lock") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(apps, key = { it.pkg }) { app ->
                        val on = app.pkg in allowed
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    Prefs.setAllowed(ctx, app.pkg, !on); allowed = Prefs.allowedApps(ctx)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(app, 32.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(app.label, Modifier.weight(1f))
                            Checkbox(checked = on, onCheckedChange = {
                                Prefs.setAllowed(ctx, app.pkg, it); allowed = Prefs.allowedApps(ctx)
                            })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickAllowed = false }) { Text("Done") } }
        )
    }

    if (editSites) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editSites = false },
            title = { Text("Blocked websites") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Works in Chrome, Samsung Internet, Firefox, Edge, Brave, Opera and others. " +
                            "Blocked apps' own sites (facebook.com, youtube.com…) are blocked automatically.",
                        color = TextDim, fontSize = 13.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            NumberBox("Website", input, { input = it.trim() }, Modifier.fillMaxWidth(), KeyboardType.Uri)
                        }
                        TextButton(onClick = {
                            val d = Sites.normalize(input)
                            if (d == null) {
                                Toast.makeText(ctx, "Type a website like example.com", Toast.LENGTH_SHORT).show()
                            } else {
                                Prefs.setSiteBlocked(ctx, d, true)
                                sites = Prefs.blockedSites(ctx).sorted()
                                input = ""
                            }
                        }) { Text("Add") }
                    }
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(sites, key = { it }) { d ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(d, color = TextMain, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    if (!strictDenied(ctx)) {
                                        Prefs.setSiteBlocked(ctx, d, false)
                                        sites = Prefs.blockedSites(ctx).sorted()
                                    }
                                }) { Text("Remove", color = Danger) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editSites = false }) { Text("Done") } }
        )
    }

    if (editContacts) {
        AlertDialog(
            onDismissRequest = { editContacts = false },
            title = { Text("Quick-call contacts") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (contacts.isEmpty()) Text("No contacts yet.", color = TextDim)
                    contacts.forEach { (name, num) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(name, color = TextMain)
                                Text(num, color = TextDim, fontSize = 13.sp)
                            }
                            TextButton(onClick = {
                                Prefs.removeQuickContact(ctx, name, num)
                                contacts = Prefs.quickContacts(ctx)
                            }) { Text("Remove", color = Danger) }
                        }
                    }
                    TextButton(onClick = {
                        try {
                            pickContact.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                        } catch (e: Exception) {
                            // no contacts app
                        }
                    }) {
                        Icon(painterResource(R.drawable.ic_plus), null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add contact")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editContacts = false }) { Text("Done") } }
        )
    }
}

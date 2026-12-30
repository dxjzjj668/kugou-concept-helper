package com.dxjzjj.kgconcept.autosign.ui

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.dxjzjj.kgconcept.autosign.SettingsProvider
import com.dxjzjj.kgconcept.autosign.audio.AudioConverter
import com.dxjzjj.kgconcept.autosign.audio.AudioFormat
import com.dxjzjj.kgconcept.autosign.audio.AudioProbe
import com.dxjzjj.kgconcept.autosign.audio.AudioProbeResult
import com.dxjzjj.kgconcept.autosign.audio.ProtectedFormat
import com.dxjzjj.kgconcept.autosign.audio.TargetFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.StrokeCap
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.InputField
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.EdgeLightSource
import top.yukonga.miuix.kmp.material.EdgePeak
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import com.dxjzjj.kgconcept.autosign.ui.liquid.lens
import com.dxjzjj.kgconcept.autosign.ui.liquid.vibrancy
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset

private const val KUGOU_PACKAGE = "com.kugou.android.lite"
private const val KUGOU_SUPPORTED = 10860

/** Default download folder of Kugou Concept on Android. */
private const val KUGOU_DOWNLOAD_DIR =
    "/storage/emulated/0/Download/KuGouLite/Music/"

/** Pager page indices. The order is also the left-to-right order on screen. */
private const val TAB_SIGN = 0
private const val TAB_CONVERT = 1
private const val TAB_SETTINGS = 2
private const val TAB_COUNT = 3

/** Sub-pages pushed on top of the tab stack. */
internal enum class SubPage { None, Appearance, Quality, About }

/** One entry of the floating bar; the icon vectors live further down. */
private class TabItem(val label: String, val icon: ImageVector)

private val TAB_ITEMS by lazy {
    listOf(
        TabItem("签到", SignIcon),
        TabItem("转换", ConvertIcon),
        TabItem("设置", SettingsIcon),
    )
}

/**
 * Space left at the end of each scrolling page so the last control can be
 * scrolled clear of the floating navigation bar.
 *
 * The bar sits inside a Box that also applies navigationBarsPadding, so this
 * only has to cover the pill itself plus a little breathing room.
 */
internal val BAR_CLEARANCE = 96.dp

private val AUDIO_EXTENSIONS = setOf(
    "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "ape", "wma", "aiff",
    "kgm", "mgk", "kgma", "vpr", "qmc0", "qmc2", "qmc3", "qmcflac", "qmcogg", "tkm")

/**
 * Playback tiers, mirroring com.kugou.common.entity.h inside the host.
 * The host skips 4 in its own numbering, so Hi-Res is 5, not 4.
 */
internal enum class QualityTier(val value: Int, val label: String, val note: String) {
    STANDARD(1, "标准", "省流量，音质一般"),
    HIGH(2, "高品", "常见的有损高码率"),
    LOSSLESS(3, "无损", "CD 级，多数会员能听"),
    HIRES(5, "Hi-Res", "最高档，需要账号有该权益");

    companion object {
        fun of(value: Int): QualityTier = entries.firstOrNull { it.value == value } ?: HIRES
    }
}

class MainActivity : ComponentActivity() {
    private var pendingInput: ((Uri) -> Unit)? = null
    private var pendingOutput: ((Uri) -> Unit)? = null

    private val openInput = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) pendingInput?.invoke(uri)
        pendingInput = null
    }
    private val openOutput = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: Exception) {
            }
            pendingOutput?.invoke(uri)
        }
        pendingOutput = null
    }

    fun launchInputPicker(onPicked: (Uri) -> Unit) {
        pendingInput = onPicked
        openInput.launch(null)
    }

    fun launchOutputPicker(onPicked: (Uri) -> Unit) {
        pendingOutput = onPicked
        openOutput.launch(null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val appearance = remember { AppearanceState(getSharedPreferences(
                SettingsProvider.PREFS, Context.MODE_PRIVATE)) }
            MiuixTheme(controller = rememberThemeController(appearance)) {
                AppRoot(this, appearance)
            }
        }
    }
}

@Composable
private fun AppRoot(activity: MainActivity, appearance: AppearanceState) {
    val prefs = activity.getSharedPreferences(SettingsProvider.PREFS, Context.MODE_PRIVATE)
    val pager = rememberPagerState(pageCount = { TAB_COUNT })
    val scope = rememberCoroutineScope()
    // Which sub-page is on top, if any. Only one can be open at a time, so a
    // single slot plus its own progress replaces the two booleans this used to
    // hold, and the push animation has somewhere to live.
    var subPage by remember { mutableStateOf(SubPage.None) }
    val subProgress = rememberCardProgress()

    val barEffect = appearance.barEffect
    val floatingBar = appearance.floatingBar
    // The glass rim is much brighter on a light background than a dark one.
    val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()

    // The page is parked into a layer backdrop so the bar can sample it.
    val pageBackdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)

    // Automatic update check: at most once a day, only when the user left it on.
    // Runs off the main thread and says nothing unless there is something to do,
    // so a normal launch is unchanged.
    LaunchedEffect(Unit) {
        if (!UpdateChecker.autoCheckEnabled(prefs) || !UpdateChecker.dueForAutoCheck(prefs)) {
            return@LaunchedEffect
        }
        val version = UpdateChecker.installedVersion(activity)
        if (version.isBlank()) return@LaunchedEffect
        val outcome = UpdateChecker.check(version)
        if (!outcome.ok) return@LaunchedEffect
        UpdateChecker.rememberCheck(prefs, outcome.latestVersion)
        if (outcome.hasUpdate) {
            android.widget.Toast.makeText(
                activity,
                "有新版本 ${outcome.latestVersion}，可到「设置 → 关于」查看",
                android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun openSub(page: SubPage) {
        subPage = page
        subProgress.snapTo(0f)
        subProgress.animateTo(1f)
    }

    /** Close through the animation; the slot is cleared by its completion. */
    fun closeSub() {
        subProgress.animateTo(0f) { subPage = SubPage.None }
    }

    // System back and the on-screen arrow both go through closeSub, so a card
    // half-dragged out never gets stranded on screen.
    androidx.activity.compose.BackHandler(enabled = subPage != SubPage.None) { closeSub() }

    // No Scaffold: the top bar has to live inside the receding layer, otherwise
    // a pushing card slides under it and the illusion of one sheet covering
    // another breaks. SmallTopAppBar applies its own status-bar inset.
    Box(modifier = Modifier.fillMaxSize()) {
        // Page content extends to the very bottom edge so the floating bar
        // overlaps it, which is the point of a backdrop-blurring bar.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(pageBackdrop)
                // The whole tab stack — top bar included — recedes while a card
                // covers it.
                .cardBehind { subProgress.value }) {
            Column(modifier = Modifier.fillMaxSize()) {
                SmallTopAppBar(title = "酷狗概念助手")
                // Three tabs as a swipeable pager: the page follows the finger
                // and the bar indicator below reads currentPageOffsetFraction, so
                // the highlight tracks the drag instead of jumping at the end.
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    // A card on top owns the gesture, and inside a page a
                    // vertical scroll must win over the horizontal drag.
                    userScrollEnabled = subPage == SubPage.None,
                    // Pager centres its pages vertically by default, which turns
                    // a short page (the sign tab) into a block floating in the
                    // middle of the screen. Pages must start at the top.
                    verticalAlignment = Alignment.Top,
                ) { index ->
                    // fillMaxSize so the page itself owns the full height and the
                    // padding lands inside it; without it the column wraps its
                    // content and Alignment.Top has nothing to align.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                    ) {
                        when (index) {
                            TAB_SIGN -> SignTab(activity, prefs)
                            TAB_CONVERT -> ConvertTab(activity, prefs)
                            else -> SettingsTab(
                                activity, prefs,
                                onOpenAppearance = { openSub(SubPage.Appearance) },
                                onOpenQuality = { openSub(SubPage.Quality) },
                                onOpenAbout = { openSub(SubPage.About) },
                            )
                        }
                    }
                }
            }
        }

        // The pushing card lives above the tab stack but below the bar, so the
        // bar keeps floating over it exactly as it does over a tab.
        if (subPage != SubPage.None) {
            PushCard(
                progress = { subProgress.value },
                onGrab = subProgress::grab,
                onDragBy = subProgress::dragBy,
                onRelease = { velocity ->
                    if (shouldCloseCard(subProgress.value, velocity)) {
                        subProgress.animateTo(0f) { subPage = SubPage.None }
                    } else {
                        subProgress.animateTo(1f)
                    }
                },
            ) {
                // The card covers the status bar too, so its own header needs the
                // inset that the top bar used to provide.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp),
                ) {
                    when (subPage) {
                        SubPage.Appearance -> AppearanceScreen(appearance) { closeSub() }
                        SubPage.Quality -> QualityScreen(activity, prefs) { closeSub() }
                        SubPage.About -> AboutScreen(activity, prefs) { closeSub() }
                        SubPage.None -> Unit
                    }
                }
            }
        }
        // Floating capsule: blur, lift saturation, bend the backdrop around the rim with a lens shader, then light the edge.
        val shape: Shape = if (floatingBar) CircleShape else RectangleShape
        val glass = barEffect == BarEffect.LiquidGlass
        val surfaceColor = MiuixTheme.colorScheme.surfaceContainer

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = if (floatingBar) 16.dp else 0.dp)
                .padding(bottom = if (floatingBar) 12.dp else 0.dp)
                .dropShadow(
                    shape = shape,
                    shadow = Shadow(
                        radius = if (glass) 16.dp else 10.dp,
                        color = Color.Black,
                        alpha = if (darkTheme) 0.22f else 0.12f,
                    ),
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .then(
                        if (barEffect.needsRenderEffect) {
                            Modifier.drawBackdrop(
                                backdrop = pageBackdrop,
                                shape = { shape },
                                effects = {
                                    vibrancy()
                                    if (glass) {
                                        blur(4.dp.toPx(), 4.dp.toPx())
                                        lens(
                                            refractionHeight = 24.dp.toPx(),
                                            refractionAmount = 24.dp.toPx(),
                                        )
                                    } else {
                                        blur(18.dp.toPx(), 18.dp.toPx())
                                    }
                                },
                                onDrawFront = {
                                    if (glass) {
                                        drawEdgeStroke(
                                            shape = shape,
                                            stroke = if (darkTheme) darkRim else lightRim,
                                            alpha = 0.75f,
                                        )
                                    }
                                },
                                onDrawSurface = {
                                    drawRect(
                                        surfaceColor.copy(
                                            alpha = when (barEffect) {
                                                BarEffect.LiquidGlass -> 0.40f
                                                BarEffect.Blur -> 0.70f
                                                else -> 0.98f
                                            }))
                                },
                            )
                        } else {
                            Modifier.background(
                                surfaceColor.copy(alpha = 0.98f), shape)
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val slotWidth = maxWidth / 3
                        Box(
                            modifier = Modifier
                                // The lambda form of offset() runs in the layout
                                // phase, so reading the pager position inside it
                                // moves the pill without recomposing the bar.
                                //
                                // Do NOT replace this with a hand-rolled
                                // Modifier.layout { }: a plain layout modifier
                                // reads the snapshot state but never subscribes
                                // to it, so the pill silently stopped moving
                                // while the page changed underneath it.
                                .offset {
                                    val pagePosition =
                                        pager.currentPage + pager.currentPageOffsetFraction
                                    androidx.compose.ui.unit.IntOffset(
                                        (slotWidth * pagePosition).roundToPx(), 0)
                                }
                                .width(slotWidth)
                                .height(56.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Read only currentPage here. PagerState.currentPage is
                        // already "the page closest to the snap position", so it
                        // flips at the halfway point and is the correct selection
                        // test on its own. The old code also read
                        // currentPageOffsetFraction alongside it, and that value
                        // changes on every frame of every swipe — which meant the
                        // whole bar recomposed continuously just to decide which
                        // icon was tinted.
                        val currentPage = pager.currentPage
                        TAB_ITEMS.forEachIndexed { index, item ->
                            NavTab(
                                selected = currentPage == index,
                                icon = item.icon,
                                label = item.label,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    // Tapping the bar while a card covers the tabs
                                    // must dismiss it, not scroll a page nobody
                                    // can see.
                                    if (subPage != SubPage.None) {
                                        closeSub()
                                    } else {
                                        scope.launch { pager.animateScrollToPage(index) }
                                    }
                                })
                        }
                    }
                }
            }
        }
    }
}

/** Rim light for a light background: nearly white along the top. */private val lightRim = EdgeStroke(
    width = 1.dp,
    bevel = 2.dp,
    color = Color.White.copy(alpha = 0.85f),
    primary = EdgeLightSource(0.5f, -0.3f, -0.05f),
    secondary = EdgeLightSource(0.5f, 0.8f, -0.5f, intensity = 0.4f),
    peak = EdgePeak.Dual,
)

/** Rim light for a dark background: dimmer so it does not blow out. */
private val darkRim = EdgeStroke(
    width = 1.dp,
    bevel = 2.dp,
    color = Color.White.copy(alpha = 0.30f),
    primary = EdgeLightSource(0.5f, -0.3f, -0.05f),
    secondary = EdgeLightSource(0.5f, 0.8f, -0.5f, intensity = 0.4f),
    peak = EdgePeak.Dual,
)


/**
 * One tab inside the floating pill.
 *
 * The selected tab gets a pill-shaped highlight tinted with the theme colour,
 * and its icon and label switch to the same colour. Animation is a short
 * colour tween so switching does not flash.
 */
@Composable
private fun NavTab(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    glass: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = MiuixTheme.colorScheme.primary
    val idle = MiuixTheme.colorScheme.onSurfaceContainerVariant
    val contentColor by animateColorAsState(
        targetValue = if (selected) accent else idle,
        animationSpec = tween(180),
        label = "navTint")

    Box(
        modifier = modifier
            .height(56.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            androidx.compose.foundation.Image(
                imageVector = icon,
                contentDescription = label,
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(contentColor),
                modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(3.dp))
            Text(
                label,
                style = MiuixTheme.textStyles.body2,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Visible)
        }
    }
}


/** Gear glyph for the settings tab. */
internal val SettingsIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Settings", defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f).apply {
        // A ring plus four teeth; drawn as one stroked path.
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        ) {
            // Outer ring approximated with two arcs.
            moveTo(15.5f, 12f)
            arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 12f)
            arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 12f)
            close()
            // Teeth.
            moveTo(12f, 3f); lineTo(12f, 6f)
            moveTo(12f, 18f); lineTo(12f, 21f)
            moveTo(3f, 12f); lineTo(6f, 12f)
            moveTo(18f, 12f); lineTo(21f, 12f)
        }
    }.build()
}

/**
 * Icons for the floating navigation bar.
 *
 * Miuix ships only a handful of glyphs and this project carries no material-icons
 * dependency, so both marks are declared as 24x24 vector paths here.
 */
internal val SignIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Sign", defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        ) {
            // Calendar frame and header line.
            moveTo(4f, 6f); lineTo(20f, 6f)
            lineTo(20f, 20f); lineTo(4f, 20f); close()
            moveTo(4f, 10f); lineTo(20f, 10f)
            // Two hanging rings.
            moveTo(8.5f, 3f); lineTo(8.5f, 7f)
            moveTo(15.5f, 3f); lineTo(15.5f, 7f)
            // A tick inside the body.
            moveTo(9f, 15f); lineTo(11f, 17f); lineTo(15.5f, 12.5f)
        }
    }.build()
}

internal val ConvertIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Convert", defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
        ) {
            // Three bars of different heights, like a level meter.
            moveTo(5f, 10f); lineTo(5f, 14f)
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(19f, 8.5f); lineTo(19f, 15.5f)
        }
    }.build()
}

@Composable
private fun SignTab(activity: MainActivity, prefs: SharedPreferences) {
    var autoEnabled by remember { mutableStateOf(!prefs.getBoolean("disabled", false)) }
    var lastResult by remember { mutableStateOf(prefs.getString("result", "").orEmpty()) }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                "disabled" -> autoEnabled = !prefs.getBoolean("disabled", false)
                "result" -> lastResult = prefs.getString("result", "").orEmpty()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // Re-check while the screen is alive. The common flow is: open the module,
    // see "not installed", go install Kugou, come back. Without a listener this
    // banner stayed red until the whole app was killed, because the check only
    // ran during the first composition.
    var compatible by remember { mutableStateOf(hostCompatible(activity)) }
    DisposableEffect(activity) {
        // Package changes are delivered as a broadcast; the same receiver also
        // fires when the host is uninstalled or updated, so the banner can go
        // back to red on its own.
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                val pkg = intent?.data?.schemeSpecificPart
                // null = the whole package list changed (rare), so re-check anyway.
                if (pkg == null || pkg == KUGOU_PACKAGE) {
                    compatible = hostCompatible(activity)
                }
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_PACKAGE_ADDED)
            addAction(android.content.Intent.ACTION_PACKAGE_REMOVED)
            addAction(android.content.Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        // A dual-SIM/HyperOS install can fire this from another process, so the
        // flag has to be present on both the filter and the registration.
        androidx.core.content.ContextCompat.registerReceiver(
            activity, receiver, filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { activity.unregisterReceiver(receiver) }
    }

    val heroState = resolveSignState(compatible, autoEnabled)
    val heroHeadline = when (heroState) {
        SignState.Active -> "模块已启用"
        SignState.Paused -> "自动签到已暂停"
        SignState.Unavailable -> "未检测到酷狗概念版"
    }
    val heroDetail = when (heroState) {
        SignState.Active -> "打开酷狗概念版时会自动领取当日概念 VIP"
        SignState.Paused -> "开关关闭，签到不会执行"
        SignState.Unavailable -> "请先安装酷狗概念版 3.4.4（10860）"
    }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        SignStatusHero(
            state = heroState,
            headline = heroHeadline,
            detail = heroDetail,
            lastResult = lastResult,
        )
        Spacer(Modifier.height(14.dp))
        Card {
            SwitchPreference(
                title = "自动签到",
                summary = "打开酷狗概念版时自动领取当日概念 VIP",
                checked = autoEnabled,
                onCheckedChange = { enable ->
                    autoEnabled = enable
                    activity.getSharedPreferences(SettingsProvider.PREFS, Context.MODE_PRIVATE)
                        .edit().putBoolean("disabled", !enable).apply()
                    val extras = Bundle().apply { putBoolean("disabled", !enable) }
                    try {
                        activity.contentResolver.call(SettingsProvider.URI, "set_disabled", null, extras)
                    } catch (_: Exception) {
                    }
                })
        }
        Spacer(Modifier.height(12.dp))
        Card {
            ArrowPreference(
                title = "立即手动签到一次",
                summary = "点这里，然后马上打开酷狗概念版，即使开关关闭也会执行",
                onClick = {
                    try {
                        activity.contentResolver.call(SettingsProvider.URI, "request_manual", null, null)
                    } catch (_: Exception) {
                    }
                    // A toast instead of a status line: the status card is gone,
                    // and this is a one-shot confirmation anyway.
                    android.widget.Toast.makeText(
                        activity,
                        "已排队：请现在打开酷狗概念版完成领取",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                })
        }
        // Leave room for the floating bar, which overlaps the content instead
        // of reserving a strip at the bottom.
        Spacer(Modifier.height(BAR_CLEARANCE))
    }
}

@Composable
private fun SettingsTab(activity: MainActivity, prefs: SharedPreferences,
                       onOpenAppearance: () -> Unit, onOpenQuality: () -> Unit,
                       onOpenAbout: () -> Unit) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Card {
            ArrowPreference(
                title = "主题设置",
                summary = "配色、Monet、自定义主题色、模糊、悬浮底栏",
                onClick = onOpenAppearance)
        }
        Spacer(Modifier.height(12.dp))
        Card {
            ArrowPreference(
                title = "音质设置",
                summary = "Hi-Res 显示、目标档位、锁定与自动抬起",
                onClick = onOpenQuality)
        }
        Spacer(Modifier.height(12.dp))
        Card {
            ArrowPreference(
                title = "关于",
                summary = "这个模块做什么、检查更新、自动检查更新",
                onClick = onOpenAbout)
        }
        Spacer(Modifier.height(12.dp))
        Spacer(Modifier.height(BAR_CLEARANCE))
    }
}

/** True when Kugou Concept 3.4.4 is installed and the version matches. */
private fun hostCompatible(activity: MainActivity): Boolean = try {
    val info = activity.packageManager.getPackageInfo(KUGOU_PACKAGE, 0)
    @Suppress("DEPRECATION")
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) {
        info.longVersionCode.toInt()
    } else {
        info.versionCode
    }
    code == KUGOU_SUPPORTED
} catch (_: PackageManager.NameNotFoundException) {
    false
}


/**
 * One scanned file.
 *
 * [name] is cached here on purpose: reading DocumentFile.name goes through the
 * ContentResolver, and doing that inside composition (once per row per
 * recomposition) is what made the list feel laggy.
 */
private data class AudioEntry(
    val file: DocumentFile,
    val name: String,
    val size: Long,
    val format: AudioFormat,
    val protectedFormat: ProtectedFormat = ProtectedFormat.UNSUPPORTED) {

    val key: String get() = file.uri.toString()
}

@Composable
private fun ConvertTab(activity: MainActivity, prefs: SharedPreferences) {
    val scope = rememberCoroutineScope()
    var inputName by remember { mutableStateOf<String?>(null) }
    var outputName by remember { mutableStateOf<String?>(null) }
    var outputUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var target by remember {
        mutableStateOf(
            runCatching { TargetFormat.valueOf(prefs.getString("target_format", "")!!) }
                .getOrDefault(TargetFormat.MP3))
    }
    val entries = remember { mutableStateListOf<AudioEntry>() }
    val statuses = remember { mutableStateMapOf<String, String>() }
    // Which files the user ticked.
    val selected = remember { mutableStateListOf<String>() }
    // Progress state for the running batch.
    var doneCount by remember { mutableStateOf(0) }
    var totalCount by remember { mutableStateOf(0) }
    var currentName by remember { mutableStateOf("") }
    // Search filter over the scanned file list.
    var query by remember { mutableStateOf("") }

    // Recompute only when the file list or the query actually changes. The old
    // version called entries.toList() on every recomposition, copying the whole
    // list each frame.
    //
    // The cache key is the list's content hash, not just its size: rescanning a
    // folder that happens to hold the same number of files as the last one used
    // to keep the previous folder's rows on screen, because the key did not
    // change. List content is a strong key here — SnapshotStateList recomputes
    // its hashCode in O(n) and n is a few hundred at most.
    val visibleEntries = remember(entries.toList(), query) {
        val q = query.trim()
        if (q.isEmpty()) entries.toList()
        else entries.filter { it.name.contains(q, ignoreCase = true) }
    }
    // Hash set rebuilt only when the selection changes; used for the O(1)
    // membership tests that every visible row performs.
    val selectedKeys = remember(selected.toList()) { selected.toHashSet() }

    // Restore the remembered output folder.
    //
    // This used to run as a plain `if` in the composable body, which meant it
    // wrote state during composition and called into the ContentResolver there
    // too. That was survivable while the page was only composed when selected,
    // but the pager keeps its neighbours composed, so it now runs on every app
    // start and every swipe. Uri.parse is cheap enough to keep in the
    // initialiser; resolving the display name is IPC and moves to an effect.
    val savedOutput = remember { prefs.getString("output_tree", null) }
    LaunchedEffect(savedOutput) {
        if (outputUri == null && savedOutput != null) {
            outputUri = Uri.parse(savedOutput)
            outputName = withContext(Dispatchers.IO) {
                DocumentFile.fromTreeUri(activity, Uri.parse(savedOutput))?.name
            }
        }
    }

    // Runs the converter over a given list, updating progress as it goes.
    fun runConversion(items: List<AudioEntry>) {
        val targetUri = outputUri
        if (targetUri == null) {
            message = "请先选择输出文件夹"
            return
        }
        if (items.isEmpty()) {
            message = "请先勾选要转换的文件"
            return
        }
        val outDir = DocumentFile.fromTreeUri(activity, targetUri)
        if (outDir == null || !outDir.canWrite()) {
            message = "输出文件夹不可写，请重新选择"
            return
        }
        busy = true
        doneCount = 0
        totalCount = items.size
        currentName = ""
        message = "准备转换…"
        scope.launch(Dispatchers.IO) {
            var ok = 0
            var skipped = 0
            var failed = 0
            var processed = 0
            try {
                for (entry in items) {
                    val key = entry.key
                    withContext(Dispatchers.Main) {
                        currentName = entry.file.name ?: ""
                    }
                    if (entry.format == AudioFormat.ENCRYPTED &&
                        !entry.protectedFormat.isSupported) {
                        skipped++
                        processed++
                        withContext(Dispatchers.Main) {
                            statuses[key] = "未识别的加密容器，没有对应解码器"
                            doneCount = processed
                        }
                        continue
                    }
                    val outcome = AudioConverter.convert(
                        activity, entry.file, outDir, target)
                    processed++
                    withContext(Dispatchers.Main) {
                        statuses[key] = when (outcome) {
                            is AudioConverter.Outcome.Success -> {
                                ok++
                                "成功：${outcome.detail}"
                            }
                            is AudioConverter.Outcome.Skipped -> {
                                skipped++
                                outcome.reason
                            }
                            is AudioConverter.Outcome.Failed -> {
                                failed++
                                outcome.reason
                            }
                        }
                        doneCount = processed
                    }
                }
            } catch (error: Exception) {
                failed++
                withContext(Dispatchers.Main) {
                    message = "转换中断：${error.javaClass.simpleName}"
                }
            } finally {
                withContext(Dispatchers.Main) {
                    busy = false
                    currentName = ""
                    if (!message.startsWith("转换中断")) {
                        message = "转换完成：成功 $ok，跳过 $skipped，失败 $failed"
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = BAR_CLEARANCE + 14.dp)) {
        item {
        Card {
            ArrowPreference(
                title = "选择歌曲文件夹",
                summary = inputName?.let { "当前：$it" }
                    ?: "建议选下列默认目录；若系统不允许选择 Android/data，请选普通音乐文件夹",
                onClick = {
                    activity.launchInputPicker { uri ->
                        inputName = DocumentFile.fromTreeUri(activity, uri)?.name ?: "已选择"
                        busy = true
                        message = "正在扫描音频文件…"
                        entries.clear()
                        statuses.clear()
                        selected.clear()
                        scope.launch(Dispatchers.IO) {
                            try {
                                val found = ArrayList<AudioEntry>()
                                walkTree(activity, DocumentFile.fromTreeUri(activity, uri), found, 0)
                                withContext(Dispatchers.Main) {
                                    entries.addAll(found)
                                    // Everything is ticked by default so the
                                    // old "convert all" behaviour is one tap away.
                                    selected.addAll(found.map { it.key })
                                    message = if (found.isEmpty()) "未在该文件夹中找到音频文件"
                                    else "共发现 ${found.size} 个音频文件，已全部勾选"
                                }
                            } catch (error: Exception) {
                                withContext(Dispatchers.Main) {
                                    message = "扫描失败：${error.javaClass.simpleName}，请重新选择文件夹"
                                }
                            } finally {
                                withContext(Dispatchers.Main) { busy = false }
                            }
                        }
                    }
                })
            ArrowPreference(
                title = "选择输出文件夹",
                summary = outputName?.let { "当前：$it" } ?: "转换结果保存到这里",
                onClick = {
                    activity.launchOutputPicker { uri ->
                        outputUri = uri
                        outputName = DocumentFile.fromTreeUri(activity, uri)?.name ?: "已选择"
                        prefs.edit().putString("output_tree", uri.toString()).apply()
                    }
                })
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    "酷狗概念版默认下载目录",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                Spacer(Modifier.height(2.dp))
                Text(
                    KUGOU_DOWNLOAD_DIR,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.primary)
                Spacer(Modifier.height(2.dp))
                Text(
                    "在文件选择器里进入「下载 / Download → KuGouLite → Music」即可。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("输出格式", style = MiuixTheme.textStyles.subtitle)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            target = TargetFormat.MP3
                            prefs.edit().putString("target_format", target.name).apply()
                        },
                        colors = if (target == TargetFormat.MP3) ButtonDefaults.buttonColorsPrimary()
                        else ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f)) { Text("MP3") }
                    Button(
                        onClick = {
                            target = TargetFormat.M4A
                            prefs.edit().putString("target_format", target.name).apply()
                        },
                        colors = if (target == TargetFormat.M4A) ButtonDefaults.buttonColorsPrimary()
                        else ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f)) { Text("M4A") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            target = TargetFormat.FLAC
                            prefs.edit().putString("target_format", target.name).apply()
                        },
                        colors = if (target == TargetFormat.FLAC) ButtonDefaults.buttonColorsPrimary()
                        else ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f)) { Text("FLAC") }
                    Button(
                        onClick = {
                            target = TargetFormat.WAV
                            prefs.edit().putString("target_format", target.name).apply()
                        },
                        colors = if (target == TargetFormat.WAV) ButtonDefaults.buttonColorsPrimary()
                        else ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f)) { Text("WAV") }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        target = TargetFormat.COPY
                        prefs.edit().putString("target_format", target.name).apply()
                    },
                    colors = if (target == TargetFormat.COPY) ButtonDefaults.buttonColorsPrimary()
                    else ButtonDefaults.buttonColors(),
                    modifier = Modifier.fillMaxWidth()) { Text("保持原样（只解密/改扩展名）") }
                Spacer(Modifier.height(6.dp))
                Text(
                    "当前：${target.label}。" + target.note,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                InputField(
                    query = query,
                    onQueryChange = { query = it },
                    onSearch = { },
                    expanded = query.isNotEmpty(),
                    onExpandedChange = { },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth())
                if (query.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (visibleEntries.isEmpty()) "没有匹配「$query」的文件"
                        else "匹配 ${visibleEntries.size} / ${entries.size} 个，已勾选 ${visibleEntries.count { selectedKeys.contains(it.key) }} 个",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val allKeys = visibleEntries.map { it.key }
                            val allSelected = allKeys.isNotEmpty() &&
                                allKeys.all { selectedKeys.contains(it) }
                            if (allSelected) {
                                selected.removeAll(allKeys)
                            } else {
                                selected.addAll(allKeys)
                            }
                        },
                        enabled = !busy && visibleEntries.isNotEmpty(),
                        modifier = Modifier.weight(1f)) {
                        val allKeys = visibleEntries.map { it.key }
                        val allSelected = allKeys.isNotEmpty() &&
                            allKeys.all { selectedKeys.contains(it) }
                        Text(
                            if (allSelected) "取消全选" else
                                if (query.isBlank()) "全选" else "全选筛选结果"
                        )
                    }
                    Button(
                        onClick = { runConversion(entries.filter { selectedKeys.contains(it.key) }) },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        enabled = !busy && selected.isNotEmpty(),
                        modifier = Modifier.weight(1f)) {
                        Text(if (selected.isEmpty()) "开始转换" else "转换选中 ${selected.size} 个")
                    }
                }
                if (totalCount > 0) {
                    Spacer(Modifier.height(10.dp))
                    val ratio = if (totalCount == 0) 0f
                    else doneCount.toFloat() / totalCount.toFloat()
                    LinearProgressIndicator(
                        progress = ratio.coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (busy) {
                            "正在转换 $doneCount / $totalCount" +
                                if (currentName.isNotBlank()) " · $currentName" else ""
                        } else {
                            "已完成 $doneCount / $totalCount"
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                }
            }
        }
        if (message.isNotEmpty()) {
            Text(
                message,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
        }
        Spacer(Modifier.height(8.dp))
        }
        items(visibleEntries, key = { it.key }) { entry ->
            val key = entry.key
            val status = statuses[key]
            val isSelected = selectedKeys.contains(key)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)) {
                Row(modifier = Modifier.padding(14.dp)) {
                    Checkbox(
                        state = if (isSelected) ToggleableState.On else ToggleableState.Off,
                        onClick = {
                            if (isSelected) {
                                selected.remove(key)
                            } else if (!selectedKeys.contains(key)) {
                                selected.add(key)
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.padding(end = 10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            entry.name.ifBlank { "未命名文件" },
                            style = MiuixTheme.textStyles.main,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${formatSize(entry.size)} · " +
                                if (entry.format == AudioFormat.ENCRYPTED &&
                                    entry.protectedFormat.isSupported) {
                                    "可解密 · ${entry.protectedFormat.label}"
                                } else {
                                    entry.format.label
                                },
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                        if (entry.format == AudioFormat.ENCRYPTED) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (entry.protectedFormat.isSupported) {
                                    "将解密为原始 ${entry.protectedFormat.label} 音频"
                                } else {
                                    "未识别的加密容器，没有对应解码器"
                                },
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary)
                        }
                        if (status != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                status,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                        }
                    }
                    // Single-file shortcut: converts just this row.
                    Button(
                        onClick = { runConversion(listOf(entry)) },
                        enabled = !busy,
                        modifier = Modifier.padding(start = 8.dp)) { Text("转这个") }
                }
            }
        }
        if (entries.isEmpty() && !busy) {
            item {
                Text(
                    "先选择歌曲文件夹。普通 MP3/FLAC/WAV/M4A 等会被修复为标准扩展名；" +
                        "能被系统解码的其他音频会转成 M4A；" +
                        "酷狗 KGM/VPR、QQ 音乐 QMC、网易云 NCM 会先解密再按所选格式导出。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceContainerVariant,
                    modifier = Modifier.padding(8.dp))
            }
        } else if (visibleEntries.isEmpty() && query.isNotBlank()) {
            item {
                Text(
                    "没有匹配「$query」的文件",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceContainerVariant,
                    modifier = Modifier.padding(8.dp))
            }
        }
    }
}

private fun walkTree(context: Context, dir: DocumentFile?, out: MutableList<AudioEntry>, depth: Int) {
    if (dir == null || depth > 6 || out.size >= 500) return
    for (child in dir.listFiles()) {
        if (out.size >= 500) return
        if (child.isDirectory) {
            walkTree(context, child, out, depth + 1)
        } else {
            // Read the name once; every later use reads the cached copy.
            val name = child.name ?: continue
            if (name.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS) {
                val probe = probeFormat(context, child)
                out += AudioEntry(child, name, child.length(), probe.format, probe.protectedFormat)
            }
        }
    }
}

private fun probeFormat(context: Context, file: DocumentFile): AudioProbeResult = try {
    context.contentResolver.openInputStream(file.uri)?.use {
        AudioProbe.probeResult(file.name ?: "", it)
    } ?: AudioProbeResult(AudioFormat.UNKNOWN)
} catch (_: Exception) {
    AudioProbeResult(AudioFormat.UNKNOWN)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1L shl 10 -> "%.0f KB".format(bytes / 1e3)
    else -> "$bytes B"
}

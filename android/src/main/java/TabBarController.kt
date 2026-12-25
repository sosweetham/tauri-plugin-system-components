package com.sosweetham.systemcomponents

import android.app.Activity
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * The native tab bar: `overlay` layout (floating capsule bar + optional
 * accessory button, ios/Sources/TabBarOverlay.swift) and `adaptive` layout
 * (Material bottom NavigationBar / NavigationRail + a top row carrying
 * navigation buttons, ios/Sources/AdaptiveTabBar.swift).
 *
 * One Compose layer (`"tabBar"`, z = [LayerZ.TAB_BAR]) renders whichever layout
 * is configured; every change goes through snapshot state, so reconfiguring
 * recomposes in place and switching layouts swaps the rendered branch. All
 * methods run on the UI thread. Validation (non-empty items, unique ids,
 * adaptive ≤ 5 tabs and no accessory, navigation placement rules) is already
 * done by the plugin.
 */
internal class TabBarController(
    private val activity: Activity,
    private val host: OverlayHost,
    private val emitter: Emitter,
) {
    private enum class Mode { OVERLAY, ADAPTIVE }

    /** A tab as rendered (the badge lives in [badges] so setBadge is cheap). */
    private data class TabEntry(
        val id: String,
        val title: String,
        val sfSymbol: String?,
        val image: String?,
        val circular: Boolean,
    )

    private data class AccessoryEntry(
        val id: String,
        val sfSymbol: String?,
        val image: String?,
        /** Label when docked, accessible name when floating. */
        val title: String,
        /** Diameter / gap from the bar in dp; null = default. */
        val size: Float? = null,
        val gap: Float? = null,
    )

    /** Edge insets in CSS px, as sent in `tabBarLayoutChanged`. */
    private data class EdgeInsets(val top: Double, val right: Double, val bottom: Double, val left: Double)

    /** Safe (system bars ∪ cutout) insets in px, read during composition. */
    private data class SafePx(val left: Int, val top: Int, val right: Int, val bottom: Int)

    // ------------------------------------------------------------ state

    private var configured = false
    private var mode by mutableStateOf<Mode?>(null)
    private var tabs by mutableStateOf<List<TabEntry>>(emptyList())
    private val badges = mutableStateMapOf<String, String>()
    private var selectedId by mutableStateOf<String?>(null)
    private var tint by mutableStateOf<Color?>(null)
    private var accessory by mutableStateOf<AccessoryEntry?>(null)
    private var barHidden by mutableStateOf(false)
    /** Overlay `style: "docked"`: a solid full-width bar instead of the capsule. */
    private var docked by mutableStateOf(false)
    /** Overlay `padding` (dp; null = default) and `itemPositioning`. */
    private var padTop by mutableStateOf<Float?>(null)
    private var padBottom by mutableStateOf<Float?>(null)
    private var padHorizontal by mutableStateOf<Float?>(null)
    private var itemPositioning by mutableStateOf<String?>(null)
    /** Overlay `height`, `itemWidth`, `itemSpacing` (dp; null = default). */
    private var barHeight by mutableStateOf<Float?>(null)
    private var itemWidth by mutableStateOf<Float?>(null)
    private var itemSpacing by mutableStateOf<Float?>(null)

    /** Adaptive navigation-bar buttons, in creation order. */
    private val buttons = mutableStateListOf<ComponentState>()

    /** Bottom of the navigation-buttons row in window px, while it is shown. */
    private var navRowBottomPx: Int? = null

    // ------------------------------------------------------------ measurements (px, layer coordinates)

    private var layerWidthPx by mutableIntStateOf(0)
    private var layerHeightPx = 0
    /** Overlay: top of the floating bar row (bar + accessory). */
    private var overlayTopPx: Float? = null
    /** Adaptive compact: top of the bottom NavigationBar. */
    private var adaptiveBarTopPx: Float? = null
    /** Adaptive expanded: horizontal extent of the NavigationRail. */
    private var railLeftPx: Float? = null
    private var railRightPx: Float? = null
    private var adaptiveExpanded = false
    private var safePx = SafePx(0, 0, 0, 0)

    /** Last `tabBarLayoutChanged` payload (dedup); null = nothing sent yet. */
    private var lastInsets: EdgeInsets? = null

    // ------------------------------------------------------------ public API

    /** A bar is mounted (configure called, remove not since). */
    val isConfigured: Boolean get() = configured

    /** The mounted bar uses the adaptive layout (navigation buttons allowed). */
    val isAdaptive: Boolean get() = configured && mode == Mode.ADAPTIVE

    /** Mount or reconfigure in place (idempotent); switching layout replaces the bar. */
    fun configure(args: ConfigureTabBarArgs) {
        val newMode = if (args.isAdaptive) Mode.ADAPTIVE else Mode.OVERLAY
        val previousSelection = if (configured) selectedId else null

        if (configured && mode != newMode) {
            // Layout switch: the other layout is torn down, like iOS unmounting
            // the old controller. Navigation buttons belong to the adaptive one.
            buttons.clear()
            barHidden = false
            if (mode == Mode.ADAPTIVE) publishZeroIfNeeded()
            resetMeasurements()
        }

        val entries = args.items.map {
            TabEntry(
                id = it.id,
                title = it.title,
                sfSymbol = it.sfSymbol,
                image = it.image,
                circular = it.circular == true,
            )
        }
        val ids = entries.map { it.id }
        val first = ids.firstOrNull() ?: return

        tabs = entries
        badges.clear()
        for (item in args.items) {
            // "" is kept: UIKit draws an empty badge as a dot.
            val b = item.badge
            if (b != null) badges[item.id] = b
        }
        tint = parseHexColor(args.tint)
        docked = newMode == Mode.OVERLAY && args.isDocked
        // Negative values would throw inside Modifier.padding: clamp to 0.
        padTop = finiteDp(args.padding?.top)
        padBottom = finiteDp(args.padding?.bottom)
        padHorizontal = finiteDp(args.padding?.horizontal)
        itemPositioning = args.itemPositioning
        barHeight = finiteDp(args.height)
        itemWidth = finiteDp(args.itemWidth)?.takeIf { it > 0f }
        itemSpacing = finiteDp(args.itemSpacing)
        accessory =
            if (newMode == Mode.OVERLAY) {
                args.accessory?.let {
                    AccessoryEntry(
                        it.id, it.sfSymbol, it.image, it.title ?: ACCESSORY_TITLE,
                        finiteDp(it.size), finiteDp(it.gap),
                    )
                }
            } else {
                null
            }

        // Keep the selection by id; fall back to the first tab and report it when
        // the requested / previous id is gone (JS still holds it otherwise).
        val wanted = args.selectedId ?: previousSelection
        if (wanted != null && wanted in ids) {
            selectedId = wanted
        } else {
            selectedId = first
            if (wanted != null) emitter.tabSelected(first)
        }

        mode = newMode
        configured = true
        if (!host.hasLayer(LAYER_KEY)) {
            host.setLayer(LAYER_KEY, below = false, z = LayerZ.TAB_BAR) { Root() }
        }
        if (newMode == Mode.ADAPTIVE) recomputeAdaptive()
    }

    /** Unmount the bar and every navigation button. */
    fun remove() {
        host.removeLayer(LAYER_KEY)
        if (mode == Mode.ADAPTIVE) publishZeroIfNeeded()
        configured = false
        mode = null
        tabs = emptyList()
        badges.clear()
        selectedId = null
        tint = null
        accessory = null
        barHidden = false
        docked = false
        padTop = null
        padBottom = null
        padHorizontal = null
        itemPositioning = null
        barHeight = null
        itemWidth = null
        itemSpacing = null
        buttons.clear()
        lastInsets = null
        resetMeasurements()
    }

    /** Fade the bar (and adaptive chrome) out/in. Only called when configured. */
    fun setHidden(hidden: Boolean) {
        if (!configured) return
        barHidden = hidden
        if (mode == Mode.ADAPTIVE) {
            if (hidden) publish(ZERO_INSETS) else recomputeAdaptive()
        }
    }

    /** Programmatic selection; does NOT emit tabSelected. false = unknown id. */
    fun select(id: String): Boolean {
        if (!configured || tabs.none { it.id == id }) return false
        selectedId = id
        return true
    }

    /** Set (a "" value shows a dot, as UIKit) or clear (null) a tab badge. false = unknown id. */
    fun setBadge(id: String, value: String?): Boolean {
        if (!configured || tabs.none { it.id == id }) return false
        if (value == null) badges.remove(id) else badges[id] = value
        return true
    }

    /** px the adaptive layout covers at the top of the window (status area and navigation
     * buttons), 0 for the overlay layout or while hidden. */
    fun topInsetPx(): Int {
        if (!isAdaptive || barHidden) return 0
        val status = ((lastInsets?.top ?: 0.0) * host.density).toInt()
        val row = navRowBottomPx.takeIf { buttons.isNotEmpty() } ?: 0
        return maxOf(status, row)
    }

    /** Height in CSS px the bar covers at the bottom (incl. the nav-bar inset), 0 when hidden. */
    fun bottomInset(): Double {
        if (!configured || barHidden) return 0.0
        return when (mode) {
            Mode.OVERLAY -> {
                val top = overlayTopPx
                if (top != null && layerHeightPx > 0) {
                    round2(host.pxToCss(max(0f, layerHeightPx - top)))
                } else {
                    // Not laid out yet (read right after configure): estimate.
                    val nav = host.pxToCss(platformNavBottomPx().toFloat())
                    round2(
                        if (docked) {
                            nav + (barHeight?.toDouble() ?: ADAPTIVE_BAR_HEIGHT) + (padTop ?: 0f) + (padBottom ?: 0f)
                        } else {
                            nav + (padBottom ?: OVERLAY_BOTTOM_MARGIN) + (barHeight ?: OVERLAY_BAR_HEIGHT)
                        },
                    )
                }
            }
            Mode.ADAPTIVE -> {
                adaptiveInsets()?.bottom ?: run {
                    val navBottom = host.pxToCss(platformNavBottomPx().toFloat())
                    val widthDp = host.pxToCss(activity.window?.decorView?.width?.toFloat() ?: 0f)
                    round2(if (widthDp >= EXPANDED_WIDTH_DP) navBottom else navBottom + ADAPTIVE_BAR_HEIGHT)
                }
            }
            null -> 0.0
        }
    }

    /** Adaptive only: add/replace a navigation-bar button (args.kind == "button", navigation leading|trailing). */
    fun createButton(args: CreateComponentArgs) {
        removeButton(args.id)
        buttons.add(ComponentState.from(args))
    }

    /** false when [id] is not a navigation button (the plugin then tries the overlay). */
    fun updateButton(id: String, props: ComponentPropsArgs): Boolean {
        val state = buttons.firstOrNull { it.id == id } ?: return false
        state.update(props)
        return true
    }

    /** No-op when absent. */
    fun removeButton(id: String) {
        buttons.removeAll { it.id == id }
    }

    // ------------------------------------------------------------ insets bookkeeping

    private fun resetMeasurements() {
        overlayTopPx = null
        adaptiveBarTopPx = null
        railLeftPx = null
        railRightPx = null
        navRowBottomPx = null
    }

    /**
     * The space the adaptive chrome occupies on each edge, in CSS px, like the
     * iOS navigation controller's safe area: system bars / cutout, plus the
     * bottom bar (compact) or the rail (expanded). Navigation buttons float over
     * the page and are not counted (as on iOS). Null until laid out.
     */
    private fun adaptiveInsets(): EdgeInsets? {
        if (mode != Mode.ADAPTIVE) return null
        if (barHidden) return ZERO_INSETS
        if (layerWidthPx <= 0 || layerHeightPx <= 0) return null
        val s = safePx
        var left = s.left.toFloat()
        var right = s.right.toFloat()
        var bottom = s.bottom.toFloat()
        val top = s.top.toFloat()
        if (adaptiveExpanded) {
            val l = railLeftPx ?: return null
            val r = railRightPx ?: return null
            if (l <= layerWidthPx / 2f) left = max(left, r) else right = max(right, layerWidthPx - l)
        } else {
            val barTop = adaptiveBarTopPx ?: return null
            bottom = max(bottom, layerHeightPx - barTop)
        }
        return EdgeInsets(
            top = round2(host.pxToCss(max(0f, top))),
            right = round2(host.pxToCss(max(0f, right))),
            bottom = round2(host.pxToCss(max(0f, bottom))),
            left = round2(host.pxToCss(max(0f, left))),
        )
    }

    private fun recomputeAdaptive() {
        if (!configured || mode != Mode.ADAPTIVE) return
        adaptiveInsets()?.let { publish(it) }
    }

    private fun publish(insets: EdgeInsets) {
        if (insets == lastInsets) return
        lastInsets = insets
        emitter.tabBarLayoutChanged(insets.top, insets.right, insets.bottom, insets.left)
    }

    /** The adaptive chrome is going away: tell the page it occupies nothing now. */
    private fun publishZeroIfNeeded() {
        val last = lastInsets
        if (last != null && last != ZERO_INSETS) publish(ZERO_INSETS)
        lastInsets = null
    }

    /** System navigation-bar height in px from the platform (used before first layout). */
    private fun platformNavBottomPx(): Int {
        val insets = activity.window?.decorView?.rootWindowInsets ?: return 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
        } else {
            @Suppress("DEPRECATION")
            insets.stableInsetBottom
        }
    }

    // ------------------------------------------------------------ composition

    @Composable
    private fun Root() {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged {
                    layerWidthPx = it.width
                    layerHeightPx = it.height
                    recomputeAdaptive()
                },
        ) {
            when (mode) {
                Mode.OVERLAY -> OverlayLayout()
                Mode.ADAPTIVE -> AdaptiveLayout()
                null -> {}
            }
        }
    }

    // ---------------------------------------------- overlay layout

    @Composable
    private fun OverlayLayout() {
        if (docked) {
            DockedLayout()
            return
        }
        val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        val items = tabs
        val selected = selectedId
        val accent = tint ?: MaterialTheme.colorScheme.primary
        val acc = accessory
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = !barHidden,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(FADE_MS)),
                exit = fadeOut(tween(FADE_MS)),
            ) {
                val horizontal = (padHorizontal ?: OVERLAY_SIDE_MARGIN).dp
                val centered = isCentered()
                Row(
                    modifier = Modifier
                        .windowInsetsPadding(insets)
                        .padding(start = horizontal, end = horizontal, bottom = (padBottom ?: OVERLAY_BOTTOM_MARGIN).dp)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .onGloballyPositioned { overlayTopPx = it.positionInRoot().y },
                    horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .then(if (centered) Modifier else Modifier.weight(1f))
                            .height((barHeight ?: OVERLAY_BAR_HEIGHT).dp)
                            .glass(CapsuleShape(Dp.Infinity))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy((itemSpacing ?: 0f).dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (item in items) {
                            OverlayTabItem(
                                item = item,
                                badge = badges[item.id],
                                selected = item.id == selected,
                                accent = accent,
                                fixedWidth = if (centered) (itemWidth ?: CENTERED_ITEM_WIDTH).dp else null,
                            ) {
                                selectedId = item.id
                                emitter.tabSelected(item.id)
                            }
                        }
                    }
                    if (acc != null) {
                        Spacer(Modifier.width((acc.gap ?: ACCESSORY_GAP).dp))
                        OverlayAccessory(acc)
                    }
                }
            }
        }
    }

    /**
     * `style: "docked"`: a solid Material 3 NavigationBar across the bottom edge,
     * padded for the system navigation bar. The accessory folds in as the last
     * item (iOS does the same), reporting taps with its id.
     */
    @Composable
    private fun DockedLayout() {
        val acc = accessory
        val items =
            if (acc == null) {
                tabs
            } else {
                tabs + TabEntry(
                    id = acc.id,
                    title = acc.title,
                    sfSymbol = acc.sfSymbol ?: "person.crop.circle",
                    image = acc.image,
                    circular = true,
                )
            }
        val selected = selectedId
        val accent = tint
        val colors =
            if (accent != null) {
                NavigationBarItemDefaults.colors(
                    selectedIconColor = accent,
                    selectedTextColor = accent,
                    indicatorColor = accent.copy(alpha = 0.18f),
                )
            } else {
                NavigationBarItemDefaults.colors()
            }
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = !barHidden,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(FADE_MS)),
                exit = fadeOut(tween(FADE_MS)),
            ) {
                val centered = isCentered()
                // The solid surface spans the edge and the system navigation bar;
                // padding and positioning apply to the row of items inside it.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .onGloballyPositioned { overlayTopPx = it.positionInRoot().y }
                        .windowInsetsPadding(
                            WindowInsets.systemBars.union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                        )
                        .padding(
                            start = (padHorizontal ?: 0f).dp,
                            end = (padHorizontal ?: 0f).dp,
                            top = (padTop ?: 0f).dp,
                            bottom = (padBottom ?: 0f).dp,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                // NavigationBarItems in a plain Row (NavigationBar fixes its own height
                // and item spacing); each item takes an equal share of the row.
                val spacing = (itemSpacing ?: 0f).dp
                val count = items.size
                Row(
                    modifier = Modifier
                        .then(
                            if (centered) {
                                Modifier.width((itemWidth ?: CENTERED_ITEM_WIDTH).dp * count + spacing * (count - 1))
                            } else {
                                Modifier.fillMaxWidth()
                            },
                        )
                        .height((barHeight ?: ADAPTIVE_BAR_HEIGHT.toFloat()).dp)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (item in items) {
                        val isAccessory = acc != null && item.id == acc.id
                        NavigationBarItem(
                            // The accessory opens something (an account menu): it never
                            // takes the selection, like the floating button.
                            selected = !isAccessory && item.id == selected,
                            onClick = {
                                if (!isAccessory) selectedId = item.id
                                emitter.tabSelected(item.id)
                            },
                            icon = { TabIconWithBadge(item, badges[item.id]) },
                            label = tabLabel(item),
                            colors = colors,
                        )
                    }
                }
                }
            }
        }
    }

    /** A CSS px option as a usable dp value: null when absent or not finite, never negative. */
    private fun finiteDp(value: Double?): Float? = value?.toFloat()?.takeIf { it.isFinite() }?.coerceAtLeast(0f)

    /** `itemPositioning`: `automatic` fills compact windows and centres expanded ones. */
    private fun isCentered(): Boolean =
        when (itemPositioning) {
            "centered" -> true
            "fill" -> false
            else -> host.pxToCss(layerWidthPx.toFloat()) >= EXPANDED_WIDTH_DP
        }

    @Composable
    private fun RowScope.OverlayTabItem(
        item: TabEntry,
        badge: String?,
        selected: Boolean,
        accent: Color,
        fixedWidth: Dp? = null,
        onClick: () -> Unit,
    ) {
        val contentColor = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
        val pill by animateColorAsState(
            targetValue = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
            animationSpec = tween(200),
            label = "tabPill",
        )
        Column(
            modifier = Modifier
                .then(if (fixedWidth != null) Modifier.width(fixedWidth) else Modifier.weight(1f))
                .fillMaxHeight()
                .clip(CapsuleShape(Dp.Infinity))
                .background(pill)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                TabIconWithBadge(item, badge)
                if (item.title.isNotEmpty()) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    /** The circular account button beside the bar; taps report as tabSelected(accessoryId), like iOS. */
    @Composable
    private fun OverlayAccessory(acc: AccessoryEntry) {
        val bitmap = rememberImageBitmap(acc.image)
        val surface =
            if (bitmap != null) {
                Modifier.shadow(6.dp, CircleShape).clip(CircleShape)
            } else {
                Modifier.glass(CircleShape)
            }
        Box(
            modifier = Modifier
                .size((acc.size ?: barHeight ?: OVERLAY_BAR_HEIGHT).dp)
                .then(surface)
                .clickable(role = Role.Button) { emitter.tabSelected(acc.id) }
                .semantics { contentDescription = acc.title },
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = SfSymbols.icon(acc.sfSymbol ?: "person.crop.circle.fill") ?: SfSymbols.fallback,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    // ---------------------------------------------- adaptive layout

    @Composable
    private fun AdaptiveLayout() {
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val safeNow = SafePx(
            left = safe.getLeft(density, direction),
            top = safe.getTop(density),
            right = safe.getRight(density, direction),
            bottom = safe.getBottom(density),
        )
        val visible = !barHidden

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val expanded = maxWidth >= EXPANDED_WIDTH_DP.dp
            SideEffect {
                safePx = safeNow
                if (expanded != adaptiveExpanded) {
                    adaptiveExpanded = expanded
                    adaptiveBarTopPx = null
                    railLeftPx = null
                    railRightPx = null
                }
                recomputeAdaptive()
            }

            AnimatedVisibility(
                visible = visible,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(FADE_MS)),
                exit = fadeOut(tween(FADE_MS)),
            ) {
                if (expanded) {
                    Row(Modifier.fillMaxSize()) {
                        AdaptiveRail()
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            NavigationButtonsRow(
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .windowInsetsPadding(
                                        safe.only(WindowInsetsSides.Top + WindowInsetsSides.End),
                                    ),
                            )
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize()) {
                        NavigationButtonsRow(
                            Modifier
                                .align(Alignment.TopCenter)
                                .windowInsetsPadding(
                                    safe.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                                ),
                        )
                        AdaptiveBottomBar(Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }

    @Composable
    private fun AdaptiveBottomBar(modifier: Modifier) {
        val items = tabs
        val selected = selectedId
        val accent = tint
        val colors =
            if (accent != null) {
                NavigationBarItemDefaults.colors(
                    selectedIconColor = accent,
                    selectedTextColor = accent,
                    indicatorColor = accent.copy(alpha = 0.18f),
                )
            } else {
                NavigationBarItemDefaults.colors()
            }
        NavigationBar(
            modifier = modifier
                .fillMaxWidth()
                .onGloballyPositioned {
                    adaptiveBarTopPx = it.positionInRoot().y
                    recomputeAdaptive()
                },
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = CHROME_ALPHA),
        ) {
            for (item in items) {
                NavigationBarItem(
                    selected = item.id == selected,
                    onClick = {
                        selectedId = item.id
                        emitter.tabSelected(item.id)
                    },
                    icon = { TabIconWithBadge(item, badges[item.id]) },
                    label = tabLabel(item),
                    colors = colors,
                )
            }
        }
    }

    @Composable
    private fun AdaptiveRail() {
        val items = tabs
        val selected = selectedId
        val accent = tint
        val colors =
            if (accent != null) {
                NavigationRailItemDefaults.colors(
                    selectedIconColor = accent,
                    selectedTextColor = accent,
                    indicatorColor = accent.copy(alpha = 0.18f),
                )
            } else {
                NavigationRailItemDefaults.colors()
            }
        NavigationRail(
            modifier = Modifier
                .fillMaxHeight()
                .onGloballyPositioned {
                    val x = it.positionInRoot().x
                    railLeftPx = x
                    railRightPx = x + it.size.width
                    recomputeAdaptive()
                },
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = CHROME_ALPHA),
        ) {
            for (item in items) {
                NavigationRailItem(
                    selected = item.id == selected,
                    onClick = {
                        selectedId = item.id
                        emitter.tabSelected(item.id)
                    },
                    icon = { TabIconWithBadge(item, badges[item.id]) },
                    label = tabLabel(item),
                    colors = colors,
                )
            }
        }
    }

    private fun tabLabel(item: TabEntry): (@Composable () -> Unit)? {
        if (item.title.isEmpty()) return null
        val title = item.title
        val label: @Composable () -> Unit = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        return label
    }

    /** Leading / trailing navigation buttons; only composed while at least one exists. */
    @Composable
    private fun NavigationButtonsRow(modifier: Modifier) {
        if (buttons.isEmpty()) return
        val leading = buttons.filter { it.navigation == "leading" }
        val trailing = buttons.filter { it.navigation != "leading" }
        Row(
            modifier = modifier
                .onGloballyPositioned { navRowBottomPx = (it.positionInWindow().y + it.size.height).toInt() }
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (b in leading) androidx.compose.runtime.key(b.id) { NavigationButton(b) }
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (b in trailing) androidx.compose.runtime.key(b.id) { NavigationButton(b) }
            }
        }
    }

    @Composable
    private fun NavigationButton(state: ComponentState) {
        val props = state.props
        val label = props.label
        val bitmap = rememberImageBitmap(props.image)
        val vector = if (bitmap == null) SfSymbols.icon(props.sfSymbol) else null
        val contentColor = parseHexColor(props.tint) ?: MaterialTheme.colorScheme.onSurface
        val menu = props.menu.orEmpty()
        var expanded by remember { mutableStateOf(false) }
        val shape = CapsuleShape(Dp.Infinity)

        Box {
            val base = Modifier
                .height(NAV_BUTTON_SIZE.dp)
                .glass(shape)
                .clickable(role = Role.Button) {
                    if (menu.isEmpty()) emitter.click(state.id) else expanded = true
                }
            if (bitmap != null || vector != null) {
                // An icon hides the title; the label becomes the content description.
                Box(
                    modifier = base
                        .width(NAV_BUTTON_SIZE.dp)
                        .semantics { if (!label.isNullOrEmpty()) contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(if (props.circular == true) CircleShape else RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    } else if (vector != null) {
                        Icon(vector, contentDescription = null, tint = contentColor, modifier = Modifier.size(22.dp))
                    }
                }
            } else {
                Box(
                    modifier = base.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label ?: "",
                        color = contentColor,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }

            DropdownMenu(
                expanded = expanded && menu.isNotEmpty(),
                onDismissRequest = { expanded = false },
            ) {
                // Destructive items in their own group at the bottom, as system menus do.
                val regular = menu.filter { it.destructive != true }
                val destructive = menu.filter { it.destructive == true }
                for (item in regular) {
                    MenuEntry(item, destructive = false) {
                        expanded = false
                        emitter.select(state.id, item.id)
                    }
                }
                if (regular.isNotEmpty() && destructive.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                }
                for (item in destructive) {
                    MenuEntry(item, destructive = true) {
                        expanded = false
                        emitter.select(state.id, item.id)
                    }
                }
            }
        }
    }

    @Composable
    private fun MenuEntry(item: MenuItemArgs, destructive: Boolean, onClick: () -> Unit) {
        val scheme = MaterialTheme.colorScheme
        val vector = SfSymbols.icon(item.sfSymbol)
        val subtitle = item.subtitle
        val leading: (@Composable () -> Unit)? =
            if (vector == null) {
                null
            } else {
                val icon: @Composable () -> Unit = { Icon(vector, contentDescription = null) }
                icon
            }
        DropdownMenuItem(
            text = {
                Column {
                    Text(item.title)
                    if (!subtitle.isNullOrEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (destructive) scheme.error.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                        )
                    }
                }
            },
            onClick = onClick,
            leadingIcon = leading,
            colors =
                if (destructive) {
                    MenuDefaults.itemColors(textColor = scheme.error, leadingIconColor = scheme.error)
                } else {
                    MenuDefaults.itemColors()
                },
        )
    }

    // ---------------------------------------------- shared tab icon

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun TabIconWithBadge(item: TabEntry, badge: String?) {
        BadgedBox(
            badge = {
                when {
                    badge == null -> {}
                    badge.isEmpty() -> Badge()
                    else -> Badge { Text(badge, maxLines = 1) }
                }
            },
        ) {
            TabIcon(item)
        }
    }

    /** Bitmap (optionally circular) wins over the SF Symbol, as on iOS. */
    @Composable
    private fun TabIcon(item: TabEntry) {
        val bitmap = rememberImageBitmap(item.image)
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier
                    .size(TAB_IMAGE_SIDE.dp)
                    .clip(if (item.circular) CircleShape else RoundedCornerShape(6.dp)),
                contentScale = ContentScale.Crop,
            )
            return
        }
        val vector = SfSymbols.icon(item.sfSymbol)
        if (vector != null) {
            Icon(vector, contentDescription = null, modifier = Modifier.size(24.dp))
        } else {
            Spacer(Modifier.size(24.dp))
        }
    }

    private companion object {
        const val LAYER_KEY = "tabBar"
        const val FADE_MS = 250
        /** Height of the floating overlay capsule (and the accessory circle). */
        const val OVERLAY_BAR_HEIGHT = 64f
        /** Gap between the overlay bar and the system navigation bar. */
        const val OVERLAY_BOTTOM_MARGIN = 8f
        /** Gap between the overlay bar and the screen sides. */
        const val OVERLAY_SIDE_MARGIN = 16f
        /** Width of one item when `itemPositioning` centres the row. */
        const val CENTERED_ITEM_WIDTH = 88f
        /** Gap between the floating bar and the accessory button. */
        const val ACCESSORY_GAP = 14f

        /** The accessory's name when `accessory.title` is unset. */
        const val ACCESSORY_TITLE = "Account"
        /** Material 3 NavigationBar height (excluding the system nav-bar inset). */
        const val ADAPTIVE_BAR_HEIGHT = 80.0
        /** Compact / expanded breakpoint (window width, dp). */
        const val EXPANDED_WIDTH_DP = 600f
        const val NAV_BUTTON_SIZE = 44f
        const val TAB_IMAGE_SIDE = 26f
        const val CHROME_ALPHA = 0.94f
        val ZERO_INSETS = EdgeInsets(0.0, 0.0, 0.0, 0.0)

        fun round2(v: Double): Double = (v * 100.0).roundToLong() / 100.0
    }
}

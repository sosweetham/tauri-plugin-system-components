package com.sosweetham.systemcomponents

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.os.Build
import android.util.Base64
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.tauri.plugin.JSObject

// Shared Compose infrastructure for the Android tab bar, navigation buttons and
// floating components. FROZEN: builders consume these APIs, they don't edit them.
//
// Threading: everything here is main-thread only (the plugin hops every command
// onto the UI thread before touching a controller).
//
// Units: Android WebView lays out CSS px at device-independent scale, so one CSS
// px == one dp (at page zoom 1). Numbers from JS (`x`, `width`, `inset`, …) are
// therefore used directly as `.dp`; insets reported back to JS are px / density.

// =====================================================================
// Events
// =====================================================================

/**
 * Sends plugin events to JS. Payloads match iOS exactly so the shared guest-js
 * listeners work unchanged. Safe to call from the UI thread (where all Compose
 * callbacks run).
 */
internal class Emitter(private val sink: (event: String, data: JSObject) -> Unit) {
    /** `tabSelected {id}`: a tab (or the overlay accessory button) was tapped. */
    fun tabSelected(id: String) = sink("tabSelected", JSObject().put("id", id))

    /** `componentEvent {id, event, on?, value?, detail?}`; null fields are omitted. */
    fun componentEvent(
        id: String,
        event: String,
        on: Boolean? = null,
        value: Double? = null,
        detail: String? = null,
    ) {
        val data = JSObject().put("id", id).put("event", event)
        if (on != null) data.put("on", on)
        if (value != null) data.put("value", value)
        if (detail != null) data.put("detail", detail)
        sink("componentEvent", data)
    }

    /** `componentEvent {id, event:"click"}`: buttons, navigation buttons without a menu. */
    fun click(id: String) = componentEvent(id, "click")

    /** `componentEvent {id, event:"change", on}`: switch. */
    fun change(id: String, on: Boolean) = componentEvent(id, "change", on = on)

    /** `componentEvent {id, event:"change", value}`: slider. */
    fun change(id: String, value: Double) = componentEvent(id, "change", value = value)

    /** `componentEvent {id, event:"select", detail}`: tabBar / segmented item id, menu item id. */
    fun select(id: String, detail: String) = componentEvent(id, "select", detail = detail)

    /**
     * `tabBarLayoutChanged {top, right, bottom, left}` in CSS px: the space the
     * adaptive chrome occupies on each edge (all 0 when hidden). Emit only when
     * the values change.
     */
    fun tabBarLayoutChanged(top: Double, right: Double, bottom: Double, left: Double) =
        sink(
            "tabBarLayoutChanged",
            JSObject().put("top", top).put("right", right).put("bottom", bottom).put("left", left),
        )
}

// =====================================================================
// Component state
// =====================================================================

/**
 * Immutable snapshot of a component's merged props (see [ComponentPropsArgs]
 * for field docs). [merged] applies an update: only non-null fields change,
 * exactly like iOS.
 */
@Stable
internal data class Props(
    val label: String? = null,
    val on: Boolean? = null,
    val value: Double? = null,
    val min: Double? = null,
    val max: Double? = null,
    val sfSymbol: String? = null,
    val image: String? = null,
    val circular: Boolean? = null,
    val glass: Boolean? = null,
    val prominent: Boolean? = null,
    val tint: String? = null,
    val width: Double? = null,
    val height: Double? = null,
    val x: Double? = null,
    val y: Double? = null,
    val cornerRadius: Double? = null,
    val stickyTop: Double? = null,
    val stickyBottom: Double? = null,
    val badgeColor: String? = null,
    val badgeTextColor: String? = null,
    val axis: String? = null,
    val align: String? = null,
    val spacing: Double? = null,
    val inset: Double? = null,
    val items: List<TabItemArgs>? = null,
    val selectedId: String? = null,
    val itemPositioning: String? = null,
    val itemWidth: Double? = null,
    val itemSpacing: Double? = null,
    val padding: PaddingArgs? = null,
    val minHeight: Double? = null,
    val glassStyle: String? = null,
    val menu: List<MenuItemArgs>? = null,
) {
    fun merged(u: ComponentPropsArgs): Props =
        Props(
            label = u.label ?: label,
            on = u.on ?: on,
            value = u.value ?: value,
            min = u.min ?: min,
            max = u.max ?: max,
            sfSymbol = u.sfSymbol ?: sfSymbol,
            image = u.image ?: image,
            circular = u.circular ?: circular,
            glass = u.glass ?: glass,
            prominent = u.prominent ?: prominent,
            tint = u.tint ?: tint,
            width = u.width ?: width,
            height = u.height ?: height,
            x = u.x ?: x,
            y = u.y ?: y,
            cornerRadius = u.cornerRadius ?: cornerRadius,
            stickyTop = u.stickyTop ?: stickyTop,
            stickyBottom = u.stickyBottom ?: stickyBottom,
            badgeColor = u.badgeColor ?: badgeColor,
            badgeTextColor = u.badgeTextColor ?: badgeTextColor,
            axis = u.axis ?: axis,
            align = u.align ?: align,
            spacing = u.spacing ?: spacing,
            inset = u.inset ?: inset,
            items = u.items ?: items,
            selectedId = u.selectedId ?: selectedId,
            itemPositioning = u.itemPositioning ?: itemPositioning,
            itemWidth = u.itemWidth ?: itemWidth,
            itemSpacing = u.itemSpacing ?: itemSpacing,
            padding = u.padding ?: padding,
            minHeight = u.minHeight ?: minHeight,
            glassStyle = u.glassStyle ?: glassStyle,
            menu = u.menu ?: menu,
        )

    companion object {
        fun from(args: ComponentPropsArgs?): Props = if (args == null) Props() else Props().merged(args)

        /** Whether an update touches geometry (x / y / width / height). */
        fun hasGeometry(u: ComponentPropsArgs): Boolean =
            u.x != null || u.y != null || u.width != null || u.height != null
    }
}

/**
 * One live component (top-level or a container child). [props] is snapshot
 * state, so `updateComponent` → [update] recomposes whatever reads it.
 * Creation-time fields (kind, anchor, children, …) never change; re-creating
 * an id replaces the whole state.
 */
@Stable
internal class ComponentState(
    val id: String,
    val kind: String,
    initialProps: Props,
    /** Default `"topTrailing"`. */
    val anchor: String,
    val dx: Double,
    val dy: Double,
    val below: Boolean,
    /** `"leading"` / `"trailing"` for adaptive navigation-bar buttons, else null. */
    val navigation: String?,
    val children: List<ComponentState>,
) {
    var props: Props by mutableStateOf(initialProps)
        private set

    /**
     * Set when this child was removed (or its id replaced) on its own: the
     * container stops rendering it, like iOS `removeFromSuperview`.
     */
    var removed: Boolean by mutableStateOf(false)

    /**
     * Bumped by every JS update that carries `selectedId`. `selectedId` is a
     * one-shot command on iOS (segmented), so renderers compare this counter
     * rather than trusting the merged prop, which keeps the last request.
     */
    var selectionRequest: Int by mutableIntStateOf(0)
        private set

    /** Merge a JS update (non-null fields win). UI thread. */
    fun update(u: ComponentPropsArgs) {
        props = props.merged(u)
        if (u.selectedId != null) selectionRequest++
    }

    /**
     * Local change from a user interaction (e.g. the switch flipped, the
     * segment picked) so the control reflects it without a JS round trip.
     */
    fun patch(transform: (Props) -> Props) {
        props = transform(props)
    }

    /** This state and every descendant, depth first (for id registration). */
    fun flatten(): List<ComponentState> = listOf(this) + children.flatMap { it.flatten() }

    companion object {
        fun from(args: CreateComponentArgs): ComponentState =
            ComponentState(
                id = args.id,
                kind = args.kind,
                initialProps = Props.from(args.props),
                anchor = args.anchor ?: "topTrailing",
                dx = args.dx ?: 0.0,
                dy = args.dy ?: 0.0,
                below = args.below ?: false,
                navigation = args.navigation,
                children = (args.children ?: emptyList()).map { from(it) },
            )
    }
}

// =====================================================================
// Renderer registry
// =====================================================================

/**
 * Renders one component kind. Implementations live in BasicComponents.kt and
 * CompositeComponents.kt and are registered by kind string.
 *
 * Contract: apply [modifier] to your root; read `state.props` (snapshot state)
 * for everything else; never read x / y / width / height (the placer —
 * ComponentsOverlay for top-level, the container for its children — sizes and
 * positions you through [modifier]); emit through `ctx.emitter`.
 */
internal interface ComponentRenderer {
    @Composable
    fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier)
}

/** Services available while rendering. */
@Stable
internal class RenderContext(
    val emitter: Emitter,
    val host: OverlayHost,
) {
    /** Render a child (container children, …) through the registry, glass-wrapped if asked. */
    @Composable
    fun RenderChild(child: ComponentState, modifier: Modifier = Modifier) {
        ComponentRegistry.Render(child, this, modifier)
    }
}

internal object ComponentRegistry {
    /** Every known kind → renderer. Keys must be exactly the Rust `ComponentKind` names. */
    val renderers: Map<String, ComponentRenderer> by lazy {
        BasicComponents.renderers + CompositeComponents.renderers
    }

    fun knows(kind: String): Boolean = renderers.containsKey(kind)

    /**
     * Render [state] by kind. When `props.glass == true` (and the kind isn't
     * itself `glass`) the control is wrapped in a [GlassCapsule] and [modifier]
     * goes on the capsule, mirroring iOS `wrapInGlassCapsule`. Unknown kinds
     * render nothing.
     */
    @Composable
    fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier = Modifier) {
        val renderer = renderers[state.kind] ?: return
        if (state.props.glass == true && state.kind != "glass") {
            GlassCapsule(modifier = modifier, props = state.props) {
                renderer.Render(state, ctx, Modifier)
            }
        } else {
            renderer.Render(state, ctx, modifier)
        }
    }
}

// =====================================================================
// Overlay hosting
// =====================================================================

/** Stacking order of above-WebView layers (higher draws on top). */
internal object LayerZ {
    const val TAB_BAR = 10
    const val COMPONENTS = 20
}

/**
 * Hosts Compose layers beside the Tauri WebView in its parent (the activity's
 * content FrameLayout). Each layer is a full-size, transparent [ComposeView]:
 * touches that land on no composable fall through to the WebView underneath,
 * so a layer only claims taps on its own controls.
 *
 * - above layers sit over the WebView, ordered by `z` ([LayerZ]);
 * - below layers sit under it; call [makeWebViewTransparent] so unpainted page
 *   regions reveal them (the page must also have a transparent background).
 *
 * Layer content is wrapped in [PluginTheme]. Window insets (status bar, nav
 * bar, cutouts) reach every layer: use `WindowInsets.safeDrawing` in Compose.
 */
internal class OverlayHost(private val activity: Activity) {
    var webView: WebView? = null
        private set

    private val layers = HashMap<String, ComposeView>()
    private val layerZ = HashMap<String, Int>()
    private val scrollState = mutableStateOf(Offset.Zero)
    private var scrollListener: ViewTreeObserver.OnScrollChangedListener? = null

    /**
     * The WebView's scroll offset in CSS px (x, y), as Compose state: read it in
     * composition / layout to follow the page (the `document` anchor).
     */
    val webScroll: State<Offset> get() = scrollState

    val density: Float get() = activity.resources.displayMetrics.density

    /** Called by the plugin from `Plugin.load(webView)`. */
    fun attachWebView(view: WebView) {
        webView = view
        scrollListener?.let { runCatching { view.viewTreeObserver.removeOnScrollChangedListener(it) } }
        val listener =
            ViewTreeObserver.OnScrollChangedListener {
                val wv = webView ?: return@OnScrollChangedListener
                val next = Offset(wv.scrollX / density, wv.scrollY / density)
                if (next != scrollState.value) scrollState.value = next
            }
        view.viewTreeObserver.addOnScrollChangedListener(listener)
        scrollListener = listener
    }

    /** The ViewGroup layers are added to: the WebView's parent, else android.R.id.content. */
    private fun container(): ViewGroup =
        (webView?.parent as? FrameLayout) ?: activity.findViewById(android.R.id.content)

    fun hasLayer(key: String): Boolean = layers.containsKey(key)

    /**
     * Create (or re-content) the layer [key]. Re-calling with an existing key
     * swaps its content in place (the ComposeView stays; state below the
     * root is recreated). [below] and [z] are fixed at creation.
     */
    fun setLayer(
        key: String,
        below: Boolean = false,
        z: Int = LayerZ.COMPONENTS,
        content: @Composable () -> Unit,
    ): ComposeView {
        layers[key]?.let { existing ->
            existing.setContent { PluginTheme(content) }
            return existing
        }
        val view = ComposeView(activity)
        (activity as? LifecycleOwner)?.let { view.setViewTreeLifecycleOwner(it) }
        (activity as? SavedStateRegistryOwner)?.let { view.setViewTreeSavedStateRegistryOwner(it) }
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        // Leave insets for siblings (the WebView, other layers).
        view.consumeWindowInsets = false
        view.setBackgroundColor(AndroidColor.TRANSPARENT)
        view.setContent { PluginTheme(content) }
        val parent = container()
        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        val wv = webView
        val webIndex = if (wv != null && wv.parent === parent) parent.indexOfChild(wv) else -1
        if (below && webIndex >= 0) {
            parent.addView(view, webIndex, lp)
        } else {
            // First above-layer with a higher z, else the end.
            var index = parent.childCount
            for (i in (webIndex + 1) until parent.childCount) {
                val child = parent.getChildAt(i)
                val k = layers.entries.firstOrNull { it.value === child }?.key ?: continue
                if ((layerZ[k] ?: 0) > z) {
                    index = i
                    break
                }
            }
            parent.addView(view, index, lp)
        }
        layers[key] = view
        layerZ[key] = z
        return view
    }

    /** Remove and dispose a layer (no-op if absent). */
    fun removeLayer(key: String) {
        val view = layers.remove(key) ?: return
        layerZ.remove(key)
        (view.parent as? ViewGroup)?.removeView(view)
        view.disposeComposition()
    }

    /**
     * Make the WebView transparent so `below` layers show through unpainted
     * page regions (the page itself must not paint an opaque background).
     */
    /** The WebView's background before the first `below` layer, restored with the last. */
    private var savedWebViewBackground: android.graphics.drawable.Drawable? = null
    private var webViewMadeTransparent = false

    fun makeWebViewTransparent() {
        val wv = webView ?: return
        if (!webViewMadeTransparent) {
            savedWebViewBackground = wv.background
            webViewMadeTransparent = true
        }
        wv.setBackgroundColor(AndroidColor.TRANSPARENT)
    }

    /** Undoes [makeWebViewTransparent] once no `below` component remains. */
    fun restoreWebViewBackground() {
        if (!webViewMadeTransparent) return
        webView?.background = savedWebViewBackground
        savedWebViewBackground = null
        webViewMadeTransparent = false
    }

    fun pxToCss(px: Float): Double = (px / density).toDouble()

    fun cssToPx(css: Double): Float = (css * density).toFloat()
}

// =====================================================================
// Theme + "glass"
// =====================================================================

/**
 * App-wide light/dark override set by `setAppearance`. `null` follows the
 * system. Snapshot state, so every plugin layer recomposes when it changes.
 */
internal object AppearanceOverride {
    var forcedDark by mutableStateOf<Boolean?>(null)

    /** Whether native UI should be dark now, for non-Compose code. */
    fun isDark(context: Context): Boolean =
        forcedDark ?: (
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            )

    /** [base] themed with [theme], with its night mode forced when overridden (for Views). */
    fun themedContext(base: Context, theme: Int): Context {
        val wrapper = android.view.ContextThemeWrapper(base, theme)
        val forced = forcedDark ?: return wrapper
        val config = Configuration(base.resources.configuration)
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            (if (forced) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        wrapper.applyOverrideConfiguration(config)
        return wrapper
    }
}

/** Material 3 theme for plugin layers: dynamic colour on Android 12+, follows dark mode
 * (or the [AppearanceOverride]). */
@Composable
internal fun PluginTheme(content: @Composable () -> Unit) {
    val dark = AppearanceOverride.forcedDark ?: isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme =
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dark -> darkColorScheme()
            else -> lightColorScheme()
        }
    MaterialTheme(colorScheme = scheme, content = content)
}

/**
 * Capsule whose corner radius never exceeds half the height (or width): a fixed
 * radius larger than that would draw pointed ends on short shapes. Mirrors iOS
 * `GlassCapsuleView` (radius min(24, h/2)). Pass `maxRadius = Dp.Infinity` for a
 * true pill.
 */
internal class CapsuleShape(private val maxRadius: Dp = 24.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cap = if (maxRadius == Dp.Infinity) Float.MAX_VALUE else with(density) { maxRadius.toPx() }
        val r = minOf(cap, size.height / 2f, size.width / 2f)
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r)))
    }

    override fun equals(other: Any?): Boolean = other is CapsuleShape && other.maxRadius == maxRadius

    override fun hashCode(): Int = maxRadius.hashCode()
}

/** Colours of the translucent Material surface standing in for Liquid Glass. */
internal data class GlassColors(val fill: Color, val border: Color)

@Composable
internal fun glassColors(tint: Color? = null, clear: Boolean = false): GlassColors {
    val scheme = MaterialTheme.colorScheme
    // `glassStyle: "clear"`: the more transparent variant, like UIGlassEffect.Style.clear.
    val alpha = if (clear) 0.42f else 0.82f
    val base = scheme.surfaceContainer.copy(alpha = alpha)
    val fill = if (tint != null) lerpColor(base, tint.copy(alpha = alpha), 0.14f) else base
    return GlassColors(fill = fill, border = scheme.outlineVariant.copy(alpha = 0.55f))
}

/**
 * Android's "glass": a translucent surfaceContainer fill, a hairline border and
 * a soft shadow, clipped to [shape]. Apply before size/padding modifiers that
 * should sit inside it.
 */
@Composable
internal fun Modifier.glass(
    shape: Shape = CapsuleShape(),
    tint: Color? = null,
    elevation: Dp = 6.dp,
    clear: Boolean = false,
): Modifier {
    val colors = glassColors(tint, clear)
    return this
        .shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.18f))
        .clip(shape)
        .background(colors.fill, shape)
        .border(BorderStroke(0.5.dp, colors.border), shape)
        // Absorb touches inside the surface (iOS: the visual-effect view takes
        // hits), so taps on its padding don't fall through to the WebView. A
        // hit pointer-input node is enough for the ComposeView to claim the
        // touch; nothing is consumed, so child controls work as usual.
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
}

/**
 * The glass capsule every `glass: true` component floats in (iOS
 * `wrapInGlassCapsule`): by default ≥ 44 dp tall, 14 dp side / 10 dp vertical
 * padding, content centred, corners capped at 24 dp. `props.padding`,
 * `minHeight`, `cornerRadius`, `glassStyle` and `tint` override.
 */
@Composable
internal fun GlassCapsule(
    modifier: Modifier = Modifier,
    props: Props,
    content: @Composable () -> Unit,
) {
    val shape = CapsuleShape(cssDp(props.cornerRadius, 24.dp))
    val p = props.padding
    Box(
        modifier = modifier
            .glass(shape, parseHexColor(props.tint), clear = props.glassStyle == "clear")
            .heightIn(min = cssDp(props.minHeight, 44.dp).coerceAtLeast(0.dp))
            .padding(
                start = cssDp(p?.horizontal, 14.dp).coerceAtLeast(0.dp),
                end = cssDp(p?.horizontal, 14.dp).coerceAtLeast(0.dp),
                top = cssDp(p?.top, 10.dp).coerceAtLeast(0.dp),
                bottom = cssDp(p?.bottom, 10.dp).coerceAtLeast(0.dp),
            ),
        contentAlignment = Alignment.Center,
    ) { content() }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color =
    Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = a.alpha + (b.alpha - a.alpha) * t,
    )

// =====================================================================
// Colours, units, images, symbols
// =====================================================================

/** `#RRGGBB` / `#RRGGBBAA` (leading `#` optional) → Compose [Color]; null if absent or malformed. */
internal fun parseHexColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    val s = hex.trim().removePrefix("#")
    if (s.length != 6 && s.length != 8) return null
    val v = s.toLongOrNull(16) ?: return null
    return if (s.length == 6) {
        Color(0xFF000000L or v)
    } else {
        val rgb = v ushr 8
        val a = v and 0xFF
        Color((a shl 24) or rgb)
    }
}

/**
 * A CSS px value from JS as dp (1 CSS px == 1 dp); [default] when null, or when
 * it is not finite as a Float (huge doubles overflow to infinity, which breaks
 * Compose measurement).
 */
internal fun cssDp(value: Double?, default: Dp = 0.dp): Dp =
    value?.toFloat()?.takeIf { it.isFinite() }?.dp ?: default

/** Apply `props.width` / `props.height` (CSS px) when present. For placers, not renderers. */
internal fun Modifier.cssSize(width: Double?, height: Double?): Modifier {
    var m = this
    if (width != null) m = m.width(width.toFloat().dp)
    if (height != null) m = m.height(height.toFloat().dp)
    return m
}

internal fun Context.pxToCss(px: Float): Double = (px / resources.displayMetrics.density).toDouble()

/** Max decoded payload: icons are tiny; backgrounds can be a few MB. */
internal const val MAX_IMAGE_BYTES: Int = 12 * 1024 * 1024

/** Base64 (raw or `data:…;base64,` URL) → [Bitmap]; null when absent, oversized or undecodable. */
internal fun decodeBitmap(src: String?, maxBytes: Int = MAX_IMAGE_BYTES): Bitmap? {
    if (src.isNullOrBlank()) return null
    return try {
        val base64 = if (src.startsWith("data:") || src.contains(",")) src.substringAfter(",") else src
        // Base64 decodes to ~3/4 of its length: refuse oversized input before allocating.
        if (base64.length.toLong() * 3 / 4 > maxBytes) return null
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        if (bytes.size > maxBytes) return null
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }
}

/** [decodeBitmap] as a Compose [ImageBitmap], decoded once per distinct [src]. */
@Composable
internal fun rememberImageBitmap(src: String?): ImageBitmap? =
    remember(src) { decodeBitmap(src)?.asImageBitmap() }

/**
 * SF Symbol name → Material icon. `.fill` names map to Filled icons, plain
 * names to Outlined where a distinct outline exists. Unknown names try their
 * base name (dropping `.fill` / `.circle` / `.fill.circle` suffixes) and then
 * fall back to a neutral outlined circle. Null / blank → null (no icon).
 */
internal object SfSymbols {
    private val map: Map<String, ImageVector> by lazy {
        mapOf(
            "house.fill" to Icons.Filled.Home,
            "house" to Icons.Outlined.Home,
            "gearshape.fill" to Icons.Filled.Settings,
            "gearshape" to Icons.Outlined.Settings,
            "gear" to Icons.Outlined.Settings,
            "photo.on.rectangle" to Icons.Outlined.PhotoLibrary,
            "photo.on.rectangle.fill" to Icons.Filled.PhotoLibrary,
            "photo.stack" to Icons.Outlined.PhotoLibrary,
            "photo" to Icons.Outlined.Image,
            "photo.fill" to Icons.Filled.Image,
            "arrow.clockwise" to Icons.Filled.Refresh,
            "arrow.counterclockwise" to Icons.Filled.Refresh,
            "ellipsis.circle" to Icons.Filled.MoreHoriz,
            "ellipsis.circle.fill" to Icons.Filled.MoreHoriz,
            "ellipsis" to Icons.Filled.MoreHoriz,
            "textformat" to Icons.Filled.TextFields,
            "textformat.size" to Icons.Filled.TextFields,
            "calendar" to Icons.Filled.CalendarMonth,
            "trash" to Icons.Outlined.Delete,
            "trash.fill" to Icons.Filled.Delete,
            "sparkles" to Icons.Filled.AutoAwesome,
            "chevron.backward" to Icons.AutoMirrored.Filled.ArrowBack,
            "chevron.left" to Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            "chevron.forward" to Icons.AutoMirrored.Filled.ArrowForward,
            "chevron.right" to Icons.AutoMirrored.Filled.KeyboardArrowRight,
            "chevron.down" to Icons.Filled.KeyboardArrowDown,
            "chevron.up" to Icons.Filled.KeyboardArrowUp,
            "arrow.left" to Icons.AutoMirrored.Filled.ArrowBack,
            "arrow.right" to Icons.AutoMirrored.Filled.ArrowForward,
            "arrow.up" to Icons.Filled.ArrowUpward,
            "arrow.down" to Icons.Filled.ArrowDownward,
            "books.vertical" to Icons.AutoMirrored.Outlined.MenuBook,
            "books.vertical.fill" to Icons.AutoMirrored.Filled.MenuBook,
            "book" to Icons.AutoMirrored.Outlined.MenuBook,
            "book.fill" to Icons.AutoMirrored.Filled.MenuBook,
            "safari" to Icons.Outlined.Explore,
            "safari.fill" to Icons.Filled.Explore,
            "compass" to Icons.Outlined.Explore,
            "square.and.arrow.up" to Icons.Filled.Share,
            "square.and.arrow.up.fill" to Icons.Filled.Share,
            "tray.fill" to Icons.Filled.Inbox,
            "tray" to Icons.Outlined.Inbox,
            "plus" to Icons.Filled.Add,
            "plus.circle" to Icons.Filled.AddCircle,
            "plus.circle.fill" to Icons.Filled.AddCircle,
            "xmark" to Icons.Filled.Close,
            "xmark.circle" to Icons.Filled.Cancel,
            "xmark.circle.fill" to Icons.Filled.Cancel,
            "magnifyingglass" to Icons.Filled.Search,
            "person.fill" to Icons.Filled.Person,
            "person" to Icons.Outlined.Person,
            "person.crop.circle" to Icons.Outlined.AccountCircle,
            "person.crop.circle.fill" to Icons.Filled.AccountCircle,
            "person.circle" to Icons.Outlined.AccountCircle,
            "person.circle.fill" to Icons.Filled.AccountCircle,
            "heart.fill" to Icons.Filled.Favorite,
            "heart" to Icons.Outlined.FavoriteBorder,
            "star.fill" to Icons.Filled.Star,
            "star" to Icons.Outlined.StarBorder,
            "bell.fill" to Icons.Filled.Notifications,
            "bell" to Icons.Outlined.Notifications,
            "checkmark" to Icons.Filled.Check,
            "checkmark.circle" to Icons.Filled.CheckCircle,
            "checkmark.circle.fill" to Icons.Filled.CheckCircle,
            "pencil" to Icons.Filled.Edit,
            "square.and.pencil" to Icons.Filled.Edit,
            "envelope" to Icons.Outlined.Email,
            "envelope.fill" to Icons.Filled.Email,
            "folder" to Icons.Outlined.Folder,
            "folder.fill" to Icons.Filled.Folder,
            "doc" to Icons.Filled.Description,
            "doc.text" to Icons.Filled.Description,
            "link" to Icons.Filled.Link,
            "bookmark" to Icons.Outlined.Bookmark,
            "bookmark.fill" to Icons.Filled.Bookmark,
            "info.circle" to Icons.Outlined.Info,
            "info.circle.fill" to Icons.Filled.Info,
            "exclamationmark.triangle" to Icons.Filled.Warning,
            "exclamationmark.triangle.fill" to Icons.Filled.Warning,
            "lock" to Icons.Outlined.Lock,
            "lock.fill" to Icons.Filled.Lock,
            "globe" to Icons.Filled.Public,
            "map" to Icons.Filled.Map,
            "map.fill" to Icons.Filled.Map,
            "location" to Icons.Filled.LocationOn,
            "location.fill" to Icons.Filled.LocationOn,
            "mappin" to Icons.Filled.LocationOn,
            "camera" to Icons.Filled.CameraAlt,
            "camera.fill" to Icons.Filled.CameraAlt,
            "music.note" to Icons.Filled.MusicNote,
            "play.fill" to Icons.Filled.PlayArrow,
            "play" to Icons.Filled.PlayArrow,
            "pause.fill" to Icons.Filled.Pause,
            "pause" to Icons.Filled.Pause,
            "list.bullet" to Icons.AutoMirrored.Filled.List,
            "square.grid.2x2" to Icons.Filled.GridView,
            "square.grid.2x2.fill" to Icons.Filled.GridView,
            "slider.horizontal.3" to Icons.Filled.Tune,
            "line.3.horizontal" to Icons.Filled.Menu,
            "line.horizontal.3" to Icons.Filled.Menu,
        )
    }

    /** Icon used for names with no mapping. */
    val fallback: ImageVector get() = Icons.Outlined.Circle

    fun icon(name: String?): ImageVector? {
        if (name.isNullOrBlank()) return null
        map[name]?.let { return it }
        for (suffix in listOf(".fill", ".circle.fill", ".fill.circle", ".circle")) {
            if (name.endsWith(suffix)) map[name.removeSuffix(suffix)]?.let { return it }
        }
        return fallback
    }

    /** Whether [name] has an explicit mapping (no fallback). */
    fun isMapped(name: String?): Boolean = name != null && map.containsKey(name)
}

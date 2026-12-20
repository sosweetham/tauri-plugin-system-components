package com.sosweetham.systemcomponents

import android.app.Activity
import android.view.ViewTreeObserver
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Floating components over (or `below`) the WebView: lifecycle (create /
 * update / remove), anchoring (topLeading … fill, absolute, document) and
 * sizing. Rendering of each kind is delegated to [ComponentRegistry].
 * Mirrors ios/Sources/ComponentsOverlay.swift.
 *
 * Two layers at most: `"components"` (above the WebView, z = COMPONENTS) and
 * `"components.below"` (under it). Each is a full-size transparent box per
 * component with no input modifiers, so touches that miss a control fall
 * through to the WebView. UI thread only.
 */
internal class ComponentsOverlay(
    private val activity: Activity,
    private val host: OverlayHost,
    private val emitter: Emitter,
) {
    private val ctx = RenderContext(emitter, host)

    /** Top-level components in creation order (later draws on top). */
    private val tops = mutableStateListOf<ComponentState>()

    /** Every registered id (top-level and children) → its state. */
    private val registry = HashMap<String, ComponentState>()

    /** Child id → the top-level state it belongs to. */
    private val ownerOf = HashMap<String, ComponentState>()

    private val layerViews = HashMap<String, ComposeView>()

    // ---- `document` anchor: WebView viewport tracking ---------------------

    /** WebView frame (px, relative to the layers), scroll (px) and scale (px per CSS px). */
    private data class CoViewport(
        val left: Int = 0,
        val top: Int = 0,
        val width: Int = 0,
        val height: Int = 0,
        val scrollX: Float = 0f,
        val scrollY: Float = 0f,
        val scale: Float = 1f,
        /** px of native chrome (status bar, adaptive top bar) covering the WebView's top. */
        val chromeTop: Int = 0,
    )

    /**
     * Bottom edge, in window px, of the native chrome covering the top of the
     * screen. Set by the plugin. A sticky `document` component pins below it,
     * like iOS, where the status bar and adaptive navigation bar are excluded.
     */
    var topChromePx: () -> Int = { 0 }

    private var viewport by mutableStateOf(CoViewport())
    private var trackedObserver: ViewTreeObserver? = null
    private var trackedWebView: WebView? = null
    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        refreshViewport()
        true
    }
    private val scrollListener = ViewTreeObserver.OnScrollChangedListener { refreshViewport() }

    // ---- lifecycle --------------------------------------------------------

    /** Create (replacing any existing component with the same id, children included). */
    fun create(args: CreateComponentArgs) {
        val state = ComponentState.from(args)
        // Replace: drop the same id and any id the new tree reuses (iOS `build`
        // removes each id before building it).
        for (s in state.flatten()) remove(s.id)
        // Unknown kinds are ignored, like iOS (`ComponentRegistry.make` → nil).
        if (!ComponentRegistry.knows(state.kind)) {
            syncLayers()
            return
        }
        register(state, state)
        tops.add(state)
        if (state.below) host.makeWebViewTransparent()
        syncLayers()
    }

    /** Merge props into the component (top-level or child) with [id]; false = unknown id. */
    fun update(id: String, props: ComponentPropsArgs): Boolean {
        val state = registry[id] ?: return false
        // Geometry (x / y / width / height / sticky*) is read by the placement
        // modifiers from `state.props`, so merging re-places the view.
        state.update(props)
        return true
    }

    /** Remove a component (and its children); no-op when absent. */
    fun remove(id: String) {
        val state = registry[id] ?: return
        val owner = ownerOf[id]
        if (owner != null && owner !== state) {
            // A child: unregister it (and its descendants) and drop it from its
            // container's rendered children (iOS `removeFromSuperview`).
            unregister(state)
            state.removed = true
            return
        }
        unregister(state)
        tops.remove(state)
        syncLayers()
    }

    /** Remove everything (activity teardown). */
    fun removeAll() {
        registry.clear()
        ownerOf.clear()
        tops.clear()
        syncLayers()
    }

    private fun register(state: ComponentState, top: ComponentState) {
        registry[state.id] = state
        ownerOf[state.id] = top
        // Children of unknown kinds are never built on iOS either.
        for (c in state.children) if (ComponentRegistry.knows(c.kind)) register(c, top)
    }

    private fun unregister(state: ComponentState) {
        for (s in state.flatten()) {
            if (registry[s.id] === s) {
                registry.remove(s.id)
                ownerOf.remove(s.id)
            }
        }
    }

    // ---- layers -----------------------------------------------------------

    private fun syncLayers() {
        syncLayer(below = false)
        syncLayer(below = true)
        val needsTracking = tops.any { it.anchor == "document" }
        if (needsTracking) startTracking() else stopTracking()
    }

    private fun syncLayer(below: Boolean) {
        val key = if (below) LAYER_BELOW else LAYER_ABOVE
        val wanted = tops.any { it.below == below }
        if (wanted && !host.hasLayer(key)) {
            layerViews[key] = host.setLayer(key, below = below, z = LayerZ.COMPONENTS) { LayerContent(below) }
        } else if (!wanted && host.hasLayer(key)) {
            host.removeLayer(key)
            layerViews.remove(key)
            if (below) host.restoreWebViewBackground()
        }
    }

    @Composable
    private fun LayerContent(below: Boolean) {
        Box(Modifier.fillMaxSize()) {
            for (state in tops) {
                if (state.below != below) continue
                key(state) { Placed(state) }
            }
        }
    }

    @Composable
    private fun Placed(state: ComponentState) {
        when (state.anchor) {
            "fill" -> ComponentRegistry.Render(state, ctx, Modifier.fillMaxSize())
            "absolute" -> ComponentRegistry.Render(state, ctx, Modifier.fillMaxSize().coAbsolute(state))
            "document" ->
                // Clipped to the WebView, like the iOS view inside its scroll view.
                Box(Modifier.fillMaxSize().coWebViewFrame().clipToBounds()) {
                    ComponentRegistry.Render(state, ctx, Modifier.coDocument(state))
                }
            else -> {
                val props = state.props
                val margin = cssDp(props.inset, 16.dp)
                // The iOS safe area: system bars + cutout, not the keyboard (IME).
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                    RenderSizedControl(
                        state,
                        Modifier.coAnchor(state.anchor, margin, cssDp(state.dx), cssDp(state.dy)),
                    )
                }
            }
        }
    }

    /**
     * Anchored kinds size the *control* (iOS puts width/height constraints on
     * the control, inside the glass capsule's padding), so the glass wrap is
     * done here rather than in [ComponentRegistry.Render] — same capsule.
     */
    @Composable
    private fun RenderSizedControl(state: ComponentState, placement: Modifier) {
        val renderer = ComponentRegistry.renderers[state.kind] ?: return
        val props = state.props
        val size = Modifier.cssSize(props.width, props.height)
        if (props.glass == true && state.kind != "glass") {
            GlassCapsule(modifier = placement, tint = parseHexColor(props.tint)) {
                renderer.Render(state, ctx, size)
            }
        } else {
            renderer.Render(state, ctx, placement.then(size))
        }
    }

    // ---- placement modifiers ---------------------------------------------
    // Each reports the full parent size (a plain, input-free box) and places
    // the component inside it, so geometry needs no parent cooperation.

    /** Safe-area anchoring (iOS `activateAnchorConstraints`). */
    private fun Modifier.coAnchor(anchor: String, margin: Dp, dx: Dp, dy: Dp): Modifier =
        layout { measurable, constraints ->
            if (!constraints.hasBoundedWidth || !constraints.hasBoundedHeight) {
                val p = measurable.measure(constraints)
                return@layout layout(p.width, p.height) { p.placeRelative(0, 0) }
            }
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val m = margin.roundToPx()
            val ox = dx.roundToPx()
            val oy = dy.roundToPx()
            val placeable =
                when (anchor) {
                    "bottom", "top" -> {
                        val span = (w - 2 * m).coerceAtLeast(0)
                        measurable.measure(Constraints(minWidth = span, maxWidth = span, minHeight = 0, maxHeight = h))
                    }
                    "leading", "trailing" -> {
                        val span = (h - 2 * m).coerceAtLeast(0)
                        measurable.measure(Constraints(minWidth = 0, maxWidth = w, minHeight = span, maxHeight = span))
                    }
                    else -> measurable.measure(Constraints(maxWidth = w, maxHeight = h))
                }
            val pw = placeable.width
            val ph = placeable.height
            layout(w, h) {
                // placeRelative mirrors x in RTL, so leading/trailing follow the
                // layout direction as on iOS.
                when (anchor) {
                    "topLeading" -> placeable.placeRelative(m + ox, m + oy)
                    "bottomLeading" -> placeable.placeRelative(m + ox, h - ph - (m + oy))
                    "bottomTrailing" -> placeable.placeRelative(w - pw - (m + ox), h - ph - (m + oy))
                    "center" -> placeable.place((w - pw) / 2 + ox, (h - ph) / 2 + oy)
                    "bottom" -> placeable.placeRelative(m + ox, h - ph - (m + oy))
                    "top" -> placeable.placeRelative(m + ox, m + oy)
                    "leading" -> placeable.placeRelative(m + ox, m)
                    "trailing" -> placeable.placeRelative(w - pw - (m + ox), m)
                    else -> placeable.placeRelative(w - pw - (m + ox), m + oy) // topTrailing
                }
            }
        }

    /** `absolute`: x / y / width ?: 200 / height ?: 120 CSS px from the layer's top-left. */
    private fun Modifier.coAbsolute(state: ComponentState): Modifier =
        layout { measurable, constraints ->
            val p = state.props
            val pw = cssDp(p.width, 200.dp).roundToPx().coerceAtLeast(0)
            val ph = cssDp(p.height, 120.dp).roundToPx().coerceAtLeast(0)
            val placeable = measurable.measure(Constraints.fixed(pw, ph))
            val w = if (constraints.hasBoundedWidth) constraints.maxWidth else pw
            val h = if (constraints.hasBoundedHeight) constraints.maxHeight else ph
            layout(w, h) {
                placeable.place(cssDp(p.x).roundToPx(), cssDp(p.y).roundToPx())
            }
        }

    /** Sizes/positions its content to the WebView's frame within the layer. */
    private fun Modifier.coWebViewFrame(): Modifier =
        layout { measurable, constraints ->
            val vp = viewport
            val placeable = measurable.measure(Constraints.fixed(vp.width.coerceAtLeast(0), vp.height.coerceAtLeast(0)))
            val w = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
            val h = if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height
            layout(w, h) { placeable.place(vp.left, vp.top) }
        }

    /**
     * `document`: page CSS px, scaled by the WebView zoom and offset by its
     * scroll, with `stickyTop` / `stickyBottom` clamping as iOS `ScrollPin.apply`.
     */
    private fun Modifier.coDocument(state: ComponentState): Modifier =
        layout { measurable, constraints ->
            val vp = viewport
            val p = state.props
            val scale = vp.scale
            val x = p.x ?: 0.0
            val y = p.y ?: 0.0
            val width = p.width ?: 200.0
            val height = p.height ?: 44.0
            var top = y
            val stickyTop = p.stickyTop
            if (stickyTop != null) {
                val visibleTop = (vp.scrollY + vp.chromeTop) / scale
                top = max(top, visibleTop + stickyTop)
                val stickyBottom = p.stickyBottom
                if (stickyBottom != null) top = max(y, min(top, stickyBottom - height))
            }
            val pw = (width * scale).roundToInt().coerceAtLeast(0)
            val ph = (height * scale).roundToInt().coerceAtLeast(0)
            val placeable = measurable.measure(Constraints.fixed(pw, ph))
            val w = if (constraints.hasBoundedWidth) constraints.maxWidth else pw
            val h = if (constraints.hasBoundedHeight) constraints.maxHeight else ph
            layout(w, h) {
                placeable.place((x * scale - vp.scrollX).roundToInt(), (top * scale - vp.scrollY).roundToInt())
            }
        }

    // ---- WebView tracking -------------------------------------------------

    private fun startTracking() {
        val wv = host.webView ?: return
        val observer = wv.viewTreeObserver
        if (trackedWebView === wv && trackedObserver === observer && observer.isAlive) {
            refreshViewport()
            return
        }
        stopTracking()
        // Our own listeners (not WebView.setOnScrollChangeListener, which would
        // replace the host app's): scroll for page scrolls, pre-draw for zoom
        // and frame changes, which don't always report a scroll.
        observer.addOnScrollChangedListener(scrollListener)
        observer.addOnPreDrawListener(preDrawListener)
        trackedObserver = observer
        trackedWebView = wv
        refreshViewport()
    }

    private fun stopTracking() {
        val wv = trackedWebView
        val observer = trackedObserver?.takeIf { it.isAlive } ?: wv?.viewTreeObserver
        if (observer != null && observer.isAlive) {
            observer.removeOnScrollChangedListener(scrollListener)
            observer.removeOnPreDrawListener(preDrawListener)
        }
        trackedObserver = null
        trackedWebView = null
    }

    private fun refreshViewport() {
        val wv = host.webView ?: return
        // Layers share the WebView's parent; subtract the layer's own origin.
        val layer = layerViews[LAYER_ABOVE] ?: layerViews[LAYER_BELOW]
        // WebView.getScale() is pixels per CSS px (page zoom × density) on
        // Chromium WebView; fall back to the density if it reports nonsense.
        @Suppress("DEPRECATION")
        val reported = wv.scale
        val scale = if (reported.isFinite() && reported > 0f) reported else host.density
        val next =
            CoViewport(
                left = wv.left - (layer?.left ?: 0),
                top = wv.top - (layer?.top ?: 0),
                width = wv.width,
                height = wv.height,
                scrollX = wv.scrollX.toFloat(),
                scrollY = wv.scrollY.toFloat(),
                scale = scale,
                chromeTop = run {
                    val loc = IntArray(2)
                    wv.getLocationInWindow(loc)
                    (topChromePx() - loc[1]).coerceAtLeast(0)
                },
            )
        if (next == viewport) return
        viewport = next
        // Both listeners run inside the current traversal, after layout. Apply
        // the write now and invalidate the layers so Compose re-places
        // `document` components in this frame's draw (AndroidComposeView runs
        // pending measure/layout in dispatchDraw) instead of a frame later,
        // which would make them trail the page while scrolling.
        Snapshot.sendApplyNotifications()
        layerViews.values.forEach { it.invalidate() }
    }

    private companion object {
        const val LAYER_ABOVE = "components"
        const val LAYER_BELOW = "components.below"
    }
}

package com.sosweetham.systemcomponents

import android.app.Activity
import android.webkit.WebView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.tauri.annotation.Command
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin

/**
 * Android implementation of the system-components plugin, at parity with iOS:
 *
 * - tab bar (overlay + adaptive layouts) → [TabBarController] (Jetpack Compose);
 * - adaptive navigation-bar buttons → [TabBarController.createButton];
 * - floating components → [ComponentsOverlay] + [ComponentRegistry];
 * - sheets → Material `BottomSheetDialog` ([SheetController]).
 *
 * Validation mirrors ios/Sources/SystemComponentsPlugin.swift so both platforms
 * reject the same calls with the same messages. Every controller call happens
 * on the UI thread. Events mirror iOS exactly so the shared guest-js listeners
 * work unchanged: `tabSelected {id}` · `componentEvent {id,event,on?,value?,detail?}`
 * · `tabBarLayoutChanged {top,right,bottom,left}` · `sheetRow {sheetId,rowId}` ·
 * `sheetField {sheetId,rowId,value}` · `sheetSubmit {sheetId,rowId,values}` ·
 * `sheetDismissed {sheetId}`.
 */
@TauriPlugin
class SystemComponentsPlugin(private val activity: Activity) : Plugin(activity) {
    private val sheets = HashMap<String, SheetController>()
    private var cleanupHooked = false

    private val emitter = Emitter { event, data -> trigger(event, data) }
    private val host = OverlayHost(activity)
    private var tabBar: TabBarController? = null
    private var components: ComponentsOverlay? = null

    /** Last `safeAreaChanged` payload, to send only real changes. */
    private var lastSafeArea: List<Double>? = null

    override fun load(webView: WebView) {
        super.load(webView)
        activity.runOnUiThread {
            host.attachWebView(webView)
            // Rotation, resizing and system bars appearing all re-lay out the
            // webview; report the safe area when it actually changed. (A window
            // insets listener would replace the one Tauri's activity may set.)
            webView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> reportSafeArea() }
            // System bars can change without a relayout in edge-to-edge mode. Insets
            // are dispatched to every child of the content view, so an invisible
            // probe of our own hears them without replacing anyone's listener.
            val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
            if (content != null) {
                val probe = android.view.View(activity)
                androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(probe) { _, insets ->
                    probe.post { reportSafeArea() }
                    insets
                }
                content.addView(probe, android.view.ViewGroup.LayoutParams(0, 0))
                androidx.core.view.ViewCompat.requestApplyInsets(probe)
            }
        }
    }

    private fun reportSafeArea() {
        val insets = safeAreaCss()
        if (insets != lastSafeArea) {
            lastSafeArea = insets
            trigger("safeAreaChanged", safeAreaPayload(insets))
        }
    }

    /** Status bar, navigation bar and cutout insets as [top, right, bottom, left] CSS px. */
    private fun safeAreaCss(): List<Double> {
        val insets = activity.window?.decorView?.rootWindowInsets ?: return listOf(0.0, 0.0, 0.0, 0.0)
        val (l, t, r, b) =
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout(),
                )
                listOf(i.left, i.top, i.right, i.bottom)
            } else {
                @Suppress("DEPRECATION")
                listOf(
                    insets.systemWindowInsetLeft,
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,
                    insets.systemWindowInsetBottom,
                )
            }
        fun css(px: Int) = Math.round(host.pxToCss(px.toFloat()) * 100.0) / 100.0
        return listOf(css(t), css(r), css(b), css(l))
    }

    private fun safeAreaPayload(insets: List<Double>): JSObject =
        JSObject()
            .put("top", insets[0])
            .put("right", insets[1])
            .put("bottom", insets[2])
            .put("left", insets[3])

    @Command
    fun getSafeAreaInsets(invoke: Invoke) {
        ui(invoke) { invoke.resolve(safeAreaPayload(safeAreaCss())) }
    }

    /**
     * Forces plugin UI light or dark (`system` follows the device): Compose
     * layers via [AppearanceOverride], sheets opened afterwards, and the
     * status/navigation bar icon colours. The webview's colours are the app's.
     */
    @Command
    fun setAppearance(invoke: Invoke) {
        val args = invoke.parseArgs(SetAppearanceArgs::class.java)
        val forced =
            when (args.appearance) {
                "light" -> false
                "dark" -> true
                "system" -> null
                else -> {
                    invoke.reject("appearance must be light, dark or system")
                    return
                }
            }
        ui(invoke) {
            AppearanceOverride.forcedDark = forced
            appearanceSet = true
            applyBarIcons(AppearanceOverride.isDark(activity))
            if (systemThemeCallback == null) {
                ensureCleanup()
                // Following the system: the activity handles uiMode changes itself
                // (no recreation), so update the bar icons when dark mode flips.
                // Unregistered in ensureCleanup's onDestroy.
                val callback =
                    object : android.content.ComponentCallbacks {
                        override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
                            if (!appearanceSet || AppearanceOverride.forcedDark != null) return
                            val night = newConfig.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
                            activity.runOnUiThread {
                                applyBarIcons(night == android.content.res.Configuration.UI_MODE_NIGHT_YES)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onLowMemory() {}
                    }
                activity.application.registerComponentCallbacks(callback)
                systemThemeCallback = callback
            }
            invoke.resolve()
        }
    }

    /** setAppearance has been called: the plugin now owns the bar icon colours. */
    private var appearanceSet = false
    private var systemThemeCallback: android.content.ComponentCallbacks? = null

    /** Light icons on a dark appearance, dark icons on a light one. */
    private fun applyBarIcons(dark: Boolean) {
        val window = activity.window ?: return
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    private fun tabBar(): TabBarController =
        tabBar ?: TabBarController(activity, host, emitter).also { tabBar = it }

    private fun components(): ComponentsOverlay =
        components ?: ComponentsOverlay(activity, host, emitter).also {
            it.topChromePx = { maxOf(statusBarPx(), tabBar?.topInsetPx() ?: 0) }
            components = it
        }

    /** The status bar (and top cutout) height in window px. */
    private fun statusBarPx(): Int {
        val insets = activity.window?.decorView?.rootWindowInsets ?: return 0
        return if (android.os.Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(
                android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.displayCutout(),
            ).top
        } else {
            @Suppress("DEPRECATION")
            insets.systemWindowInsetTop
        }
    }

    /** Run [block] on the UI thread, rejecting [invoke] if it throws. */
    private fun ui(invoke: Invoke, block: () -> Unit) {
        activity.runOnUiThread {
            try {
                block()
            } catch (e: Exception) {
                invoke.reject(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    // ------------------------------------------------------------ tab bar

    @Command
    fun configureTabBar(invoke: Invoke) {
        val args = invoke.parseArgs(ConfigureTabBarArgs::class.java)
        if (args.items.isEmpty()) {
            invoke.reject("configureTabBar requires at least one item")
            return
        }
        if (args.isAdaptive && (args.items.size > 5 || args.accessory != null)) {
            invoke.reject("adaptive layout supports up to five tabs; use navigation buttons instead of accessory")
            return
        }
        if (args.items.map { it.id }.toSet().size != args.items.size) {
            invoke.reject("tab ids must be unique")
            return
        }
        ui(invoke) {
            tabBar().configure(args)
            invoke.resolve()
        }
    }

    @Command
    fun removeTabBar(invoke: Invoke) {
        ui(invoke) {
            tabBar?.remove()
            invoke.resolve()
        }
    }

    @Command
    fun showTabBar(invoke: Invoke) = setHidden(false, invoke)

    @Command
    fun hideTabBar(invoke: Invoke) = setHidden(true, invoke)

    private fun setHidden(hidden: Boolean, invoke: Invoke) {
        ui(invoke) {
            val bar = tabBar?.takeIf { it.isConfigured }
            if (bar == null) {
                invoke.reject("tab bar is not configured")
            } else {
                bar.setHidden(hidden)
                invoke.resolve()
            }
        }
    }

    @Command
    fun selectTab(invoke: Invoke) {
        val args = invoke.parseArgs(SelectTabArgs::class.java)
        ui(invoke) {
            val bar = tabBar?.takeIf { it.isConfigured }
            when {
                bar == null -> invoke.reject("tab bar is not configured")
                bar.select(args.id) -> invoke.resolve()
                else -> invoke.reject("unknown tab id: ${args.id}")
            }
        }
    }

    @Command
    fun setBadge(invoke: Invoke) {
        val args = invoke.parseArgs(SetBadgeArgs::class.java)
        ui(invoke) {
            val bar = tabBar?.takeIf { it.isConfigured }
            when {
                bar == null -> invoke.reject("tab bar is not configured")
                bar.setBadge(args.id, args.value) -> invoke.resolve()
                else -> invoke.reject("unknown tab id: ${args.id}")
            }
        }
    }

    @Command
    fun getTabBarInsets(invoke: Invoke) {
        ui(invoke) {
            val bottom = tabBar?.takeIf { it.isConfigured }?.bottomInset() ?: 0.0
            invoke.resolve(JSObject().put("bottom", bottom))
        }
    }

    // ------------------------------------------------------------ components

    @Command
    fun createComponent(invoke: Invoke) {
        val args = invoke.parseArgs(CreateComponentArgs::class.java)
        ui(invoke) {
            if (hasNestedNavigation(args.children)) {
                invoke.reject("navigation placement is only supported on top-level components, not children")
                return@ui
            }
            val placement = args.navigation
            if (placement != null) {
                val bar = tabBar
                if (args.kind != "button" || placement !in setOf("leading", "trailing") ||
                    bar == null || !bar.isAdaptive
                ) {
                    invoke.reject("navigation placement requires a button and adaptive tab layout")
                    return@ui
                }
                components?.remove(args.id)
                bar.createButton(args)
                invoke.resolve()
                return@ui
            }
            tabBar?.removeButton(args.id)
            components().create(args)
            invoke.resolve()
        }
    }

    @Command
    fun updateComponent(invoke: Invoke) {
        val args = invoke.parseArgs(UpdateComponentArgs::class.java)
        ui(invoke) {
            if (tabBar?.updateButton(args.id, args.props) == true ||
                components?.update(args.id, args.props) == true
            ) {
                invoke.resolve()
            } else {
                invoke.reject("unknown component: ${args.id}")
            }
        }
    }

    @Command
    fun updateComponents(invoke: Invoke) {
        val args = invoke.parseArgs(UpdateComponentsArgs::class.java)
        ui(invoke) {
            // Batched DOM-sync updates: unknown ids are skipped, like iOS.
            for (item in args.components) {
                if (tabBar?.updateButton(item.id, item.props) != true) {
                    components?.update(item.id, item.props)
                }
            }
            invoke.resolve()
        }
    }

    @Command
    fun removeComponent(invoke: Invoke) {
        val args = invoke.parseArgs(RemoveComponentArgs::class.java)
        ui(invoke) {
            tabBar?.removeButton(args.id)
            components?.remove(args.id)
            invoke.resolve()
        }
    }

    /** Whether any descendant asks for a navigation-bar placement (top-level only). */
    private fun hasNestedNavigation(children: List<CreateComponentArgs>?): Boolean =
        (children ?: emptyList()).any { it.navigation != null || hasNestedNavigation(it.children) }

    // ------------------------------------------------------------ sheets

    /**
     * Dismiss any open sheets when the host activity is destroyed — otherwise the
     * dialogs leak their window and the controllers dangle. Registered once,
     * lazily, the first time a sheet is presented. Clearing `sheets` before
     * dismissing avoids the dismiss listener mutating the map mid-iteration.
     */
    private fun ensureCleanup() {
        if (cleanupHooked) return
        val owner = activity as? LifecycleOwner ?: return
        cleanupHooked = true
        owner.lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    systemThemeCallback?.let { activity.application.unregisterComponentCallbacks(it) }
                    systemThemeCallback = null
                    val open = sheets.values.toList()
                    sheets.clear()
                    for (controller in open) runCatching { controller.dismiss() }
                }
            },
        )
    }

    private fun sheetOptions(args: PresentSheetArgs) =
        SheetOptions(
            detents = args.detents,
            grabber = args.grabber ?: true,
            cornerRadius = args.cornerRadius,
            dismissible = args.dismissible ?: true,
        )

    @Command
    fun presentSheet(invoke: Invoke) {
        val args = invoke.parseArgs(PresentSheetArgs::class.java)
        activity.runOnUiThread {
            ensureCleanup()
            try {
                val existing = sheets[args.id]
                if (existing != null && existing.isShowing) {
                    // Already up — refresh the rows and presentation in place (matches iOS).
                    existing.update(args.rows)
                    existing.applyOptions(sheetOptions(args))
                    invoke.resolve()
                    return@runOnUiThread
                }
                val controller =
                    SheetController(
                        activity,
                        args.tint,
                        args.rows,
                        options = sheetOptions(args),
                        callbacks =
                        SheetCallbacks(
                            onRow = { rowId ->
                                emit("sheetRow", payload(args.id).put("rowId", rowId))
                            },
                            onField = { rowId, value ->
                                emit(
                                    "sheetField",
                                    payload(args.id).put("rowId", rowId).put("value", value),
                                )
                            },
                            onSubmit = { rowId, values ->
                                emit(
                                    "sheetSubmit",
                                    payload(args.id).put("rowId", rowId).put("values", values),
                                )
                            },
                            onDismissed = {
                                sheets.remove(args.id)
                                emit("sheetDismissed", payload(args.id))
                            },
                        ),
                    )
                sheets[args.id] = controller
                controller.show()
                invoke.resolve()
            } catch (e: Exception) {
                invoke.reject(e.message ?: "presentSheet failed")
            }
        }
    }

    @Command
    fun dismissSheet(invoke: Invoke) {
        val args = invoke.parseArgs(DismissSheetArgs::class.java)
        activity.runOnUiThread {
            sheets.remove(args.id)?.dismiss()
            invoke.resolve()
        }
    }

    private fun payload(sheetId: String): JSObject = JSObject().put("sheetId", sheetId)

    private fun emit(event: String, data: JSObject) = trigger(event, data)
}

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

    override fun load(webView: WebView) {
        super.load(webView)
        activity.runOnUiThread { host.attachWebView(webView) }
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
                    val open = sheets.values.toList()
                    sheets.clear()
                    for (controller in open) runCatching { controller.dismiss() }
                }
            },
        )
    }

    @Command
    fun presentSheet(invoke: Invoke) {
        val args = invoke.parseArgs(PresentSheetArgs::class.java)
        activity.runOnUiThread {
            ensureCleanup()
            try {
                val existing = sheets[args.id]
                if (existing != null && existing.isShowing) {
                    // Already up — refresh the rows in place (matches iOS).
                    existing.update(args.rows)
                    invoke.resolve()
                    return@runOnUiThread
                }
                val controller =
                    SheetController(
                        activity,
                        args.tint,
                        args.rows,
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

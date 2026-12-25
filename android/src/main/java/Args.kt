package com.sosweetham.systemcomponents

import app.tauri.annotation.InvokeArg

// Invoke argument models, decoded by Tauri's Jackson mapper (unknown fields are
// ignored; JSON null into a primitive fails, so every optional is nullable).
// Field names are the camelCase keys the Rust layer serialises (src/models.rs)
// and mirror ios/Sources/SystemComponentsPlugin.swift + Components/ComponentArgs.swift.
// Treat instances as read-only once decoded.

// ---------------------------------------------------------------- sheets

@InvokeArg
internal class SheetOptionArg {
    lateinit var value: String
    lateinit var label: String
}

@InvokeArg
internal class SheetRowArg {
    lateinit var id: String
    var kind: String? = null
    var label: String = ""
    var detail: String? = null
    var image: String? = null
    var sfSymbol: String? = null
    var badge: String? = null
    var destructive: Boolean? = null
    var header: Boolean? = null
    var value: String? = null
    var on: Boolean? = null
    var placeholder: String? = null
    var options: List<SheetOptionArg>? = null
}

@InvokeArg
internal class PresentSheetArgs {
    lateinit var id: String
    var tint: String? = null
    var rows: List<SheetRowArg> = emptyList()
    /** `"half"` / `"full"` / height in CSS px (a number); null = half + full. */
    var detents: List<Any>? = null
    /** Drag handle; null = shown. */
    var grabber: Boolean? = null
    /** Top corner radius, CSS px; null = Material's. */
    var cornerRadius: Double? = null
    /** Swipe down / tap outside closes it; null = true. */
    var dismissible: Boolean? = null
}

@InvokeArg
internal class DismissSheetArgs {
    lateinit var id: String
}

// ---------------------------------------------------------------- tab bar

@InvokeArg
internal class TabItemArgs {
    lateinit var id: String
    var title: String = ""
    var sfSymbol: String? = null
    /** Bitmap icon as base64 (raw or data: URL), e.g. an avatar. Wins over sfSymbol. */
    var image: String? = null
    /** Clip the bitmap to a circle (avatar style). */
    var circular: Boolean? = null
    var badge: String? = null
}

/** The standalone account button beside the bar (overlay layout only). */
@InvokeArg
internal class AccessoryArgs {
    lateinit var id: String
    var sfSymbol: String? = null
    var image: String? = null
    /** Label when docked, accessible name when floating; null = "Account". */
    var title: String? = null
    /** Diameter, CSS px; null = the bar's height. */
    var size: Double? = null
    /** Gap from the bar, CSS px; null = 14. */
    var gap: Double? = null
}

@InvokeArg
internal class ConfigureTabBarArgs {
    /** `"overlay"` (default, also when null) or `"adaptive"`. */
    var layout: String? = null
    var items: List<TabItemArgs> = emptyList()
    var selectedId: String? = null
    /** Hex accent `#RRGGBB[AA]` for the selected item. */
    var tint: String? = null
    /** Overlay layout only; the plugin rejects it with `adaptive`. */
    var accessory: AccessoryArgs? = null
    /** Overlay layout: `"fill"`, `"centered"` or `"automatic"` (default). */
    var itemPositioning: String? = null
    /** Overlay layout: `"floating"` (default, also when null) or `"docked"`. */
    var style: String? = null
    /** Overlay layout: spacing around the bar, CSS px. */
    var padding: PaddingArgs? = null
    /** Overlay layout: item row height, CSS px. */
    var height: Double? = null
    /** Overlay layout: item width when centred, CSS px. */
    var itemWidth: Double? = null
    /** Overlay layout: gap between items, CSS px. */
    var itemSpacing: Double? = null

    val isAdaptive: Boolean get() = layout == "adaptive"
    val isDocked: Boolean get() = style == "docked"
}

@InvokeArg
internal class PaddingArgs {
    var top: Double? = null
    var bottom: Double? = null
    var horizontal: Double? = null
}

@InvokeArg
internal class SetAppearanceArgs {
    /** `"light"`, `"dark"` or `"system"`. */
    var appearance: String = "system"
}

@InvokeArg
internal class SelectTabArgs {
    lateinit var id: String
}

@InvokeArg
internal class SetBadgeArgs {
    lateinit var id: String
    /** null clears the badge; "" shows a dot (as UIKit). */
    var value: String? = null
}

// ---------------------------------------------------------------- components

/** One action in a navigation-bar button's menu. */
@InvokeArg
internal class MenuItemArgs {
    lateinit var id: String
    var title: String = ""
    var sfSymbol: String? = null
    var subtitle: String? = null
    var destructive: Boolean? = null
}

/**
 * Per-kind properties. All optional; a component reads only what it needs. In
 * an update only the non-null fields change (see [Props.merged]).
 */
@InvokeArg
internal class ComponentPropsArgs {
    var label: String? = null
    var on: Boolean? = null
    var value: Double? = null
    var min: Double? = null
    var max: Double? = null
    var sfSymbol: String? = null
    var image: String? = null
    var circular: Boolean? = null
    var glass: Boolean? = null
    var prominent: Boolean? = null
    var tint: String? = null
    var width: Double? = null
    var height: Double? = null
    /** Top-left position in CSS px, for `absolute` / `document` placement. */
    var x: Double? = null
    var y: Double? = null
    /** Corner radius for `glass` panels. */
    var cornerRadius: Double? = null
    /** `document` anchor: stick this many CSS px below the top of the visible area
     * (below the status bar and the adaptive top bar). */
    var stickyTop: Double? = null
    /** `document` anchor: bottom edge (document CSS px) of the containing block. */
    var stickyBottom: Double? = null
    /** `tabBar`: item width / gap, CSS px. */
    var itemWidth: Double? = null
    var itemSpacing: Double? = null
    /** Glass capsule insets (`glass: true`) or a button's content padding. */
    var padding: PaddingArgs? = null
    /** Minimum glass capsule height, CSS px (default 44). */
    var minHeight: Double? = null
    /** `"regular"` (default) or `"clear"`: a lighter glass fill. */
    var glassStyle: String? = null
    /** `segmented`: fill and text colours of an item's badge pill. */
    var badgeColor: String? = null
    var badgeTextColor: String? = null
    // `container` layout.
    /** `"horizontal"` (default) or `"vertical"`. */
    var axis: String? = null
    /** `"center"` (default), `"leading"`, `"trailing"`, `"fill"`. */
    var align: String? = null
    var spacing: Double? = null
    var inset: Double? = null
    // `tabBar` / `segmented`.
    var items: List<TabItemArgs>? = null
    var selectedId: String? = null
    /** `"fill"`, `"centered"`, `"automatic"` (default). */
    var itemPositioning: String? = null
    /** Navigation-bar button menu; an empty list removes it (taps `click` again). */
    var menu: List<MenuItemArgs>? = null
}

@InvokeArg
internal class CreateComponentArgs {
    /** `"leading"` / `"trailing"`: a button in the adaptive navigation bar. */
    var navigation: String? = null
    lateinit var id: String
    /** switch | button | slider | progress | image | glass | container | tabBar | segmented */
    lateinit var kind: String
    var props: ComponentPropsArgs? = null
    /** Default `"topTrailing"`; see `ComponentAnchor` in src/models.rs. */
    var anchor: String? = null
    var dx: Double? = null
    var dy: Double? = null
    /** Insert below the (made-transparent) WebView instead of above it. */
    var below: Boolean? = null
    /** Child components, for `kind == "container"` (recursive). */
    var children: List<CreateComponentArgs>? = null
}

@InvokeArg
internal class UpdateComponentArgs {
    lateinit var id: String
    var props: ComponentPropsArgs = ComponentPropsArgs()
}

@InvokeArg
internal class UpdateComponentsArgs {
    var components: List<UpdateComponentArgs> = emptyList()
}

@InvokeArg
internal class RemoveComponentArgs {
    lateinit var id: String
}

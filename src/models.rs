use serde::{Deserialize, Serialize};

/// A single tab in the native bottom tab bar.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TabItem {
    /// Stable identifier reported back in `tabSelected` events.
    pub id: String,
    /// User-visible label under the icon.
    pub title: String,
    /// SF Symbol name (e.g. "house.fill"). Must exist on the device's OS
    /// version; unknown names render a label-only item.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub sf_symbol: Option<String>,
    /// Bitmap icon as base64 (raw or `data:` URL) — e.g. a user avatar.
    /// Takes precedence over `sf_symbol`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub image: Option<String>,
    /// Clip the bitmap `image` to a circle (avatar style).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub circular: Option<bool>,
    /// Optional badge text (e.g. "3"). `None` shows no badge.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub badge: Option<String>,
}

/// A standalone account button floated beside the bar (Apple Music
/// search-button style). `image` (base64 / data URL) wins over `sf_symbol`.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AccessoryItem {
    /// Stable id reported back in `tabSelected` events when tapped.
    pub id: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub sf_symbol: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub image: Option<String>,
    /// Label where the accessory rides in the bar as its last item, and its
    /// screen-reader name where it is a round button. Default "Account".
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
    /// Diameter of the button, CSS px. Default: the bar's height.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub size: Option<f64>,
    /// Gap between the bar and the button, CSS px. Default 14.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub gap: Option<f64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum TabBarLayout {
    Overlay,
    Adaptive,
}

/// Look of the overlay tab bar.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum TabBarStyle {
    /// A capsule floating above the bottom edge (Liquid Glass on iOS 26). The default.
    Floating,
    /// A solid, full-width bar docked to the bottom edge, extending under the
    /// home indicator / system navigation bar. An accessory becomes its last item.
    Docked,
}

/// How a tab bar lays out its items (`UITabBar.itemPositioning` on iOS).
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum ItemPositioning {
    /// Spread across the full width.
    Fill,
    /// Hugged in the middle.
    Centered,
    /// Let the platform decide (fill on phones). The default.
    Automatic,
}

/// Edge spacing in CSS px. Unset values keep the default. What it pads depends
/// on where it is used: see `ConfigureTabBarOptions::padding` and
/// `ComponentProps::padding`.
#[derive(Debug, Clone, Copy, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Padding {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub top: Option<f64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub bottom: Option<f64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub horizontal: Option<f64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum NavigationPlacement {
    Leading,
    Trailing,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ConfigureTabBarOptions {
    /// Opt into system-managed tab/navigation placement (UIKit on iOS,
    /// Material 3 bar or rail on Android).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub layout: Option<TabBarLayout>,
    /// Overlay layout only: `Floating` (default) or `Docked`. Ignored with
    /// `layout: Adaptive` and on macOS.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub style: Option<TabBarStyle>,
    /// Overlay layout only: spacing around the bar.
    ///
    /// - `Docked`: `top` / `bottom` add space above / below the row of items
    ///   inside the solid bar, `horizontal` insets the row from the sides
    ///   (default 0).
    /// - `Floating`: `horizontal` is the capsule's gap from the screen sides,
    ///   `bottom` its gap from the bottom safe area (Android default 16 / 8; on
    ///   iOS added to the system's own placement, default 0). `top` does not apply.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub padding: Option<Padding>,
    /// Overlay layout only: how the items are laid out (default `Automatic`).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub item_positioning: Option<ItemPositioning>,
    /// Overlay layout only: height of the row of items, CSS px, excluding the
    /// home-indicator / navigation-bar area. Default: docked 50 (iOS) / 80
    /// (Android), floating capsule 64 (Android). The iOS floating capsule is
    /// the system tab bar and keeps its own height.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub height: Option<f64>,
    /// Overlay layout only: width of one item when the items are centred, CSS
    /// px (default 88; iOS floating: the system's). Maps to `UITabBar.itemWidth`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub item_width: Option<f64>,
    /// Overlay layout only: gap between items, CSS px (default 0; iOS
    /// floating: the system's). Maps to `UITabBar.itemSpacing`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub item_spacing: Option<f64>,
    pub items: Vec<TabItem>,
    /// Tab to select initially; defaults to the first item.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub selected_id: Option<String>,
    /// Hex accent color `#RRGGBB[AA]` — selected-item color on iOS and Android, glass
    /// capsule tint + selected segment color on macOS.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tint: Option<String>,
    /// Optional circular account button beside the bar (iOS, Android). Ignored on macOS,
    /// where the account button is an overlay component instead. Rejected with
    /// `layout: Adaptive`: use navigation buttons there.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub accessory: Option<AccessoryItem>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SelectTabOptions {
    pub id: String,
}

/// An option for a `select` sheet row.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SheetOption {
    pub value: String,
    pub label: String,
}

/// One row in a native sheet (iOS, Android), rendered natively. Tappable rows report
/// the `id` via `sheetRow`; form rows report via `sheetField` / `sheetSubmit`.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SheetRow {
    pub id: String,
    /// `header | action | text | textfield | toggle | datetime | select | submit`.
    /// Defaults to `action` (or `header` when `header == true`).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub kind: Option<String>,
    pub label: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub detail: Option<String>,
    /// Bitmap (base64 / data URL) — wins over `sf_symbol`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub image: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub sf_symbol: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub badge: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub destructive: Option<bool>,
    /// Back-compat: same as `kind: "header"`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub header: Option<bool>,
    /// Initial value: `textfield` text / `datetime` ISO-8601 with a time zone,
    /// such as JavaScript's `date.toISOString()` / `select` value.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub value: Option<String>,
    /// Initial `toggle` state.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub on: Option<bool>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub placeholder: Option<String>,
    /// `select` options.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub options: Option<Vec<SheetOption>>,
}

/// A named sheet height.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum SheetHeight {
    /// Half the screen.
    Half,
    /// The full height the platform allows (just below the status bar).
    Full,
}

/// A height a sheet can rest at: `"half"`, `"full"`, or a height in CSS px.
#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
#[serde(untagged)]
pub enum SheetDetent {
    Named(SheetHeight),
    Height(f64),
}

/// Present a native bottom sheet (Liquid Glass on iOS, Material on Android) with natively-rendered rows.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PresentSheetOptions {
    /// Stable id reported in `sheetRow` / `sheetDismissed` events.
    pub id: String,
    /// Hex accent `#RRGGBB[AA]` for badges / selection.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tint: Option<String>,
    pub rows: Vec<SheetRow>,
    /// Heights the sheet can rest at. Default `["half", "full"]`. iOS 15 has no
    /// custom heights and rounds a number to the nearest named one; Android
    /// uses the smallest and largest.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub detents: Option<Vec<SheetDetent>>,
    /// Show the drag handle at the top. Default true.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub grabber: Option<bool>,
    /// Top corner radius, in CSS px. Default 24 on iOS, Material's on Android.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub corner_radius: Option<f64>,
    /// Swiping down or tapping outside closes the sheet. Default true; false
    /// keeps it up until `dismissSheet` (or a submit row) closes it.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub dismissible: Option<bool>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DismissSheetOptions {
    pub id: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SetBadgeOptions {
    pub id: String,
    /// `None` clears the badge.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub value: Option<String>,
}

/// Space the web content should reserve so the floating bar doesn't cover it.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TabBarInsets {
    /// Bar height + bottom safe area, in CSS points.
    pub bottom: f64,
}

/// `UIGlassEffect.Style`: how much the glass obscures what is behind it.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum GlassStyle {
    Regular,
    Clear,
}

/// Light/dark appearance for native UI.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Appearance {
    Light,
    Dark,
    /// Follow the system setting (the default).
    System,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SetAppearanceOptions {
    pub appearance: Appearance,
}

/// Window edges covered by system UI (status bar, display cutout, home
/// indicator, system navigation bar), in CSS px.
#[derive(Debug, Clone, Copy, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SafeAreaInsets {
    pub top: f64,
    pub right: f64,
    pub bottom: f64,
    pub left: f64,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WindowGlassOptions {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub corner_radius: Option<f64>,
    /// Hex color, `#RRGGBB` or `#RRGGBBAA`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tint_color: Option<String>,
}

/// Payload of the `system-components://tab-selected` event emitted on macOS
/// (iOS and Android deliver the same shape through the plugin event channel).
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TabSelectedPayload {
    pub id: String,
}

/// Kind of native overlay component.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum ComponentKind {
    /// UISwitch / NSSwitch — emits `change` with `on`.
    Switch,
    /// UIButton (glass configuration on iOS 26) / NSButton — emits `click`.
    Button,
    /// UISlider / NSSlider — emits `change` with `value`.
    Slider,
    /// UIProgressView / NSProgressIndicator — display only.
    Progress,
    /// UIImageView / NSImageView — display only (avatars, thumbnails).
    Image,
    /// A bare glass panel (UIGlassEffect / NSGlassEffectView, blur
    /// fallback) — pair with `below: true` + `absolute` placement to back
    /// DOM elements with real glass (see `attachGlassCard` in the JS API).
    Glass,
    /// A layout container (UIStackView / NSStackView) that arranges its
    /// `children` along `props.axis` — the building block consumers compose
    /// their own nav (bar or sidebar) from. Imposes no specific layout.
    Container,
    /// The system tab bar (UITabBar / NSSegmentedControl) as a composable
    /// component: `props.items` are the tabs; selection arrives as a
    /// `select` component event whose `detail` is the chosen tab id.
    TabBar,
    /// UISegmentedControl (the iOS "tab view" of the HIG) — on a Liquid Glass
    /// capsule on iOS 26. `props.items` are the segments; selection arrives as a
    /// `select` component event whose `detail` is the chosen item id. iOS and
    /// Android.
    Segmented,
}

/// Where a component is pinned, relative to the window/safe area.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum ComponentAnchor {
    TopLeading,
    #[default]
    TopTrailing,
    BottomLeading,
    BottomTrailing,
    Center,
    /// Centered against one edge of the safe area — for docking a nav
    /// container as a bottom bar (`Bottom`) or a side rail (`Leading` /
    /// `Trailing`). `props.inset` sets the gap from that edge.
    Bottom,
    Top,
    Leading,
    Trailing,
    /// Position by `props.x`/`props.y` (CSS points from the top-left) —
    /// for views synced to DOM element rects.
    Absolute,
    /// Cover the whole window, resizing with it (e.g. background images).
    Fill,
    /// Position by `props.x`/`props.y` in *document* coordinates. The view
    /// lives inside the webview's scroll view, so it scrolls with the page
    /// natively; `props.stickyTop` pins it like `position: sticky`. iOS and
    /// Android (macOS treats it as `Absolute`).
    Document,
}

/// Per-kind properties. All optional; irrelevant fields are ignored.
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct ComponentProps {
    /// Text: button title, switch/slider accessibility label.
    pub label: Option<String>,
    /// Switch state.
    pub on: Option<bool>,
    /// Slider/progress value (progress is 0..1).
    pub value: Option<f64>,
    pub min: Option<f64>,
    pub max: Option<f64>,
    /// SF Symbol for buttons.
    pub sf_symbol: Option<String>,
    /// Bitmap as base64 (raw or `data:` URL) — image components, button icons.
    pub image: Option<String>,
    /// Clip the bitmap to a circle (avatar style).
    pub circular: Option<bool>,
    /// Wrap the control in a floating glass capsule.
    pub glass: Option<bool>,
    /// Prominent (tinted) button style.
    pub prominent: Option<bool>,
    /// Hex tint color `#RRGGBB[AA]`.
    pub tint: Option<String>,
    /// Explicit size in points (defaults to the control's natural size).
    pub width: Option<f64>,
    pub height: Option<f64>,
    /// Top-left position in CSS points, for `absolute` placement. Also
    /// accepted by `update_component` to move/resize (DOM scroll sync).
    pub x: Option<f64>,
    pub y: Option<f64>,
    /// Corner radius for `glass` panels.
    pub corner_radius: Option<f64>,
    /// `document` anchor: sticky offset from the top of the visible area,
    /// which starts below the chrome along the top edge: the status bar and,
    /// in the adaptive layout, the navigation buttons (not the bottom bar or
    /// side rail). An update can change it but not remove it — recreate the component to
    /// stop sticking.
    pub sticky_top: Option<f64>,
    /// `document` anchor: bottom edge of the containing block, in document
    /// CSS points. Like CSS sticky, the view stops sticking once its bottom
    /// reaches it. Requires `sticky_top` (ignored without it); omit to stick
    /// indefinitely. An update can change it but not remove it — recreate the
    /// component instead.
    pub sticky_bottom: Option<f64>,
    /// `segmented`: fill and text colors (`#RRGGBB[AA]`) of the item `badge` pill.
    pub badge_color: Option<String>,
    pub badge_text_color: Option<String>,

    // ── `container` layout ───────────────────────────────────────────────
    /// `horizontal` (a bar) or `vertical` (a sidebar). Default `horizontal`.
    pub axis: Option<String>,
    /// Cross-axis alignment of children: `center` (default) | `leading` |
    /// `trailing` | `fill`.
    pub align: Option<String>,
    /// Gap between children, in points.
    pub spacing: Option<f64>,
    /// Gap from the anchored edge of the safe area, in points.
    pub inset: Option<f64>,

    // ── `tabBar` ─────────────────────────────────────────────────────────
    /// The tabs, when `kind == tabBar`.
    pub items: Option<Vec<TabItem>>,
    /// Initially-selected tab id (defaults to the first).
    pub selected_id: Option<String>,
    /// How the `tabBar` lays out its items (default `Automatic`).
    pub item_positioning: Option<ItemPositioning>,
    /// `tabBar`: width of one item, CSS px (default 76).
    pub item_width: Option<f64>,
    /// `tabBar`: gap between items, CSS px (default the platform's).
    pub item_spacing: Option<f64>,

    // ── surface ──────────────────────────────────────────────────────────
    /// Space between the content and its surface, CSS px: the glass capsule
    /// of a `glass: true` control (default top/bottom 10, horizontal 14), or a
    /// button's own background (default the platform's).
    pub padding: Option<Padding>,
    /// Minimum height of the glass capsule around a `glass: true` control, CSS
    /// px (default 44).
    pub min_height: Option<f64>,
    /// Glass look: `Regular` (default) or `Clear`, the more transparent
    /// variant (`UIGlassEffect.Style`; a lighter fill on Android).
    pub glass_style: Option<GlassStyle>,

    // ── navigation-bar `button` ──────────────────────────────────────────
    /// A native menu opened by tapping the button (adaptive layout, iOS and Android).
    /// Choices arrive as a `select` component event whose `detail` is the
    /// item id; an empty list removes the menu so taps `click` again.
    pub menu: Option<Vec<MenuItem>>,
}

/// One action in a navigation-bar button's menu.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MenuItem {
    /// Reported as the `select` event's `detail`.
    pub id: String,
    pub title: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub sf_symbol: Option<String>,
    /// Secondary line under the title (iOS 16+; ignored below).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub subtitle: Option<String>,
    /// Red, destructive styling (e.g. delete).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub destructive: Option<bool>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CreateComponentOptions {
    /// Place a button in the adaptive navigation bar (iOS, Android). Top-level
    /// components only: it is rejected on `children`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub navigation: Option<NavigationPlacement>,
    /// Stable identifier, reported back in component events.
    pub id: String,
    pub kind: ComponentKind,
    #[serde(default)]
    pub props: ComponentProps,
    #[serde(default)]
    pub anchor: ComponentAnchor,
    /// Offset from the anchor, in points (dx grows inward/right, dy inward/down).
    #[serde(default)]
    pub dx: f64,
    #[serde(default)]
    pub dy: f64,
    /// Insert the view *below* the webview instead of above it. The webview
    /// is made transparent so unpainted DOM regions reveal the view — this
    /// is how glass panels sit behind DOM content (text stays sharp on
    /// top while the glass refracts what's behind the page). On iOS, with
    /// `Document`, the view sits under the page content and still scrolls
    /// with it (macOS treats `Document` as `Absolute`).
    #[serde(default)]
    pub below: bool,
    /// Child components, when `kind == container` — arranged along
    /// `props.axis`. Each child is a full component spec (so containers may
    /// nest, and a `tabBar` or `button` can live inside).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub children: Option<Vec<CreateComponentOptions>>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateComponentOptions {
    pub id: String,
    pub props: ComponentProps,
}

/// Batched form of [`UpdateComponentOptions`] — one IPC round trip and one
/// (animation-disabled) native transaction for all geometry updates of a
/// frame. Used by the DOM scroll-sync path.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateComponentsOptions {
    pub components: Vec<UpdateComponentOptions>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RemoveComponentOptions {
    pub id: String,
}

/// Payload of the `system-components://component-event` event on macOS (iOS
/// and Android deliver the same shape through the plugin event channel).
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ComponentEventPayload {
    pub id: String,
    /// `click` (button), `change` (switch/slider), or `select` (tab bar,
    /// segmented control, navigation-button menu).
    pub event: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub on: Option<bool>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub value: Option<f64>,
    /// String payload on `select` events: the chosen item id (`tabBar`,
    /// `segmented`) or menu item id (navigation button).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub detail: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GlassSupport {
    /// `true` when real Liquid Glass is available: iOS 26+ (built with
    /// Xcode 26+) or macOS 26+.
    pub supported: bool,
    /// `true` when iOS or macOS would draw a blur instead: an older system, or
    /// an iOS app built with an older Xcode. Both are `false` on Android,
    /// Windows and Linux.
    pub fallback: bool,
}

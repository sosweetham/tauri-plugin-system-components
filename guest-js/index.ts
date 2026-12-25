import { invoke, addPluginListener } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';

/** A single tab in the native bottom tab bar. */
export interface TabItem {
  /** Stable identifier reported back in `tabSelected` events. */
  id: string;
  /** User-visible label under the icon. */
  title: string;
  /**
   * SF Symbol name (e.g. `house.fill`). Must exist on the device's OS
   * version; unknown names render a label-only item.
   */
  sfSymbol?: string;
  /**
   * Bitmap icon as base64 (raw or `data:` URL) — e.g. a user avatar.
   * Takes precedence over `sfSymbol`.
   */
  image?: string;
  /** Clip the bitmap `image` to a circle (avatar style). */
  circular?: boolean;
  /** Optional badge text (e.g. `"3"`). */
  badge?: string;
}

/**
 * A standalone account button floated beside the bar (Apple Music
 * search-button style). `image` (base64 / `data:` URL) wins over `sfSymbol`.
 */
export interface TabBarAccessory {
  /** Stable id reported back in `tabSelected` events when tapped. */
  id: string;
  sfSymbol?: string;
  image?: string;
  /**
   * Label where the accessory rides in the bar as its last item (docked, and
   * any bar on iOS before 26), and its screen-reader name where it is a round
   * button. Default `"Account"`.
   */
  title?: string;
  /** Diameter of the button, CSS px. Default: the bar's height. */
  size?: number;
  /** Gap between the bar and the button, CSS px. Default 14. */
  gap?: number;
}

// ── Allowed values ───────────────────────────────────────────────────────────
// Each list is the single source of its union type, so apps can build pickers
// or validate input from them instead of repeating the values.

/** {@link ConfigureTabBarOptions.layout} */
export const TAB_BAR_LAYOUTS = ['overlay', 'adaptive'] as const;
export type TabBarLayout = (typeof TAB_BAR_LAYOUTS)[number];

/** {@link ConfigureTabBarOptions.style} */
export const TAB_BAR_STYLES = ['floating', 'docked'] as const;
export type TabBarStyle = (typeof TAB_BAR_STYLES)[number];

/** {@link ConfigureTabBarOptions.itemPositioning} and the `tabBar` component. */
export const ITEM_POSITIONINGS = ['automatic', 'fill', 'centered'] as const;
export type ItemPositioning = (typeof ITEM_POSITIONINGS)[number];

/** {@link ComponentProps.axis} */
export const CONTAINER_AXES = ['horizontal', 'vertical'] as const;
export type ContainerAxis = (typeof CONTAINER_AXES)[number];

/** {@link ComponentProps.align} */
export const CONTAINER_ALIGNMENTS = ['center', 'leading', 'trailing', 'fill'] as const;
export type ContainerAlignment = (typeof CONTAINER_ALIGNMENTS)[number];

/** {@link ComponentProps.glassStyle} */
export const GLASS_STYLES = ['regular', 'clear'] as const;
export type GlassStyle = (typeof GLASS_STYLES)[number];

/** {@link CreateComponentOptions.navigation} */
export const NAVIGATION_PLACEMENTS = ['leading', 'trailing'] as const;
export type NavigationPlacement = (typeof NAVIGATION_PLACEMENTS)[number];

/** {@link ComponentEvent.event} */
export const COMPONENT_EVENTS = ['click', 'change', 'select'] as const;
export type ComponentEventName = (typeof COMPONENT_EVENTS)[number];

/** {@link setAppearance} */
export const APPEARANCES = ['system', 'light', 'dark'] as const;
/** Light/dark appearance for native UI. `system` follows the OS setting. */
export type Appearance = (typeof APPEARANCES)[number];

/** {@link SheetRow.kind} */
export const SHEET_ROW_KINDS = [
  'header',
  'action',
  'text',
  'textfield',
  'toggle',
  'datetime',
  'select',
  'submit',
] as const;
export type SheetRowKind = (typeof SHEET_ROW_KINDS)[number];

/** Named sheet heights: half the screen, or as tall as the platform allows. */
export const SHEET_HEIGHTS = ['half', 'full'] as const;
export type SheetHeight = (typeof SHEET_HEIGHTS)[number];
/** A height a sheet can rest at: a named height or CSS px. */
export type SheetDetent = SheetHeight | number;

export interface ConfigureTabBarOptions {
  /** iOS: UIKit-managed tabs and navigation, including Duo's vertical rail.
   * Android: a Material 3 navigation bar, or a navigation rail on wide windows.
   * Defaults to the legacy overlay. Adaptive mode supports up to five tabs;
   * use navigation buttons instead of `accessory`. Ignored on macOS. */
  layout?: TabBarLayout;
  /**
   * Overlay layout only. `floating` (default): a capsule above the bottom edge
   * (Liquid Glass on iOS 26). `docked`: a solid, full-width bar on the bottom
   * edge that extends under the home indicator / system navigation bar; an
   * `accessory` becomes its last item. Ignored with `layout: 'adaptive'` and
   * on macOS.
   */
  style?: TabBarStyle;
  /**
   * Overlay layout only: spacing around the bar, in CSS px. Unset values keep
   * the default.
   * - `docked`: `top` / `bottom` add space above / below the row of items
   *   inside the solid bar (default 0); `horizontal` insets the row from the
   *   sides (default 0).
   * - `floating`: `horizontal` is the gap between the capsule and the screen
   *   sides, `bottom` the gap above the bottom safe area (Android default
   *   16 / 8; on iOS added to the system's own placement, default 0). `top`
   *   does not apply.
   */
  padding?: Padding;
  /** Overlay layout only: `fill` spreads the items across the bar, `centered`
   * hugs them in the middle, `automatic` (default) lets the platform decide. */
  itemPositioning?: ItemPositioning;
  /** Overlay layout only: height of the row of items in CSS px, excluding the
   * home-indicator / navigation-bar area. Default: docked 50 (iOS) / 80
   * (Android), floating capsule 64 (Android). The iOS floating capsule is the
   * system tab bar and keeps its own height. */
  height?: number;
  /** Overlay layout only: width of one item when the items are centred, CSS
   * px (default 88; iOS floating: the system's, via `UITabBar.itemWidth`). */
  itemWidth?: number;
  /** Overlay layout only: gap between items, CSS px (default 0; iOS
   * floating: the system's, via `UITabBar.itemSpacing`). */
  itemSpacing?: number;
  items: TabItem[];
  /** Tab to select initially; defaults to the first item. */
  selectedId?: string;
  /**
   * Hex accent color `#RRGGBB[AA]` — selected-item color on iOS and Android, glass
   * capsule tint + selected segment color on macOS.
   */
  tint?: string;
  /**
   * Optional circular account button beside the bar — iOS renders it as a
   * native tab-bar accessory (the bar shrinks to make room), Android as a
   * circular button beside the bar; taps arrive
   * through {@link onTabSelected} with this `id`. Ignored on macOS.
   */
  accessory?: TabBarAccessory;
}

/** The edges {@link Padding} sets. */
export const PADDING_EDGES = ['top', 'bottom', 'horizontal'] as const;
export type PaddingEdge = (typeof PADDING_EDGES)[number];

/** Edge spacing in CSS px; unset values keep the default. See
 * {@link ConfigureTabBarOptions.padding} and {@link ComponentProps.padding}. */
export type Padding = Partial<Record<PaddingEdge, number>>;

/** Space the web content should reserve so the floating bar doesn't cover it. */
export interface TabBarInsets {
  /** Bar height + bottom safe area, in CSS points. */
  bottom: number;
}

/** Every component kind, in the order of {@link ComponentKind}. */
export const COMPONENT_KINDS = [
  'switch',
  'button',
  'slider',
  'progress',
  'image',
  'glass',
  /** A layout container (stack) arranging its `children` along `props.axis` —
   * compose your own nav (bar or sidebar) from it; imposes no layout. */
  'container',
  /** The system tab bar as a component: `props.items` are the tabs; selection
   * arrives as a `select` event whose `detail` is the chosen tab id. */
  'tabBar',
  /** A segmented control (the HIG "tab view"), on a Liquid Glass capsule on
   * iOS 26: `props.items` are the segments (an item `badge` renders as a
   * colored pill); selection arrives as a `select` event whose `detail` is the
   * chosen item id. iOS and Android (a Material 3 segmented button). */
  'segmented',
] as const;
/** Kind of native overlay component. */
export type ComponentKind = (typeof COMPONENT_KINDS)[number];

/** Every anchor, in the order of {@link ComponentAnchor}. */
export const COMPONENT_ANCHORS = [
  'topLeading',
  'topTrailing',
  'bottomLeading',
  'bottomTrailing',
  'center',
  /** Centered against one safe-area edge — for docking a nav container as a
   * bottom bar or a side rail. `props.inset` sets the gap from the edge. */
  'bottom',
  'top',
  'leading',
  'trailing',
  /** Position by `props.x`/`props.y` (CSS points from the top-left). */
  'absolute',
  /** Cover the whole window, resizing with it. */
  'fill',
  /** Position by `props.x`/`props.y` in *document* coordinates (CSS points
   * from the top of the page). The view lives inside the webview's scroll view
   * and scrolls with the content natively — no per-frame JS sync — and
   * `props.stickyTop` pins it like `position: sticky`. iOS and Android (Android
   * follows the WebView's scroll and zoom); macOS treats it as `absolute`. */
  'document',
] as const;
/** Where a component is pinned, relative to the window/safe area. */
export type ComponentAnchor = (typeof COMPONENT_ANCHORS)[number];

/** Per-kind properties. All optional; irrelevant fields are ignored. */
export interface ComponentProps {
  /** Button title / accessibility label. */
  label?: string;
  /** Switch state. */
  on?: boolean;
  /** Slider/progress value (progress is 0..1 by default). */
  value?: number;
  min?: number;
  max?: number;
  /** SF Symbol for buttons. */
  sfSymbol?: string;
  /** Bitmap as base64 (raw or `data:` URL) — image components, button icons. */
  image?: string;
  /** Clip the bitmap to a circle (avatar style). */
  circular?: boolean;
  /** Wrap the control in a floating glass capsule. */
  glass?: boolean;
  /** Prominent (tinted) button style. */
  prominent?: boolean;
  /** Hex tint color `#RRGGBB[AA]`. */
  tint?: string;
  /** Explicit size in points (defaults to the control's natural size). */
  width?: number;
  height?: number;
  /**
   * Top-left position in CSS points: from the window's top-left for
   * `absolute`, from the top-left of the page for `document`. Also accepted
   * by {@link updateComponent} to move/resize.
   */
  x?: number;
  y?: number;
  /** Corner radius for `glass` panels. */
  cornerRadius?: number;
  /** `document` anchor: stick this many CSS points below the top of the
   * visible area, like `position: sticky; top: …`. The visible area starts
   * below the chrome along the top edge (the status bar and, in the adaptive
   * layout, the navigation buttons; not the bottom bar or side rail), so
   * `stickyTop: 8` sits just under it. An update can change it
   * but not remove it — recreate the component to stop sticking. */
  stickyTop?: number;
  /** `document` anchor: bottom edge of the containing block, in page CSS
   * points. Like CSS sticky, the view stops sticking once its bottom reaches
   * it. Requires `stickyTop` (ignored without it); omit to stick
   * indefinitely. An update can change it but not remove it — recreate the
   * component instead. */
  stickyBottom?: number;
  /** `segmented`: hex fill and text colors of the item `badge` pill. */
  badgeColor?: string;
  badgeTextColor?: string;

  // ── `container` layout ──────────────────────────────────────────────────
  /** `horizontal` (a bar) or `vertical` (a sidebar). Default `horizontal`. */
  axis?: ContainerAxis;
  /** Cross-axis alignment of children. Default `center`. */
  align?: ContainerAlignment;
  /** Gap between children, in points. */
  spacing?: number;
  /** Gap from the anchored safe-area edge, in points. */
  inset?: number;

  // ── `tabBar` / `segmented` ──────────────────────────────────────────────
  /** The tabs (`tabBar`) or segments (`segmented`). A `segmented` item shows
   * its `title`, or its `sfSymbol` only when `title` is empty (VoiceOver then
   * reads the item `id`). Updating `items` on a `segmented` rebuilds it. */
  items?: TabItem[];
  /** Selected item id (defaults to the first); via update, re-selects
   * without emitting an event. If updated `segmented` items drop the selected
   * item, the first is selected and reported as a `select` event. */
  selectedId?: string;
  /**
   * How the bar lays out its items (maps to `UITabBar.itemPositioning`):
   * `fill` spreads them across the full width, `centered` hugs them in the
   * middle, `automatic` (default) lets the system decide.
   */
  itemPositioning?: ItemPositioning;
  /** `tabBar`: width of one item, CSS px (default 76). */
  itemWidth?: number;
  /** `tabBar`: gap between items, CSS px (default the platform's). */
  itemSpacing?: number;

  // ── surface ──────────────────────────────────────────────────────────────
  /** Space between the content and its surface, CSS px: the glass capsule of a
   * `glass: true` control (default top/bottom 10, horizontal 14), or a
   * button's own background (default the platform's). */
  padding?: Padding;
  /** Minimum height of the glass capsule around a `glass: true` control, CSS
   * px (default 44). */
  minHeight?: number;
  /** `regular` (default) or `clear`, the more transparent glass
   * (`UIGlassEffect.Style`; a lighter fill on Android). */
  glassStyle?: GlassStyle;

  // ── navigation-bar `button` ─────────────────────────────────────────────
  /**
   * Adaptive layout: a native menu (a Liquid Glass popover on iOS 26, a
   * Material dropdown menu on Android)
   * opened by tapping the button. Choices arrive as a `select` component
   * event whose `detail` is the item id. An empty list removes the menu, so
   * taps report `click` again.
   */
  menu?: MenuItem[];
}

/** One action in a navigation-bar button's menu. */
export interface MenuItem {
  /** Reported as the `select` event's `detail`. */
  id: string;
  title: string;
  sfSymbol?: string;
  /** Secondary line under the title (iOS 16+; ignored below). */
  subtitle?: string;
  /** Red, destructive styling; grouped in its own section at the bottom. */
  destructive?: boolean;
}

export interface CreateComponentOptions {
  /** Adaptive layout only (iOS, Android): place a button in the system
   * navigation bar.
   * Set props.label for VoiceOver; an image/symbol hides the visible title.
   * Clicks use the usual component event. Anchor/dx/dy are ignored.
   * Top-level components only: it is rejected on `children`. */
  navigation?: NavigationPlacement;
  /** Stable identifier, reported back in component events. */
  id: string;
  kind: ComponentKind;
  props?: ComponentProps;
  /** Defaults to `topTrailing`. */
  anchor?: ComponentAnchor;
  /** Offset from the anchor, in points (grows inward). Ignored by `absolute`,
   * `fill` and `document`, which position by `props.x`/`props.y`. */
  dx?: number;
  dy?: number;
  /**
   * Insert the view *below* the webview instead of above it. The webview is
   * made transparent so unpainted DOM regions reveal the view (e.g. a
   * full-window `fill` backdrop image behind the page). On iOS, with
   * `document`, the view sits under the page content and still scrolls with
   * it (macOS treats `document` as `absolute`).
   */
  below?: boolean;
  /** Child components, when `kind === 'container'` — arranged along
   * `props.axis`. Each child is a full spec, so containers nest and a
   * `tabBar`/`button` can live inside. */
  children?: CreateComponentOptions[];
}

export interface ComponentEvent {
  id: string;
  /** `click` (button), `change` (switch/slider), or `select` (tab bar,
   * segmented control, navigation-button menu). */
  event: ComponentEventName;
  /** Switch state, on `change` events from switches. */
  on?: boolean;
  /** Slider value, on `change` events from sliders. */
  value?: number;
  /** On `select` events: the chosen item id (`tabBar`, `segmented`) or menu
   * item id (navigation button). */
  detail?: string;
}

export interface WindowGlassOptions {
  cornerRadius?: number;
  /** Hex color, `#RRGGBB` or `#RRGGBBAA`. */
  tintColor?: string;
}

export interface GlassSupport {
  /** `true` when real Liquid Glass is available: iOS 26+ (app built with
   * Xcode 26+) or macOS 26+. */
  supported: boolean;
  /** `true` when iOS or macOS would draw a blur instead: an older system, or
   * an iOS app built with an older Xcode. */
  fallback: boolean;
}

export interface TabSelectedEvent {
  id: string;
}

/** Subscription handle returned by {@link onTabSelected}. */
export interface TabSelectedListener {
  unregister(): Promise<void>;
}

/**
 * Mounts (or reconfigures) the native tab bar over the webview.
 *
 * **iOS, Android and macOS** — rejects on Windows/Linux. That rejection is
 * the supported way to detect the platform: catch it and render an HTML tab
 * bar instead.
 *
 * - iOS: a real `UITabBar`. On iOS 26+ (app built with Xcode 26) it's
 *   Liquid Glass and refracts the web content behind it; older versions get
 *   the classic translucent bar.
 * - Android: a Material 3 navigation bar drawn with Jetpack Compose above the
 *   webview, on a translucent capsule surface (no glass material exists).
 * - macOS: an `NSSegmentedControl` (the native tab-switcher control) inside
 *   a floating `NSGlassEffectView` capsule on macOS 26, blur capsule on
 *   older systems.
 *
 * Idempotent: calling again updates the existing bar in place.
 */
export async function configureTabBar(
  options: ConfigureTabBarOptions,
): Promise<void> {
  await invoke('plugin:system-components|configure_tab_bar', { options });
}

/** Unmounts the native tab bar. iOS/Android/macOS. */
export async function removeTabBar(): Promise<void> {
  await invoke('plugin:system-components|remove_tab_bar');
}

/** Shows a previously hidden tab bar. iOS/Android/macOS. */
export async function showTabBar(): Promise<void> {
  await invoke('plugin:system-components|show_tab_bar');
}

/** Hides the tab bar without unmounting it. iOS/Android/macOS. */
export async function hideTabBar(): Promise<void> {
  await invoke('plugin:system-components|hide_tab_bar');
}

/**
 * Programmatically selects a tab. Does **not** emit a `tabSelected` event
 * (matching AppKit/UIKit, which only report user interaction). iOS/Android/macOS.
 */
export async function selectTab(id: string): Promise<void> {
  await invoke('plugin:system-components|select_tab', { options: { id } });
}

/**
 * Sets (or clears, when `value` is omitted) a tab's badge. iOS and Android —
 * NSSegmentedControl has no badge concept, so this rejects on macOS.
 */
export async function setBadge(id: string, value?: string): Promise<void> {
  await invoke('plugin:system-components|set_badge', { options: { id, value } });
}

/**
 * Height of the region the bar occludes at the bottom of the window, in CSS
 * points — pad your page's bottom by this so content can scroll clear of the
 * floating bar. iOS/Android/macOS.
 */
export async function getTabBarInsets(): Promise<TabBarInsets> {
  return await invoke('plugin:system-components|get_tab_bar_insets');
}


/**
 * Forces native UI light or dark, or back to the system setting: the tab bar,
 * components, sheets and status-bar icons on iOS and Android, and the app
 * theme on desktop (Tauri's `setTheme`). The webview's own colours stay
 * yours to switch; on iOS the webview's `prefers-color-scheme` follows the
 * forced appearance too.
 */
export async function setAppearance(appearance: Appearance): Promise<void> {
  await invoke('plugin:system-components|set_appearance', { options: { appearance } });
}

/** Window edges covered by system UI, in CSS px. */
export interface SafeAreaInsets {
  top: number;
  right: number;
  bottom: number;
  left: number;
}

/**
 * Edges covered by the status bar, display cutout, home indicator and system
 * navigation bar, in CSS px. Android's WebView reports `0` for every
 * `env(safe-area-inset-*)` while drawing edge to edge, so use this there
 * (on iOS it matches `env()`). Zero on desktop.
 */
export async function getSafeAreaInsets(): Promise<SafeAreaInsets> {
  return await invoke('plugin:system-components|get_safe_area_insets');
}

/** Fires when {@link getSafeAreaInsets} would return new values (rotation,
 * system bars changing). iOS/Android. */
export async function onSafeAreaChanged(handler: (insets: SafeAreaInsets) => void) {
  return addPluginListener('system-components', 'safeAreaChanged', handler);
}

/**
 * Listens for user taps on the native tab bar. Drive your page switching
 * from this. iOS/Android/macOS (never fires elsewhere).
 *
 * Internally this subscribes to both transports — the mobile plugin event
 * channel (iOS, Android) and the `system-components://tab-selected` Tauri event (macOS);
 * only the platform-active one ever fires.
 */
export async function onTabSelected(
  handler: (event: TabSelectedEvent) => void,
): Promise<TabSelectedListener> {
  const unlistenEvent = await listen<TabSelectedEvent>(
    'system-components://tab-selected',
    (event) => handler(event.payload),
  );
  // register_listener only exists on the mobile plugin; rejects on desktop.
  const pluginListener = await addPluginListener<TabSelectedEvent>(
    'system-components',
    'tabSelected',
    handler,
  ).catch(() => null);
  return {
    async unregister() {
      unlistenEvent();
      await pluginListener?.unregister();
    },
  };
}

/** An option for a `select` row. */
export interface SheetSelectOption {
  value: string;
  label: string;
}

/** One natively-rendered row in a native sheet (iOS, Android). */
export interface SheetRow {
  /** Stable id reported in events. */
  id: string;
  /**
   * `header` (identity), `action` (tappable → `sheetRow`), `text` (paragraph),
   * `textfield`, `toggle`, `datetime`, `select`, `submit` (→ `sheetSubmit`).
   * Defaults to `action`.
   */
  kind?: SheetRowKind;
  label: string;
  /** Secondary line. */
  detail?: string;
  /** Bitmap (base64 / `data:` URL) — e.g. the avatar. Wins over `sfSymbol`. */
  image?: string;
  sfSymbol?: string;
  /** Trailing badge text (e.g. a count). */
  badge?: string;
  /** Render in the destructive (red) style. */
  destructive?: boolean;
  /** Back-compat shorthand for `kind: 'header'`. */
  header?: boolean;
  /** Initial value: `textfield` text / `datetime` ISO-8601 with a time zone,
   * such as `date.toISOString()` / `select` value. */
  value?: string;
  /** Initial `toggle` state. */
  on?: boolean;
  placeholder?: string;
  /** `select` options. */
  options?: SheetSelectOption[];
}

export interface PresentSheetOptions {
  /** Stable id reported in `sheetRow` / `sheetDismissed` events. */
  id: string;
  /** Hex accent `#RRGGBB[AA]` for badges. */
  tint?: string;
  rows: SheetRow[];
  /** Heights the sheet can rest at: `'half'` (half the screen), `'full'` (as
   * tall as the platform allows) or a height in CSS px. Default
   * `['half', 'full']`. iOS 15 has no custom heights and rounds a number to the
   * nearest named one; Android uses the smallest and largest. */
  detents?: SheetDetent[];
  /** Show the drag handle at the top. Default true. */
  grabber?: boolean;
  /** Top corner radius in CSS px. Default 24 on iOS, Material's on Android. */
  cornerRadius?: number;
  /** Swiping down or tapping outside closes the sheet. Default true; `false`
   * keeps it up until {@link dismissSheet} or a submit row closes it. */
  dismissible?: boolean;
}

export interface SheetRowEvent {
  sheetId: string;
  rowId: string;
}

export interface SheetDismissedEvent {
  sheetId: string;
}

/** A form field's value changed. */
export interface SheetFieldEvent {
  sheetId: string;
  rowId: string;
  /** New value (toggle: `"true"`/`"false"`; datetime: ISO-8601; select: value). */
  value: string;
}

/** A `submit` row was tapped, carrying all current field values. */
export interface SheetSubmitEvent {
  sheetId: string;
  rowId: string;
  /** JSON object string of `{ rowId: value }` for every form row. */
  values: string;
}

/**
 * Presents a native bottom sheet whose rows are rendered natively from
 * `rows`: a Liquid Glass sheet on iOS, a Material `BottomSheetDialog` on
 * Android. `detents`, `grabber`, `cornerRadius` and `dismissible` work on
 * both. Rejects on
 * macOS/Windows/Linux (use an HTML sheet there). Row taps arrive through
 * {@link onSheetRow}; user dismissal through {@link onSheetDismissed}.
 */
export async function presentSheet(options: PresentSheetOptions): Promise<void> {
  await invoke('plugin:system-components|present_sheet', { options });
}

/** Dismisses a sheet by id. iOS/Android. */
export async function dismissSheet(id: string): Promise<void> {
  await invoke('plugin:system-components|dismiss_sheet', { options: { id } });
}

/** Listens for taps on a native sheet's rows. */
export async function onSheetRow(
  handler: (event: SheetRowEvent) => void,
): Promise<TabSelectedListener> {
  const unlistenEvent = await listen<SheetRowEvent>(
    'system-components://sheet-row',
    (event) => handler(event.payload),
  );
  const pluginListener = await addPluginListener<SheetRowEvent>(
    'system-components',
    'sheetRow',
    handler,
  ).catch(() => null);
  return {
    async unregister() {
      unlistenEvent();
      await pluginListener?.unregister();
    },
  };
}

/** Listens for user dismissal (swipe / tap-away) of a native sheet. */
export async function onSheetDismissed(
  handler: (event: SheetDismissedEvent) => void,
): Promise<TabSelectedListener> {
  const unlistenEvent = await listen<SheetDismissedEvent>(
    'system-components://sheet-dismissed',
    (event) => handler(event.payload),
  );
  const pluginListener = await addPluginListener<SheetDismissedEvent>(
    'system-components',
    'sheetDismissed',
    handler,
  ).catch(() => null);
  return {
    async unregister() {
      unlistenEvent();
      await pluginListener?.unregister();
    },
  };
}

/** Listens for form-field value changes in a native sheet. */
export async function onSheetField(
  handler: (event: SheetFieldEvent) => void,
): Promise<TabSelectedListener> {
  const unlistenEvent = await listen<SheetFieldEvent>(
    'system-components://sheet-field',
    (event) => handler(event.payload),
  );
  const pluginListener = await addPluginListener<SheetFieldEvent>(
    'system-components',
    'sheetField',
    handler,
  ).catch(() => null);
  return {
    async unregister() {
      unlistenEvent();
      await pluginListener?.unregister();
    },
  };
}

/** Listens for a `submit` row tap (carries all field values as a JSON string). */
export async function onSheetSubmit(
  handler: (event: SheetSubmitEvent) => void,
): Promise<TabSelectedListener> {
  const unlistenEvent = await listen<SheetSubmitEvent>(
    'system-components://sheet-submit',
    (event) => handler(event.payload),
  );
  const pluginListener = await addPluginListener<SheetSubmitEvent>(
    'system-components',
    'sheetSubmit',
    handler,
  ).catch(() => null);
  return {
    async unregister() {
      unlistenEvent();
      await pluginListener?.unregister();
    },
  };
}

/**
 * Creates (or replaces, by `id`) a native overlay component floating over
 * the webview: switch, button, slider, progress bar, or image view (e.g. a
 * user avatar). iOS, Android and macOS — rejects on Windows/Linux.
 *
 * Interactive components report through {@link onComponentEvent}. Pass
 * `props.glass: true` to float the control in a glass capsule (real glass
 * on iOS 26 / macOS 26, material blur before that, a translucent Material
 * surface on Android).
 */
export async function createComponent(
  options: CreateComponentOptions,
): Promise<void> {
  await invoke('plugin:system-components|create_component', { options });
}

/** Updates a component's props (state, value, label, image). iOS/Android/macOS. */
export async function updateComponent(
  id: string,
  props: ComponentProps,
): Promise<void> {
  await invoke('plugin:system-components|update_component', {
    options: { id, props },
  });
}

/**
 * Batched {@link updateComponent}: one IPC round trip and one
 * animation-disabled native transaction for all entries. Unknown ids are
 * skipped. Use this for per-frame geometry sync.
 */
export async function updateComponents(
  components: Array<{ id: string; props: ComponentProps }>,
): Promise<void> {
  await invoke('plugin:system-components|update_components', {
    options: { components },
  });
}

/** Removes a component created with {@link createComponent}. iOS/Android/macOS. */
export async function removeComponent(id: string): Promise<void> {
  await invoke('plugin:system-components|remove_component', { options: { id } });
}

/**
 * Listens for interaction with native components: button `click`s,
 * switch/slider `change`s, and tab bar / segmented / navigation-button menu
 * `select`s (the chosen id is in `detail`). Same dual-transport mechanism as
 * {@link onTabSelected}.
 */
export async function onComponentEvent(
  handler: (event: ComponentEvent) => void,
): Promise<TabSelectedListener> {
  const unlistenEvent = await listen<ComponentEvent>(
    'system-components://component-event',
    (event) => handler(event.payload),
  );
  const pluginListener = await addPluginListener<ComponentEvent>(
    'system-components',
    'componentEvent',
    handler,
  ).catch(() => null);
  return {
    async unregister() {
      unlistenEvent();
      await pluginListener?.unregister();
    },
  };
}

/**
 * Reports whether real Liquid Glass is available (iOS 26+ in an app built with
 * Xcode 26+, macOS 26+), or whether glass falls back to a blur. Resolves
 * `{ supported: false, fallback: false }` on Android/Windows/Linux.
 */
export async function isGlassSupported(): Promise<GlassSupport> {
  return await invoke('plugin:system-components|is_glass_supported');
}

/**
 * Installs a glass view behind the webview of the current window.
 *
 * **macOS only** — rejects everywhere else. Requires the window to be
 * `transparent: true` and `app.macOSPrivateApi: true` in tauri.conf.json so
 * the webview lets the glass show through; the page must also leave the
 * regions where glass should appear unpainted (transparent body/elements).
 * Idempotent: calling again replaces the previous glass view.
 */
export async function setWindowGlass(
  options?: WindowGlassOptions,
): Promise<void> {
  await invoke('plugin:system-components|set_window_glass', { options });
}

/** Removes the glass view installed by {@link setWindowGlass}. macOS only. */
export async function clearWindowGlass(): Promise<void> {
  await invoke('plugin:system-components|clear_window_glass');
}

/** Insets occupied by adaptive navigation (UIKit on iOS, Material 3 on
 * Android), including the system status area.
 * Subscribe before configuring adaptive tabs; updates follow layout/rotation.
 * Use max(inset, env(safe-area-inset-*)), not their sum. iOS/Android. */
export async function onTabBarLayoutChanged(
  handler: (insets: { top: number; right: number; bottom: number; left: number }) => void,
) {
  return addPluginListener('system-components', 'tabBarLayoutChanged', handler);
}

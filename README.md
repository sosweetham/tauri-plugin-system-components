# tauri-plugin-system-components

**[Documentation](https://www.kodski.com/docs/system-components)**: install, guides with screenshots, and the API, page by page.

Native **system UI components** for [Tauri 2](https://tauri.app) apps — real UIKit/AppKit/Jetpack Compose controls over the webview, including Apple's Liquid Glass material on iOS 26 / macOS 26:

<table>
  <tr>
    <th>Overview, iOS</th>
    <th>Overview, Android</th>
    <th>Components, iOS</th>
    <th>Components, Android</th>
  </tr>
  <tr>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/overview-ios.webp" width="200" alt="A hiking app on iOS with a Liquid Glass tab bar floating over the page and a segmented control at the top"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/overview-android.webp" width="200" alt="The same app on Android with a Material tab bar and segmented buttons"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/components-ios.webp" width="200" alt="Native switch, slider, progress bar, avatar and button over a web page on iOS"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/components-android.webp" width="200" alt="The same controls drawn with Material 3 on Android"></td>
  </tr>
</table>

The page behind the controls is HTML in the webview; the bars and controls are
native. Screenshots are from iOS 27 and Android 16.

- **iOS — native bottom tab bar.** A real UIKit `UITabBar` floated over the
  webview. Built with Xcode 26 against the iOS 26 SDK, it adopts Liquid Glass
  automatically and **refracts the live web content rendered behind it** —
  something CSS cannot reproduce, because glass samples the native layers
  beneath the view (the same mechanism Safari's own iOS 26 toolbars use over
  a `WKWebView`). Tab taps are delivered to JS as `tabSelected` events so the
  web app drives its own page switching. On pre-26 devices the same bar
  renders the classic translucent look.
- **Android — native bottom tab bar.** The same `configureTabBar` API draws
  the tab bar with Jetpack Compose in a layer above the webview: the default
  `overlay` layout is a floating capsule with its own tab items, and
  `layout: 'adaptive'` uses a Material 3 `NavigationBar` (a `NavigationRail`
  on wide screens). Android has no Liquid Glass, so "glass" renders as a translucent
  Material surface with a subtle border and capsule shapes. Tab taps arrive
  as the same `tabSelected` events, and badges, show/hide and the adaptive
  layout (bottom bar on phones, navigation rail on wide windows) work as on
  iOS.
- **macOS — native floating tab bar.** The same `configureTabBar` API mounts
  an `NSSegmentedControl` (the control `NSTabViewController` uses for
  toolbar-style tabs, with SF Symbol icons) inside a floating
  `NSGlassEffectView` capsule pinned to the bottom center of the window —
  blur capsule fallback pre-26. Selection reaches JS through the same
  `onTabSelected` helper.
- **macOS — glass window background.** An `NSGlassEffectView` (macOS 26)
  inserted behind a transparent webview, with an `NSVisualEffectView` blur
  fallback on older systems. The class is resolved dynamically at runtime, so
  the plugin builds and runs against older SDKs/systems.

- **Native overlay components** on iOS, Android and macOS via one generic API:
  `createComponent({ id, kind, props, anchor, dx, dy })` with kinds
  `switch` (UISwitch/NSSwitch), `button` (glass `UIButton.Configuration`
  on iOS 26 / NSButton / Material 3 on Android), `slider`, `progress`, and
  `image`. Components float
  over the webview anchored to a corner/center, optionally inside a glass
  capsule (`props.glass: true`). Interaction arrives via
  `onComponentEvent(({ id, event, on, value }) => …)`; state updates go
  back with `updateComponent(id, props)`.
- **Image data everywhere.** Tab items and components accept bitmaps as
  base64 / `data:` URLs (`image`), decoded natively to `UIImage`/`NSImage`,
  with `circular: true` for the avatar treatment — e.g. a user avatar as
  the profile tab icon, rendered by the real native bar.

Windows and Linux are graceful stubs: the commands reject with
`unsupported on this platform`, which is the documented signal to fall back
to an HTML UI (see the example app). Android implements tab bars (overlay and
adaptive), navigation-bar buttons with menus, overlay components and sheets
with Jetpack Compose (Material 3); event names and payloads match iOS. Tab
badges (`setBadge`) work on iOS and Android, not macOS —
`NSSegmentedControl` has no badge concept.

## Install

```toml
# src-tauri/Cargo.toml
[dependencies]
tauri-plugin-system-components = { path = "..." }
```

```rust
// src-tauri/src/lib.rs
tauri::Builder::default()
    .plugin(tauri_plugin_system_components::init())
```

```json
// src-tauri/capabilities/default.json
{ "permissions": ["system-components:default"] }
```

```bash
pnpm add @sosweetham/tauri-plugin-system-components-api
```

### Android requirements

The Android side is built with Jetpack Compose (Material 3, Compose BOM
2025.08), which needs a reasonably current Gradle setup in the app's generated
project (`src-tauri/gen/android`). Projects from Tauri's current Android
template already meet these; older ones fail at build time otherwise.

- **Kotlin Gradle plugin >= 2.0** in `src-tauri/gen/android/build.gradle.kts`
  (the plugin stops the build with a message if it is older).
- **compileSdk >= 35** for the app module (Compose 1.9 and androidx.core
  1.15 declare `minCompileSdk = 35`; `checkDebugAarMetadata` fails below it).
- **Android Gradle Plugin >= 8.8.2** (the Compose 1.9 lint checks need it).
- `google()` and `mavenCentral()` in the project's repositories.
- The Compose compiler is matched to the app's Kotlin Gradle plugin version.
  If the Kotlin compiler runs a different version than the Gradle plugin, set
  it in `src-tauri/gen/android/gradle.properties`:
  `systemComponents.composeCompilerVersion=<kotlin version>`.

## Usage

```ts
import {
  configureTabBar,
  onTabSelected,
  getTabBarInsets,
  isGlassSupported,
  setWindowGlass,
} from '@sosweetham/tauri-plugin-system-components-api';

try {
  // Native tab bar (iOS UITabBar / Android Material 3 / macOS glass capsule).
  await configureTabBar({
    items: [
      { id: 'home', title: 'Home', sfSymbol: 'house.fill' },
      // A bitmap icon — e.g. the user's avatar — clipped to a circle:
      { id: 'profile', title: 'Profile', image: avatarDataUrl, circular: true },
      { id: 'settings', title: 'Settings', sfSymbol: 'gearshape.fill' },
    ],
    selectedId: 'home',
  });
  // Pad the page bottom so content scrolls clear of the floating bar.
  const { bottom } = await getTabBarInsets();
  await onTabSelected(({ id }) => router.goto(id));
} catch {
  // Windows/Linux reject. On macOS, put glass behind the (transparent) webview instead:
  const { supported, fallback } = await isGlassSupported();
  await setWindowGlass({}).catch(() => {/* Windows/Linux */});
}
```

Native overlay components:

```ts
import {
  createComponent, updateComponent, removeComponent, onComponentEvent,
} from '@sosweetham/tauri-plugin-system-components-api';

await createComponent({
  id: 'wifi', kind: 'switch', anchor: 'topTrailing',
  props: { glass: true, on: true },
});
await createComponent({
  id: 'volume', kind: 'slider', anchor: 'bottomTrailing', dy: 96,
  props: { glass: true, min: 0, max: 100, value: 40 },
});
await createComponent({
  id: 'me', kind: 'image', anchor: 'topLeading',
  props: { image: avatarDataUrl, circular: true, width: 48, height: 48 },
});
await onComponentEvent(({ id, event, on, value }) => {
  if (id === 'volume' && event === 'change') setVolume(value);
});
await updateComponent('wifi', { on: false });
await removeComponent('me');
```

Segmented control (iOS and Android), scrolling with the page. With the `document` anchor
the view moves with the content natively (inside the webview's scroll view
on iOS; tracked from the WebView's scroll position on Android); `stickyTop` pins it like `position: sticky`, and `stickyBottom`
releases it at the end of its containing block. Keep an invisible DOM
placeholder that holds the space and carries the sticky CSS:

```css
#day-tabs {
  position: sticky;
  top: calc(env(safe-area-inset-top) + 8px); /* becomes stickyTop */
  height: 44px;
  visibility: hidden; /* the native control draws on top */
}
```

```ts
const el = document.querySelector<HTMLElement>('#day-tabs')!;

// Page geometry of the placeholder, as if it weren't stuck.
function measure() {
  const stickyTop = parseFloat(getComputedStyle(el).top) || 0;
  const position = el.style.position;
  el.style.position = 'static';
  const { left, top, width, height } = el.getBoundingClientRect();
  el.style.position = position;
  const parent = el.parentElement!.getBoundingClientRect();
  return {
    x: left + scrollX, y: top + scrollY, width, height,
    stickyTop, stickyBottom: parent.bottom + scrollY,
  };
}

await createComponent({
  id: 'days', kind: 'segmented', anchor: 'document',
  props: {
    items: [
      { id: 'tue', title: 'Tuesday' },
      { id: 'wed', title: 'Wednesday', badge: '3' },
    ],
    selectedId: 'tue',
    badgeColor: '#5b0f5b', badgeTextColor: '#ffffff',
    ...measure(),
  },
});
// Scrolling needs no JS; re-measure only when the layout changes.
new ResizeObserver(() => updateComponent('days', measure())).observe(document.body);

await onComponentEvent(({ id, event, detail }) => {
  if (id === 'days' && event === 'select') showDay(detail);
});
await updateComponent('days', { selectedId: 'wed' });
```

On iOS 26 the control sits on a Liquid Glass capsule, like segmented
controls in system bars. A segment shows its `title`, or its `sfSymbol` only
when `title` is empty.

Other commands: `removeTabBar`, `showTabBar`, `hideTabBar`,
`selectTab(id)` (no event, mirrors AppKit/UIKit), `setBadge(id, value?)`
(iOS and Android), `clearWindowGlass`.

### Allowed values

Every option that takes a fixed set of values has an exported list, and its
type is derived from that list: `APPEARANCES`, `TAB_BAR_LAYOUTS`,
`TAB_BAR_STYLES`, `ITEM_POSITIONINGS`, `SHEET_HEIGHTS`, `SHEET_ROW_KINDS`,
`COMPONENT_KINDS`, `COMPONENT_ANCHORS`, `CONTAINER_AXES`,
`CONTAINER_ALIGNMENTS`, `GLASS_STYLES`, `NAVIGATION_PLACEMENTS`,
`COMPONENT_EVENTS` and `PADDING_EDGES`. Build pickers or validate input from
them instead of repeating the strings:

```ts
import { APPEARANCES, setAppearance } from '@sosweetham/tauri-plugin-system-components-api';

for (const appearance of APPEARANCES) addButton(appearance, () => setAppearance(appearance));
```

### Tab bar style

The overlay bar floats as a capsule by default: Liquid Glass on iOS 26 and a
translucent Material capsule on Android. iOS 14–25 has no floating tab bar and
shows the classic full-width translucent `UITabBar` instead. Pass
`style: 'docked'` for a solid, full-width bar on the bottom edge instead; it
extends under the home indicator or system navigation bar, and an `accessory`
becomes its last item. iOS builds it from UIKit controls, because a standalone
`UITabBar` always floats on iOS 26; Android uses a Material 3
`NavigationBar`. Ignored with `layout: 'adaptive'` and on macOS.

```ts
await configureTabBar({ items, selectedId: 'home', style: 'docked' });
```

<table>
  <tr>
    <th>Floating, iOS</th>
    <th>Floating, Android</th>
    <th>Docked, iOS</th>
    <th>Docked, Android</th>
  </tr>
  <tr>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/floating-ios.webp" width="200" alt="Floating capsule tab bar on iOS"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/floating-android.webp" width="200" alt="Floating capsule tab bar on Android"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/docked-ios.webp" width="200" alt="Solid full-width tab bar on the bottom edge on iOS"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/docked-android.webp" width="200" alt="Solid full-width tab bar on the bottom edge on Android"></td>
  </tr>
</table>

Both overlay styles take `padding` (CSS px; unset values keep the default),
`itemPositioning` (`'fill' | 'centered' | 'automatic'`, default `automatic`:
fill on phones, centred on wide windows), `height` (the row of items; default
docked 50 on iOS / 80 on Android, floating 64 on Android; the iOS floating
capsule is the system tab bar and keeps its own), `itemWidth` (centred items,
default 88) and `itemSpacing` (default 0). The accessory takes `size` (default
the bar's height), `gap` (default 14) and `title` (default `"Account"`): its
label where it rides in the bar as the last item, and its screen-reader name
where it is a round button.

- **docked**: `top` / `bottom` add space above / below the row of items
  inside the solid bar, `horizontal` insets the row from the sides. Default 0.
- **floating**: `horizontal` is the capsule's gap from the screen sides,
  `bottom` its gap from the bottom safe area (Android default 16 / 8; on iOS
  added to the system's own placement, default 0). `top` does not apply.

```ts
await configureTabBar({
  items, style: 'docked', padding: { top: 6, bottom: 4 }, itemPositioning: 'centered',
});
```

### Sheets

`presentSheet` renders `rows` natively (Liquid Glass on iOS, Material on
Android). Presentation options, on Android and iOS 15+ (iOS 14 shows a plain
modal that ignores them, apart from `dismissible`):

<table>
  <tr>
    <th>iOS</th>
    <th>Android</th>
  </tr>
  <tr>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/sheet-half-ios.webp" width="240" alt="Half-height native sheet on iOS with a header, text field, toggle, date picker and action rows"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/sheet-half-android.webp" width="240" alt="The same half-height sheet on Android"></td>
  </tr>
</table>

| Option | Default | |
|---|---|---|
| `detents` | `['half', 'full']` | Heights it can rest at: `'half'`, `'full'` (as tall as the platform allows) or a number in CSS px. iOS 15 rounds numbers to the nearest named height; Android uses the smallest and largest. |
| `grabber` | `true` | Drag handle at the top. |
| `cornerRadius` | 24 (iOS), Material's (Android) | Top corner radius, CSS px. |
| `dismissible` | `true` | `false` blocks swipe-down and tap-outside; close it with `dismissSheet` or a submit row. |

### Component surfaces

Every component takes `padding` (the glass capsule around a `glass: true`
control, default top/bottom 10 and horizontal 14, or a button's own content
padding), `minHeight` (the glass capsule, default 44), `glassStyle`
(`'regular'` or `'clear'`, the more transparent `UIGlassEffect.Style`; a
lighter fill on Android) and `cornerRadius` (glass capsules cap it at half
their height). The `tabBar` component also takes `itemWidth` (default 76) and
`itemSpacing`. These are read when the component is created.

### Light and dark

`setAppearance('light' | 'dark' | 'system')` forces native UI light or dark,
or back to the system setting: the tab bar, components, sheets and status-bar
icons on iOS and Android, and Tauri's app theme on desktop. Your page's own
colours stay yours to switch. On iOS the webview's `prefers-color-scheme`
follows the forced appearance; on Android it keeps following the system.

<table>
  <tr>
    <th>Dark, iOS</th>
    <th>Dark, Android</th>
  </tr>
  <tr>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/floating-dark-ios.webp" width="240" alt="Dark tab bar over a dark page on iOS"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/floating-dark-android.webp" width="240" alt="Dark tab bar over a dark page on Android"></td>
  </tr>
</table>

### Safe areas

Android's WebView draws under the status and navigation bars but reports `0`
for every `env(safe-area-inset-*)`. `getSafeAreaInsets()` returns the real
insets (status bar, cutout, home indicator, navigation bar) in CSS px on iOS
and Android, and `onSafeAreaChanged` reports changes such as rotation. Desktop
returns zeros.

```ts
const paint = (insets) => {
  for (const edge of ['top', 'right', 'bottom', 'left'])
    document.documentElement.style.setProperty(`--safe-${edge}`, `${insets[edge]}px`);
};
paint(await getSafeAreaInsets());
await onSafeAreaChanged(paint);
// CSS: padding-top: var(--safe-top, env(safe-area-inset-top));
```

`onTabSelected` subscribes to both transports under the hood — the mobile
plugin event channel on iOS and Android, and the `system-components://tab-selected` Tauri event
on macOS — so app code is identical everywhere.

## Adaptive navigation (iOS, including iPhone Duo, and Android)

The tab bar has an opt-in UIKit-managed layout. The default `overlay` layout is
unchanged. Use `layout: 'adaptive'` to let `UITabBarController` and
`UINavigationController` place tabs and actions: standard labeled tabs on regular
iPhones, and the system vertical rail alongside the status area on Duo. Placement
follows UIKit traits, rotation, and display changes; no device-model checks,
forced size classes, or hidden tab titles are used.

<table>
  <tr>
    <th>iPhone</th>
    <th>Android phone</th>
  </tr>
  <tr>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/adaptive-ios.webp" width="240" alt="Tab bar with native back and menu buttons at the top on an iPhone"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/adaptive-android.webp" width="240" alt="Material navigation bar with back and menu buttons on an Android phone"></td>
  </tr>
</table>

<table>
  <tr>
    <th>iPad</th>
    <th>Android tablet</th>
  </tr>
  <tr>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/adaptive-wide-ios.webp" width="360" alt="Tab bar at the top of the screen on an iPad"></td>
    <td><img src="https://raw.githubusercontent.com/sosweetham/tauri-plugin-system-components/main/media/adaptive-wide-android.webp" width="360" alt="Navigation rail on the left edge on an Android tablet"></td>
  </tr>
</table>

```ts
import {
  configureTabBar, createComponent, onComponentEvent, onTabBarLayoutChanged,
} from '@sosweetham/tauri-plugin-system-components-api';

// Register before configuration so the first layout is delivered too.
const layout = await onTabBarLayoutChanged((insets) => {
  for (const edge of ['top', 'right', 'bottom', 'left'] as const) {
    document.documentElement.style.setProperty(`--native-${edge}`, `${insets[edge]}px`);
  }
});
await configureTabBar({
  layout: 'adaptive',
  items: [
    { id: 'library', title: 'Library', sfSymbol: 'books.vertical' },
    { id: 'browse', title: 'Browse', sfSymbol: 'safari' },
  ],
  selectedId: 'library',
});
const actions = await onComponentEvent(({ id, event }) => {
  if (id === 'back' && event === 'click') history.back();
});
await createComponent({
  id: 'back', kind: 'button', navigation: 'leading',
  props: { label: 'Back', sfSymbol: 'chevron.backward' },
});
// removeComponent('back') when returning to the root page.
// Unregister `layout` and `actions` when tearing down navigation.
```

Reserve the reported insets on the page instead of keeping a fixed bottom-tab
padding. They **include** the status/safe area; combine them with CSS using
`max(env(safe-area-inset-right), var(--native-right, 0px))`, and the equivalent
for each other edge, rather than adding them. Updates arrive after layout,
including rotation, navigation button changes and show/hide (hidden chrome
reports zero on every edge). `getTabBarInsets().bottom` remains available;
side-rail layouts require the four-edge event.

Navigation buttons support `navigation: 'leading' | 'trailing'`, with the same
click events, update/remove commands, symbols, bitmap images, tint, and accessible
labels as other components. UIKit controls their placement. The SPA still owns
route history and the back callback; this does not synthesize a native page stack
or native interactive-pop transitions. The overlay passes content touches through
to the existing webview, preserving its scrolling and back/forward gestures.
Only top-level components can take `navigation`; it is rejected on `children`.

A navigation button with `props.menu` opens a native menu (a Liquid Glass popover
on iOS 26) instead of reporting `click`. The choice arrives as a `select` event
whose `detail` is the item id. Destructive items are grouped at the bottom, and
`updateComponent(id, { menu: [] })` turns the button back into a plain one.

```ts
await createComponent({
  id: 'more', kind: 'button', navigation: 'trailing',
  props: {
    label: 'More', sfSymbol: 'ellipsis.circle',
    menu: [
      { id: 'share', title: 'Share', sfSymbol: 'square.and.arrow.up' },
      { id: 'delete', title: 'Delete', sfSymbol: 'trash', destructive: true },
    ],
  },
});
await onComponentEvent(({ id, event, detail }) => {
  if (id === 'more' && event === 'select') console.log('chose', detail);
});
```

Adaptive mode supports one to five uniquely identified tabs. The legacy floating
`accessory` is rejected in this mode; use a navigation button for account/actions.
Show/hide commands hide the adaptive chrome together (tabs and navigation actions),
so HTML modal sheets can cover the screen. Other component types remain ordinary
overlays. The adaptive layout runs on iOS and Android; macOS keeps its existing
tab implementation. On Android it is a Material 3 `NavigationBar` on compact
widths and a `NavigationRail` from 600dp, with navigation buttons in a row
along the top; menus open as Material dropdown menus.
The Duo vertical-bar presentation requires the iOS 27.1 SDK/runtime or later;
UIKit provides its regular navigation on earlier devices.

Native checks (after Tauri has populated `.tauri/tauri-api`):

```sh
cd ios
xcodebuild test -scheme tauri-plugin-system-components -destination 'platform=iOS Simulator,id=YOUR_SIMULATOR_ID'
```

## Requirements & caveats

- **Seeing glass on iOS requires building with Xcode 26** (iOS 26 SDK) and an
  iOS 26 device/simulator. The bar itself works from iOS 14.
- **macOS window glass requires** `"transparent": true` on the window and
  `"app": { "macOSPrivateApi": true }` in `tauri.conf.json` (plus the
  `macos-private-api` tauri feature) so the webview lets the glass show
  through — note the private-API flag has App Store implications. Real glass
  needs macOS 26; older systems get a behind-window blur.
- The web page must leave regions transparent (no opaque full-bleed
  background) wherever macOS glass should be visible.
- `tabBarMinimizeBehavior` (bar collapses on scroll) is not exposed yet — it
  lives on `UITabBarController`, not the bare `UITabBar`; planned for a later
  iteration along with more glass components (switches, etc.).
- Keyboard does not auto-hide the bar (standard for floating bars).
- **iOS: the plugin repairs the keyboard's layout-viewport shrink.** Focusing a
  text field makes WebKit take the input accessory bar's height off the
  webview's *layout* viewport — `window.innerHeight`, `100dvh`, and the
  containing block of every `position: fixed` element — and iOS often never
  gives it back once the keyboard leaves, stranding bottom-anchored UI 44–53pt
  above the screen for the life of the web view (a page reload does not clear
  it). Merely loading the plugin installs a guard that restores the viewport
  once the keyboard is gone; there is no API and nothing to opt into. It costs
  one hidden 0.5pt resize of the webview per keyboard dismissal.

## Example app

`examples/tauri-app` is a Svelte 5 + Vite app with an animated gradient
background (so the refraction is obvious), four pages switched by in-app
state, the native bar on iOS and Android, and an HTML fallback bar + window glass on
desktop.

```bash
cd examples/tauri-app
pnpm install
pnpm tauri dev                      # macOS: HTML bar + window glass
pnpm tauri ios dev "iPhone 17 Pro"  # iOS 26 simulator: Liquid Glass bar
pnpm tauri android dev              # Android: Material 3 bar
```

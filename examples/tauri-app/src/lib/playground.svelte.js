/**
 * Shared playground state for the demo: user-picked images and glass
 * properties, plus the single place that (re)configures the native tab bar
 * from them.
 */
import {
  configureTabBar,
  createComponent,
  removeComponent,
  getTabBarInsets,
  getSafeAreaInsets,
  onSafeAreaChanged,
  setAppearance,
} from '@sosweetham/tauri-plugin-system-components-api';
import { makeAvatar } from './avatar.js';

export const pg = $state({
  /** data URL override for the profile avatar; null → generated default */
  avatar: null,
  /** data URL for a full-window photo background; null → animated gradient */
  background: null,
  /** hex accent for the native tab bar; '' → system default */
  tabTint: '',
  /** mobile tab layout: 'overlay' (floating bar) or 'adaptive' (system-managed) */
  layout: 'overlay',
  /** insets taken by adaptive navigation, from onTabBarLayoutChanged */
  insets: { top: 0, right: 0, bottom: 0, left: 0 },
  /** last navigation-bar button event, shown at the top of the page */
  navEvent: '',
  /** 'system' | 'light' | 'dark', remembered across launches */
  theme: localStorage.getItem('theme') ?? 'system',
  /** overlay bar look: 'floating' (pill) or 'docked' (solid full-width bar) */
  tabStyle: localStorage.getItem('tabStyle') ?? 'floating',
  /** overlay bar spacing (CSS px); null keeps the plugin default */
  tabPadding: { top: null, bottom: null, horizontal: null },
  /** overlay bar items: 'automatic' | 'fill' | 'centered' */
  itemPositioning: 'automatic',
  /** overlay bar sizes (CSS px); null keeps the plugin default */
  tabSizing: { height: null, itemWidth: null, itemSpacing: null },
  /** bottom padding (px) the overlay bar covers, from getTabBarInsets */
  bottomPad: 0,
  /** native safe-area insets (CSS px); null until read, and on desktop */
  safe: null,
});

export const isIOS =
  /iPhone|iPad|iPod/.test(navigator.userAgent) ||
  (navigator.userAgent.includes('Mac') && navigator.maxTouchPoints > 1);

export const isAndroid = /Android/.test(navigator.userAgent);

/** Segmented controls, the document anchor and adaptive navigation run on
 * iOS and Android; desktop builds keep the simpler demo. */
export const isMobile = isIOS || isAndroid;

export const tabs = [
  { id: 'home', title: 'Home', sfSymbol: 'house.fill', icon: '⌂' },
  { id: 'gallery', title: 'Gallery', sfSymbol: 'photo.on.rectangle', icon: '▦' },
  // Bitmap icon: the user's avatar rendered natively in the tab bar,
  // clipped to a circle (the Pendi profile-tab pattern).
  { id: 'profile', title: 'Profile', icon: '◉' },
  { id: 'settings', title: 'Settings', sfSymbol: 'gearshape.fill', icon: '⚙' },
];

export function currentAvatar() {
  return pg.avatar ?? makeAvatar('P');
}

/** (Re)configures the native bar from the current playground state. */
export async function applyTabBar(selectedId) {
  await configureTabBar({
    items: tabs.map((t) =>
      t.id === 'profile'
        ? { id: t.id, title: t.title, image: currentAvatar(), circular: true }
        : { id: t.id, title: t.title, sfSymbol: t.sfSymbol },
    ),
    selectedId,
    tint: pg.tabTint || undefined,
    layout: pg.layout,
    style: pg.tabStyle,
    padding: Object.fromEntries(
      Object.entries(pg.tabPadding).filter(([, v]) => v !== null),
    ),
    itemPositioning: pg.itemPositioning,
    ...Object.fromEntries(Object.entries(pg.tabSizing).filter(([, v]) => v !== null)),
  });
}

/** Re-reads the space the overlay bar covers. Read again a moment later: the
 * first answer can be an estimate made before the bar's first layout. */
export async function refreshBottomPad() {
  pg.bottomPad = (await getTabBarInsets()).bottom;
  setTimeout(async () => {
    pg.bottomPad = (await getTabBarInsets().catch(() => ({ bottom: pg.bottomPad }))).bottom;
  }, 400);
}

/** Switches the overlay bar between the floating pill and the solid docked
 * bar. Without a native bar (`native` false) only the HTML bar changes. */
export async function setTabStyle(style, selectedId, native = true) {
  const previous = pg.tabStyle;
  pg.tabStyle = style;
  localStorage.setItem('tabStyle', style);
  if (!native || pg.layout !== 'overlay') return;
  try {
    await applyTabBar(selectedId);
  } catch (e) {
    // The bar refused the style, so it still shows the previous one.
    pg.tabStyle = previous;
    localStorage.setItem('tabStyle', previous);
    throw e;
  }
  // The bar switched: a failed inset read is not a reason to roll back.
  await refreshBottomPad();
}

const darkQuery = matchMedia('(prefers-color-scheme: dark)');

/** Applies pg.theme to the page (data-theme on <html>). */
function paintTheme() {
  const dark = pg.theme === 'dark' || (pg.theme === 'system' && darkQuery.matches);
  document.documentElement.dataset.theme = dark ? 'dark' : 'light';
}

/** Sets the theme for the page and for native UI (bars, sheets, status bar). */
export async function setTheme(theme) {
  pg.theme = theme;
  localStorage.setItem('theme', theme);
  // Native first: on iOS the webview's prefers-color-scheme follows it.
  await setAppearance(theme).catch(() => {});
  paintTheme();
}

/** Paints the saved theme and keeps "system" in step with the OS. */
export async function initTheme() {
  paintTheme();
  darkQuery.addEventListener('change', paintTheme);
  await setTheme(pg.theme);
}

function paintSafeArea(insets) {
  pg.safe = insets;
  const root = document.documentElement.style;
  for (const edge of ['top', 'right', 'bottom', 'left']) {
    root.setProperty(`--safe-${edge}`, `${insets[edge]}px`);
  }
}

/** Native safe-area insets into --safe-* CSS variables. Android's WebView
 * reports 0 for env(safe-area-inset-*) while drawing under the system bars. */
export async function initSafeArea() {
  if (!isMobile) return;
  try {
    paintSafeArea(await getSafeAreaInsets());
    await onSafeAreaChanged(paintSafeArea);
  } catch {
    // Keep the env() defaults from style.css.
  }
}

const NAV_BUTTONS = ['nav-refresh', 'nav-more'];

/** Switches between the floating overlay bar and adaptive system navigation.
 * Adaptive mode also puts two buttons in the system navigation bar: a plain
 * button (click events) and one with a native menu (select events). */
export async function setLayout(layout, selectedId) {
  // applyTabBar reads pg.layout: set it for the call, and put it back if the
  // native bar refuses, so state never claims a layout the bar doesn't show.
  const previous = pg.layout;
  pg.layout = layout;
  try {
    await applyTabBar(selectedId);
  } catch (e) {
    pg.layout = previous;
    throw e;
  }
  // Only after the bar switched: a failed switch leaves the buttons in place.
  for (const id of NAV_BUTTONS) await removeComponent(id);
  if (layout === 'overlay') {
    pg.insets = { top: 0, right: 0, bottom: 0, left: 0 };
    await refreshBottomPad();
  }
  if (layout !== 'adaptive') return;
  await createComponent({
    id: 'nav-refresh',
    kind: 'button',
    navigation: 'leading',
    props: { label: 'Refresh', sfSymbol: 'arrow.clockwise' },
  });
  await createComponent({
    id: 'nav-more',
    kind: 'button',
    navigation: 'trailing',
    props: {
      label: 'More',
      sfSymbol: 'ellipsis.circle',
      menu: [
        { id: 'sort-name', title: 'Sort by name', sfSymbol: 'textformat' },
        { id: 'sort-date', title: 'Sort by date', subtitle: 'Newest first', sfSymbol: 'calendar' },
        { id: 'delete', title: 'Delete all', sfSymbol: 'trash', destructive: true },
      ],
    },
  });
}

export function readFileAsDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(file);
  });
}

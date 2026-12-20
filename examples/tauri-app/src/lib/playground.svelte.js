/**
 * Shared playground state for the demo: user-picked images and glass
 * properties, plus the single place that (re)configures the native tab bar
 * from them.
 */
import {
  configureTabBar,
  createComponent,
  removeComponent,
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
  });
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
  if (layout === 'overlay') pg.insets = { top: 0, right: 0, bottom: 0, left: 0 };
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

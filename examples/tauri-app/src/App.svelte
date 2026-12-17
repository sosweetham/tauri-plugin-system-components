<script>
  import { onMount } from 'svelte';
  import {
    getTabBarInsets,
    onTabSelected,
    onTabBarLayoutChanged,
    onComponentEvent,
    isGlassSupported,
    setWindowGlass,
  } from '@sosweetham/tauri-plugin-system-components-api';
  import TabBarHtml from './lib/TabBarHtml.svelte';
  import { pg, tabs, applyTabBar, isMobile } from './lib/playground.svelte.js';
  import Home from './lib/pages/Home.svelte';
  import Gallery from './lib/pages/Gallery.svelte';
  import Profile from './lib/pages/Profile.svelte';
  import Settings from './lib/pages/Settings.svelte';

  const pages = { home: Home, gallery: Gallery, profile: Profile, settings: Settings };

  let selected = $state('home');
  /** true once the native tab bar is mounted */
  let nativeBar = $state(false);
  /** bottom padding (px) reserved for the floating native bar */
  let bottomPad = $state(0);
  /** glass support report on desktop, null elsewhere */
  let glass = $state(null);

  // onMount (not $effect): this must run exactly once — an effect would
  // track its reactive reads and re-run the whole init on every change,
  // stacking duplicate tabSelected listeners.
  onMount(async () => {
    if (isMobile) {
      // Subscribe before configuring: adaptive layout reports its insets on
      // the first layout pass.
      await onTabBarLayoutChanged((insets) => (pg.insets = insets)).catch(() => {});
      await onComponentEvent((e) => {
        if (!e.id.startsWith('nav-')) return;
        pg.navEvent = e.event === 'select' ? `${e.id} → ${e.detail}` : `${e.id} ${e.event}`;
      }).catch(() => {});
    }
    try {
      // iOS: native Liquid Glass UITabBar; Android: Material 3 navigation bar;
      // macOS: NSSegmentedControl in a
      // floating glass capsule. Windows/Linux reject with "unsupported on
      // this platform" — the documented signal to use the HTML bar instead.
      await applyTabBar(selected);
      nativeBar = true;
      bottomPad = (await getTabBarInsets()).bottom;
      await onTabSelected(({ id }) => {
        selected = id;
      });
    } catch {
      // Windows/Linux: plain gradient, HTML bar.
    }
    try {
      // macOS: glass window background — real glass on 26+, blur fallback
      // before that. Rejects on every other platform.
      glass = await isGlassSupported();
      await setWindowGlass({});
      document.body.classList.add('desktop-glass');
    } catch {
      glass = null;
    }
  });

  const Page = $derived(pages[selected]);

  // Adaptive layout: pad by the insets system navigation takes (tabs at the
  // bottom, or a side rail), never less than the safe area.
  const padding = $derived.by(() => {
    if (nativeBar && pg.layout === 'adaptive') {
      const { top, right, bottom, left } = pg.insets;
      return [
        `max(${top + 16}px, calc(24px + env(safe-area-inset-top)))`,
        `max(${right + 20}px, 20px)`,
        `max(${bottom}px, env(safe-area-inset-bottom))`,
        `max(${left + 20}px, 20px)`,
      ].join(' ');
    }
    return null;
  });
</script>

{#if pg.background}
  <!-- Fixed photo layer: content scrolls over it, so the glass bar refracts
       both the photo and the moving content. -->
  <div class="photo-bg" style:background-image={`url(${pg.background})`}></div>
{/if}

<main
  style:padding={padding}
  style:padding-bottom={padding ? null : nativeBar ? `${bottomPad}px` : 'calc(72px + env(safe-area-inset-bottom))'}
>
  {#if pg.navEvent}
    <div class="card"><p class="muted">Navigation bar: {pg.navEvent}</p></div>
  {/if}
  <Page {glass} {nativeBar} {selected} />
</main>

{#if !nativeBar}
  <TabBarHtml {tabs} bind:selected />
{/if}

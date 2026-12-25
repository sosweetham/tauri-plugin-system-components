<script>
  import { isAndroid, pg } from '../playground.svelte.js';

  let { glass = null, nativeBar = false } = $props();
</script>

<div class="hero">
  <h1>System Components Demo</h1>
  <p>
    {#if nativeBar && glass}
      The capsule below is a native <code>NSSegmentedControl</code> floating
      over this webview
      {#if glass.supported}
        inside a real <code>NSGlassEffectView</code> — and the window
        background is glass too.
      {:else}
        inside a blur capsule (macOS pre-26 fallback).
      {/if}
    {:else if nativeBar && isAndroid && pg.layout === 'overlay' && pg.tabStyle === 'docked'}
      The bar below is a native Material 3 navigation bar, drawn with Jetpack
      Compose and docked to the bottom edge.
    {:else if nativeBar && isAndroid}
      The bar below is a native Material 3 navigation bar, drawn with Jetpack
      Compose over this webview as a translucent capsule.
    {:else if nativeBar && pg.layout === 'overlay' && pg.tabStyle === 'docked'}
      The bar below is a native UIKit bar docked to the bottom edge — the
      solid alternative to the floating Liquid Glass capsule.
    {:else if nativeBar}
      The bar below is a real UIKit <code>UITabBar</code> floating over this
      webview — on iOS 26 it's Liquid Glass, refracting this gradient as you
      scroll.
    {:else}
      Native tab bar unavailable here — using the HTML fallback bar.
    {/if}
  </p>
</div>

<div class="card">
  <h2>Scroll me</h2>
  <p>
    Content scrolls behind the floating bar; the page reserves bottom padding
    reported by <code>getTabBarInsets()</code> so nothing gets stuck under it.
  </p>
</div>

{#each Array(8) as _, i}
  <div class="card">
    <h2>Card {i + 1}</h2>
    <p class="muted">
      Filler content so the page scrolls — watch the bar refract the gradient
      moving behind it.
    </p>
  </div>
{/each}

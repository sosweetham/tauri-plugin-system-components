<script module>
  let mounts = 0;
</script>

<script>
  import { onMount, onDestroy } from 'svelte';
  import {
    createComponent,
    updateComponent,
    removeComponent,
    onComponentEvent,
  } from '@sosweetham/tauri-plugin-system-components-api';
  import { isMobile } from '../playground.svelte.js';

  let { nativeBar = false } = $props();

  const swatches = [
    ['#ff5e62', true], ['#f9d423', true], ['#38ef7d', false], ['#4facfe', false],
    ['#c471ed', false], ['#f64f59', true], ['#12c2e9', false], ['#f5af19', true],
    ['#0f9b8e', false], ['#fc466b', true], ['#3f5efb', false], ['#11998e', false],
  ].map(([color, warm]) => ({ color, warm }));

  const count = (warm) => String(swatches.filter((s) => s.warm === warm).length);
  const filters = [
    { id: 'all', title: 'All', badge: String(swatches.length) },
    { id: 'warm', title: 'Warm', badge: count(true) },
    { id: 'cool', title: 'Cool', badge: count(false) },
  ];

  let filter = $state('all');
  const shown = $derived(
    swatches.filter((s) => filter === 'all' || (filter === 'warm') === s.warm),
  );

  // iOS and Android: a native segmented control with the `document` anchor. It
  // scrolls with the page without any JS (iOS: a subview of the webview's
  // scroll view; Android: a Compose layer that follows the WebView's scroll),
  // sticks below the top like `position: sticky`, and stops at the end of the
  // section. Elsewhere, the HTML buttons below stand in for it.
  const native = isMobile && nativeBar;
  // A fresh id per mount: a late cleanup from an earlier mount can't remove
  // the control a quick remount just created.
  const ID = `gallery-filter-${++mounts}`;

  /** @type {HTMLElement} */ let slot;
  /** @type {HTMLElement} */ let section;
  let listener = null;
  let observer = null;
  /** Set on unmount: a still-pending onMount must undo what it creates. */
  let destroyed = false;

  /** The placeholder's place in page coordinates, plus the sticky range. */
  function geometry() {
    const r = slot.getBoundingClientRect();
    const s = section.getBoundingClientRect();
    return {
      x: r.left + window.scrollX,
      y: r.top + window.scrollY,
      width: r.width,
      height: r.height,
      // Measured from below the status bar and navigation bar, natively.
      stickyTop: 8,
      stickyBottom: s.bottom + window.scrollY,
    };
  }

  const sync = () => updateComponent(ID, geometry()).catch(() => {});

  onMount(async () => {
    if (!native) return;
    const l = await onComponentEvent((e) => {
      if (e.id === ID && e.event === 'select' && e.detail) filter = e.detail;
    });
    if (destroyed) return l.unregister();
    listener = l;
    await createComponent({
      id: ID,
      kind: 'segmented',
      anchor: 'document',
      props: {
        items: filters,
        selectedId: filter,
        badgeColor: '#ffffff',
        badgeTextColor: '#1d1d1f',
        ...geometry(),
      },
    });
    if (destroyed) return removeComponent(ID).catch(() => {});
    // Filtering changes the section's height, and rotation the width.
    observer = new ResizeObserver(sync);
    observer.observe(section);
    observer.observe(document.body);
  });

  onDestroy(() => {
    destroyed = true;
    observer?.disconnect();
    listener?.unregister();
    if (native) removeComponent(ID).catch(() => {});
  });
</script>

<div class="card">
  <h1>Gallery</h1>
  <p class="muted">
    Bright swatches to push the glass refraction around.
    {#if native}
      The filter is a native <code>segmented</code> control with the
      <code>document</code> anchor: it scrolls with the page, sticks under
      the top edge, and lets go at the end of the gallery.
    {/if}
  </p>
</div>

<section bind:this={section}>
  <div class="segment-slot" bind:this={slot}>
    {#if !native}
      {#each filters as f}
        <button
          class:active={filter === f.id}
          aria-pressed={filter === f.id}
          onclick={() => (filter = f.id)}
        >
          {f.title} ({f.badge})
        </button>
      {/each}
    {/if}
  </div>

  <div class="swatches">
    {#each shown as s (s.color)}
      <div class="swatch" style:background={s.color}></div>
    {/each}
  </div>
</section>

{#each Array(6) as _, i}
  <div class="card">
    <h2>After the gallery {i + 1}</h2>
    <p class="muted">Scroll on: the filter stopped sticking at the gallery's end.</p>
  </div>
{/each}

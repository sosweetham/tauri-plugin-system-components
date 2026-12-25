<script>
  import { onMount, onDestroy } from 'svelte';
  import {
    setBadge,
    hideTabBar,
    showTabBar,
    selectTab,
    clearWindowGlass,
    setWindowGlass,
    createComponent,
    updateComponent,
    removeComponent,
    onComponentEvent,
    APPEARANCES,
    TAB_BAR_STYLES,
    ITEM_POSITIONINGS,
    PADDING_EDGES,
  } from '@sosweetham/tauri-plugin-system-components-api';
  import {
    pg,
    applyTabBar,
    currentAvatar,
    readFileAsDataUrl,
    setLayout,
    setTabStyle,
    setTheme,
    refreshBottomPad,
    isMobile,
  } from '../playground.svelte.js';

  // The values come from the plugin; only the wording is this app's.
  const LABELS = {
    system: 'System',
    light: 'Light',
    dark: 'Dark',
    floating: 'Floating pill',
    docked: 'Solid bar',
    automatic: 'Automatic',
    fill: 'Fill',
    centered: 'Centered',
  };
  const SIZES = [
    ['height', 'height', 32, 96],
    ['itemWidth', 'item width', 48, 140],
    ['itemSpacing', 'item spacing', 0, 32],
  ];
  /** Spawned components: the clear glass variant and a roomier capsule. */
  let clearGlass = $state(false);
  let roomyCapsules = $state(false);

  /** Re-applies the overlay bar after a layout knob changed. */
  async function applyBarLayout() {
    if (!nativeBar || pg.layout !== 'overlay') return;
    await applyTabBar(selected);
    await refreshBottomPad();
  }

  let { glass = null, nativeBar = false, selected = 'settings' } = $props();
  let status = $state('');
  let compEvent = $state('');
  let componentsOn = $state(false);

  // Glass property knobs.
  let tabTint = $state('#4facfe');
  let glassRadius = $state(0);
  let glassTint = $state('#4facfe');
  let glassTintOn = $state(false);

  async function pickImage(event, apply) {
    const file = event.target.files?.[0];
    if (!file) return;
    const dataUrl = await readFileAsDataUrl(file);
    await run(file.name, () => apply(dataUrl));
    event.target.value = '';
  }

  async function reconfigure() {
    if (nativeBar) await applyTabBar(selected);
  }

  async function applyWindowGlass() {
    await setWindowGlass({
      cornerRadius: glassRadius > 0 ? glassRadius : undefined,
      tintColor: glassTintOn ? glassTint : undefined,
    });
    document.body.classList.add('desktop-glass');
  }

  const COMPONENT_IDS = [
    'demo-switch',
    'demo-slider',
    'demo-button',
    'demo-progress',
    'demo-avatar',
  ];

  let listener = null;
  onMount(async () => {
    listener = await onComponentEvent(async (e) => {
      compEvent = JSON.stringify(e);
      // Drive the native progress bar from the native slider.
      if (e.id === 'demo-slider' && e.value != null) {
        await updateComponent('demo-progress', { value: e.value / 100 }).catch(() => {});
      }
    });
  });
  onDestroy(() => listener?.unregister());

  /** Surface props for the glass-wrapped demo components. */
  function surface() {
    return {
      glassStyle: clearGlass ? 'clear' : 'regular',
      ...(roomyCapsules ? { padding: { top: 16, bottom: 16, horizontal: 22 }, minHeight: 56 } : {}),
    };
  }

  async function toggleComponents() {
    if (componentsOn) {
      for (const id of COMPONENT_IDS) {
        await removeComponent(id).catch(() => {});
      }
      componentsOn = false;
      return;
    }
    await createComponent({
      id: 'demo-switch',
      kind: 'switch',
      anchor: 'topTrailing',
      props: { glass: true, on: true, ...surface() },
    });
    await createComponent({
      id: 'demo-avatar',
      kind: 'image',
      anchor: 'topTrailing',
      dy: 72,
      props: { image: currentAvatar(), circular: true, width: 48, height: 48 },
    });
    await createComponent({
      id: 'demo-button',
      kind: 'button',
      anchor: 'topLeading',
      props: { label: 'Glass', sfSymbol: 'sparkles', prominent: true },
    });
    await createComponent({
      id: 'demo-slider',
      kind: 'slider',
      anchor: 'bottomTrailing',
      dy: 96,
      props: { glass: true, min: 0, max: 100, value: 40, ...surface() },
    });
    await createComponent({
      id: 'demo-progress',
      kind: 'progress',
      anchor: 'bottomLeading',
      dy: 96,
      props: { glass: true, value: 0.4, ...surface() },
    });
    componentsOn = true;
  }

  async function run(label, fn) {
    try {
      await fn();
      status = `${label}: ok`;
    } catch (e) {
      status = `${label}: ${e}`;
    }
  }
</script>

<div class="card">
  <h1>Settings</h1>
  <p class="muted">Debug controls for the plugin commands.</p>
</div>

<div class="card">
  <h2>Theme &amp; tab bar</h2>
  <p class="muted">
    The theme switches this page and native UI: tab bar, components, sheets
    and status-bar icons (<code>setAppearance</code>).
  </p>
  <div class="choices" role="group" aria-label="Theme">
    {#each APPEARANCES.map((v) => [v, LABELS[v]]) as [value, label] (value)}
      <button
        aria-pressed={pg.theme === value}
        onclick={() => run(`theme: ${label}`, () => setTheme(value))}>{label}</button
      >
    {/each}
  </div>
  <p class="muted">
    Tab bar style: a capsule floating above the bottom edge, or a solid
    full-width bar docked to it (<code>style: 'docked'</code>).
    {#if nativeBar && pg.layout === 'adaptive'}
      The adaptive layout uses the system bar; switch back to the overlay to
      see this.
    {:else if nativeBar && !isMobile}
      macOS keeps its segmented control.
    {/if}
  </p>
  <div class="choices" role="group" aria-label="Tab bar style">
    {#each TAB_BAR_STYLES.map((v) => [v, LABELS[v]]) as [value, label] (value)}
      <button
        aria-pressed={pg.tabStyle === value}
        onclick={() =>
          run(`tab bar: ${label}`, () => setTabStyle(value, selected, nativeBar))}
        >{label}</button
      >
    {/each}
  </div>
  <!-- Positioning, padding and sizes go to the native bar only; the HTML
       fallback bar (Windows/Linux) has its own fixed layout. -->
  {#if nativeBar}
  <p class="muted">
    Item positioning (<code>itemPositioning</code>) and bar padding
    (<code>padding</code>, CSS px). Docked: space above and below the items
    and their side inset. Floating: the capsule's gap from the sides and from
    the bottom safe area; top does not apply.
  </p>
  <div class="choices" role="group" aria-label="Item positioning">
    {#each ITEM_POSITIONINGS.map((v) => [v, LABELS[v]]) as [value, label] (value)}
      <button
        aria-pressed={pg.itemPositioning === value}
        onclick={() =>
          run(`positioning: ${label}`, async () => {
            pg.itemPositioning = value;
            await applyBarLayout();
          })}>{label}</button
      >
    {/each}
  </div>
  {#each PADDING_EDGES as edge (edge)}
    <div class="field">
      <label>
        {edge}
        <input
          type="range"
          min="0"
          max="48"
          step="2"
          value={pg.tabPadding[edge] ?? 0}
          onchange={(e) =>
            run(`padding ${edge}`, async () => {
              pg.tabPadding[edge] = Number(e.currentTarget.value);
              await applyBarLayout();
            })}
        />
        {pg.tabPadding[edge] ?? 'default'}
      </label>
    </div>
  {/each}
  <p class="muted">
    Sizes: <code>height</code> (row of items; the iOS floating capsule keeps
    the system's), <code>itemWidth</code> (centred items) and
    <code>itemSpacing</code>.
  </p>
  {#each SIZES as [key, label, min, max] (key)}
    <div class="field">
      <label>
        {label}
        <input
          type="range"
          {min}
          {max}
          step="2"
          value={pg.tabSizing[key] ?? min}
          onchange={(e) =>
            run(label, async () => {
              pg.tabSizing[key] = Number(e.currentTarget.value);
              await applyBarLayout();
            })}
        />
        {pg.tabSizing[key] ?? 'default'}
      </label>
    </div>
  {/each}
  <button
    onclick={() =>
      run('bar layout: defaults', async () => {
        pg.tabPadding = { top: null, bottom: null, horizontal: null };
        pg.tabSizing = { height: null, itemWidth: null, itemSpacing: null };
        await applyBarLayout();
      })}>Default padding &amp; sizes</button
  >
  {:else}
    <p class="muted">
      Item positioning, padding and sizes apply to the native bar (iOS,
      Android, macOS).
    </p>
  {/if}
  {#if pg.safe}
    <p class="muted">
      Safe area (CSS px, from <code>getSafeAreaInsets</code>): top {pg.safe.top}
      · right {pg.safe.right} · bottom {pg.safe.bottom} · left {pg.safe.left}
    </p>
  {/if}
</div>

<div class="card">
  <h2>Appearance playground</h2>
  <div class="field">
    <img class="avatar-preview" src={pg.avatar ?? currentAvatar()} alt="avatar" />
    <label>
      Profile image
      <input
        type="file"
        accept="image/*"
        onchange={(e) =>
          pickImage(e, async (dataUrl) => {
            pg.avatar = dataUrl;
            await reconfigure();
          })}
      />
    </label>
  </div>
  <div class="field">
    <label>
      Background photo (scroll the pages to watch the glass refract it)
      <input
        type="file"
        accept="image/*"
        onchange={(e) => pickImage(e, async (dataUrl) => (pg.background = dataUrl))}
      />
    </label>
  </div>
  <button
    onclick={() =>
      run('reset images', async () => {
        pg.avatar = null;
        pg.background = null;
        await reconfigure();
      })}
  >
    Reset images
  </button>
</div>

{#if nativeBar}
  <div class="card">
    <h2>Tab bar properties</h2>
    <div class="field">
      <label>
        Accent tint
        <input type="color" bind:value={tabTint} />
      </label>
      <button
        onclick={() =>
          run('tint', async () => {
            pg.tabTint = tabTint;
            await reconfigure();
          })}
      >
        Apply
      </button>
      <button
        onclick={() =>
          run('clear tint', async () => {
            pg.tabTint = '';
            await reconfigure();
          })}
      >
        Clear
      </button>
    </div>
  </div>
{/if}

{#if nativeBar && isMobile}
  <div class="card">
    <h2>Adaptive navigation (iOS, Android)</h2>
    <p class="muted">
      <code>layout: 'adaptive'</code> hands the tabs to the system: a bottom bar on
      phones, a side rail where the system uses one. It also adds a Refresh
      button and a More menu to the system navigation bar. The page padding
      follows <code>onTabBarLayoutChanged</code>.
    </p>
    <p class="muted">
      layout: {pg.layout} · insets: top {Math.round(pg.insets.top)}, bottom
      {Math.round(pg.insets.bottom)}, left {Math.round(pg.insets.left)}, right
      {Math.round(pg.insets.right)}
    </p>
    <button
      onclick={() =>
        run('layout', () => setLayout(pg.layout === 'adaptive' ? 'overlay' : 'adaptive', selected))}
    >
      {pg.layout === 'adaptive' ? 'Back to overlay bar' : 'Switch to adaptive'}
    </button>
  </div>
{/if}

{#if nativeBar}
  <div class="card">
    <h2>Native components</h2>
    <p class="muted">
      Floats a native switch, glass button, slider, progress bar and a
      circular avatar image over the page. The slider drives the progress
      bar natively.
    </p>
    <div class="field">
      <label>
        <input type="checkbox" bind:checked={clearGlass} disabled={componentsOn} /> Clear glass
        (<code>glassStyle</code>)
      </label>
      <label>
        <input type="checkbox" bind:checked={roomyCapsules} disabled={componentsOn} /> Roomy capsules
        (<code>padding</code>, <code>minHeight</code>)
      </label>
    </div>
    <button onclick={() => run('components', toggleComponents)}>
      {componentsOn ? 'Remove components' : 'Spawn components'}
    </button>
    {#if compEvent}
      <p class="muted">last event: {compEvent}</p>
    {/if}
  </div>
{/if}

{#if nativeBar}
  <div class="card">
    <h2>Native tab bar</h2>
    {#if isMobile}
      <!-- Badges are iOS and Android only: macOS's segmented bar has none. -->
      <button onclick={() => run('setBadge', () => setBadge('gallery', '3'))}>
        Badge Gallery
      </button>
      <button onclick={() => run('clearBadge', () => setBadge('gallery'))}>
        Clear badge
      </button>
    {/if}
    <button
      onclick={() =>
        run('hide/show', async () => {
          await hideTabBar();
          await new Promise((r) => setTimeout(r, 1200));
          await showTabBar();
        })}
    >
      Hide for 1.2s
    </button>
    <button onclick={() => run('selectTab', () => selectTab('home'))}>
      Select Home (no event)
    </button>
  </div>
{/if}

{#if glass}
  <div class="card">
    <h2>Window glass (macOS)</h2>
    <p class="muted">
      supported: {glass.supported} · fallback: {glass.fallback}
    </p>
    <div class="field">
      <label>
        Corner radius: {glassRadius}
        <input type="range" min="0" max="48" bind:value={glassRadius} />
      </label>
    </div>
    <div class="field">
      <label>
        Tint
        <input type="color" bind:value={glassTint} />
      </label>
      <label>
        <input type="checkbox" bind:checked={glassTintOn} />
        use tint
      </label>
    </div>
    <button onclick={() => run('setWindowGlass', applyWindowGlass)}>
      Apply glass
    </button>
    <button
      onclick={() =>
        run('clearWindowGlass', async () => {
          await clearWindowGlass();
          document.body.classList.remove('desktop-glass');
        })}
    >
      Clear glass
    </button>
  </div>
{/if}

{#if status}
  <div class="card">
    <p class="muted">{status}</p>
  </div>
{/if}

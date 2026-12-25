<script>
  import { onMount, onDestroy } from 'svelte';
  import {
    presentSheet,
    dismissSheet,
    onSheetRow,
    onSheetField,
    onSheetSubmit,
    onSheetDismissed,
    SHEET_HEIGHTS,
  } from '@sosweetham/tauri-plugin-system-components-api';
  import { currentAvatar, isMobile } from '../playground.svelte.js';

  let { nativeBar = false } = $props();

  const SHEET = 'profile-sheet';
  let profile = $state({ name: 'Pendi', notifications: true, theme: 'system', birthday: '' });
  let lastEvent = $state('');
  let error = $state('');
  const listeners = [];
  /** Set on unmount: listeners that finish registering later unregister at once. */
  let destroyed = false;
  /** True between a save and the dismissal it causes. */
  let closingAfterSave = false;

  // Presentation options for the sheet.
  // Height sets to try: all named heights, each alone, and a custom height.
  const DETENT_SETS = [[...SHEET_HEIGHTS], ...SHEET_HEIGHTS.map((h) => [h]), [320, 'full']];
  const detentLabel = (set) =>
    set.map((d) => (typeof d === 'number' ? `${d} px` : d)).join(' + ') + (set.length === 1 ? ' only' : '');
  /** Index into DETENT_SETS ($state would proxy an array, breaking === checks). */
  let detentIndex = $state(0);
  let grabber = $state(true);
  let dismissible = $state(true);
  let cornerRadius = $state(24);

  // A native Liquid Glass sheet (iOS; Android has its own sheet) built from
  // `rows`: every row kind, with events for taps, field edits, submit and
  // dismissal.
  async function openSheet() {
    error = '';
    closingAfterSave = false;
    try {
      await presentSheet({
        id: SHEET,
        tint: '#4facfe',
        detents: DETENT_SETS[detentIndex],
        grabber,
        dismissible,
        cornerRadius,
        rows: [
          { id: 'me', kind: 'header', label: profile.name, detail: 'Tap a row, edit a field, or save', image: currentAvatar() },
          { id: 'about', kind: 'text', label: 'Rows are rendered natively from JSON; the web app only gets events.' },
          { id: 'name', kind: 'textfield', label: 'Name', value: profile.name, placeholder: 'Your name' },
          { id: 'notifications', kind: 'toggle', label: 'Notifications', on: profile.notifications },
          { id: 'birthday', kind: 'datetime', label: 'Birthday', value: profile.birthday || undefined },
          {
            id: 'theme',
            kind: 'select',
            label: 'Theme',
            value: profile.theme,
            options: [
              { value: 'system', label: 'System' },
              { value: 'light', label: 'Light' },
              { value: 'dark', label: 'Dark' },
            ],
          },
          { id: 'share', label: 'Share profile', sfSymbol: 'square.and.arrow.up' },
          { id: 'inbox', label: 'Messages', sfSymbol: 'tray.fill', badge: '4' },
          { id: 'sign-out', label: 'Sign out', sfSymbol: 'rectangle.portrait.and.arrow.right', destructive: true },
          { id: 'save', kind: 'submit', label: 'Save' },
        ],
      });
    } catch (e) {
      error = String(e);
    }
  }

  /** Keeps a listener, or drops it right away if the page is already gone. */
  function keep(listener) {
    if (destroyed) listener.unregister();
    else listeners.push(listener);
  }

  onMount(async () => {
    keep(
      await onSheetRow(({ rowId }) => {
        lastEvent = `row tapped: ${rowId}`;
        if (rowId === 'sign-out') dismissSheet(SHEET).catch(() => {});
      }),
    );
    keep(await onSheetField(({ rowId, value }) => (lastEvent = `field ${rowId} = ${value}`)));
    keep(
      await onSheetSubmit(({ values }) => {
        const v = JSON.parse(values);
        profile = {
          name: v.name || profile.name,
          notifications: v.notifications === 'true',
          theme: v.theme ?? profile.theme,
          birthday: v.birthday ?? profile.birthday,
        };
        lastEvent = `saved: ${values}`;
        closingAfterSave = true;
        dismissSheet(SHEET).catch(() => {});
      }),
    );
    keep(
      await onSheetDismissed(() => {
        // Keep the "saved" line for the dismissal a save causes; report others.
        if (!closingAfterSave) lastEvent = 'sheet dismissed';
        closingAfterSave = false;
      }),
    );
  });
  onDestroy(() => {
    destroyed = true;
    listeners.forEach((l) => l.unregister());
  });
</script>

<div class="card">
  <h1>Profile</h1>
  <p>
    This page switch was driven by a native <code>tabSelected</code> event on
    iOS and Android (or the HTML bar elsewhere) — the web app owns all page state.
  </p>
</div>

<div class="card">
  <h2>Native sheet</h2>
  <p class="muted">
    {profile.name} · notifications {profile.notifications ? 'on' : 'off'} · theme
    {profile.theme}{profile.birthday ? ` · birthday ${profile.birthday.slice(0, 10)}` : ''}
  </p>
  {#if nativeBar && isMobile}
    <div class="choices" role="group" aria-label="Sheet heights">
      {#each DETENT_SETS as set, i (set.join())}
        <button aria-pressed={detentIndex === i} onclick={() => (detentIndex = i)}>{detentLabel(set)}</button>
      {/each}
    </div>
    <div class="field">
      <label><input type="checkbox" bind:checked={grabber} /> Grabber</label>
      <label>
        <input type="checkbox" bind:checked={dismissible} /> Swipe to dismiss
      </label>
    </div>
    <div class="field">
      <label>
        Corner radius
        <input type="range" min="0" max="40" step="2" bind:value={cornerRadius} />
        {cornerRadius}
      </label>
    </div>
    {#if !dismissible}
      <p class="muted">Not dismissible: Save or Sign out closes it.</p>
    {/if}
    <button onclick={openSheet}>Edit profile</button>
  {:else}
    <p class="muted">Native sheets are iOS and Android only.</p>
  {/if}
  {#if lastEvent}<p class="muted">last event: {lastEvent}</p>{/if}
  {#if error}<p class="muted">{error}</p>{/if}
</div>

<div class="card">
  <h2>How it works</h2>
  <p class="muted">
    Swift: <code>UITabBarDelegate.didSelect</code> →
    <code>trigger("tabSelected")</code> → JS
    <code>addPluginListener('system-components', 'tabSelected', …)</code> → Svelte
    state.
  </p>
</div>

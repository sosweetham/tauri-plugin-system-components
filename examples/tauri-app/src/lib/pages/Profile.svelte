<script>
  import { onMount, onDestroy } from 'svelte';
  import {
    presentSheet,
    dismissSheet,
    onSheetRow,
    onSheetField,
    onSheetSubmit,
    onSheetDismissed,
  } from '@sosweetham/tauri-plugin-system-components-api';
  import { currentAvatar } from '../playground.svelte.js';

  let { nativeBar = false } = $props();

  const SHEET = 'profile-sheet';
  let profile = $state({ name: 'Pendi', notifications: true, theme: 'system', birthday: '' });
  let lastEvent = $state('');
  let error = $state('');
  const listeners = [];

  // A native Liquid Glass sheet (iOS; Android has its own sheet) built from
  // `rows`: every row kind, with events for taps, field edits, submit and
  // dismissal.
  async function openSheet() {
    error = '';
    try {
      await presentSheet({
        id: SHEET,
        tint: '#4facfe',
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

  onMount(async () => {
    listeners.push(
      await onSheetRow(({ rowId }) => {
        lastEvent = `row tapped: ${rowId}`;
        if (rowId === 'sign-out') dismissSheet(SHEET).catch(() => {});
      }),
      await onSheetField(({ rowId, value }) => (lastEvent = `field ${rowId} = ${value}`)),
      await onSheetSubmit(({ values }) => {
        const v = JSON.parse(values);
        profile = {
          name: v.name || profile.name,
          notifications: v.notifications === 'true',
          theme: v.theme ?? profile.theme,
          birthday: v.birthday ?? profile.birthday,
        };
        lastEvent = `saved: ${values}`;
        dismissSheet(SHEET).catch(() => {});
      }),
      await onSheetDismissed(() => {
        if (!lastEvent.startsWith('saved')) lastEvent = 'sheet dismissed';
      }),
    );
  });
  onDestroy(() => listeners.forEach((l) => l.unregister()));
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
  {#if nativeBar}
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

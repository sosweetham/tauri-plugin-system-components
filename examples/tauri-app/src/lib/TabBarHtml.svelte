<script>
  /** docked: a solid full-width bar on the bottom edge instead of the pill */
  let { tabs, docked = false, selected = $bindable() } = $props();
</script>

<nav class="tab-bar-html" class:docked aria-label="Tabs">
  {#each tabs as tab (tab.id)}
    <button
      class:active={selected === tab.id}
      aria-current={selected === tab.id ? 'page' : undefined}
      onclick={() => (selected = tab.id)}
    >
      <span class="icon" aria-hidden="true">{tab.icon}</span>
      <span>{tab.title}</span>
    </button>
  {/each}
</nav>

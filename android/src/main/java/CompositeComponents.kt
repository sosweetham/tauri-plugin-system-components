@file:OptIn(ExperimentalMaterial3Api::class)

package com.sosweetham.systemcomponents

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Composite components: `glass`, `container`, `tabBar`, `segmented`.
 * Mirrors ios/Sources/Components/{Glass,Container,TabBar,Segmented}Component.swift.
 */
internal object CompositeComponents {
    val renderers: Map<String, ComponentRenderer> = mapOf(
        "glass" to GlassRenderer,
        "container" to ContainerRenderer,
        "tabBar" to TabBarRenderer,
        "segmented" to SegmentedRenderer,
    )
}

// =====================================================================
// glass
// =====================================================================

/**
 * A bare glass panel (iOS `GlassComponent`): translucent surface with
 * `cornerRadius` (default 18, as iOS). Sized entirely by the placer.
 */
private object GlassRenderer : ComponentRenderer {
    @Composable
    override fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier) {
        val props = state.props
        val shape = RoundedCornerShape(cssDp(props.cornerRadius, 18.dp).coerceAtLeast(0.dp))
        Box(modifier.glass(shape = shape, tint = parseHexColor(props.tint), clear = props.glassStyle == "clear"))
    }
}

// =====================================================================
// container
// =====================================================================

/** Per-child layout info for the container's measure policy. */
private data class CompositeChildTag(
    /** Takes the leftover main-axis space when the container has a fixed main size (iOS low hugging). */
    val flex: Boolean,
    /** The child set its own cross-axis size: `align = fill` does not stretch it. */
    val explicitCross: Boolean,
)

/**
 * A stack of `children` along `axis` (iOS `ContainerComponent` / UIStackView):
 * `spacing` between children, `align` center (default) | leading | trailing |
 * fill on the cross axis. Children with `width` / `height` get those sizes; a
 * `tabBar` child without an explicit width fills the leftover width of a
 * horizontal container whose width is fixed by its placer (the iOS bar hugs
 * loosely, so a sibling such as an account button keeps its size).
 */
private object ContainerRenderer : ComponentRenderer {
    @Composable
    override fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier) {
        val props = state.props
        val vertical = props.axis == "vertical"
        val align = props.align
        val spacing = cssDp(props.spacing, 0.dp)
        // `removed` is snapshot state: removing a child id re-lays out the stack.
        val children = state.children.filter { !it.removed && ComponentRegistry.knows(it.kind) }

        Layout(
            modifier = modifier,
            content = {
                for (child in children) {
                    key(child.id) {
                        val cp = child.props
                        val tag = CompositeChildTag(
                            flex = !vertical && child.kind == "tabBar" && cp.width == null,
                            explicitCross = if (vertical) cp.width != null else cp.height != null,
                        )
                        ctx.RenderChild(child, Modifier.layoutId(tag).cssSize(cp.width, cp.height))
                    }
                }
            },
        ) { measurables, c ->
            val horizontal = !vertical
            val mainMin = if (horizontal) c.minWidth else c.minHeight
            val mainMax = if (horizontal) c.maxWidth else c.maxHeight
            val crossMin = if (horizontal) c.minHeight else c.minWidth
            val crossMax = if (horizontal) c.maxHeight else c.maxWidth
            val n = measurables.size
            if (n == 0) return@Layout layout(c.minWidth, c.minHeight) {}

            val gap = spacing.roundToPx().coerceAtLeast(0)
            val tags = measurables.map { it.layoutId as? CompositeChildTag }

            // `fill`: stretch children to the container's cross size (fixed by
            // the placer) or to the tallest/widest child.
            val fillCross: Int? = when {
                align != "fill" -> null
                crossMin == crossMax -> crossMax
                else -> runCatching {
                    measurables.maxOf {
                        if (horizontal) it.maxIntrinsicHeight(Constraints.Infinity)
                        else it.maxIntrinsicWidth(Constraints.Infinity)
                    }
                }.getOrNull()?.coerceIn(crossMin, crossMax)
            }

            fun mainOf(p: Placeable) = if (horizontal) p.width else p.height
            fun crossOf(p: Placeable) = if (horizontal) p.height else p.width
            fun childConstraints(i: Int, mainLimit: Int, exactMain: Int?): Constraints {
                val stretch = fillCross != null && tags[i]?.explicitCross != true
                val cMin = if (stretch) fillCross!! else 0
                val cMax = if (stretch) fillCross!! else crossMax
                val mMin = exactMain ?: 0
                val mMax = exactMain ?: mainLimit
                return if (horizontal) Constraints(mMin, mMax, cMin, cMax) else Constraints(cMin, cMax, mMin, mMax)
            }
            fun remaining(used: Int): Int =
                if (mainMax == Constraints.Infinity) Constraints.Infinity else (mainMax - used).coerceAtLeast(0)

            val placeables = arrayOfNulls<Placeable>(n)
            var used = gap * (n - 1)
            // Fixed children first, then flexible ones share what is left.
            for (i in 0 until n) {
                if (tags[i]?.flex == true) continue
                val p = measurables[i].measure(childConstraints(i, remaining(used), null))
                placeables[i] = p
                used += mainOf(p)
            }
            val flexIdx = (0 until n).filter { placeables[it] == null }
            if (flexIdx.isNotEmpty()) {
                val fixedMain = mainMax != Constraints.Infinity && mainMin == mainMax
                val share = if (fixedMain) remaining(used) / flexIdx.size else null
                for (i in flexIdx) {
                    val p = measurables[i].measure(childConstraints(i, remaining(used), share))
                    placeables[i] = p
                    used += mainOf(p)
                }
            }

            val all = placeables.map { it!! }
            val mainSize = used.coerceIn(mainMin, mainMax)
            val crossContent = all.maxOf { crossOf(it) }
            val crossSize = maxOf(crossContent, fillCross ?: 0).coerceIn(crossMin, crossMax)
            val width = if (horizontal) mainSize else crossSize
            val height = if (horizontal) crossSize else mainSize

            layout(width, height) {
                var pos = 0
                for (p in all) {
                    val free = crossSize - crossOf(p)
                    val crossPos = when (align) {
                        "leading" -> 0
                        "trailing" -> free
                        else -> free / 2
                    }
                    if (horizontal) p.placeRelative(pos, crossPos) else p.placeRelative(crossPos, pos)
                    pos += mainOf(p) + gap
                }
            }
        }
    }
}

// =====================================================================
// Shared item icon (tabBar)
// =====================================================================

/** `image` (bitmap, optionally circular) wins over `sfSymbol`, as on iOS. */
@Composable
private fun CompositeItemIcon(item: TabItemArgs, color: Color, size: Dp, description: String?) {
    val bitmap = rememberImageBitmap(item.image)
    if (bitmap != null) {
        val clip = if (item.circular == true) Modifier.clip(CircleShape) else Modifier
        Image(
            bitmap = bitmap,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).then(clip),
        )
        return
    }
    val vector = SfSymbols.icon(item.sfSymbol) ?: if (item.sfSymbol != null) SfSymbols.fallback else null
    if (vector != null) {
        Icon(imageVector = vector, contentDescription = description, tint = color, modifier = Modifier.size(24.dp))
    }
}

// =====================================================================
// tabBar (component)
// =====================================================================

/** Approximate width of one tab slot (iOS `ComponentTabBar.itemWidth`). */
private val COMPOSITE_TAB_ITEM_WIDTH = 76.dp

/** Height of the bar's capsule (iOS 26 glass pill). */
private val COMPOSITE_TAB_BAR_HEIGHT = 62.dp

/**
 * iOS `ComponentTabBar` selection rule: a missing `selectedId` selects the
 * first tab; an explicit id (even "") selects the match or nothing.
 */
private fun compositeSelectedTab(selectedId: String?, ids: List<String>): String? =
    if (selectedId == null) ids.firstOrNull() else selectedId.takeIf { it in ids }

/**
 * The tab bar as a component (iOS `TabBarComponent`): a compact capsule row of
 * `items` (icon + title + badge). A tap emits `select` with the item id;
 * `selectedId` updates re-highlight silently. `itemPositioning`: `centered`
 * packs fixed-width items in the middle; `fill` / `automatic` spread them
 * evenly. Without a fixed width from the placer the bar sizes itself to
 * `76dp × items`.
 */
private object TabBarRenderer : ComponentRenderer {
    @Composable
    override fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier) {
        val props = state.props
        val items = props.items.orEmpty()
        val ids = items.map { it.id }
        val selected = compositeSelectedTab(props.selectedId, ids)
        val accent = parseHexColor(props.tint) ?: MaterialTheme.colorScheme.primary
        val inactive = MaterialTheme.colorScheme.onSurfaceVariant
        val centered = props.itemPositioning == "centered"
        val shape = CapsuleShape(Dp.Infinity)
        val count = items.size.coerceAtLeast(1)
        // The registry already wraps `glass: true` in a capsule; don't double it.
        val ownGlass =
            if (props.glass == true) Modifier else Modifier.glass(shape, parseHexColor(props.tint), clear = props.glassStyle == "clear")
        val itemWidth = props.itemWidth?.takeIf { it > 0 }?.let { cssDp(it) } ?: COMPOSITE_TAB_ITEM_WIDTH
        val spacing = cssDp(props.itemSpacing, 0.dp).coerceAtLeast(0.dp)

        Row(
            modifier = modifier
                .layout { measurable, c ->
                    val w = if (c.hasFixedWidth) {
                        c.maxWidth
                    } else {
                        (itemWidth * count + spacing * (count - 1)).roundToPx().coerceIn(c.minWidth, c.maxWidth)
                    }
                    val h = if (c.hasFixedHeight) {
                        c.maxHeight
                    } else {
                        COMPOSITE_TAB_BAR_HEIGHT.roundToPx().coerceIn(c.minHeight, c.maxHeight)
                    }
                    val p = measurable.measure(Constraints.fixed(w, h))
                    layout(p.width, p.height) { p.place(0, 0) }
                }
                .then(ownGlass)
                .padding(4.dp),
            horizontalArrangement =
                if (centered) Arrangement.spacedBy(spacing, Alignment.CenterHorizontally) else Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (item in items) {
                key(item.id) {
                    val isSelected = item.id == selected
                    val color = if (isSelected) accent else inactive
                    val sizing = if (centered) Modifier.width(itemWidth) else Modifier.weight(1f)
                    Column(
                        modifier = sizing
                            .fillMaxHeight()
                            .clip(shape)
                            .selectable(
                                selected = isSelected,
                                role = Role.Tab,
                                onClick = {
                                    state.patch { it.copy(selectedId = item.id) }
                                    ctx.emitter.select(state.id, item.id)
                                },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 52.dp, height = 28.dp)
                                .clip(shape)
                                .background(if (isSelected) accent.copy(alpha = 0.16f) else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            val badge = item.badge
                            BadgedBox(
                                badge = {
                                    // "" is a dot, as UIKit draws an empty badgeValue.
                                    when {
                                        badge == null -> {}
                                        badge.isEmpty() -> Badge()
                                        else -> Badge { Text(badge, maxLines = 1) }
                                    }
                                },
                            ) {
                                CompositeItemIcon(
                                    item = item,
                                    color = color,
                                    size = 26.dp,
                                    description = if (item.title.isEmpty()) item.id else null,
                                )
                            }
                        }
                        if (item.title.isNotEmpty()) {
                            Spacer(Modifier.size(2.dp))
                            Text(
                                text = item.title,
                                color = color,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

// =====================================================================
// segmented
// =====================================================================

/** What the segmented control last applied, so each JS update is applied once (as iOS `update`). */
private class CompositeSegmentTracker {
    /** The `items` list last applied (identity: every JS `items` update is a new list). */
    var items: List<TabItemArgs>? = null
    var ids: List<String>? = null
    /** [ComponentState.selectionRequest] last applied. */
    var request: Int = 0
}

/** iOS `.systemRed`. */
private val COMPOSITE_BADGE_RED = Color(0xFFFF3B30)

/**
 * iOS `SegmentedComponent`: a Material 3 single-choice segmented row. Each
 * item shows its `title`, or its `sfSymbol` when the title is empty (the id is
 * the content description), plus an optional `badge` pill in `badgeColor` /
 * `badgeTextColor`. A user pick emits `select` with the item id. Updating
 * `items` keeps the selection by id; if the selected item disappears the first
 * item is selected and reported. Updating `selectedId` selects silently (an
 * unknown id clears the selection). `selectedId` is a one-shot command, as on
 * iOS: a later `items` update does not re-apply an earlier request.
 */
private object SegmentedRenderer : ComponentRenderer {
    @Composable
    override fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier) {
        val props = state.props
        val itemsRef = props.items
        val items = itemsRef.orEmpty()
        val ids = items.map { it.id }
        val request = state.selectionRequest
        val tracker = remember { CompositeSegmentTracker() }
        /** The selected item id (null = none), the control's own state like UISegmentedControl's. */
        val selection = remember { mutableStateOf<String?>(null) }

        var shown: String?
        var emit: String? = null
        if (tracker.ids == null) {
            // make: selectedId ?: first item; an unknown id selects nothing.
            val initial = props.selectedId
            shown = if (initial == null) ids.firstOrNull() else initial.takeIf { it in ids }
        } else {
            // update: only a request made since the last pass counts.
            val explicit = if (request != tracker.request) props.selectedId else null
            val current = selection.value
            shown = current
            if (itemsRef !== tracker.items) {
                // Items rebuilt: keep the selection by id, else select the first
                // item and report it so JS stops tracking the removed id.
                shown = (explicit ?: current)?.takeIf { it in ids }
                if (shown == null && ids.isNotEmpty()) {
                    shown = ids.first()
                    if (current != null || explicit != null) emit = shown
                }
            }
            // An explicit id applies only when it exists: otherwise keep what was just
            // shown (the fallback above), so the display matches any emitted select.
            if (explicit != null && explicit in ids) shown = explicit
        }
        val finalShown = shown
        val finalEmit = emit
        SideEffect {
            tracker.items = itemsRef
            tracker.ids = ids
            tracker.request = request
            if (selection.value != finalShown) selection.value = finalShown
            // Mirror the selection into props so a re-created composable starts
            // from it (the request counter keeps this from acting as a command).
            if (finalShown != null && finalShown != state.props.selectedId) {
                state.patch { it.copy(selectedId = finalShown) }
            }
            if (finalEmit != null) ctx.emitter.select(state.id, finalEmit)
        }

        val badgeColor = parseHexColor(props.badgeColor) ?: COMPOSITE_BADGE_RED
        val badgeTextColor = parseHexColor(props.badgeTextColor) ?: Color.White
        val tint = parseHexColor(props.tint)
        val defaults = SegmentedButtonDefaults.colors()
        // Glass platter look (iOS 26 floats the control on glass), unless the
        // registry already wraps it in a glass capsule.
        val inactiveFill = if (props.glass == true) Color.Transparent else glassColors(tint).fill
        val colors = SegmentedButtonDefaults.colors(
            activeContainerColor = tint?.copy(alpha = 0.22f) ?: defaults.activeContainerColor,
            inactiveContainerColor = inactiveFill,
        )

        SingleChoiceSegmentedButtonRow(modifier = modifier) {
            items.forEachIndexed { index, item ->
                key(item.id) {
                    SegmentedButton(
                        selected = item.id == finalShown,
                        onClick = {
                            if (item.id != finalShown) {
                                selection.value = item.id
                                ctx.emitter.select(state.id, item.id)
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = items.size),
                        colors = colors,
                        icon = {},
                    ) {
                        CompositeSegmentLabel(item, badgeColor, badgeTextColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompositeSegmentLabel(item: TabItemArgs, badgeColor: Color, badgeTextColor: Color) {
    val badge = item.badge
    if (!badge.isNullOrEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.title, maxLines = 1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .heightIn(min = 20.dp)
                    .widthIn(min = 20.dp)
                    .background(badgeColor, CapsuleShape(Dp.Infinity))
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(badge, color = badgeTextColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        return
    }
    if (item.title.isEmpty() && item.sfSymbol != null) {
        val vector = SfSymbols.icon(item.sfSymbol) ?: SfSymbols.fallback
        Icon(imageVector = vector, contentDescription = item.id, modifier = Modifier.size(20.dp))
        return
    }
    Text(item.title, maxLines = 1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
}

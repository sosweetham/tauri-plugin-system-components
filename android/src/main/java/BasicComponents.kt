package com.sosweetham.systemcomponents

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Leaf components: `switch`, `button`, `slider`, `progress`, `image`.
 * Mirrors ios/Sources/Components/{Switch,Button,Slider,Progress,Image}Component.swift.
 *
 * Every renderer reads `state.props` in composition, so `updateComponent`
 * (value / on / label / image / tint / ...) recomposes in place. User
 * interactions patch the state first, then emit, so the control reflects the
 * change without a JS round trip. Programmatic updates never emit.
 */
internal object BasicComponents {
    val renderers: Map<String, ComponentRenderer> = mapOf(
        "switch" to BasicSwitchRenderer,
        "button" to BasicButtonRenderer,
        "slider" to BasicSliderRenderer,
        "progress" to BasicProgressRenderer,
        "image" to BasicImageRenderer,
    )
}

/** Same default as iOS for controls with no intrinsic width (UISlider / UIProgressView). */
private val BasicDefaultTrackWidth = 160.dp

/** Readable content colour on top of an arbitrary tint. */
private fun basicContentColorOn(background: Color): Color =
    if (background.luminance() > 0.5f) Color.Black else Color.White

/**
 * When neither dimension is given, size to [side]; when only one is given
 * (the placer already applied it), mirror it to the other one so the result
 * is square. Both given → the placer's sizing stands.
 */
private fun Modifier.basicSquareFallback(width: Double?, height: Double?, side: Dp): Modifier = when {
    width == null && height == null -> this.size(side)
    width == null -> this.width(height!!.toFloat().dp)
    height == null -> this.height(width!!.toFloat().dp)
    else -> this
}

// ---------------------------------------------------------------------
// switch
// ---------------------------------------------------------------------

private object BasicSwitchRenderer : ComponentRenderer {
    @Composable
    override fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier) {
        val props = state.props
        val tint = parseHexColor(props.tint)
        val checked = props.on ?: false
        val colors = if (tint != null) {
            SwitchDefaults.colors(
                checkedTrackColor = tint,
                checkedThumbColor = basicContentColorOn(tint),
                checkedBorderColor = tint,
            )
        } else {
            SwitchDefaults.colors()
        }
        val onChange: (Boolean) -> Unit = { v ->
            state.patch { it.copy(on = v) }
            ctx.emitter.change(state.id, v)
        }
        // iOS draws a bare UISwitch: `label` is the accessibility label only.
        val label = props.label
        val a11y = if (label.isNullOrEmpty()) modifier else modifier.semantics { contentDescription = label }
        Switch(checked = checked, onCheckedChange = onChange, modifier = a11y, colors = colors)
    }
}

// ---------------------------------------------------------------------
// button
// ---------------------------------------------------------------------

private object BasicButtonRenderer : ComponentRenderer {
    @Composable
    override fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier) {
        val props = state.props
        // Icon-only buttons need an accessible name: fall back to the symbol, then the id.
        val named = if (props.label.isNullOrEmpty()) {
            modifier.semantics { contentDescription = props.sfSymbol ?: state.id }
        } else {
            modifier
        }
        val bitmap = rememberImageBitmap(props.image)
        val circular = props.circular == true
        val prominent = props.prominent == true
        val tint = parseHexColor(props.tint)
        val onClick: () -> Unit = { ctx.emitter.click(state.id) }

        // Circular bitmap (avatar): full-bleed, edge to edge, like iOS.
        if (circular && bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = props.label?.takeIf { it.isNotEmpty() } ?: props.sfSymbol ?: state.id,
                contentScale = ContentScale.Crop,
                modifier = named
                    .basicSquareFallback(props.width, props.height, 50.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClick),
            )
            return
        }

        val symbol = if (bitmap == null) SfSymbols.icon(props.sfSymbol) else null
        val hasIcon = bitmap != null || symbol != null
        val label = props.label?.takeIf { it.isNotEmpty() }

        // Inside the registry's glass capsule a filled button would draw a
        // second surface; render just the content as a borderless press target.
        if (props.glass == true) {
            val content = tint ?: if (prominent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            CompositionLocalProvider(LocalContentColor provides content) {
                Row(
                    modifier = named
                        .clip(CapsuleShape(Dp.Infinity))
                        .clickable(onClick = onClick)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicButtonContent(bitmap, symbol, circular, label)
                }
            }
            return
        }

        if (label == null && hasIcon) {
            // Icon-only → round icon button. `padding` sizes it around the 24 dp icon
            // (Material's 40 dp button = 8 dp on each side).
            val ip = props.padding
            val iconButton =
                if (ip == null) {
                    named
                } else {
                    val side = cssDp(ip.horizontal, 8.dp).coerceAtLeast(0.dp)
                    val top = cssDp(ip.top, 8.dp).coerceAtLeast(0.dp)
                    val bottom = cssDp(ip.bottom, 8.dp).coerceAtLeast(0.dp)
                    named.size(width = 24.dp + side * 2, height = 24.dp + top + bottom)
                }
            if (prominent) {
                val colors = if (tint != null) {
                    IconButtonDefaults.filledIconButtonColors(containerColor = tint, contentColor = basicContentColorOn(tint))
                } else {
                    IconButtonDefaults.filledIconButtonColors()
                }
                FilledIconButton(onClick = onClick, modifier = iconButton, colors = colors) {
                    BasicButtonIcon(bitmap, symbol, circular)
                }
            } else {
                val colors = if (tint != null) {
                    IconButtonDefaults.filledTonalIconButtonColors(containerColor = tint, contentColor = basicContentColorOn(tint))
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                }
                FilledTonalIconButton(onClick = onClick, modifier = iconButton, colors = colors) {
                    BasicButtonIcon(bitmap, symbol, circular)
                }
            }
            return
        }

        val defaultPadding: PaddingValues =
            if (hasIcon) ButtonDefaults.ButtonWithIconContentPadding else ButtonDefaults.ContentPadding
        val p = props.padding
        val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
        val padding: PaddingValues =
            if (p == null) {
                defaultPadding
            } else {
                PaddingValues(
                    start = cssDp(p.horizontal, defaultPadding.calculateStartPadding(dir)).coerceAtLeast(0.dp),
                    end = cssDp(p.horizontal, defaultPadding.calculateEndPadding(dir)).coerceAtLeast(0.dp),
                    top = cssDp(p.top, defaultPadding.calculateTopPadding()).coerceAtLeast(0.dp),
                    bottom = cssDp(p.bottom, defaultPadding.calculateBottomPadding()).coerceAtLeast(0.dp),
                )
            }
        if (prominent) {
            val colors = if (tint != null) {
                ButtonDefaults.buttonColors(containerColor = tint, contentColor = basicContentColorOn(tint))
            } else {
                ButtonDefaults.buttonColors()
            }
            Button(onClick = onClick, modifier = named, colors = colors, contentPadding = padding) {
                BasicButtonContent(bitmap, symbol, circular, label)
            }
        } else {
            val colors = if (tint != null) {
                ButtonDefaults.filledTonalButtonColors(containerColor = tint, contentColor = basicContentColorOn(tint))
            } else {
                ButtonDefaults.filledTonalButtonColors()
            }
            FilledTonalButton(onClick = onClick, modifier = named, colors = colors, contentPadding = padding) {
                BasicButtonContent(bitmap, symbol, circular, label)
            }
        }
    }
}

/** Icon (20 dp, image wins over sfSymbol) + 6 dp gap + label, as iOS `imagePadding = 6`. */
@Composable
private fun BasicButtonContent(
    bitmap: ImageBitmap?,
    symbol: ImageVector?,
    circular: Boolean,
    label: String?,
) {
    val hasIcon = bitmap != null || symbol != null
    if (hasIcon) BasicButtonIcon(bitmap, symbol, circular)
    if (hasIcon && label != null) Spacer(Modifier.width(6.dp))
    if (label != null) {
        Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BasicButtonIcon(
    bitmap: ImageBitmap?,
    symbol: ImageVector?,
    circular: Boolean,
) {
    if (bitmap != null) {
        val shape: Shape = if (circular) CircleShape else RectangleShape
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(20.dp).clip(shape),
        )
    } else if (symbol != null) {
        Icon(imageVector = symbol, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

// ---------------------------------------------------------------------
// slider
// ---------------------------------------------------------------------

private object BasicSliderRenderer : ComponentRenderer {
    @Composable
    override fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier) {
        val props = state.props
        var lo = (props.min ?: 0.0).toFloat()
        var hi = (props.max ?: 1.0).toFloat()
        if (!lo.isFinite()) lo = 0f
        if (!hi.isFinite()) hi = 1f
        if (hi < lo) hi = lo
        val raw = (props.value ?: 0.0).toFloat()
        val value = if (raw.isFinite()) raw.coerceIn(lo, hi) else lo
        val tint = parseHexColor(props.tint)
        val colors = if (tint != null) {
            SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint, activeTickColor = tint)
        } else {
            SliderDefaults.colors()
        }
        Slider(
            value = value,
            onValueChange = { v ->
                val d = v.toDouble()
                state.patch { it.copy(value = d) }
                ctx.emitter.change(state.id, d)
            },
            valueRange = lo..hi,
            colors = colors,
            modifier = if (props.width == null) modifier.width(BasicDefaultTrackWidth) else modifier,
        )
    }
}

// ---------------------------------------------------------------------
// progress
// ---------------------------------------------------------------------

private object BasicProgressRenderer : ComponentRenderer {
    @Composable
    override fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier) {
        val props = state.props
        val raw = (props.value ?: 0.0).toFloat()
        val target = if (raw.isFinite()) raw.coerceIn(0f, 1f) else 0f
        // iOS animates `setProgress(_, animated: true)` on update.
        val progress by animateFloatAsState(targetValue = target, label = "progress")
        val color = parseHexColor(props.tint) ?: MaterialTheme.colorScheme.primary
        val sized = if (props.width == null) modifier.width(BasicDefaultTrackWidth) else modifier
        // Centre the 4 dp track vertically when the placer gives a taller box.
        Box(modifier = sized, contentAlignment = Alignment.Center) {
            LinearProgressIndicator(
                progress = { progress },
                color = color,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.fillMaxWidth().clip(CapsuleShape(Dp.Infinity)),
            )
        }
    }
}

// ---------------------------------------------------------------------
// image
// ---------------------------------------------------------------------

private object BasicImageRenderer : ComponentRenderer {
    @Composable
    override fun Render(state: ComponentState, ctx: RenderContext, modifier: Modifier) {
        val props = state.props
        val bitmap = rememberImageBitmap(props.image)
        val shape: Shape = when {
            props.circular == true -> CircleShape
            props.cornerRadius != null -> RoundedCornerShape(cssDp(props.cornerRadius).coerceAtLeast(0.dp))
            else -> RectangleShape
        }
        val sized = modifier.basicSquareFallback(props.width, props.height, 48.dp).clip(shape)
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = props.label,
                contentScale = ContentScale.Crop,
                modifier = sized,
            )
        } else {
            // Keep the slot's size so layout doesn't jump when the image arrives.
            Box(modifier = sized)
        }
    }
}

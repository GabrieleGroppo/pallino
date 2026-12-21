package me.pallino.ui

import me.pallino.ui.theme.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationItemIconPosition
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.R
import me.pallino.data.NavDestination
import me.pallino.data.NavigationPreferences


/** The margin on the left of the writing fields, which they reach into (see [reachIntoMargin]). */
val WritingGutter = 20.dp

/**
 * Lets a text field reach [gutter] into the margin on its left without moving its text: a tap in the margin puts
 * the cursor at the start of that line, which a finger can hardly do on the first letter alone. The field's
 * decoration box pads the text by the same [gutter].
 */
fun Modifier.reachIntoMargin(gutter: Dp = WritingGutter) = layout { measurable, constraints ->
    val extra = gutter.roundToPx()
    val wide = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth
    val p = measurable.measure(constraints.copy(minWidth = (constraints.minWidth + extra).coerceAtMost(wide), maxWidth = wide))
    layout((p.width - extra).coerceAtLeast(0), p.height) { p.place(-extra, 0) }
}

/**
 * Fades the ends of a row that scrolls sideways ([state] is its scroll), on the side where there is more to see,
 * instead of cutting a chip in half. Goes before `horizontalScroll`.
 */
fun Modifier.fadeScrollEdges(state: ScrollState, width: Dp = 24.dp) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = width.toPx()
        if (state.canScrollForward) {
            drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - w, endX = size.width), blendMode = BlendMode.DstIn)
        }
        if (state.canScrollBackward) {
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = w), blendMode = BlendMode.DstIn)
        }
    }

@Composable
fun RoundIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    background: Color = OnColorFill,
    tint: Color = Color.White,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** The supplied Notte icon, with rounded corners for use inside the app. */
@Composable
fun PallinoLogo(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Image(painterResource(R.drawable.pallino_logo), "Pallino", modifier.size(size))
}

/** The supplied DM Sans wordmark, outlined so it stays identical on every device. */
@Composable
fun PallinoWordmark(
    modifier: Modifier = Modifier,
    color: Color = Brand.Brown,
    dotColor: Color = Brand.Beige,
) {
    Image(
        painter = painterResource(R.drawable.pallino_wordmark),
        contentDescription = null, // The adjacent logo names the combined button.
        colorFilter = ColorFilter.tint(color),
        modifier = modifier.height(32.dp).aspectRatio(2883f / 1021f).drawWithContent {
            drawContent()
            // Original 0.24em dot, centred over the dotless i in the outlined artwork.
            val radius = size.height * (120f / 1021f)
            drawCircle(dotColor, radius, Offset(size.width * (1640f / 2883f), radius))
        },
    )
}

/** Pill-shaped button: rounded row with a background, used for chips and nav items. */
@Composable
fun Pill(
    onClick: (() -> Unit)?,
    background: Color,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    radius: Dp = height / 2,
    startPad: Dp = 16.dp,
    endPad: Dp = 16.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Row(
        modifier
            .height(height)
            .clip(shape)
            .background(background, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = startPad, end = endPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

typealias NavTab = NavDestination

internal fun navigationIcon(destination: NavTab, selected: Boolean = false): ImageVector = when (destination) {
    NavTab.Focus -> if (selected) AppIcons.FocusChosen else AppIcons.Focus
    NavTab.Timeline -> AppIcons.Timeline
    NavTab.Tasks -> AppIcons.ListCheck
    NavTab.Notes -> AppIcons.NoteDoc
}

/**
 * One renderer for all primary destinations, in the user's chosen order and visibility: Material 3's short navigation
 * bar, docked along the bottom in the page's colour ([Ink.Surface]), the tab shown in a pill of [activeBg]. It is
 * [NavBarHeight] tall, so what sits above it (the +) keeps clear of it.
 */
@Composable
fun BottomNav(
    /** The tab shown, or null on a page that isn't one of them (Search). */
    selected: NavTab?,
    activeBg: Color,
    activeFg: Color,
    onSelect: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
    preferences: NavigationPreferences = NavigationPreferences(),
    /** Search, after the tabs: not one of them (it can't be moved or hidden), a page over the one it was opened from. */
    onSearch: (() -> Unit)? = null,
    /** Search is the page shown. */
    searching: Boolean = false,
) {
    // Phones: the tabs share the width, icon over label. Wider screens (tablets, foldables open): grouped in the
    // middle, icon beside label, as Material asks of the short bar.
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    // The Box hands the bar loose constraints: given a fixed width (the callers' fillMaxWidth), material3 1.4.0's
    // ShortNavigationBar measures every item as wide as the whole bar, and only the first is seen.
    Box(modifier) {
        ShortNavigationBar(
            containerColor = Ink.Surface,
            arrangement = if (wide) ShortNavigationBarArrangement.Centered else ShortNavigationBarArrangement.EqualWeight,
        ) {
            preferences.visible.forEach { tab ->
                val on = selected == tab
                ShortNavigationBarItem(
                    selected = on,
                    onClick = { if (!on) onSelect(tab) },
                    icon = { Icon(navigationIcon(tab, on), null, modifier = Modifier.size(24.dp)) },
                    label = { Text(tab.label, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1) },
                    iconPosition = if (wide) NavigationItemIconPosition.Start else NavigationItemIconPosition.Top,
                    colors = ShortNavigationBarItemDefaults.colors(
                        selectedIconColor = activeFg,
                        selectedTextColor = Ink.Text,
                        selectedIndicatorColor = activeBg,
                        unselectedIconColor = Ink.Muted,
                        unselectedTextColor = Ink.Muted,
                    ),
                )
            }
            if (onSearch != null) ShortNavigationBarItem(
                selected = searching,
                onClick = { if (!searching) onSearch() },
                icon = { Icon(AppIcons.Search, null, modifier = Modifier.size(24.dp)) },
                label = { Text("Search", fontSize = 12.sp, fontWeight = if (searching) FontWeight.Bold else FontWeight.Medium, maxLines = 1) },
                iconPosition = if (wide) NavigationItemIconPosition.Start else NavigationItemIconPosition.Top,
                colors = ShortNavigationBarItemDefaults.colors(
                    selectedIconColor = Ink.Text,
                    selectedTextColor = Ink.Text,
                    selectedIndicatorColor = Ink.NeutralContainer,
                    unselectedIconColor = Ink.Muted,
                    unselectedTextColor = Ink.Muted,
                ),
            )
        }
    }
}

/** The height of the navigation bar (Material 3's short bar), above the phone's own bar: the + goes above it. */
val NavBarHeight = 64.dp

/** The corners of [pageSheet]. */
val PageSheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

/**
 * The page under a header (the list of Tasks, Notes, Focus, Timeline; a task; Profile): the page's colour with
 * rounded top corners and a fine light edge along them, which fades going down, so that it stands out from the
 * header in the dark theme too.
 */
fun Modifier.pageSheet(): Modifier = this
    .clip(PageSheetShape)
    .background(Ink.Surface)
    .border(
        1.dp,
        Brush.verticalGradient(0f to Ink.Handle.copy(alpha = if (Appearance.dark) 0.55f else 0.35f), 0.06f to Color.Transparent),
        PageSheetShape,
    )

package me.pallino.ui.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.logic.pool.PoolStats
import me.pallino.logic.pool.SpaceShare
import me.pallino.ui.AppIcons
import me.pallino.ui.PallinoLogo
import me.pallino.ui.PallinoWordmark
import me.pallino.ui.appVersion
import me.pallino.ui.theme.Brand
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.container
import me.pallino.ui.theme.main
import me.pallino.ui.spaces.SpacesColour
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector

/** Where the user's page leads: what there is to set up, and which Pallino this is. */
enum class UserPlace(internal val label: String, internal val icon: ImageVector, internal val colour: Color) {
    Spaces("Spaces and people", AppIcons.Layers, SpacesColour),
    Profile("Profile and settings", AppIcons.Person, Color(0xFF6C7683)),
    Connections("Connections", AppIcons.Plug, Color(0xFF5F7B3C)),
    About("About", AppIcons.Info, Color(0xFF3B8A9C));

    internal val what: String
        @Composable get() = when (this) {
            Spaces -> "Who you share with"
            Profile -> "Account, backup, looks"
            Connections -> "API keys for other programs"
            About -> "Version ${appVersion()}"
        }
}

/** The user's page, which opens from their picture: the tasks in numbers, and what there is to set up. */
@Composable
internal fun PoolProfilePage(state: PoolUiState, onGo: (UserPlace) -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Ink.Surface).statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TopButton(AppIcons.Back, "Back to the tasks", onClose)
            PallinoLogo()
            PallinoWordmark(color = Ink.Wordmark, dotColor = Brand.Beige)
        }
        Numbers(state.stats)
        // one space says no more than the numbers do
        if (state.stats.spaces.size > 1) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { state.stats.spaces.forEach { Share(it) } }
        Column {
            UserPlace.entries.forEach { place ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onGo(place) }.heightIn(min = 64.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(Modifier.size(38.dp).background(place.colour, RoundedCornerShape(11.4.dp)), contentAlignment = Alignment.Center) {
                        Icon(place.icon, null, tint = Color.White, modifier = Modifier.size(23.5.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(place.label, color = Ink.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        Text(place.what, color = Ink.Muted, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Numbers(stats: PoolStats) = FlowRow(
    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2,
) {
    @Composable
    fun number(n: Int, what: String, ink: Color = Ink.Text) = Column(
        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Ink.Chip).padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {},
    ) {
        Text("$n", color = ink, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
        Text(what, color = Ink.Muted, fontSize = 14.sp)
    }
    number(stats.today, "today")
    number(stats.overdue, "overdue", if (stats.overdue > 0) Ink.Danger else Ink.Text)
    number(stats.toDo, "to do")
    number(stats.done, "done")
}

/** A space, and how much of its work is done, in its colour. */
@Composable
private fun Share(s: SpaceShare) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics(mergeDescendants = true) { contentDescription = "${s.space.name}, ${s.done} of ${s.all} done" },
    verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SpaceMark(s.space, 16.dp)
        Text(s.space.name, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("${s.done} of ${s.all} done", color = Ink.Muted, fontSize = 14.sp)
    }
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(s.space.container)) {
        if (s.done > 0) Box(Modifier.fillMaxWidth(s.done.toFloat() / s.all).height(8.dp).background(s.space.main, CircleShape))
    }
}

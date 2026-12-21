package me.pallino.ui.projects

import androidx.compose.ui.graphics.vector.ImageVector
import me.pallino.data.Project
import me.pallino.logic.projects.ProjectIconKeys
import me.pallino.ui.AppIcons

/** How a project's icon ([Project.icon], one of [ProjectIconKeys.all]) is drawn: a folder when it has none. */
object ProjectIcons {
    private val byKey: Map<String, ImageVector> = mapOf(
        "book" to AppIcons.Book, "school" to AppIcons.GraduationCap, "briefcase" to AppIcons.Briefcase,
        "code" to AppIcons.CodeBrackets, "lab" to AppIcons.TestTube, "idea" to AppIcons.Lightbulb, "chart" to AppIcons.Chart,
        "money" to AppIcons.Coin, "people" to AppIcons.Users, "calendar" to AppIcons.Cal, "home" to AppIcons.Home,
        "heart" to AppIcons.Heart, "fitness" to AppIcons.Dumbbell, "leaf" to AppIcons.Leaf, "music" to AppIcons.Music,
        "camera" to AppIcons.Camera, "palette" to AppIcons.Palette, "travel" to AppIcons.Plane, "shopping" to AppIcons.Cart,
        "gift" to AppIcons.Gift, "globe" to AppIcons.Globe, "rocket" to AppIcons.Rocket, "trophy" to AppIcons.Trophy,
        "star" to AppIcons.Star,
    )

    /** The icon of [key]; the folder for none, or for a key this version doesn't know (a backup from a later one). */
    fun of(key: String?): ImageVector = byKey[key.orEmpty()] ?: AppIcons.Folder

    /** [project]'s icon; the folder without a project too. */
    fun of(project: Project?): ImageVector = of(project?.icon)

    /** The icon to draw on a folder: the plain folder every project starts with would be one inside another. */
    fun onFolder(key: String?): ImageVector? = of(key).takeIf { it != AppIcons.Folder }

    /** Whether [key] has an icon of its own. */
    fun knows(key: String): Boolean = key in byKey
}

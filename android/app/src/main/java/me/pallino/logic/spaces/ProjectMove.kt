package me.pallino.logic.spaces

import me.pallino.data.Project
import me.pallino.data.SpaceId
import me.pallino.data.sameProjectName

/** What moving a space into another does to one of its projects: it becomes one with [joins], there by that name, or it just moves. */
data class ProjectMove(val project: Project, val joins: Project?)

/** What becomes of the projects of [from] if what is in it goes to [to]. */
fun projectMoves(projects: List<Project>, from: SpaceId, to: SpaceId): List<ProjectMove> =
    projects.filter { it.space == from }.map { p -> ProjectMove(p, projects.firstOrNull { it.space == to && sameProjectName(it.name, p.name) }) }

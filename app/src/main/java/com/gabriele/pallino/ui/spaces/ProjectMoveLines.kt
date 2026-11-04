package com.gabriele.pallino.ui.spaces

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.qualifiedProjectName
import com.gabriele.pallino.logic.spaces.ProjectMove

/** One line per project of [from] going to [to], each named with its space, before the user confirms. */
@Composable
fun ProjectMoveLines(moves: List<ProjectMove>, from: String, to: String) {
    moves.forEach { move ->
        val source = qualifiedProjectName(from, move.project.name)
        val line = if (move.joins != null) "$source joins ${qualifiedProjectName(to, move.joins.name)}" else "$source moves to ${qualifiedProjectName(to, move.project.name)}"
        Text(line, fontSize = 14.sp)
    }
}

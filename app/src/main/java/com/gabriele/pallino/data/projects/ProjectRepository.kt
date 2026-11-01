package com.gabriele.pallino.data.projects

import com.gabriele.pallino.data.Project
import kotlinx.coroutines.flow.Flow

/** The projects of every space. */
interface ProjectRepository {
    /** Every project, in list order; emits again after every change. */
    fun observeProjects(): Flow<List<Project>>
}

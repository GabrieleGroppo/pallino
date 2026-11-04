package com.gabriele.pallino.data.projects

import com.gabriele.pallino.data.Project

/** What [ProjectRepository.add] and [ProjectRepository.resolve] did. */
sealed interface AddProjectResult {
    /** The new project, or the one the space already had by that name. */
    data class Added(val project: Project) : AddProjectResult

    /** The space already has [MAX_PROJECTS] projects (or more, from an import, a restore or the account): none was made. */
    data object Full : AddProjectResult
}

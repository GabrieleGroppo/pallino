package com.gabriele.pallino.ui.projects

import com.gabriele.pallino.logic.projects.ProjectIconKeys
import com.gabriele.pallino.ui.AppIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectIconsTest {
    @Test fun everyKeyHasItsOwnIconAndAnUnknownOneIsTheFolder() {
        ProjectIconKeys.all.forEach { assertTrue(it, ProjectIcons.knows(it)) }
        assertEquals(ProjectIconKeys.all.size, ProjectIconKeys.all.map(ProjectIcons::of).toSet().size)
        ProjectIconKeys.all.forEach { assertNotEquals(it, AppIcons.Folder, ProjectIcons.of(it)) }
        assertEquals(AppIcons.Folder, ProjectIcons.of(""))
        assertEquals(AppIcons.Folder, ProjectIcons.of("from-a-later-version"))
        assertEquals(AppIcons.Folder, ProjectIcons.of(null as String?))
    }
}

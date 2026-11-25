package com.gabriele.pallino.data.settings.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.data.settings.CapturePreferences
import com.gabriele.pallino.data.settings.NotesPreferences
import com.gabriele.pallino.data.settings.SavedNoteFilters
import com.gabriele.pallino.data.settings.SearchPreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.settings.TasksPreferences
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.TaskFilters
import kotlinx.coroutines.flow.Flow

/** [SettingsRepository] on the [RoomStore]: the preferences are read and written with the rules of DataEditor. */
class RoomSettingsRepository(private val data: RoomStore) : SettingsRepository {
    override fun observeSearchPreferences(): Flow<SearchPreferences> =
        data.observe { SearchPreferences(recentSearches.toList(), navigation) }

    override suspend fun recordSearch(query: String) = data.edit { recordSearch(query) }

    override fun observeNotesPreferences(): Flow<NotesPreferences> = data.observe {
        NotesPreferences(
            space = if (spacesShared) sharedSpaceScope else notesSpace,
            filters = noteFilters, sharedNavigation = sharedSpaceNavigation, currentSpace = space,
            navigation = navigation, savedFilters = savedNoteFilters,
        )
    }

    override suspend fun showNotesOf(space: SpaceId?) = data.edit {
        if (spacesShared) selectSpaceScope(space) else {
            if (notesSpace != space) noteFilters = noteFilters.forOtherSpace(toAll = space == null)
            notesSpace = space
        }
    }

    override suspend fun setNoteFilters(filters: NoteFilters) = data.edit { noteFilters = filters }

    override suspend fun updateSavedNoteFilters(change: (SavedNoteFilters) -> SavedNoteFilters) =
        data.edit { savedNoteFilters = change(savedNoteFilters) }

    override fun observeTasksPreferences(): Flow<TasksPreferences> = data.observe {
        TasksPreferences(
            space = tasksSpace, filters = taskFilters, sharedNavigation = sharedSpaceNavigation, sideMenu = sideMenu,
            swipeRight = swipeRight, swipeLeft = swipeLeft, reminderLead = reminderLead,
            initials = initials, navigation = navigation,
        )
    }

    override suspend fun showTasksOf(space: SpaceId?) = data.edit {
        if (spacesShared) selectSpaceScope(space) else {
            if (tasksSpace != space) taskFilters = taskFilters.forOtherSpace(toAll = space == null)
            tasksSpace = space
        }
    }

    override suspend fun setTaskFilters(filters: TaskFilters) = data.edit { taskFilters = filters }

    override suspend fun showInOverviews(space: SpaceId?, project: String?) = data.edit { showInOverviews(space, project) }

    override fun observeCapturePreferences(): Flow<CapturePreferences> = data.observe {
        CapturePreferences(
            currentSpace = space, sharedNavigation = sharedSpaceNavigation, keyboardBar = showKeyboardBar,
            addTiles = showAddTiles, shortcutTiles = showShortcutTiles, quickToggles = quickToggleOrder, dayParts = dayParts,
            speechLanguage = speechLanguage, firstName = firstName,
            initials = initials, navigation = navigation,
        )
    }

    override suspend fun setCurrentSpace(space: SpaceId) = data.edit { this.space = space }



    private fun DataEditor.current() = AppSettings(
        extractionMode = extractionMode, localModel = localModel, cloudAiSteps = cloudAiSteps,
        firstName = firstName, lastName = lastName, theme = theme, lowColour = lowColour, materialYou = materialYou, noteFont = noteFont,
        swipeRight = swipeRight, swipeLeft = swipeLeft, reminderLead = reminderLead, summaryAt = summaryAt,
        eveningAt = eveningAt, speechLanguage = speechLanguage, keyboardBar = showKeyboardBar,
        addTiles = showAddTiles, shortcutTiles = showShortcutTiles, quickToggles = quickToggleOrder, dayParts = dayParts, sharedNavigation = sharedSpaceNavigation,
        syncSpaces = syncSpaces, sideMenu = sideMenu, autoBackup = autoBackup, spaceOpening = spaceOpening, navigation = navigation, currentSpace = space,
        legacyName = legacyName,
    )

    override fun observeSettings(): Flow<AppSettings> = data.observe { current() }

    override suspend fun getSettings(): AppSettings = data.get { current() }

    override suspend fun applyOpeningSpace(task: TaskId?) = data.edit { applyOpeningSpace(notificationTaskId = task) }

    override suspend fun alignOverviewsOnAdd() = data.edit {
        if (spacesShared && sharedSpaceScope == null) selectSpaceScope(space)
    }

    override suspend fun updateSettings(change: (AppSettings) -> AppSettings): Unit = data.edit {
        val before = current()
        val after = change(before)
        // each preference changed is set on its own, with what setting it does (the alarms, the shared space)
        if (after.extractionMode != before.extractionMode) extractionMode = after.extractionMode
        if (after.localModel != before.localModel) localModel = after.localModel
        if (after.cloudAiSteps != before.cloudAiSteps) cloudAiSteps = after.cloudAiSteps
        if (after.firstName != before.firstName) firstName = after.firstName
        if (after.lastName != before.lastName) lastName = after.lastName
        if (after.theme != before.theme) theme = after.theme
        if (after.lowColour != before.lowColour) lowColour = after.lowColour
        if (after.materialYou != before.materialYou) materialYou = after.materialYou
        if (after.noteFont != before.noteFont) noteFont = after.noteFont
        if (after.swipeRight != before.swipeRight) swipeRight = after.swipeRight
        if (after.swipeLeft != before.swipeLeft) swipeLeft = after.swipeLeft
        if (after.reminderLead != before.reminderLead) reminderLead = after.reminderLead
        if (after.summaryAt != before.summaryAt) summaryAt = after.summaryAt
        if (after.eveningAt != before.eveningAt) eveningAt = after.eveningAt
        if (after.speechLanguage != before.speechLanguage) speechLanguage = after.speechLanguage
        if (after.keyboardBar != before.keyboardBar) showKeyboardBar = after.keyboardBar
        if (after.addTiles != before.addTiles) showAddTiles = after.addTiles
        if (after.shortcutTiles != before.shortcutTiles) showShortcutTiles = after.shortcutTiles
        if (after.quickToggles != before.quickToggles) quickToggleOrder = after.quickToggles
        if (after.dayParts != before.dayParts) dayParts = after.dayParts
        if (after.sharedNavigation != before.sharedNavigation) sharedSpaceNavigation = after.sharedNavigation
        if (after.syncSpaces != before.syncSpaces) syncSpaces = after.syncSpaces
        if (after.sideMenu != before.sideMenu) sideMenu = after.sideMenu
        if (after.autoBackup != before.autoBackup) autoBackup = after.autoBackup
        if (after.spaceOpening != before.spaceOpening) spaceOpening = after.spaceOpening
        if (after.navigation != before.navigation) navigation = after.navigation
        after.currentSpace?.let { if (it != before.currentSpace) space = it }
    }
}

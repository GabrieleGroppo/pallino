package me.pallino.data.settings.local

import me.pallino.data.DataEditor
import me.pallino.data.local.RoomStore
import me.pallino.data.SpaceId
import me.pallino.data.TaskId
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.CapturePreferences
import me.pallino.data.settings.NotesLayout
import me.pallino.data.settings.NotesPreferences
import me.pallino.data.settings.SavedNoteFilters
import me.pallino.data.settings.SavedTaskFilters
import me.pallino.data.settings.SearchPreferences
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.settings.TaskGrouping
import me.pallino.data.settings.TasksPreferences
import me.pallino.logic.NoteFilters
import me.pallino.logic.TaskFilters
import kotlinx.coroutines.flow.Flow

/** [SettingsRepository] on the [RoomStore]: the preferences are read and written with the rules of DataEditor. */
class RoomSettingsRepository(private val data: RoomStore) : SettingsRepository {
    override fun observeSearchPreferences(): Flow<SearchPreferences> =
        data.observe { SearchPreferences(recentSearches.toList(), navigation) }

    override suspend fun recordSearch(query: String) = data.edit { recordSearch(query) }

    override fun observeNotesPreferences(): Flow<NotesPreferences> = data.observe {
        NotesPreferences(
            space = overviewSpace, filters = noteFilters, currentSpace = space,
            navigation = navigation, savedFilters = savedNoteFilters, spaceDots = spaceDots, layout = notesLayout,
        )
    }

    override suspend fun showSpace(space: SpaceId?, fromTimeline: Boolean) = data.edit { selectSpaceScope(space, fromTimeline) }

    override suspend fun setNoteFilters(filters: NoteFilters) = data.edit { noteFilters = filters }


    override suspend fun setNotesLayout(layout: NotesLayout) = data.edit { notesLayout = layout }

    override suspend fun updateSavedNoteFilters(change: (SavedNoteFilters) -> SavedNoteFilters) =
        data.edit { savedNoteFilters = change(savedNoteFilters) }

    override fun observeTasksPreferences(): Flow<TasksPreferences> = data.observe {
        TasksPreferences(
            space = overviewSpace, filters = taskFilters,
            swipeLeft = swipeLeft, reminderLead = reminderLead,
            initials = initials, navigation = navigation, spaceDots = spaceDots, timelineShowAll = timelineShowAll, grouping = taskGrouping,
            savedFilters = savedTaskFilters,
        )
    }

    override suspend fun setTaskFilters(filters: TaskFilters) = data.edit { taskFilters = filters }

    override suspend fun updateSavedTaskFilters(change: (SavedTaskFilters) -> SavedTaskFilters) =
        data.edit { savedTaskFilters = change(savedTaskFilters) }

    override suspend fun setTaskGrouping(grouping: TaskGrouping) = data.edit { taskGrouping = grouping }

    override suspend fun setTimelineShowAll(enabled: Boolean) = data.edit { timelineShowAll = enabled }

    override suspend fun showInOverviews(space: SpaceId?, project: String?, fromTimeline: Boolean) =
        data.edit { showInOverviews(space, project, fromTimeline) }

    override fun observeCapturePreferences(): Flow<CapturePreferences> = data.observe {
        CapturePreferences(
            currentSpace = space, keyboardBar = showKeyboardBar, keyboardOnAdd = keyboardOnAdd,
            addTiles = showAddTiles, shortcutTiles = showShortcutTiles, quickToggles = quickToggleOrder, dayParts = dayParts,
            speechLanguage = speechLanguage, firstName = firstName,
        )
    }

    override suspend fun setCurrentSpace(space: SpaceId) = data.edit { this.space = space }



    private fun DataEditor.current() = AppSettings(
        aiMode = aiMode, localModel = localModel, cloudAi = cloudAi,
        tidyOnSave = tidyOnSave, tidyAiWins = tidyAiWins,
        firstName = firstName, lastName = lastName, theme = theme, appTheme = appTheme, noteFont = noteFont,
        swipeLeft = swipeLeft, reminderLead = reminderLead, summaryAt = summaryAt,
        eveningAt = eveningAt, speechLanguage = speechLanguage, keyboardBar = showKeyboardBar,
        keyboardOnAdd = keyboardOnAdd, addTiles = showAddTiles, shortcutTiles = showShortcutTiles, quickToggles = quickToggleOrder, dayParts = dayParts,
        autoBackup = autoBackup, timelineCalendars = timelineCalendars, othersTasks = othersTasks, spaceDots = spaceDots, navigation = navigation, homeSections = homeSections, homeShortcuts = homeShortcuts, pullForPath = pullForPath, currentSpace = space,
        legacyName = legacyName,
    )

    override fun observeSettings(): Flow<AppSettings> = data.observe { current() }

    override suspend fun getSettings(): AppSettings = data.get { current() }

    override suspend fun openSpaceOf(task: TaskId) = data.edit { openSpaceOf(task) }

    override suspend fun updateSettings(change: (AppSettings) -> AppSettings): Unit = data.edit {
        val before = current()
        val after = change(before)
        // each preference changed is set on its own, with what setting it does (the alarms)
        if (after.aiMode != before.aiMode) aiMode = after.aiMode
        if (after.localModel != before.localModel) localModel = after.localModel
        if (after.cloudAi != before.cloudAi) cloudAi = after.cloudAi
        if (after.tidyOnSave != before.tidyOnSave) tidyOnSave = after.tidyOnSave
        if (after.tidyAiWins != before.tidyAiWins) tidyAiWins = after.tidyAiWins
        if (after.firstName != before.firstName) firstName = after.firstName
        if (after.lastName != before.lastName) lastName = after.lastName
        if (after.theme != before.theme) theme = after.theme
        if (after.appTheme != before.appTheme) appTheme = after.appTheme
        if (after.noteFont != before.noteFont) noteFont = after.noteFont
        if (after.swipeLeft != before.swipeLeft) swipeLeft = after.swipeLeft
        if (after.reminderLead != before.reminderLead) reminderLead = after.reminderLead
        if (after.summaryAt != before.summaryAt) summaryAt = after.summaryAt
        if (after.eveningAt != before.eveningAt) eveningAt = after.eveningAt
        if (after.speechLanguage != before.speechLanguage) speechLanguage = after.speechLanguage
        if (after.keyboardBar != before.keyboardBar) showKeyboardBar = after.keyboardBar
        if (after.keyboardOnAdd != before.keyboardOnAdd) keyboardOnAdd = after.keyboardOnAdd
        if (after.addTiles != before.addTiles) showAddTiles = after.addTiles
        if (after.shortcutTiles != before.shortcutTiles) showShortcutTiles = after.shortcutTiles
        if (after.quickToggles != before.quickToggles) quickToggleOrder = after.quickToggles
        if (after.dayParts != before.dayParts) dayParts = after.dayParts
        if (after.autoBackup != before.autoBackup) autoBackup = after.autoBackup
        if (after.timelineCalendars != before.timelineCalendars) timelineCalendars = after.timelineCalendars
        if (after.othersTasks != before.othersTasks) othersTasks = after.othersTasks
        if (after.spaceDots != before.spaceDots) spaceDots = after.spaceDots
        if (after.navigation != before.navigation) navigation = after.navigation
        if (after.homeSections != before.homeSections) homeSections = after.homeSections
        if (after.homeShortcuts != before.homeShortcuts) homeShortcuts = after.homeShortcuts
        if (after.pullForPath != before.pullForPath) pullForPath = after.pullForPath
        after.currentSpace?.let { if (it != before.currentSpace) space = it }
    }
}

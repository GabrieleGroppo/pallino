# Changelog

What each version of Pallino brings, newest first. The format follows [Keep a Changelog](https://keepachangelog.com),
and the numbers follow [Semantic Versioning](https://semver.org): `.claude/skills/semver/references/android.md`, in the repository's
root, says what counts as breaking for this app. Pallino Cloud and the web app have their own: `cloud/CHANGELOG.md` and
`web/CHANGELOG.md`.

Every feature branch adds its lines under `[Unreleased]` before it merges into `dev`. `scripts/release.sh start`
turns `[Unreleased]` into the new version, and the GitHub Release of that version shows its section. The sections are:

- **Breaking**: something users rely on is removed, means something else, or stops working with an earlier version
  (data, files, sync, Add syntax). MAJOR, or MINOR while the version is 0.x.
- **Added**: something new. MINOR.
- **Changed**: something that works differently but still works. MINOR.
- **Fixed**: bugs, and the same thing done faster or lighter. PATCH.
- **Security**: a vulnerability closed, in the app or in a dependency. PATCH.

Tests, docs, refactors and CI get no line.

## [Unreleased]

## [0.33.0] - 2026-12-26

### Added

- Rambler, the page to speak your tasks: they come as cards while you speak, each with its day, deadline, priority, person, reminders,
  space and project. What you say after corrects what you said before ("Friday, no, Monday"), and closing it by mistake can be undone.
- The AI understands which space and project each spoken task is for, also when you don't name them, and a tap on the card
  corrects the space. For this, with the AI in the cloud, the names of your spaces, projects and people go to the service you
  chose, with what you say.
- A tap on a spoken task opens it, to change before you add it: its words, description, date, priority, project and all the rest.
  What you change stays as you go on speaking.
- *Forgot password?*, where you sign in to Pallino Cloud, sends you an email with a link to choose a new one. It needs a
  server that sends emails: one that doesn't says so.
- On first use, Pallino shows how to write a task, find it in Timeline, pull down for Focus, swipe to Notes and choose
  a space. Skip at any time or try again from Profile → Quick tour. The practice tasks stay out of your lists and the cloud.

### Changed

- Rambler opens from the +: its sheet has the button for it until something is written. The line at the bottom is longer, up
  to the edge.
- What is said goes to the space chosen on that sheet, if one is.
- The dots of the voice move more smoothly, and the button to speak has a simpler icon.
- The screen stays on while you speak your tasks.

## [0.32.0] - 2026-12-25

### Breaking

- The AI on the phone is gone, with its models (Gemma and Qwen): it was slow, and took most of the app's size, now about 5
  MB instead of 56. If you used *Local*, AI is now off: *Find tasks* reads your notes with the rules, and nothing goes to
  the cloud unless you choose it in Profile. The models downloaded are deleted, up to 3.2 GB. Dictation stays as it was,
  and the text of photos is still read on the phone.

### Added

- The top of a note moves it to another space or project. Its linked tasks go with it to the new space, and Undo brings
  everything back.

### Changed

- Writing in a long note is quicker: a key no longer reads the styles of all its lines again.
- With a keyboard attached, Tab and Shift Tab in a note move its lines in and out.
- Undo in a note goes past the steps that changed nothing.
- With nothing to do, Tasks shows Pallino in an empty desert. The examples to tap are gone.
- Notes are cards in two columns, each with the start of its text, its project and the day it was written. The page is
  called Notes, and the projects over it have the colour of their space. Your picture is over the tasks only.
- A note is in one project, as a task is. One that was in more stays in the first.
- The database goes from version 17 to 18 (the text a note waiting to be sent was changed from), migrated automatically as
  the app starts. The backup format is unchanged.

### Fixed

- A change made to a note on the web or on another phone shows in its page also while it is open to be written, with the
  cursor where it was, and what you write next goes on from it. It was lost at the next save.
- A note changed here and on another device before either was sent keeps what both wrote. The later text took the place of
  the other, which could be missing from *History* too.

## [0.31.0] - 2026-12-24

### Breaking

- Notes are simpler, as CommonMark with to-do boxes. Tables, formulas, Mermaid diagrams, callouts, underline, highlight
  and strikethrough are no longer drawn: what is written stays in the note as it is, and the web still draws it. `_x_` is
  italic, as everywhere else, where it was underline.
- Gone from a note's menu: Merge, Rename, Add to Home and the export of a single note as `.pallino`. The export of every
  note and of the backups stays where it was.
- The archive and the templates of the notes are gone for now, with their pages, Archive and Save as template. The notes
  archived and the templates saved stay as they are, on the phone, in the backups and on Pallino Cloud: they are not among
  the other notes, but looking for their words finds them, and one archived can be taken out from its menu.
- A note has no more Edit and Preview. The lock prevents typing while keeping the same layout and scroll position.
- Make task links tasks to the note and leaves the selected lines intact. Existing task blocks still work.
  Copying a block now pastes a plain checklist item.
- The page to add a task or a note is gone, and with it the dots of the spaces, the quick toggles and the AI that tidied
  tasks as they were saved. A draft left there is now a note.
- The Pomodoro is gone, with its page, its notifications and the lengths of its focus and break. Tasks and notes stay as
  they are.
- In the line at the bottom of the tasks `#` calls up a project, and makes it if it isn't there: `#thesis` where it was
  `&thesis`, which still works. It is only for projects: tags are no longer shown nor written. Projects, tags and notes
  saved stay as they are.
- The app opens on one list with every task, in place of Home, Tasks and Search, and the bottom bar is gone, with the path
  at the top of the other pages.

### Added

- The + on the page of the tasks opens a sheet over the keyboard to write one, with chips for all it can have: date, time,
  priority, project, person, reminder, deadline, duration and repeat. A tap opens a small menu on the chip, with the
  keyboard still up, so no sign has to be known; a chip then says what is chosen. The arrow adds the task and the sheet
  stays for another. The New task shortcut and widget open it too.
- Speak your tasks, with the dots beside the line of the tasks and of Timeline: say all you have to do in one go, and the AI chosen in Profile
  finds each task with its day, time, priority, project and person. You see them before they are added, leave out the
  wrong ones or say more. With AI off, or when it can't be reached, they are read by the rules, one to a sentence.
- What is written on the line at the bottom is looked for, and its + opens that sheet with the words in it. Enter, a lens on
  the keyboard, makes no task: it puts the keyboard away and leaves what was found.
- The + on the page of the notes opens a new one on the whole screen to write in. Left empty, it is not kept.
- What is written on the line at the bottom is looked for among tasks and notes: a button goes to the ones on the other page.
- One line at the bottom finds the tasks there are already, opens a project or a space, and starts a new task. While you
  write it says what the task will be and where it goes, and proposes the projects or people a "#" or "@" may be.
- The list of tasks is divided by day, project, priority or person, as you choose, and stays so. By project, the ones with
  most to do come first, and a tap on the name of one shows only its tasks.
- Filters, at the right of the chips over the tasks and the notes, opens from the bottom: tasks by when they are, priority,
  status and person, notes by what is to do in them. Keep the ones you use often under a name: they are at the top of the
  same sheet, where holding one renames or deletes it. The filters you had kept for the notes are there.
- The spaces are behind the round button beside the line: hold it, slide to one and let go, or tap it twice to be back in
  all of them. The list then has only the tasks of that space.
- Timeline is at the left of the tasks, with a swipe to the right, over the same line. The space or project you choose
  counts in both: in Timeline the other timed tasks stay faint.
- Timeline and Focus have the rows of the list: the box in the shape of its space, on the line of the day in Timeline, the
  project after its `#`, and the hours as the phone shows them.
- Your notes are at the right of the tasks, with a swipe to the left, the last written first. There the line at the bottom
  looks for words in all their text, with the same space and project as the tasks.
- Tasks, Timeline and Notes each have their icon at the top, and while you swipe the three of them show for a moment over
  the line, with the one you are on.
- The notes can be narrowed to a project, from the top of their page.
- A note can be in more than one project: tap them at its top.
- Order the lists, in a note's menu, has each of its lists to be dragged in order, ticked, and cleared of its ticks.
- Your initials open your tasks in numbers, how much is done in each space, and the way to spaces, people, Profile,
  Connections and About, with the version.
- Pull the list down for long to be in Focus: only what is urgent, late or for today, until you close it.
- A list pasted on the line is a task for each of its lines.
- Dates can be written with the month's name, before or after the day: `5 gennaio`, `January 5th`; hours as `at 18`.
- A task opens over the list as the line it could be written in, to change by writing, with its day, person and
  priority a tap away. Its space is in Details. Open note takes you to its linked note.
- The number at the top of a note counts open tasks. Tap it to see all linked tasks, add one, tick it, edit it or unlink it.
- Pictures in a note can be made narrower, as on the web: tap one while you write and drag a handle on its side, or use
  the bar that takes the place of the formatting one, with its width, its caption, the whole screen and Delete (with
  Undo). The width is the same on the web and in print.
- With a keyboard attached, `/` in a note opens the blocks: headings, lists, to-do, quote, code, line, a picture, today's
  date. Write some of the name to find one.
- Numbered lists keep their numbers in order as items are added, moved and taken away.

### Changed

- Every page has the same look: its name at the top over a plain page, the same round buttons, and each space by its shape
  and colour, also in a task's details, its editor, Profile and settings and the page of a space.
- Tasks from every space are in one list by time, each with its box in the shape and colour of its space.
- A swipe to the left on a task no longer snoozes it, unless you had chosen what it does: it goes to the notes. Swipe left
  in Profile turns it on again.
- With the keyboard open a swipe no longer changes page.
- Anytime starts collapsed in Timeline so scheduled tasks stay visible. Tap the heading to show or hide unscheduled tasks.
- Spaces and people has more room for the list. The shortcut to the task search bar is gone from this settings page.
- Spaces and projects are shown by their icon alone, without the drawing of a folder around it. In Spaces a tap opens the
  page of the space, with its people, its colour and its prompt.
- Each space has a distinct colour, including spaces from backups and shared accounts. Colours in use are disabled.
  Magenta has a twelve-tooth wheel inspired by Rotaract. Teal has the rounded pentagon.
- The app stays open after a task is written from the New task shortcut or widget.
- The bar over the keyboard has what a note can be written with: headings, lists, bold, italic, code, link, picture, the
  text from a photo, and the rest under its last button.
- API keys are in Connections, out of Profile.
- The hours in a task's details and editor are as the phone shows them.

## [0.30.0] - 2026-12-21

### Breaking

- Bookmarks and the old list type are gone: Add writes tasks and notes, Notes has no Bookmarks tab, and Pallino no longer appears when sharing a link. Existing bookmarks and lists become notes with their text unchanged, also from older backups and files.
- Notes can't be pinned any more: the pin, its filter and the pinned notes at the top are gone. A filter kept for pinned
  notes only goes too. Which notes were pinned stays saved and synced, for the web and for earlier versions.
- Known locations are gone from Profile: Add no longer suggests them after `at`, nor finds one of several words
  ("at main library") or an Italian one ("a casa") in what you write. `at library` still sets a task's place, longer
  ones go in its Location, and tasks keep the place they have. The names saved stay in the backups.
- The theme Fireworks is gone: who had it finds Pallino, with the grey headers and the neutral cards of the other themes.

### Added

- Home (`~`) shows what you choose of the tasks and notes of every space: what is overdue, today's tasks, the ones coming
  up, the notes written last and the ones with items still to tick. Focus's ranking and Pallino with the review of today
  can be added too. Drag them to put them in order; each list has three at most, and its title opens all of it in Tasks
  or Notes, already filtered.
- Shortcuts on Home: the notes, spaces and projects you open often, as icons a tap away. Choose them from Home, or a note
  from its menu (Add to Home). They are kept on this phone and in its backups.
- Spaces (`~/spaces`) lists every space; drag one by its handle to change their order.
- Tasks has a view of what is overdue, one tap away.
- AI in the cloud can run on Mistral too, with your own key, as well as on Google: pick the service in Profile → AI. Each
  keeps its key, and only the one picked is used. Mistral's API needs a paid plan or credit there.

### Changed

- Pallino is browsed as folders, as on the web's desktop. A wide path bar (`~ / tasks / University / Thesis`), in the
  colour of the space it is in, replaces the side menu and the titles: tap a folder to open it, or the bar to go to one
  by its name. Pallino's own places, `~/profile` and `~/about` among them, are apart from your folders there, and Tasks
  and Notes each show their own. When the path is too long, its first folders are their icons alone.
- The bar at the bottom has the places you pin, up to five: Home, Timeline, Tasks and Notes to start with, and Focus,
  Spaces and Profile to choose from (Profile → Navigation bar). Home takes the place of Focus, and Pallino opens on it;
  the order chosen for the other tabs stays.
- Search is one of the places of the path, `~/search`, no longer a button on every page. Its field is the path bar with
  `>` in place of `~`, and it lists the notes one per row, as Home and Notes do.
- Notes shows its folders first, with the notes written last under them, or all of them together. In Tasks the folders
  are a low row over the tasks.
- Add is the + at the bottom right.
- The folder of what has no project is called Loose, as on the web.
- Focus and Timeline show every space, whatever Tasks and Notes show: the Timeline eye and the space dots are gone from
  both. The Pomodoro opens from `~/pomodoro`, no longer from the top of Focus.
- A task in Focus takes two lines: its title, and icons for its space, its priority and the day that counts most. All of
  why it ranks there is on its page.
- A pull down at the top of a page opens the path instead of Search, with no keyboard until its field is tapped. It can
  still be turned off in Profile → Navigation.
- A tap on the tab shown goes back to the top of the page and, in Tasks and Notes, from there out of the space or project.
- Timeline has no Today button at the top: tap today, circled in the week, to go back to it, or Timeline again from
  another week or month.
- The spaces are on Spaces (`~/spaces`), no longer in Profile too: their order, their settings (the gear) and New space.
- Tidy now uses the same rules as the optional Kotlin engine on the web to compare the AI answer with what you wrote and rebuild the editable preview in Add.

### Fixed

- Reminders keep their order when the clocks move forward. When an hour repeats, a reminder for that hour rings once.
- Habit totals and streaks stay at the maximum supported count instead of rolling over to a negative number.
- Add keeps the year in dates such as `31/12/2028`, including deadlines and dates picked from the calendar.
  An extra deadline stays in the title.
- Add leaves invalid times and reminders such as `13pm` and `;18:75` in the title. A word after `in` is no longer taken
  for a place, so “Hand in homework” and “Scrivere in inglese” keep all their words.

## [0.29.0] - 2026-12-17

### Added

- Project icons now sync through Pallino Cloud, including changes and removals in shared spaces. On older servers
  your icons stay on the device.

## [0.28.0] - 2026-12-15

### Added

- A Dracula theme in Profile: Dracula's dark greys and purple, Alucard's cream in light, and titles in JetBrains Mono.
  The themes row scrolls sideways when they don't all fit.

## [0.27.0] - 2026-12-14

### Added

- The eye on Timeline shows the day across all spaces and remembers your choice across tabs and app restarts.
  Tap it again to return to the menu selection.

### Changed

- Tasks, Notes, Focus and Timeline leave more room for content by keeping page names in the bottom bar.
- Timeline follows the selected project or Inbox. Other timed tasks stay faint unless they conflict with the selection
  or a calendar event. The bar no longer repeats the date shown in the calendar.
- Focus follows the project or Inbox picked in the menu, including Review today and Pallino's mood. The bar shows
  the selection without the “Ranked by importance” subtitle.
- Notes and Bookmarks have separate chips with the same icons as Add. Each keeps its own filters.
- Note cards fit their contents and keep the same spacing after the last pinned note in both list and grid views.
  Pins replace section headings. The creation date appears beside the tags when available.

### Fixed

- On launch, Pallino stays on screen until the first tab is ready, so an empty All spaces no longer flashes up.

## [0.26.0] - 2026-12-14

### Breaking

- Size is gone from Profile, and Small with it: the top of the screens is one, a little more compact than Standard
  was. Who had Small finds this one, with the big titles back.

### Changed

- At the top of Tasks, Notes, Focus and Timeline the bar always says where you are, the space and the project, and
  the big title under it the page: Focus, Timeline, Tasks, Notes, or Bookmarks on their tab. No counts there any
  more ("7 open", "12 notes", "5 to do, 1 done"): Timeline's bar says the day shown instead.
- Pallino on Focus is out of its square and of the card: beside it one line says why it feels as it does ("A deadline
  is close"), without the task's name, which is first in the list under it, and Review today under that.

## [0.25.1] - 2026-12-14

### Fixed

- On Add, "@" names a person only with nothing before it: "email a@b.com about invoice" keeps the address whole in
  its title, where it was "Email a .com about invoice" for someone called B.
- On Add, "next monday" is the Monday after today, a week on when today is Monday, and leaves no "next" in the title;
  "lunedì prossimo" and "il prossimo lunedì" too, and "settimana prossima" is next week as "prossima settimana" is.
- On Add, a day that doesn't exist, "31/02" or "32/13", stays in the title, as an hour that doesn't exist does,
  instead of making the task today's; "29/02" is the next one there is.

## [0.25.0] - 2026-12-14

### Breaking

- Labs: the space schedules are gone, and with them the space Pallino learned to open at an hour. The app opens on
  the space last shown; a task's notification still opens its space.
- High colour is gone, and Colour with it: extra high colour is a theme of its own, Fireworks. Who had Pallino in extra
  high colour finds Fireworks chosen; who had high colour, the grey headers.
- AI is one choice in Profile, Off, Local or Cloud, for Extract, Tidy and the text of photos alike, in place of the
  extraction mode and a cloud switch for each step. Who had a step in the cloud finds Cloud; who used AI on the phone,
  Local; the others, Off. With AI off, Tidy isn't on Add and photos are read on the phone.

### Added

- Themes, in Profile → Appearance, each shown as a small page of itself: Pallino (paper and cocoa, serif titles and
  Inter), Typewriter (paper and ink, all in iA Writer Quattro) and Material You (the wallpaper's colours, from
  Android 12). A theme sets the app's colours and typefaces, in light and dark alike; spaces keep their colours.
  Fireworks is Pallino with every space's colour let loose: headers in it, notes, their cards and an open note on its tint.
- Projects have an icon, in place of the folder wherever a project shows (the side menu, the rows of tasks and notes,
  Add, the editors, a task's page): a new project gets the one its name suggests, in English or Italian ("Exams",
  "Tesi" a graduation cap, "Viaggio" a plane), and in the space's settings a tap on a project changes it, or takes it
  away, among 24. It stays on the phone and in backups; Pallino Cloud keeps only the name, as before.
- Tasks in notes, as blocks: a task can be a block of a note, on a line of its own and never in a list, drawn as the
  task itself: its round box ticks it, its title, day, deadline, priority and person are the task's as they are now,
  and a tap shows it on the note, in a panel coming down from the top as a list's does, with Edit, Open and Take off
  the note (the task staying). In a note being written, the bar has Tasks, a button of its own: New task (Add, in
  the note's space and project: the task saved is the note's, a block where the cursor was), Attach task (a task
  there is already, searched among the open ones, goes where the cursor is) and Make task (the lines selected,
  or the cursor's, become tasks read as Add reads one, "call Marco friday" due friday, in the note's space and project,
  with its tags; a list they were in goes on around them). The same task can be in several notes, copied and pasted in
  Pallino too, and is ticked or renamed in all of them; deleted, its blocks are plain to-dos again. Backspace takes a
  block away, the task staying, and the cursor never stops on one: writing goes on the line under it. In the text a
  block is "[[ts:<id>|Title]]", the title kept for where the task isn't; copied to another app, shared or exported as
  Markdown or .pallino, it is the to-do it stands for, "- [ ] Title".

### Changed

- Notes show one note per row unless the grid is chosen (⋯ → Show as grid), and a row has no icon in front of it.
- Notes has two tabs, Notes (notes and lists) and Bookmarks, in place of the All, Notes and Bookmarks chips; it opens on
  Notes. Each tab has filters of its own, kept as it was left when the other is shown: its own tags, its saved filters
  (those saved before are in Notes), and no checklists to filter bookmarks by. The project chosen in the menu stays
  across them. In Small the tabs take less room.
- The saved filters are at the top of the sheet of filters, as its other choices, instead of chips under the header:
  the header has only the title and the tabs, and says under the title what is filtered ("7 notes · Pinned", or the
  saved filter's name).
- Material You is one of the themes instead of a switch: who had it on finds it chosen. Light or dark is a choice of
  its own, for every theme.
- Notes are in the theme's typeface ("Theme's", the new default) unless another is chosen for them; one chosen before stays.
- The database goes from version 15 to 16 (a project's icon), migrated automatically as the app starts. Backups keep
  the icon in a field of their own, which earlier versions leave aside.
- With all spaces shown, Tasks and Notes are titled "All spaces", as in the menu and as a space is titled with its name, instead of "All tasks" and "All notes".
- A new look: warm colours from Pallino's beige and brown (paper in the light theme, cocoa in the dark one) in place of the cold grey, in dialogs, menus and switches too.
- The big titles of Focus, Timeline, Tasks, Notes and the welcome screen are in a serif, and the app's text is in Inter.
- The tabs at the bottom are Material 3's short navigation bar: lower, on the page's colour, with the tab shown in a pill that changes colour as you move; the + has a soft gradient and a shadow in its colour.
- Chips, note cards and the pages under the headers have softer corners and a fine edge, so they stand out in the dark theme too.
- Pallino has a new icon, Pop: its thoughts jump around its head on three arcs, it looks up at the white dot with
  bigger, shining eyes and pink cheeks, on a night with a soft light. It is the launcher icon (themed icons too), the
  logo in the app, the New task widget and the notifications' icon.
- Pallino itself looks as in the new icon wherever it shows up: in Focus with its moods, in the celebrations, while
  AI works and on the welcome screen.
- A note written on Add starts with its title: the text opens on a heading ("# "), which alone is still nothing written.
- A note read (locked) has more room: its lines a little more apart, a list's items too, and more where the text has an
  empty line between two parts.

### Fixed

- The button of a list in a note being written no longer hides the words of a long first item: it goes on the line
  above the list, or on the first of the list with room for it.
- A task's page says its date once: "Fri 18 Dec", not "Fri 18 Dec · Fri 18 Dec".
- In a note being written, boxes, code blocks, tables and formulas don't blink at each key any more.
- Back from a task opened in a note, and then from the note, leads out to the notes again. A note opened from its
  task's page left the two pages going back to each other, and the note could no longer be left.

## [0.24.0] - 2026-12-13

### Added

- Tidy: on Add, where AI is ready (the model picked is on the phone, or a Google AI Studio key for Tidy in
  the cloud), the bar of a task has Tidy. The AI gets what is written and what Add read in it, and gives the task
  its title as an action ("devo ritirare il pane domani alle 7" becomes "Ritira il pane"), with its own reading of the
  day, time, deadline, priority and place. Pallino thinks while it works, then the AI's reading becomes the task on
  Add: the field says it in Add's words ("Ritira il pane domani alle 7", "Compra il regalo by mon"), so its chips
  and the bar's shortcuts show it and change it as any task, and Undo is a step back. The toast and Tidy on the
  bar, lit, say As written, which puts the task back as it was written. The task gets one reading whole, never half of
  each ("per lunedì" is a day for the rules and may be a deadline for the AI).
- Profile → Tidy → Tidy as tasks are saved: every task written or dictated on Add is tidied once it is saved,
  with Undo on the toast; where the AI and the rules disagree, it gets the reading picked there (Rules, as before, or
  AI).
- Tidy knows your spaces: their prompts and their projects. It puts a task in the project it is about, and in
  another space when it clearly belongs there ("rivedere il capitolo 2 della tesi" written in Personal goes to
  University, in Tesi): Add itself goes to that space, with the project on its tile, and As written takes it back
  where it was written; the toast of a task tidied as it is saved says which space it went to. With Tidy in the
  cloud, the names, prompts and projects of the spaces go to Google AI Studio with the task.
- A tidied task's page shows what was written, in Written as.
- The side menu opens as it was left: a space folded away with its arrow stays folded the next time the app opens
  (kept on the phone, not in backups nor in Pallino Cloud).

## [0.23.0] - 2026-12-11

### Breaking

- Lists are a note's now. Add has no List mode any more, nor its Style toggle, and Notes has no Lists filter (one saved
  with it shows every note): a list is written in a note, where it has its button and panel (Live), and Checked to the
  bottom makes it a shopping list. A list made before opens as a note and is saved as one, its title a heading over its
  items that its name then follows; a list left unsaved on Add comes back as a note the same way.

### Added

- A list's panel has Checked to the bottom: from then on, a to-do ticked in that list goes to the bottom by itself (with
  the items under it), as in a shopping list, wherever it is ticked; its button shows an arrow. The list keeps it in a
  comment on the line above it (`<!-- pallino: done-last -->`), out of sight in Live (but on the cursor's line), the
  preview, other apps and older versions.

- A list in a note has a button beside it while the note is written: for to-dos it says how many are ticked ("2/5").
  A tap opens the list in a panel from the top, where its items are ticked, moved by their handle with the items under
  them, and all unticked at once with Uncheck all.
- Several notes selected in Notes can be pinned at once (or unpinned, when they all are), with Undo.

### Changed

- A note's page keeps only the lock and ⋯ at the top: Pin and Archive are the first items of its ⋯ menu.

## [0.22.0] - 2026-12-02

### Added

- A note is drawn as it is written (Live): headings, styles, links, bullets, quotes, rules and to-dos with a box to
  tick, their Markdown marks shown, faint, only on the line with the cursor. Each note can be written in Live or as
  plain Markdown, picked from its menu, and kept that way on the phone.
- In Live, code, Mermaid diagrams, formulas and tables are drawn whole, and a tap opens one in an editor that comes
  down from the top: there a table's rows and columns are added, taken away and lined up, and code and formulas are
  written with a keyboard that corrects nothing, a formula drawn as it is typed. Typing `$$` opens it for a new
  formula: alone on its line it is a formula of its own lines, otherwise one in the line. Closed with nothing written,
  the two dollars stay as they are; Delete takes them away.
- Code blocks have a Copy button, in Live and in Preview.
- A list can be numbered (1. 2. 3., and again from 1 under an item), besides ticks and dots: its style is picked from
  the bar on Add and from a menu on its page. Pallino on the web and older versions show it with dots until they have
  it too; its items stay as they are.

### Changed

- A note opens drawn and ready to be written in, instead of in Preview with Edit at the bottom: a lock at the top of
  its page leaves it only to read (Preview, where its to-dos can still be ticked), and the Edit and Preview buttons
  are gone. Lists and bookmarks open locked, as before.
- Pallino is under the GNU Affero General Public License v3.0 or later, instead of the GPL v3: whoever offers it as
  a service over a network has to publish their changes too. A section 7 permission lets the `play` build use
  Firebase, ML Kit and Google Play services, and the name and logo stay Pallino's own.
- A task on Add has one bar with its Project and shortcuts (date, priority, #tag…), as a note's page has: it stays at
  the bottom and goes up and down with the keyboard, instead of giving way to tiles under the text. A shortcut opens
  its choices right above the bar, with no sheet and without the keyboard going down, and another shortcut switches
  them; Remove takes away what is written. While you write, Reminder, Duration, Person, Place and Tags start their `;`,
  `~`, `@`, `at` or `#` in the task, and the choices follow what you type after it, as when you type it yourself. The
  calendar and the clock wait for the keyboard to be down. Notes, lists and bookmarks have theirs the same way, so
  Add has no tiles under the text any more: a note the formatting bar of its page with its tags, date and templates, a
  list its style and indent with its tags and date, a bookmark its tags and date.
- What Add reads in a task is coloured as you type it, as in the guide of Pallino on the web (a day blue, a priority
  red, a #tag purple…), so a task no longer has Preview; its text is a little smaller.
- Profile no longer has Quick toggles and Quick toggle order, for now: what they were set to stays as it was.
- The space on Add, and on the sheet that saves a shared link, opens a menu of the spaces to pick from, each with its
  colour, instead of going on to the next one at each tap.
- The send button of Add is next to the bar, on its level, always in reach.
- A note's bar is the same on Add and on its page: To-do is in the Lists menu with bulleted and numbered lists (Enter
  goes on with a new to-do), Indent and Outdent are on the bar, the tags and the date are in More and the templates at
  its end, and on the page too they open their choices right above the bar. A list's page has Add's bar for its style,
  indent, tags and date, at the bottom instead of the row at the top.

## [0.21.0] - 2026-11-30

### Changed

- The app opens on the first tab of the bar, from the left, after it was closed (Focus, unless the tabs were moved in
  Profile → Navigation bar), and Back ends there before leaving the app. It opened on Tasks whatever the order.

### Fixed

- A pull down could open Search when it wasn't meant to: Profile → Navigation → Pull down for Search turns the gesture
  off, and Search stays its button at the top. It is on as before until you turn it off.
- Selecting words in a note was hard: as the finger held and dragged them, the page moved under it, so the selection
  ran ahead of the finger and its first handle went out of sight, leaving one. Now the page stays still while words
  are selected or the cursor is moved with a tap or its handle, and both handles stay where the finger left them; the
  line goes up as you write, as before.

## [0.20.0] - 2026-11-30

### Changed

- Notes have no title over their text: a note or a bookmark is its text, on its page, on Add, in its card and in its
  row, where a first `# heading` leads, as big as the titles were. What was the title is the note's name: taken from
  the text when the note is made, as the title was, it follows the text; Rename in the note's ⋯ menu gives it another,
  and left empty it follows the text again. The name is the file's when a note is saved, and how Search, tasks, Merge
  and templates (`@name`) call it. A list keeps its title over its items, as they alone don't say what it is.
- Add writes a note with the note's editor: the text alone, with the formatting bar over the keyboard as on a note's
  page, Undo and Redo, a picture and the text of a photo, and the project first. A task is written in the same
  editor, whose bar has the task's shortcuts instead (Date, Priority, Reminder, Deadline, Duration, Tags, Person, Place,
  Repeat, lit when written, each opening its sheet), the project, Undo and Redo; a list's has its ticks or dots, the
  indent and the project.
- Back shows where it goes, as Android asks of apps made for Android 16: from the first page Pallino shrinks over the
  home screen while the finger moves, and the side menu follows the finger as it closes.

## [0.19.0] - 2026-11-30

### Added

- The web's formatting bar is over the keyboard while a note is written, with Preview at its end: headings, to-do,
  lists and their indent, bold, italic, highlight, underline, strikethrough, code, link, table, picture, text from a
  photo, quote, callout, code block, formula, line, Undo and Redo. It writes the Markdown, lights up what the cursor
  is in, and keeps the keyboard up while its lists are open.

- Timeline goes back in time and has the month: the days at the top are the week of the day shown, from Monday, and a
  swipe takes them to the week before or after. Pulled down (or tapped), the handle under them opens the month, with
  arrows to the months before and after; a day tapped is shown and the month stays open, to look at another one, until
  the handle closes it. A day gone by shows what was planned on it. Away from today, Today goes back to it.
- Writing goes on where it stopped: Pallino remembers where the cursor was in each note, in a list the item and where
  in it, also after the app was closed. Edit puts it back there, with the keyboard, and Preview, or the note opened
  again, starts from there too.
- Writing is comfortable at once: the line with the cursor goes a third of the way down the room the keyboard leaves,
  and as you write on, the text goes up a line at a time so that the cursor stays in the upper half, clear of the
  keyboard and of the buttons at the bottom. A line tapped low down goes up the same way; so does a list's item.

### Changed

- On Focus, Pallino and Review today are one card: under Pallino's words, the Review today button says how many
  tasks are left for today (with none, there is no button). The card stays at the top as the ranking scrolls.
- Focus's icon on the bottom bar is a pallino in its ring, instead of a star.
- A deadline has one icon everywhere, a target with a pallino in the middle: on Tasks, Timeline, a task's page and
  editor, Add, the swipe actions and Focus's review. It was an alarm clock, a calendar or a flag, which also stands for
  priority.
- When the big title of Tasks, Notes, Focus or Timeline goes up as the list scrolls, the bar at the top says where you
  are, as in the small size: the space or All spaces, and how many things are there.
- Focus's review ends with a tick when all is clear for today, instead of a star.
- Profile → Timeline: the phone's calendars are in a row that opens and closes. Closed, it says which ones Timeline
  shows and how many of all; open, they are listed by account, to tick.
- A pull down on a note's page no longer opens Search: there it is going back up the text, or writing.
- Tasks' list is more compact: a row shows no description (it is on the task's page) and no words for what its icons
  say: the deadline is the target and its date, the task it is part of the arrow and its title. TalkBack still reads
  them whole.
- What Pallino is (its version and how much it keeps on the phone) opens from its logo at the top of the side menu;
  Add's logo no longer opens it.
- Timeline's Today is at the top, beside Search: a calendar with today's date, there whenever today is out of sight
  (another day shown, or another week or month).

### Fixed

- The bar at the top could stay empty when the big title went up as the list scrolled.

## [0.18.0] - 2026-11-28

### Added

- Profile → Appearance → Colour has three choices instead of the High colour switch: Low (as before), High (as Pallino
  on the web) and Extra high, where the notes, their cards and an open note up to its top, are on a soft gradient of
  their space's tint.
- Profile → Appearance → Size: Small takes the big title off Tasks, Notes, Focus and Timeline. The bar at the top
  says where you are instead, beside the menu button: the space's icon and name, and under it the project picked in
  the menu and how many things are there. The chips are lower and the title of an open note and task smaller, so more
  of the list or the text is seen; the text of notes stays as it is. Standard is as before.
- Notes as a list: Notes ⋯ → Show as list puts one note per row across the page, with its kind, its title, the start
  of its text on two lines, its space and its tags. Show as grid goes back to the cards. The archive and the templates
  follow the same choice.
- Your calendars on Timeline: Profile → Timeline asks to read the phone's calendars, then lists them by account to
  choose which ones Timeline shows. Their events are on the line beside the tasks, in every space, in the calendar's
  colour: their time isn't free, and a task that starts during one says Overlaps. Those that take the whole day are
  under All day, at the top. A tap opens the event in the calendar app. Pallino only reads them.
- Pallino on Focus: the mascot, in its night square, says how it feels about your tasks. It is happy when you have
  just done one or nothing is left, worried when a deadline is two days away or less, and sad with three or more tasks
  overdue. Its eyes and mouth move with its mood, it blinks and looks around now and then, and it hops at a tap.
- Ticking a task off throws confetti from the bottom corners. For an urgent or high priority task (`!!!` or `!!`),
  Pallino comes up from the bottom instead and shoots down with its rockets the tasks escaping from its head. Neither
  plays with the phone's animations off.

### Changed

- On Focus the toast (with its Undo) is above the bottom bar, so it doesn't cover Pallino.
- In a space, a note's card and row say its project, with its folder, instead of the space's name, which the page
  says already; in a project they say neither. With All spaces they say the space and the project.
- With All spaces, in high and extra high colour, the header of Tasks, Notes, Focus and Timeline goes through the
  colours of all the spaces, as on the web, instead of the charcoal or Material You's colour.
- The side menu is on the grey in high colour, as in low colour; in extra high colour it is in the colour of the space
  shown, and with All spaces on the colours of all of them, never on Material You's colour.
- High colour keeps the headers in the space's colour, but the notes are neutral, light or dark with the theme: their
  cards, and an open note under its top row (Back, the space, Pin, Archive, ⋯), which stays on the space's colour as
  the header of the other pages. The open note's title is in the space's colour.
- Focus and Timeline show what is yours to do: the tasks assigned to someone else are left out, on Timeline from the
  line too, as their time is theirs; yours and those of nobody stay. In the spaces you own, Profile → Focus and
  Timeline → Tasks assigned to others shows them again; in a space someone else shares with you, they stay out.

## [0.17.0] - 2026-11-26

### Added

- New task from the home screen: a long press on Pallino's icon offers it, and so does a widget, Pallino's icon with a
  white +. Both open Add for a task, with the keyboard up, in the app as it was; what is already written on Add stays.
  Saving the task, or closing Add, goes back to the home screen (or the app you were in) with the toast on it, and
  Pallino shows what it showed before when you return. Other apps can open it too, with the action
  `me.pallino.NEW_TASK`.

### Changed

- Notifications show Pallino in the status bar, the half pallino with its thoughts, instead of a plain dot.
- Add opens with the keyboard up, from the + too, ready to write a task. Profile → Keyboard on Add turns it off, for the
  + and for the New task shortcut and widget alike.

## [0.16.0] - 2026-11-26

### Breaking

- The side menu is how one moves among the spaces and their projects. Gone are the chips of spaces and projects on Tasks
  and Notes (the archive and the templates keep theirs), Same space on every tab, Search at the top, and Add and Search
  as tabs. Every tab shows one space: where they had their own, Tasks' stays, and Add keeps the one it writes in. A
  swipe to the right on a task opens the menu: its action and its setting are gone.

### Added

- A side menu, as the web app's on a phone. ☰, or a swipe to the right on Tasks, Notes, Focus or Timeline, opens the
  spaces with their Inbox and projects, and how much each holds; the one picked is shown in Tasks and Notes, and its
  space in Focus and Timeline. Add is a + over Tasks and Notes (Focus and Timeline have none), Search is at the top,
  the chips are views (Today, Next 7 days, Assigned to me; Notes, Lists, Bookmarks), and the app opens on Tasks.
- Each space has an icon, the shape of its colour, and so have the kinds of note.
- Labs → Space dots, the shared space navigation of before: the dots of Add on Tasks, Notes, Focus and Timeline too, at
  the right edge, to change the space of every tab with a tap or a slide. Who had it on has them again.
- A pull down at the top of any page opens Search; Back returns to the page.
- Notes has your filters in the place of the tags: + makes one (type, pinned, tag, content) and keeps it under a name, a
  tap applies it or takes it off, a long press renames or deletes it. They are in the backups.
- A pomodoro timer on Focus: the tomato at the top, next to Search, opens it. The focus and the break last as long as
  you set (25 and 5 minutes to start with); start, pause, skip or stop it, and a notification rings when the focus ends
  and when the break ends, with the app closed too. While one is going, the tomato shows the time left.
- Diagrams in notes: a ```` ```mermaid ```` code block (flowchart, sequence, class, state, ER, gantt, pie, mind map
  and the other Mermaid diagrams) is drawn in the preview, on the cards and in the printed PDF, in the colours of the
  space and without the network. A tap opens it on the whole screen, to zoom in; one with a mistake shows its code and
  what is wrong.
- Text from a photo: a button in the note editor writes the text of a picked photo where the cursor is; Notes → ⋯ →
  Note from a photo makes a new note of it, and Add has a Photo text quick toggle for notes. The photo is read on the
  phone with ML Kit (Play builds), or, with Profile → AI → Text of photos in the cloud, by Gemini with your Google AI
  Studio key, which also reads handwriting and gives lists, to-dos and tables back as Markdown.
- Timeline, a new tab: the day from the top down, in the space picked in the menu or in all of them. The tasks with a
  time hang on a line, each as long as it takes, with the free time between them and a red line for now; above them,
  what is to be done today at any time, the overdue tasks and the deadlines of today included. With one space, the
  tasks of the others stay on the line, pale, since their time is taken. Seven days from today to pick from at the top.

### Changed

- A task that doesn't say who it is for is yours, however it is made: in Add, as a subtask, from a note. Nobody is still
  a choice in the task's editor, and the tasks made before stay as they are.
- Reminders and the morning and evening summaries are only of the tasks assigned to you, and of those assigned to
  nobody. Someone else's no longer ring on your phone, nor does your phone take off the reminders that are still to
  ring on theirs.
- Tasks shows your initials, and Focus says "Assigned to you", only in the spaces with other people.
- Low colour is how the app looks, with grey headers; High colour, in Profile → Appearance, brings the spaces' colours
  back to them. Who had chosen either keeps it.

## [0.15.1] - 2026-11-23

### Fixed

- Signing in to Pallino Cloud proposes `https://cloud.pallino.me`, its address now. An account signed in already stays on
  the server it is on, and the address can still be changed as you sign in.

## [0.15.0] - 2026-11-21

### Breaking

- Footnotes are no longer drawn: `[^1]` and `[^1]: …` stay as they are written. Links by reference
  (`[words][id]` with `[id]: https://…`) still work.

### Added

- A space can be shared through Pallino Cloud: invite with a QR code or a link, join, see who is in it, leave or
  remove someone. The QR code of an invitation opens the app on Join, on the server of one's own account.
- API keys, for programs that act for you such as an MCP server: Profile → Pallino Cloud → API keys makes one with
  what it may do space by space (read, create, complete, reschedule, delete…), shows its secret once, and renames,
  changes or revokes it.
- Notes go to Pallino Cloud and come back, with lists, bookmarks and templates, also in shared spaces.
- Tasks go to Pallino Cloud and come back, with their subtasks and who they are for, also in shared spaces.
- The pictures of notes reach the other phones: uploaded to the note's space, downloaded when the note is opened.
- A note's History: its earlier texts, and one can be put back.
- Pictures in notes: picked from the phone, shown with a caption, carried by exports and backups.
- Import in the header of Notes: a note, a zip of notes, or notes with their pictures, into the space shown.
- Print a note, or save it as PDF.
- Search at the top of Add, also opened with a swipe down.
- Skip in the review of today (Focus): a swipe down, or the Skip button, puts a task aside without changing it; once
  the others are through, Review skipped goes back to the ones left.
- Material You: a switch in Profile gives lists, sheets and menus the wallpaper's colours.

### Changed

- The space picked in Notes, Tasks or Add is the space of the other tabs too.
- Notes: Import, Templates and Archive are in one menu at the top.
- More room in a note: the title scrolls with the text, and writing has no bar under it.
- The space dots on Add sit where the rail has them on the other tabs.
- Signed in, the account is checked every half hour, and nothing is downloaded when it has nothing new.
- The database goes from version 7 to 15, migrated automatically as the app starts. The backup format is unchanged.
- Versions are numbered with SemVer: Profile and the information sheet show e.g. `0.15.0+build.130`, without `-beta`.

### Fixed

- A long note opens at once, and writing in it, or in a note with many formulas, no longer stops the app.
- Opening Notes, changing a space or a preference, and adding or moving a note or a task read and write much less;
  the database opens off the main thread; release builds go through R8 with a Baseline Profile.
- A first sync longer than a page arrives whole, a shared space named like one here settles, a server restored from a
  backup is synced again from the start, and a project the server refuses waits instead of blocking the others.
- The word pallino shows on the information sheet in the light theme too.

## 0.14-beta and earlier

Versions before SemVer were numbered `0.N-beta`. What they brought is in the git history and in `docs/BETA.md`.

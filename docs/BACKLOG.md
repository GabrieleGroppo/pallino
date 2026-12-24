# Backlog

Things agreed on but not built yet. The first two sections are in order of priority; the others, newest requests
first, wait for their order to be chosen.

## Pallino Cloud and sync, in order

Ordered by coupling (what points to what goes after it), how much it matters and how hard it is. Done: account,
profile, a session that renews itself, spaces synced (the latest change wins, deletions as tombstones, live updates),
deleting the cloud account apart from this phone's, a periodic check every 30 minutes that asks before downloading,
and, released in 0.15.0, shared spaces, notes with their versions, tasks, the pictures of notes and API keys.
Backend side: `docs/BACKLOG.md` of pallino-cloud. The plan for what the backend added on 14–16 November (protocol 2,
shared spaces, notes with versions, tasks, images), phase by phase: `docs/CLOUD-PLAN.md`. It replaces the order of
points 2, 3 and 8 below (sharing comes before notes) and the conflict copy of point 2 (the server keeps versions).

1. **Incremental sync and projects: implementation present.** Room 6, cursor, write outcomes, same-name identity,
   atomic space/project sync, SSE, WorkManager and play/foss variants. Complete the real FCM delivery check with
   Firebase dev configuration; see docs/SYNC.md. Keep tombstones until a reset protocol exists.

2. **Notes: done** (17 November, with the versions of the text on the server). Left: telling `saved_version` when a
   text here lost (it is in History already).
3. **Tasks: done** (17 November), and the pictures of notes with them. Left: the weak spot of "latest wins" on a
   whole task (a completion offline lost to a later rename; habit counters), to decide with use; resuming an
   interrupted round from its page (`sync_page`).
4. **People and the order of the spaces**, in the space's record (`/v1/spaces/sync`). People are recreated from
   tasks already (`peopleOfTasks`), so it matters little.
5. **Places**: nothing to do, the known locations are gone (21 December 2026).
6. **A server to use from real phones**: the release build proposes `https://cloud.pallino.me`, where the backend's
   releases run; the app hides what the server lacks. Left on the backend: the rate limit behind the proxy (one limit
   for everyone), then email.
7. **Email in the app**, after the backend's: verify the address, change it, reset a forgotten password.
8. **Shared spaces: done** (17 November): invitations by QR code or link, members, leaving and removing. Left, after
   the backend's: approval by the owner, members without an account, a read-only role, handing a space to another
   owner (`docs/proposals/shared-spaces.md` in pallino-cloud).
9. **API keys: done in the app** (18 November): made in Profile, granted space by space, shown once, revoked. Left:
   the MCP server that offers them as tools, on the backend (its point 9, with what a key may read: versions,
   pictures).
10. Later: sign in with the username (the API has it), several accounts or servers on one phone, passkeys.

Preferences and the trash stay on each phone.

## Technical, in order

1. **Repository contracts as abstract tests** run by Room and by the fakes (`docs/MVVM.md`).
2. **Foreign keys in Room** (a migration), to decide before notes and tasks sync: they constrain the order in which
   synced rows are written.
3. **Android backup rules checked on the device** (what a restore brings back, the old `pallino.db` included).
4. Move the UI files still flat (`ui/TaskEditor.kt`, `ui/NoteViews.kt`, …) into domain packages when they are
   touched; `continueLists` toward the editor's UI.
5. **Markino: the Markdown parser as a library of its own** (Mark + -ino, like Pallino; requested 2026-11-05). The
   parser is already plain Kotlin in `logic/notes/Markdown*.kt` (blocks, inline, tables, regions) and the renderer is
   Compose in `ui/notes/NotePreview.kt`; their tests are `logic/notes/Markdown*Test.kt` and `ui/notes/MarkdownPreviewTest.kt`.
   - *API first, inside Pallino:* one entry point (`Markino.parse(text)`: blocks with their line numbers, references,
     where the text isn't prose) and a flavour for what is Pallino's own: `_underline_` (italic elsewhere),
     `==highlight==`, `#tags`, comments hidden, tappable to-dos. GitHub's flavour is the default. What only Pallino
     does stays in Pallino on top of it: #tags and &projects (`proseOnly`), Extract tasks, titles, list notes
     (`perLine`), merges.
   - *Modules:* `markino` (Kotlin Multiplatform, `commonMain` only: strings and regexes; JVM and Android first, the
     lookbehinds to check before JS or Native) and `markino-compose` (the renderer, with its own colours and type
     instead of Pallino's `Header`); math, if it comes, as `markino-math`, so its library's license binds only that.
   - *Tests:* the ones above move with the code, plus the CommonMark and GFM spec examples of what it supports; what
     it leaves out on purpose (Setext headings, indented code, HTML, lines joined in paragraphs) is listed.
   - *License and name:* Pallino is AGPL-3.0; for the library it is the user's choice (GPL-3.0 the same, Apache-2.0
     or MIT for any app). Group `it.gabrielegroppo.markino`, its own GitHub repository.
   - *Steps:* the API and flavour in Pallino; the module in this repository (an included build); the repository of
     its own, Maven Central 0.1; Pallino on the published version.
6. **The parts of a note drawn whole as a sealed type** (to evaluate; requested 2026-12-02, with Live notes). Today
   `LiveMarkdown.Embed` is one data class with an `EmbedKind`, and each kind's look, room and editor are picked by a
   `when` on it (`ui/notes/LiveEmbeds.kt`, `EmbedPanel.kt`, `logic/notes/NoteEmbeds.kt`). Instead: a
   `sealed interface Embed` in `logic/notes` with one class per kind (`Code` with its language, `Diagram`,
   `MathBlock`, `Formula`, `Table` with the table read), so that every `when` has to cover each kind and a new one
   (pictures next) is pointed out by the compiler wherever it is missing. What the text does with one (written anew,
   taken away, its source) can be its members; drawing, room and editor stay in `ui/notes`, as logic has no Compose:
   one exhaustive `when` each, or a small renderer per kind. No measurable cost (the same objects: the time goes to
   the text's layout and the formulas' measuring), no format or data change, about 4–5 files and their tests. Best
   before pictures are drawn in Live.

## Finding things faster, still to decide

Brainstorming of 2026-12-23, in the order proposed.

The path stays, since it says where one is; what is slow is getting to a task. The first two are wanted, the others are
ideas still to decide. All of them are for the web too.

1. **One field that finds everything.** The path bar looks like a search, but its field looks only through the folders
   (`matching` in `ui/workspace/WorkspacePaths.kt`): a task's words answer "No folder by that name", and Search is a
   tile away since 0.30.0. The same field finds folders, tasks and notes (`logic/search/Search.kt`, which doesn't read a
   task's project yet).
2. **Tasks and notes out of the path.** The path says where (`~ / University / Thesis`), the bottom bar says what. The
   open folder is already one for Tasks and Notes (`showInOverviews`), and the sheet opened from Home would list each
   folder once instead of twice. To decide: whether Home shows only the open folder (proposed: yes), Focus and Timeline
   staying on `~`; what switches between Tasks and Notes on the web's desktop, which has no bottom bar. The web's
   addresses can stay as they are.
3. **Projects and tags become one thing** (idea). Two systems do nearly the same job. Instead of turning projects into
   tags, a task or a note can be in several projects, and `#tag` goes. A project keeps its id, name and icon, so
   renaming one changes one record: a `&project` is taken out of a note's text, while a `#tag` stays written in it. A
   space stays a partition: no link between the projects of two spaces, and everyone in it sees them all, as today.
   - *Path:* a row of filters. `~ / University / Thesis / Exams` is what is in both, the same from either one.
   - *Sign:* `&` stays, with no migration and no conflict. `*` is Markdown's (italic, bold, lists) in notes. No
     setting for it: the parser, the guide and the exports would have to follow it, on the phone and on the web.
   - *Data (expand, migrate, contract):* `project_id` stays the first project; the others go in `data`, which the
     server keeps without reading and earlier apps send back untouched (`DATA.md` in pallino-cloud). To write down there:
     ids of deleted projects, or of another space, count as absent, and what an earlier app's change of `project_id`
     does to the others. The API keys see the first one only, until the server knows the rest.
   - *Existing tags are never deleted:* in notes they stay written in the text; a task's become projects of its space,
     so the limit of 10 has to go up. Dropping `#tag` is Breaking (promise 4 of the semver skill).
   - *To decide:* the name (project, or label), and the limits per space and per task.
4. **Tasks starts higher, folders come first** (idea). One row over the list, the views as one chip (`All ▾`) and then
   the folders, in place of two rows. In the sheet the user's folders first, with their counts, and Pallino's places
   under them. On the web's desktop a side panel of folders that folds away, beside the path.
5. **A task done several times** (idea). `Buy bread x3`: each tap fills a slice of its dot, and the third completes it.
   Not `for 3` / `per 3`, which is also a dinner for three. It is a new field in `data`; "latest wins" on a whole
   task loses one of two taps made offline on two phones. Several weekdays (`every Monday and Thursday`) are another
   thing, a wider `Recurrence`, which has one unit and one interval today.
6. **Add notices the same task** (idea). A title that an open task of the space already has offers *Add to that one* or
   *A new one*; it never merges by itself, and a task is still its id.
7. **Add suggests the project** (idea), from the tasks written before, without AI: one tap accepts it. Never by itself
   into a shared space. Tidy can do that today: it is given every space (`logic/tasks/TidyTask.kt`), so with *Tidy as
   tasks are saved* on and AI winning, a private task can end up where others see it. To fix first, on its own.

## Product, order to choose

- **Add reads too much into what is written.** The parser takes the word after *in* or *at* for a place
  (`LOCATION` in `logic/TaskLanguage.kt`), so "Hand in the report by tomorrow" saves a task called "Hand" at the place
  "Report" (seen 2026-11-28), like "Hand in homework", "Check in at 18" and "in the morning". It isn't alone: dates
  with slashes, "13pm", an email taken for @someone, "next" left in the title and two deadlines are in `docs/BUGS.md`
  (D1–D14), and nothing says before saving that part of the title went. To fix them together: when *in* is a
  place (there are no known locations to tell it by any more); phrases that stay in the title ("hand in", "check in", "in the morning",
  "in inglese"); Add showing the title it will save when it took something out; a table test over all these sentences,
  so that fixing one doesn't break another. What already works keeps its meaning (promise 4 of the semver skill). The
  local AI may do it better later (`docs/BETA.md`). (Requested 2026-11-28.)
- **Add and back-to-top buttons on the lists.** In Tasks and Notes, a button on the right opens Add, already in the
  matching mode (a task from Tasks, a note from Notes), without going through the bottom bar (where Add can be
  hidden). A small one on the left takes the list back to the top; also in Focus. It shows only once the page has
  scrolled, and the header that went up (`collapsible`) comes back with it. Notes and Focus scroll with
  `verticalScroll` (`animateScrollTo(0)`), Tasks with a `LazyColumn` (`animateScrollToItem(0)`);
  `CollapsingHeaderState` (`ui/common/CollapsingHeader.kt`) needs a way to open again, since `offset` has a private
  setter. Add is `NavTab.Add` → `Screen.Capture` (`ui/App.kt`). (Requested 2026-11-05.)
- **An archive for projects, with their tasks.** The limit of 10 projects per space would count only the active ones. A
  project goes to the archive with all its tasks, and a task of a project can go there earlier, on its own. The archive
  lists *No project* first, then the projects, with a symbol for those archived whole; a task archived on its own is
  under its project. A project archived whole comes back only when its space has fewer than 10 active. Only notes have an
  archive today, so this needs a field on tasks and projects (a Room migration), the sync and pallino-cloud, and a decision
  on what Search and Focus do with them. It goes with *Completed tasks that don't pile up*. (Requested 2026-11-04.)

- **Projects that end and come back, and who sees them** (ideas). What is still good of the projects plan of 2026-12-16,
  written before projects were called with `#` and tags went away. Each is to be looked at again with the app as it is now:
  - *Repeat project:* a project, open or archived, made again for the next year or term. One chooses its name, the tasks to
    bring along and the new date of its last task; all the other dates move by the same number of days. By hand, not by
    itself: each phone of a shared space would make its own copy.
  - *A project's page:* its next task, how many are to do, waiting for others (and for whom) and done, the date of the last
    one, its notes. The app works it out from what is there already, with no new data.
  - *Groups in a shared space:* its members in groups (a club's board and its members), and each project seen by everyone or
    by some groups only. The server has to enforce it in the sync, the pictures and the API keys: hiding it on the phone
    isn't enough.
  - *One project shared between different spaces:* each person keeps it in the space they want. After the groups, and the
    dearest of these, as sharing is by space in many places today.
  - *Where the AI's proposals wait:* new tasks and changes proposed by the AI stay aside, seen only by their owner, until
    they are accepted, changed or thrown away. It can be turned off, but nothing from the AI goes into a shared space
    without a yes.

- **Planning in Pallino (phase 3).** Tasks with a day, a time and a duration become blocks of the day; with the ones
  without a time: "I have 30 minutes, what can I do?", a filter by duration; the AI reads the duration from a note. The
  status (To do / In progress / Done), the duration and the Timeline tab (the day's blocks, free time, now and totals,
  in one space or in all of them, on `feature/daily-timeline`) are done, and so are the events of the phone's calendars
  on it (`feature/timeline-calendars`). Left for the Timeline: putting a task without a time into a free slot (drag, or
  "Plan it" on a free line), the next occurrences of repeating tasks on the days ahead, and habits on the line.
  (Requested 2026-11-02.)

- **Completed tasks that don't pile up.** Hidden by default in Tasks is not enough: in a year there can be a
  thousand of them. Ideas to choose from: archive them (an archive for tasks, like the one for notes, by hand or
  on their own after N days), or gather them into a note (a "done" list per space, project or week, as a log of
  what was done), or both. To decide what Search and Focus do with them. (Requested 2026-10-28.)
- **An activity log: who did what.** A page that lists what happened (a task made, completed, moved, assigned;
  a note written or archived) with who and when. Alone on the phone it is all "you"; it means more with shared
  spaces, and the sync's per-row `updated_at` and revisions can feed it. (Requested 2026-10-28.)
- **Pallino as the database for AI.** Use the app as the database an AI works with: its tasks, notes, lists,
  spaces and people are the data the AI reads and writes. (Requested 2026-10-28; not planned yet.)
- **Ideas, with a status, voted by teams.** A repository of ideas, each with its status, that the team of a
  space votes on once spaces are shared; optionally they can also be voted on, or proposed, from outside, in a
  collection. (Requested 2026-10-28; not planned yet.)
- **Your own pallino.** Let each user pick the colour of the dot and of the beige around it, for the logo
  and the app icon. In the app it is just `Brand`; the launcher icon can't be recoloured at run time, so it
  needs a few ready-made icons switched with `activity-alias` entries.
- **Daily automatic export to Google Drive.** Once a day, upload a backup (the same `.json` as
  *Export backup*) to a Drive folder chosen by the user. WorkManager, only on Wi-Fi and while charging,
  keeping the last N copies.
- **Local full-screen notifications.** For urgent reminders (p1 or a deadline due now), like an alarm:
  `setFullScreenIntent` with the `USE_FULL_SCREEN_INTENT` permission (Android 14+ asks the user), and
  Done / Snooze actions.
- **When a note was written.** Notes (and tasks) keep no date: save when a note was created and last changed
  (a Room migration, a field in the backup). Show it on the note, sort and search by it, and give it to task
  extraction: "domani" or "sabato" mean the day after the note (or the sentence) was written, not the day it is
  extracted again. Today the extraction reads them from the day it runs, and leaves alone the tasks whose sentence
  hasn't changed so that they don't move.

## AI and Focus

- Send each space's prompt to the real AI (now matched by words on the phone), and an AI section in
  Profile for Focus (on/off, local or cloud). Profile → AI already has the choice between phone and cloud
  (Google or Mistral, bring your own key); new AI functions add their `AiStep` and their function to `AiProvider`.
- An AI-centric Focus: an on-device ranking model instead of rules, with a short reason per task.
- Semantic Ask: search by meaning (embeddings) for tasks and notes, not just words.
- Location from Wi-Fi (home, university) to bring up tasks with "at …".
- A chat assistant inside Focus.
- Validate task extraction quality, peak memory and latency for Gemma 4 E2B and Qwen3 0.6B on a Pixel 10a;
  the local `AiProvider`/LiteRT-LM implementation exists, and Gemini 3.5 Flash-Lite or Mistral Small 4 with the user's key: compare
  the two on the same notes. Gemini Nano
  (AICore) remains future work; a choice of cloud model (3.8 Flash) if Flash-Lite falls short.
- Tidy, next: a real handling of disagreements between the AI and the rules, field by field (today one of the two
  readings wins whole: the AI's first on the card of Add, a tap from the rules'; Profile's for those saved), and the ones of the tasks tidied as they are saved, kept to
  be looked at later instead of being decided by Profile alone. An audio straight into a task, read by the AI.
  Tidy on Pallino on the web. Its quality on the phone's small models, measured on a corpus as Extract's, now with
  the spaces in the input too (their prompts make it longer). The space prompts for Extract and Focus as well.
- Real voice input: Whisper on the phone for dictation and meetings.

## Data

- **One trash entry for a space deleted elsewhere.** The sync deletes its projects one by one, so the trash gets an entry
  per project besides the space's, and restoring the space doesn't bring them back. Each entry also encodes the whole trash
  again: with 600 projects it took 26 s. Few projects hide the cost now that a space holds 10 (2026-11-04).
- A note archive, so merging notes can be undone.
- Reordering spaces and projects; archiving a space instead of deleting it.

## Backend features beyond the sync

- The account and the sync are in "Pallino Cloud and sync, in order" above. Later, beyond them:
- **Meeting mode** (a simulated demo until 0.14, then removed): on Add, record a meeting; the phone transcribes
  (Whisper), the transcript goes to the remote AI, which pulls out the tasks and writes the minutes (the minutes
  don't repeat the tasks). A card in Focus brings them back to review: the minutes become a note, the tasks are
  attached to it. Options per meeting: pull out tasks, write the minutes. Needs an async queue (transcript → tasks
  and minutes), push when ready, and the jobs kept in the database.
- Cron jobs on the server (summaries, reminders across devices).
- An AI gateway that picks the model server-side (Ollama/llama or Claude).

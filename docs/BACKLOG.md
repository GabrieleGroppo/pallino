# Backlog

Things agreed on but not built yet. Newest requests first.

## Next up

- **Planning in Pallino (phase 3).** Tasks with a day, a time and a duration become blocks of the day; with the ones
  without a time: "I have 30 minutes, what can I do?", the day's totals, a filter by duration; the AI reads the
  duration from a note. The status (To do / In progress / Done) and the duration come first, on
  `feature/status-duration`. (Requested 2026-11-02.)

- **Refactor Compose screens to MVVM, starting from the Models.** Separate the domain models (`Task`,
  `Recurrence`, `HabitProgress`, `Note`, `Space`, `Project`) from Compose state and persistence; move `AppStore`
  operations behind repositories and use cases (including completion/rescheduling of habits). Introduce a
  `ViewModel` per screen exposing an immutable `UiState` via `StateFlow`, collected with
  `collectAsStateWithLifecycle`, and explicit user actions/events. Keep Composables focused on rendering and
  state hoisting, replacing direct store writes and global mutable state (`Spaces`, `Appearance`). Migrate
  incrementally, covering ViewModels/domain behaviour with tests. Search is done; the phases, their order
  (contracts first, then Notes, Tasks, Add and Focus, Profile) and the decisions are in `docs/MVVM.md`: the
  Room release uses a new schema and imports the legacy database once, while `.pallino` files and older
  backups stay importable. (Requested 2026-10-31; plan updated 2026-11-01.)

- **Completed tasks that don't pile up.** Hidden by default in Tasks is not enough: in a year there can be a
  thousand of them. Ideas to choose from: archive them (an archive for tasks, like the one for notes, by hand or
  on their own after N days), or gather them into a note (a "done" list per space, project or week, as a log of
  what was done), or both. To decide what Search and Focus do with them. (Requested 2026-10-28.)
- **An activity log: who did what.** A page that lists what happened (a task made, completed, moved, assigned;
  a note written or archived) with who and when. Alone on the phone it is all "you"; it means more with shared
  spaces, and the sync's per-row `updatedAt` and outbox can feed it. (Requested 2026-10-28.)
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
  Profile for Focus (on/off, local or cloud). Profile → AI already has the per-step choice between phone and
  Google AI Studio (bring your own key); new AI functions add their `AiStep` and their function to `AiProvider`.
- An AI-centric Focus: an on-device ranking model instead of rules, with a short reason per task.
- Semantic Ask: search by meaning (embeddings) for tasks and notes, not just words.
- Location from Wi-Fi (home, university) to bring up tasks with "at …".
- A chat assistant inside Focus.
- Validate task extraction quality, peak memory and latency for Gemma 4 E2B and Qwen3 0.6B on a Pixel 10a;
  the local `AiProvider`/LiteRT-LM implementation exists, and Gemini 3.5 Flash-Lite with the user's key. Gemini Nano
  (AICore) remains future work; a choice of cloud model (3.8 Flash) if Flash-Lite falls short.
- Real voice input: Whisper on the phone for dictation and meetings.

## Data and sync

- A note archive, so merging notes can be undone.
- UUIDs for tasks too, as notes already have (part of the Room phase in `docs/MVVM.md`).
- Sync foundations: `updatedAt`/`deletedAt` per row, an outbox of changes, and per-row writes instead of
  rewriting whole tables (per-row writes come with the Room phase; the sync details wait for the cloud service).
- Space ids and members (spaces are still referred to by position), for sync and shared spaces (space ids
  are part of the Room phase).
- Reordering spaces and projects; archiving a space instead of deleting it.

## Backend (Pallino Cloud)

- Accounts: sign-in, sign-up, the profile (name) kept in step, a session that renews itself (rotating refresh
  tokens), spaces synced between devices (name, colour, prompt; the latest change wins) and deleting the cloud
  account (the phone keeps its data) are done (Pallino Cloud in the settings). Next: sync of tasks, notes and projects, then the order of the spaces and their people, then
  shared spaces with other people; passkeys, email verification and reset (backend backlog).
- **Meeting mode** (a simulated demo until 0.14, then removed): on Add, record a meeting; the phone transcribes
  (Whisper), the transcript goes to the remote AI, which pulls out the tasks and writes the minutes (the minutes
  don't repeat the tasks). A card in Focus brings them back to review: the minutes become a note, the tasks are
  attached to it. Options per meeting: pull out tasks, write the minutes. Needs an async queue (transcript → tasks
  and minutes), push when ready, and the jobs kept in the database.
- Cron jobs on the server (summaries, reminders across devices).
- An AI gateway that picks the model server-side (Ollama/llama or Claude).

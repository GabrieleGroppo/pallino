# Backlog

Things agreed on but not built yet. Newest requests first.

## Next up

- **Your own pallino.** Let each user pick the colour of the dot and of the beige around it, for the logo
  and the app icon. In the app it is just `Brand`; the launcher icon can't be recoloured at run time, so it
  needs a few ready-made icons switched with `activity-alias` entries.
- **Daily automatic export to Google Drive.** Once a day, upload a backup (the same `.json` as
  *Export backup*) to a Drive folder chosen by the user. WorkManager, only on Wi-Fi and while charging,
  keeping the last N copies.
- **Local notifications for deadlines and due times.** Reminders for tasks with a time, the day a
  deadline is due and the day before. AlarmManager or WorkManager, a channel per kind, and settings in
  Profile. Everything stays local, with no push from a server.
- **Local full-screen notifications.** For urgent reminders (p1 or a deadline due now), like an alarm:
  `setFullScreenIntent` with the `USE_FULL_SCREEN_INTENT` permission (Android 14+ asks the user), and
  Done / Snooze actions.

## AI and Focus

- Send each space's prompt to the real AI (now matched by words on the phone), and an AI section in
  Profile (on/off, local or cloud).
- An AI-centric Focus: an on-device ranking model instead of rules, with a short reason per task.
- Semantic Ask: search by meaning (embeddings) for tasks and notes, not just words.
- Habits: recurring tasks with streaks.
- Location from Wi-Fi (home, university) to bring up tasks with "at …".
- A chat assistant inside Focus.
- Check what Gemini Nano (AICore) can do on a Pixel 10a; keep an `AiProvider` abstraction with local,
  cloud and none.
- Real voice input: Whisper on the phone for dictation and meetings.

## Data and sync

- A note archive, so merging notes can be undone.
- UUIDs for tasks too, as notes already have.
- Sync foundations: `updatedAt`/`deletedAt` per row, an outbox of changes, and per-row writes instead of
  rewriting whole tables.
- Space ids and members (spaces are still referred to by position), for sync and shared spaces.
- Reordering spaces and projects; archiving a space instead of deleting it.
- Meeting jobs saved to the database, since they are lost if the app is killed.

## Backend (Pallino Cloud)

- Accounts, sync between devices, and shared spaces with other people.
- An async queue for meetings (transcript → tasks and minutes), push when ready, and cron jobs.
- An AI gateway that picks the model server-side (Ollama/llama or Claude).

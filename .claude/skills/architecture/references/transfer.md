# Files in and out: formats, import and restore

The formats are a contract with the user's files: whatever an older Pallino wrote must still import. The
database schema may change freely (`docs/MVVM.md`); these may not.

## What exists

| Format | Written by | Read by | Holds |
|--------|-----------|---------|-------|
| `.pallino` note | `notePallino` (`logic/Export.kt`) | `parseNoteMarkdown` | front matter (Title, Type, Project, Tags, Tasks by title) and the text as written |
| Markdown `.md` | `noteMarkdown` | `parseNoteMarkdown` (a leading `# Title`; old `.md` exports had front matter too) | portable text only |
| zip of notes | `notesZip` | `notesFromZip` | one `.pallino` or `.md` per note |
| backup `.json` | `Backup.write` (`data/Backup.kt`), `format: pallino-backup`, `version` 8 (bookmark note type; version 7 added `createdAt`) | `Backup.read` | tasks with every detail, notes, spaces with people, projects, places, settings; dates as epoch days |
| demo | the same backup with `relativeDates` and no settings: `android/demo/pallino-demo.json` | `Backup.read`; `DemoFileTest` keeps it equal to `DemoData.kt` | sample data, "today" is the day it's imported |
| automatic backups | `AutoBackup` (`data/AutoBackup.kt`), one a day, the last `KEEP` in the app's files | restored whole | as the backup |

`ui/ImportFlow.kt` decides what a picked file is (zip, backup, note file). Neither the backup nor `.pallino`
holds the trash or the profile photo; `.pallino` doesn't hold the space, pin/archive or task details.

## How a format is handled

```
bytes → <Format>Reader → transfer model (<Format>Contents) → importer → repositories (one transaction)
models from repositories → <Format>Writer → bytes
```

- Readers and writers are pure: no repository, store, database or `Context`; they live in `data/transfer` (the
  current ones move there with phase 6 or 8). They are tested on strings and byte arrays.
- A transfer model describes the file, not the database: it says what the file had and leaves out what it
  didn't, with ids as the file wrote them. It is never written to the database as it is.
- The importer maps the transfer model to the repositories: it resolves names (spaces and projects join by
  name), remaps ids, and writes in one operation of the data layer.

## Compatibility rules

- Readers stay for every version ever written: backups without spaces (version 1, the three fixed spaces of
  then), people as plain names (build 39), the `who` codes `"G"`, `"L"`, `"M"` (`legacyWho`), no deadline time,
  no note type, no archive. A missing field gets the meaning it had then, never a guess.
- A change to a format raises its `version`; readers accept every older one, writers write only the newest.
- Each version has a fixture file in the tests, read and checked field by field. A new field means a new fixture,
  not editing the old one.
- What an older file lacks can't be rebuilt; say so in the import result rather than inventing values.

## Import and restore are different operations

- **Import** adds to what is on the phone (bug B3, `DataEditor.importBackup`): spaces and projects join by name,
  places by name, tasks get new ids, a note whose id is taken gets a new one, what is already there is not added
  again (importing twice adds nothing), and the settings stay unless there is no user yet.
- **Restore** (an automatic backup) replaces everything with that day (`DataEditor.replaceAll`), settings included.
- Each has its own method, tests and result; neither is a special case of the other.
- Identities: legacy Int task ids and space indices map to UUIDs through a mapping built during the import;
  parent, note, project, person and preference links follow the mapping. A collision gets a new id, never an
  overwrite.

## Tests

Round trip (write, then read: equal), every historical fixture, merging twice adds nothing, restore replaces
everything, links resolve after remapping, the demo stays equal to `DemoData.kt`.

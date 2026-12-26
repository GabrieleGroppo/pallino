# Changelog

What each version of Pallino Cloud brings, newest first. The format follows [Keep a Changelog](https://keepachangelog.com),
and the numbers follow [Semantic Versioning](https://semver.org): `.claude/skills/semver/references/cloud.md`, in the repository's root,
says what counts as breaking for this server.

What changes in the web app the server serves is in `web/CHANGELOG.md`, under the same version numbers from 0.28.0 on.
Up to 0.27.0 the server had a repository of its own, `pallino-cloud`: its `v0.27.0` is `cloud-v0.27.0` here.

Every feature branch adds its lines under `[Unreleased]` before it merges into `dev`. `scripts/release.sh start`
turns `[Unreleased]` into the new version, and the GitHub Release of that version shows its section. The sections are:

- **Breaking**: something clients or whoever runs the server rely on is removed, means something else, or stops
  working with an earlier version (the data kept, the API, the sync protocol, configuration and commands). MAJOR, or
  MINOR while the version is 0.x.
- **Added**: something new. MINOR.
- **Changed**: something that works differently but still works. MINOR.
- **Fixed**: bugs, and the same thing done faster or lighter. PATCH.
- **Security**: a vulnerability closed, in the server or in a dependency. PATCH.

Tests, docs, refactors and CI get no line.

## [Unreleased]

## [0.28.0] - 2026-12-26

### Breaking

- The server's image is `ghcr.io/<owner>/pallino/cloud`, no longer `ghcr.io/<owner>/pallino-cloud`, and its source is the
  folder `cloud/` of the repository `pallino`. Whoever deploys it with doco-cd points its poll at that repository; the
  Compose project, its volumes, the variables and the data stay as they are. The images up to 0.27.0 stay where they were.

### Changed

- The web app comes out with the server, under the same version: `x-web-image` in `deploy/compose.yaml` names
  `ghcr.io/<owner>/pallino/web:X.Y.Z`, built from the same commit and tried with it, no longer a commit of its own.

## [0.27.0] - 2026-12-26

### Added

- Whoever forgot their password gets an email with a link to choose a new one: `POST /v1/auth/password/forgot` asks for
  it, `POST /v1/auth/password/reset` uses it. The link works once and for an hour, ends every session of the account, and
  opens `/reset` of the web app. The answer never says whether an account exists. `password_reset` in the capabilities
  says that the server can do it.
- The server sends email through any SMTP server: `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`,
  `SMTP_SECURITY` and `MAIL_FROM`, all optional. Without `SMTP_HOST` it sends none, as before. `docs/DEPLOY.md`, «Email»,
  has the values for Resend and Cloudflare.
- The release stack serves Pallino Web `8010b0b`. Where one signs in, **Forgot password?** asks for the email, when the
  server sends any; its link opens the page to choose the new password.

## [0.26.0] - 2026-12-25

### Added

- The release stack serves Pallino Web `8f0599c`, from pallino's repository, where the web app now lives next to the
  Android app: its image is `ghcr.io/gabrielegroppo/pallino/web`, no longer `pallino-web`. On the web the top of a note
  moves it to another space too, with its linked tasks, and *Undo* puts everything back.

### Changed

- On the web, with nothing to do, *Tasks* shows Pallino in an empty desert; the example tasks are gone.

### Fixed

- On the web a note changed here and on another device before either was sent keeps what both wrote.
- On the web a space just joined shows at once with what it holds, also while a sync is running.

## [0.25.0] - 2026-12-24

### Added

- An MCP server, `POST /mcp`: an AI client such as Claude reads and writes projects, notes and tasks with an API key,
  within what the key is granted. It derives from [pallino-mcp](https://github.com/gorlix/pallino-mcp) by Alessandro
  Gorla ([gorlix](https://github.com/gorlix)), with the same tools: thank you! New here: the icons of projects, the
  app's marks in notes kept as they are, the user's day given by the caller, and MCP 2026-07-28 next to the earlier
  versions.

### Changed

- With the web app served, `/mcp` and the addresses under `/.well-known/` where a client looks for OAuth are the
  API's, no longer the app's page.

## [0.24.0] - 2026-12-24

### Added

- The release stack serves pallino-web `05413d0`. On the web a task opens at the side of the list or in the middle, as
  one chooses with a button of the task; the list stays where it is.
- On the web a task in progress has its icon full to the middle, in the list, on the board and in the task.

### Changed

- On the web a note opens on the whole page, in the middle, no longer beside the list; **Esc** goes back to its row.
- On the web a note is in one project of its space, or in none, chosen at the top of the note. A note that was in more
  shows the first; the others stay written in it until another project is chosen.
- On the web the board starts from the middle, with wider columns, and the filters look as *Add* does.
- The web has no day's note any more, nor its **Today** button: the notes named after a day stay, with that name.

### Fixed

- On the web *Tasks* and *Notes* no longer stop following what is chosen once they are left and opened again: the page
  had to be loaded again. A choice made right after another is kept.

## [0.23.0] - 2026-12-24

### Added

- Everyone in a space gives it the icon and colour they like, those who were invited too, and nobody else sees their
  choice: `look` with a space in `POST /v1/sync` and `POST /v1/spaces/sync`, and `sync.space_looks` in
  `/v1/capabilities` to say so. It follows the account on all its devices, and the latest choice wins. The palette the
  owner gives the space stays for who hasn't chosen.
- Apps from before this show the choice too: `palette` is what the account that asks sees. The copy of the space they
  send back at every sync doesn't change it.
- The release stack serves pallino-web `e1316e9`, that is now as the Android app of today, laid out for a computer. A
  sidebar has *Tasks*, *Notes* and the spaces, with the projects of the one chosen; tasks are a list or a board, and a
  task or a note opens beside the list. On a phone the same places are in a bar at the bottom.
- **Add** on the web is one line, with the words it understands in colour and a bar for everything a task can have. The
  search is a button (or **/**, **Ctrl K**) that only searches.
- On the web a note is drawn as it is written, with a lock to only read it, and **Today** opens the day's note.

### Changed

- Migration 017 adds each member's icon and colour, null for those there are. `migrate` applies it before the API
  starts, as always: nothing to do by hand, and the previous version still runs on the new schema.
- Notes on the web draw the Markdown that Android draws. Tables, formulas, diagrams, callouts and highlights stay in the
  text as they were written: nothing is lost, and nothing is rewritten.
- The web has only tasks and notes: Home, Timeline, the calendar, Focus and Tidy are gone. So are templates and the
  archive, for now, as on Android: what was archived or saved as a template is kept, here and on the phones, and the
  search finds it by its words.

### Fixed

- On the web, in Firefox, a character composed over several selected lines (**à** from a dead key) is taken back by one
  **Ctrl Z**, and what it replaced comes back alone.

## [0.22.0] - 2026-12-22

### Added

- The release stack serves pallino-web `d8620af`. Code blocks in a note have the colours of their language, while it is
  written, locked and in print. Pasted code keeps its indentation, and code copied from VS Code becomes a block in its
  language by itself; in a block **Tab** indents as its lines do and **Enter** keeps the indentation.
- On the web the handle of a block selects it, with an outline, and opens its menu: *Callout* or *Remove callout*,
  *Copy* and *Delete*.
- Pictures in a note on the web have a caption under them, kept as standard Markdown (`![caption](img/…)`), and can stay
  under an item of a list. A note with pictures is exported as a zip with them.
- Lists with letters (`a.` or `a)`) on the web, that count on by themselves as the numbered ones do.

### Changed

- A quote on the web holds formatted text only; headings, lists, tables, code and formulas go under it. Callouts still
  hold them all.

### Fixed

- Callouts on the web hold code, indented lists, tables and formulas, and taking one off no longer leaves `[!NOTE]`.
- A quote on the web has one line beside all the rows of its text, in the note and in print.
- Scrolling a note with code blocks on the web the text no longer shakes or jumps, and **Alt ↓** on its last line no
  longer scrolls the page away.

## [0.21.0] - 2026-12-22

### Added

- The release stack serves pallino-web `ef61367`. In a note **/** opens the list of blocks (headings, lists, formula,
  code, table, callout, picture, date, task…), filtered by what is typed, and **$** closes itself: twice on an empty
  line it opens a formula's block.
- **Tidy Markdown**, in a note's menu when AI runs in the cloud, puts its indents, lists and spaces in order with the
  user's own key: Gemini, or on Mistral *Mistral 5 Nano* (*GLM 5.3 Flash* where it isn't available). The note's text
  goes from the browser to that service, never through this server. An answer that changes words, formulas or code is
  refused.
- On the web a note scrolls past its last line, and a click beside the text puts the cursor on that line.
- **Tables** in a note on the web are written in their cells: **Tab** and **Enter** go to the next cell and add a row at
  the end, the arrows go in and out. Handles drag rows and columns and open a menu to add, align or delete them, and
  cells copied from a spreadsheet are pasted in their place. The note keeps them as Markdown.

### Changed

- A formula's block on the web shows its source while it is written and its drawing once the cursor leaves it.

### Fixed

- The web editor no longer stops showing the Markdown marks of the paragraph being written.
- In a note scrolled to its end new lines no longer push the text up, and the first change no longer moves it down.
- A note written on the web in two tabs at once, or while a sync changes it, keeps the words of both.
- Writing in a long note on the web is as smooth as in a short one, and **Ctrl Z** goes back over many more changes.

### Security

- Built with Go 1.27.5, which closes seven vulnerabilities of its standard library, five of them within reach of this
  server (`net/http` and `encoding/json`), and with `golang.org/x/crypto` 0.61.0.
- The web app is built with SvelteKit 3, Vite 8 and Vitest 5: none of its npm packages has a known vulnerability left
  (14 before, 4 of them critical). One of low severity stays in the Mermaid copy that draws diagrams, isolated from the
  page.

## [0.20.0] - 2026-12-21

### Added

- The release stack serves pallino-web `77d114c`. In the web app **Tidy** runs on Google or on Mistral: *Profile → AI →
  Cloud service* picks one, each with its own key, kept in that browser only, never on this server. Only the one picked
  is asked; the web app's CSP lets it reach `api.mistral.ai` too. Nothing changes in the deploy.
- **Home** on the web shows the parts chosen with *Choose what to show* (*Overdue*, *Today*, *Coming up*, *Recent notes*,
  *Notes to finish* and, on a computer, *Folders*); a phone and a computer have each its own choice.
- On a phone the path at the top opens **Go to folder**, with Pallino's places and the folders, filtered by what is
  typed; a pull down from the top of a page opens it too, unless turned off in Profile. Search is a page of its own, and
  Tasks has the *Overdue* filter.

### Changed

- The web app on a phone is laid out as the Android app: the + is over the list, at the bottom right. The layout of a
  computer is as before.
- The web app no longer has the Fireworks theme: who had it gets Pallino's.

## [0.19.0] - 2026-12-20

### Added

- The release stack serves pallino-web `0376464`, browsed as folders. **Home** gathers today's tasks, the recent
  notes and the *Tasks*, *Notes* and *Spaces* folders, and the top bar shows where you are as a path
  (`~ / tasks / Space / Project`) whose parts open with a click, that goes up a level and that takes a typed path.
- Search lives in the same bar (**/**, **Ctrl K**, or **Tab** with nothing focused) and filters by kind and space.
- Tasks and Notes show spaces and projects as folders with their counts; a space's tasks and notes outside its
  projects are in *Loose*. Notes lists the recently edited notes under the folders.
- A task opens in a panel over the list: from the list, the board, Home and a task's block in a note.
- On a computer a handle at the left of a note's text drags a paragraph, a list or the selection, and a numbered list
  renumbers itself when an item is added, removed or moved.
- *Spaces* is a list put in order by the handle on each row, dragged or with **↑** and **↓**.

### Changed

- The web app's sidebar, space picker and phone side menu give way to the path bar and the folders; on a phone a bar
  at the foot has *Home*, *Tasks* and *Notes*.
- Paused for now on the web: the Pomodoro, the task calendar (a computer has *List* and a centred *Board*) and, on a
  phone, every task view but the list.
- Add, repeats, habits, reminders and deadlines on the web use only the Kotlin/JS core shared with Android.
- The web app no longer shows bookmarks or notes of the list type: Add makes tasks and notes, and Notes has no tabs by
  kind. Saved filters are managed from the *Filters* panel.
- A note's title on the web is its leading `# heading` until it is renamed, and search lists notes in the list's
  order, the archived last.
- **Attach task** in a note offers only the tasks of its space and project, and in Add `tt ` turns a note into a task
  only at the start of its text.

## [0.18.0] - 2026-12-20

### Added

- The release stack serves pallino-web `295c460`. Images in Live notes can be resized with the right handle or arrow
  keys, and double-clicking restores full width.
- Right-clicking selected text or a word in the note editor opens a formatting context menu.

### Changed

- Notes always open full-page, and the formatting bar moves less frequent commands into its `⋯` menu.
- Notes keeps the **Notes** and **Bookmarks** tabs (without *All*) and moves *Pinned* and *With unchecked items* into
  *Filters*.
- Deleting a space asks explicitly whether to move its contents to another space or send them to Trash, with a preview
  of merged projects.
- Removed places from Add, task details/editor, and Tidy.
- Locking a note hides list handles and counters while keeping checkboxes interactive.

### Fixed

- Code blocks keep consistent typography, line breaks and spacing when the cursor enters or leaves them.
- Pressing **Enter** on an empty list item exits the list on the same line, and pictures stay inline with a tight
  selection outline and no stray text caret.
- Callouts reveal their Markdown type when active so title, type and body can be edited in place, and selections stay
  visible across colored blocks, blank lines and block formulas.

## [0.17.0] - 2026-12-19

### Added

- The release stack serves pallino-web `4bd39fd`. The web app now syncs project icons with Pallino Cloud, including
  changes made offline and edits that only change or remove an icon.
- In Add, **Compare** shows how TypeScript and Kotlin/JS read a task, when it repeats and when its reminders fire.
  You can choose either engine for the current tab. Reloading the page restores TypeScript.

### Changed

- Locking a note keeps the same layout and scroll position. **Ctrl+F** searches the whole note, and links open with
  one click while the note is locked.
- **Save name** in Profile saves both names together and starts syncing them with Pallino Cloud.

### Fixed

- A monthly task due on the 31st returns to the 31st after February. Reminders stay in order across clock changes,
  and simultaneous reminders for the same task produce one notification.
- Long notes with many code blocks, formulas or tables open and update faster.

## [0.16.0] - 2026-12-17

### Added

- A project's icon syncs, as the app has had it since 0.25: `icon` in `POST /v1/sync`, the key of its icon
  ("school", "travel") or "" for none, and `sync.project_icons` in `/v1/capabilities` to say so. A client that
  doesn't send `icon`, as the apps before this one, renames or moves a project without taking its icon away; a
  project no client with icons has written yet comes with `icon` null, and a client keeps the icon it has.
- API keys see and set a project's icon: `icon` in what they read, and in `POST /v1/agent/spaces/{space}/projects`
  and `PATCH /v1/agent/projects/{project}`, which now changes the name, the icon or both.

### Changed

- Migration 016 adds the icon to the projects, null for those there are. `migrate` applies it before the API starts,
  as always: nothing to do by hand, and the previous version still runs on the new schema.

## [0.15.0] - 2026-12-17

### Added

- The release stack serves pallino-web b0acb7a: the web app catches up with Pallino Android 0.23–0.28. Projects
  have an icon (kept on the device and in backups; this server still syncs only the name), tasks can live in a note
  as a line ticked in place, lists keep the ticked items at the bottom, AI is one choice in Profile (Off or Cloud),
  Add reads "next Monday" and people the way the phone does, the Timeline follows the space or project chosen with an
  eye to show every space's day, the themes Pallino, Typewriter, Fireworks and Dracula come with a note font of their
  own, and the icon is the new Pop. Nothing changes in the deploy.

## [0.14.0] - 2026-12-11

### Added

- The release stack serves pallino-web 17637d4. In the web app, Tidy, which the phone already has: a button by Add task
  (or Ctrl J) has AI put the task written in order and in its place. Its title becomes an action, with its own reading
  of when, how urgent and where, in the space and project it belongs in, written back in Add's words; *As written* puts
  it back, and the task's page keeps what was written. It runs on Gemini with the user's own Google AI Studio key, kept
  in that browser only, never on this server (Profile → Tidy, with Tidy as tasks are saved and who wins when AI and
  rules disagree). The web app's CSP lets it reach `generativelanguage.googleapis.com` for that. Nothing changes in the
  deploy.
- In the web app a note's text is in the middle of the window, not of the pane beside the sidebar, and the table's
  editor writes its Markdown too and adds rows and columns where they are wanted.

## [0.13.0] - 2026-12-03

### Added

- The release stack serves pallino-web 6a25e16. In the web app on a computer the tasks can be seen as a calendar:
  *List | Board | Calendar* in Tasks, a month or a week by the hour, with each task on its day, the days it repeats on
  and the day it is due by. A task dragged to another day or hour moves there, with Undo, and a click on an empty day or
  hour writes a task there in Add. On a phone the third view is the Timeline, which is no longer a page of its own.
  Nothing changes in the deploy.
- The web app has what the phone has had since 0.17-0.22: numbered lists; Copy on a code block; the notes as a list
  (*Grid | List*); colour Low, High or Extra high; confetti when a task is done, and Pallino with its rockets for an
  urgent or high one; Add as one bar with the project and the task's shortcuts, colouring what the task reads as it is
  typed; a note's page with no title over its text, opening written. The Timeline has the week from Monday, the month
  under its handle and the days gone by, and leaves out the tasks assigned to someone else.
- The web app's Pomodoro has presets (15/3, 25/5, 50/10, 90/15), and its tile in the sidebar is in the colour of its
  phase while it goes.

### Changed

- The web app's Live editor works as in Obsidian: the marks that format a line are seen faint on the cursor's line, and
  code, diagrams and formulas are written where they are. Only a table still opens its editor.
- In the web app the header of Tasks is as tall in each view, with *Group by* a chip. On a phone every page has its ⋮ in
  the same place, with Pomodoro and Trash. Add leaves in the title what it can't read (a day that doesn't exist, 13pm),
  and a deadline has one icon everywhere.

### Fixed

- The web app: a quick view becomes the note's page on Firefox too when the window is made as narrow as a phone.

## [0.12.0] - 2026-11-27

### Added

- The release stack serves pallino-web e26e767. In the web app the tasks can be seen as a board, as a kanban: *List |
  Board* in Tasks, and *Group by* chooses the columns (status, date, priority, project, person, space). A card dragged
  to another column takes its value, with Undo; 10,000 tasks stay quick. On a phone a long press on a task, a board's
  card or a note's card opens the menu of the right click, and on the board moving the finger takes the card to another
  column. Nothing changes in the deploy.

### Changed

- The web app in high colour: a note open on a phone is on the page's grey, with a band of its space's colour along the
  top, instead of in that colour from edge to edge; the open task has an edge in its space's colour.

### Fixed

- The web app: a dialog asked for again just after Esc closed it (Add's guide) opens instead of staying closed.

## [0.11.0] - 2026-11-27

### Added

- The release stack serves pallino-web dd18aa7. In the web app a right click on a task or a note's card shows what can
  be done to it without opening it: for a task its date, priority, person, completion and more, for a note opening,
  pinning, archiving and more. A switch in a note's bar chooses between the quick view and the whole page, and the
  next note opens as the last was left. Nothing changes in the deploy.

### Changed

- The web app in high colour: a note open on the computer is on the page's grey, with its space's colour for edge,
  instead of in that colour; with All spaces the frame goes through the spaces' colours.

## [0.10.0] - 2026-11-26

### Added

- The release stack serves pallino-web eb1383e. In the web app tasks are written on Add alone: `/` (or `\`) and a space's
  name move it to that space, `tt`, `nn`, `ll`, `bb` and a space make it a task, a note, a list, a bookmark, and the (i)
  of Add tells how to write there, with Pallino. Nothing changes in the deploy.

### Changed

- The web app: the field over the task list is gone, and Add suggests the space's projects after `&` and its people
  after `@`. A task that names nobody is yours, as on the phone.

### Fixed

- The web app's reminders go off only for your tasks and nobody's, as on the phone: not for those a shared space gives
  to someone else.

## [0.9.0] - 2026-11-25

### Added

- The release stack serves pallino-web f86679e. In the web app a note's ```` ```mermaid ```` blocks are drawn as diagrams;
  Timeline is the day from the top down with every space together; a pomodoro has a page of its own; Notes' filters are kept
  under a name; an invitation to a space has its QR code; notes are imported from the header of Notes. Nothing changes in
  the deploy.

### Changed

- The web app: headers are grey (low colour) for who starts now, and High colour in Profile brings the spaces' colours back
  to them. Each space has the shape of its colour in place of its initial. Signing in from the welcome asks only for the
  account, not for a name.

## [0.8.0] - 2026-11-25

### Added

- `GET /v1/api` answers the whole API as an OpenAPI 3.0 document (JSON), without a token: for Swagger UI, Bruno, Postman
  or a client generator. Its `info.version` is the server's version.

## [0.7.0] - 2026-11-25

### Added

- The release stack serves pallino-web 6b5d1c6. In the web app, on a computer, a note opens over its list in a quick view,
  that Expand makes the whole page, and the sidebar collapses to a strip that brings it back under the pointer. Nothing
  changes in the deploy.

### Changed

- The web app: a note opened from Search, a task or Add has the whole page; the note centred on the frame and the full
  screen are gone.

### Fixed

- The web app: installed on an iPhone it goes to the bottom of the screen, and its sections are nearer to the home
  indicator. What is pressed in a note's bar while its editor comes is done as it comes, and a picture chosen then isn't
  lost. "New version" is no longer said of the first one.

## [0.6.0] - 2026-11-24

### Added

- The release stack serves pallino-web f10b49d. In the web app pictures are added to a note (chosen, pasted or dropped) and
  go to its space on the account, with the routes there already are; a note's editor has a bar for headings, to-dos,
  lists, marks, links, tables and blocks; a space has an inbox, for what is in none of its projects. Nothing changes in
  the deploy.

### Changed

- The web app: on a phone the spaces and their projects are in a side menu, with the settings, Search is in the header
  and only Tasks and Notes are at the bottom; with all spaces chosen, the sidebar of a computer has the same tree. The
  spaces are changed on a page of their own, out of the settings, where the known locations are no longer either. Add
  opens in the space and the project shown. A note's title goes with its text, and the text goes to the bottom of the
  note.

### Fixed

- The web app: in the spaces' settings a person's name and role were drawn over the button beside them, and a name that
  wasn't taken stayed written. A dialog opened again as it closed no longer closes by itself.

## [0.5.0] - 2026-11-23

### Changed

- The release stack serves pallino-web 927501e. In a phone's window the web app has the Android app's frame: the
  header in the space's colour, the sections at the bottom, a small + over the list. Tasks and Notes are its two
  sections, and lists and bookmarks are notes that tabs filter; the spaces are in a selector. A note opens where it was
  left, and on a computer a long one has a timeline of its headings. Nothing changes in the deploy.

### Fixed

- The web app no longer loses the last words typed in a note. After a save the text of before could come back for a
  moment and be saved over them, again and again, with the cursor in two places.

## [0.4.0] - 2026-11-23

### Added

- The web app: with `WEB_DIR` set to pallino-web's build, the server serves it from its own origin, next to the API,
  so an invitation's link opened in a browser opens the app. Without `WEB_DIR` nothing changes.
- The release stack serves the web app: `deploy/compose.yaml` runs pallino-web's image, the one of the commit named in
  `x-web-image`, before the API, and it puts the build in the volume `web_app`, which the API serves with `WEB_DIR`.
  A browser at `PUBLIC_URL` opens the app. The host pulls it with its ghcr.io login, as the server's image; a new web
  app reaches it with a release that names its commit (docs/DEPLOY.md, «App web»).

## [0.3.0] - 2026-11-22

### Breaking

- `deploy/compose.yaml` no longer runs a PostgreSQL of its own: the release runs on a database outside the host
  (Neon), named in `/etc/pallino/pallino.env` by `DATABASE_URL`, now required, and `DIRECT_DATABASE_URL`, the
  direct connection for the migrations and LISTEN/NOTIFY. The `db` service and the `postgres_data` volume are gone,
  and `POSTGRES_*` there is no longer read (deploy/pallino.env.example, docs/DEPLOY.md).

## [0.2.0] - 2026-11-22

### Added

- API keys for programs that act for an account, such as an MCP server: `POST /v1/keys` (with the password), listed,
  renamed and revoked at `/v1/keys`. Each key is granted, space by space, which kinds of content it reaches
  (projects, notes, tasks) and what it may do with each: read, create, edit, organize, rename, complete,
  reschedule, delete. The server keeps only the key's SHA-256; a key leaves a space with the account's membership.
- `/v1/agent/...`: what a key reads and writes, with filtered, paged listings of projects, notes and tasks and one
  route per change. What a key writes reaches the phones and the other members like any change of the account, and
  a note's text it replaces is kept as a version.
- `deploy/`: the released server on a host of its own, kept up to date by doco-cd. When `main` gets a release, it
  runs `migrate` and then the new API from that version's image, with the values that stay out of git in
  `/etc/pallino/pallino.env` (docs/DEPLOY.md).
- Completing a recurring task with a key completes its occurrence as the app does: it comes back on its next date,
  with its habit counted and its subtasks moved along.
- `GET /v1/capabilities` announces `agent`: how many keys an account may have and the actions each kind may be
  granted.
- Migration `015_api_keys` adds the tables `api_keys` and `api_key_grants`: run `migrate` before the new API.

### Fixed

- A phone that asks again for a refresh whose answer it never got (a timeout while the server wakes up, a connection
  cut, the app closed mid-request) gets a new pair instead of losing the session, which made it ask to sign in again
  after a day or so. A refresh token used again after its new pair was used still ends the session. Needs `migrate`
  (014).

## [0.1.0] - 2026-11-18

### Added

- Accounts with a username or an email and a password (Argon2id), sessions renewed for 90 days, logout, profile
  changes, a password change that ends every session, and account deletion with everything the server keeps for it.
- Registration can be closed (`REGISTRATION_MODE=disabled`), and `create-user` makes an account from the command
  line, with the password read from stdin.
- Spaces belong to the account that makes them and sync with `POST /v1/spaces/sync`: the latest change wins,
  deletions too, and what only a phone has is uploaded.
- A space can be shared: the owner invites with a one-time link (`PUBLIC_URL`), members edit its content, leave or
  are removed.
- Projects, notes (with lists, bookmarks and templates) and tasks (with subtasks and who they are for) sync together
  with `POST /v1/sync`, protocol 2: one transaction, only what changed, also in shared spaces.
- A note's earlier texts are kept as versions, and one can be put back.
- Pictures of notes are kept per space (`BLOB_DIR`), travel with their notes, and go 45 days after no note uses them.
- Changes reach the other devices and members at once, through SSE (`GET /v1/events`) and, with
  `FCM_CREDENTIALS_FILE`, Firebase push.
- `GET /v1/capabilities` says what the server can do: the sync protocol, the kinds, sharing, versions, pictures and
  the limits.
- `migrate` applies the schema in order, each file once and checked; after a restore from a backup,
  `migrate rotate-epochs` has every phone sync again from the start without losing what it has.
- Docker Compose with PostgreSQL 18, the migrations and a read-only API container; `/health/live` and
  `/health/ready`, and `/health/live` says which version is running.
- Registration, login, password changes and account deletion are limited to 20 requests a minute per address.

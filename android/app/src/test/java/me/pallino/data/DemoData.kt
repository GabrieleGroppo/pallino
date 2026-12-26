package me.pallino.data

/**
 * The tests' sample data: three spaces with their prompts, projects, places, tasks (with subtasks and note links)
 * and notes. Days count from today. android/demo/pallino-demo.json is the same data, to import for a demo (DemoFileTest
 * keeps the two the same).
 */

val UNIVERSITY = SpaceId("5e0a1c2d-0000-4000-8000-000000000001")
val PERSONAL = SpaceId("5e0a1c2d-0000-4000-8000-000000000002")
val ROTARACT = SpaceId("5e0a1c2d-0000-4000-8000-000000000003")

fun demoSpaces() = listOf(
    Space("University", 0, "The thesis comes first. Exams matter in the weeks before them. Reading groups can wait.", id = UNIVERSITY),
    Space("Personal", 1, "Health and paperwork with a deadline first. Shopping can wait.", id = PERSONAL),
    Space("Rotaract", 2, "The charity dinner is the priority this month. Club meetings can wait.", people = listOf(Person("Luca", "Treasurer"), Person("Marta", "Secretary")), id = ROTARACT),
)

/** The demo task with number [n] (its id in the demo). */
fun demoTask(n: Int) = tid(n)

fun demoPlaces() = listOf(
    Place(PlaceId("9a1d2c3b-4e5f-4a6b-8c7d-0e1f2a3b4c01"), "Home"),
    Place(PlaceId("9a1d2c3b-4e5f-4a6b-8c7d-0e1f2a3b4c02"), "Campus"),
    Place(PlaceId("9a1d2c3b-4e5f-4a6b-8c7d-0e1f2a3b4c03"), "Main library"),
)

// Fixed ids for the demo notes, so demo tasks can point at them.
val NOTE_THESIS = NoteId("6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a01")
val NOTE_DINNER = NoteId("6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a02")
val NOTE_PASSPORT = NoteId("6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a03")
val NOTE_ALGO = NoteId("6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a04")
val NOTE_SPONSORS = NoteId("6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a05")
val NOTE_GIFTS = NoteId("6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a06")
val NOTE_DINNER_IDEAS = NoteId("6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a07")

val PROJECT_THESIS = ProjectId("0b6e3d52-8c1f-4a7e-a2d9-5f4c3b2a1e01")
val PROJECT_EXAMS = ProjectId("0b6e3d52-8c1f-4a7e-a2d9-5f4c3b2a1e02")
val PROJECT_PAPERWORK = ProjectId("0b6e3d52-8c1f-4a7e-a2d9-5f4c3b2a1e03")
val PROJECT_DINNER = ProjectId("0b6e3d52-8c1f-4a7e-a2d9-5f4c3b2a1e04")

fun demoProjects() = listOf(
    Project(PROJECT_THESIS, UNIVERSITY, "Thesis"),
    Project(PROJECT_EXAMS, UNIVERSITY, "Exams"),
    Project(PROJECT_PAPERWORK, PERSONAL, "Paperwork"),
    Project(PROJECT_DINNER, ROTARACT, "Charity dinner"),
)

fun demoTasks() = listOf(
    Task(demoTask(1), UNIVERSITY, "Submit Machine Learning assignment", "Report + notebook, PDF only", inDays(0), "9:00 PM", deadline = inDays(2), deadlineTime = "11:59 PM", prio = 1, tags = listOf("ml"), projectId = PROJECT_EXAMS),
    Task(demoTask(2), ROTARACT, "Finalize charity dinner menu", "Confirm vegetarian options with the caterer", inDays(0), "6:00 PM", prio = 1, tags = listOf("dinner"), who = "Luca", noteId = NOTE_DINNER, projectId = PROJECT_DINNER),
    Task(demoTask(3), PERSONAL, "Call the dentist", day = inDays(0), time = "5:30 PM", prio = 3),
    Task(demoTask(4), UNIVERSITY, "Study for Algorithms midterm", "Chapters 4–7 and past papers", inDays(1), "10:00 AM", deadline = inDays(3), prio = 2, tags = listOf("exam"), noteId = NOTE_ALGO, projectId = PROJECT_EXAMS),
    Task(demoTask(5), ROTARACT, "Send sponsor reminder emails", day = inDays(1), prio = 2, tags = listOf("sponsors"), who = ME, noteId = NOTE_SPONSORS, projectId = PROJECT_DINNER),
    Task(demoTask(6), PERSONAL, "Renew passport", "Book a slot online, bring two photos", inDays(4), prio = 2, tags = listOf("admin"), noteId = NOTE_PASSPORT, projectId = PROJECT_PAPERWORK),
    Task(demoTask(7), UNIVERSITY, "Email Prof. Rossi about thesis topic", day = inDays(4), prio = 3, tags = listOf("thesis"), noteId = NOTE_THESIS, projectId = PROJECT_THESIS),
    Task(demoTask(8), PERSONAL, "Buy a birthday gift for Marta", noteId = NOTE_GIFTS),
    Task(demoTask(9), ROTARACT, "Book venue for club meeting", tags = listOf("meetings"), who = "Marta"),
    Task(demoTask(17), UNIVERSITY, "Prepare slides for the reading group", day = inDays(3), tags = listOf("reading")),
    Task(demoTask(10), UNIVERSITY, "Ask Prof. Rossi about datasets", day = inDays(2), prio = 3, noteId = NOTE_THESIS, projectId = PROJECT_THESIS),
    // subtasks (one level only): they take the parent's tags and project
    Task(demoTask(11), UNIVERSITY, "Chapters 4–5", day = inDays(0), tags = listOf("exam"), done = true, parentId = demoTask(4), projectId = PROJECT_EXAMS),
    Task(demoTask(12), UNIVERSITY, "Chapters 6–7", day = inDays(0), tags = listOf("exam"), parentId = demoTask(4), projectId = PROJECT_EXAMS),
    Task(demoTask(13), UNIVERSITY, "Past papers 2022–2024", day = inDays(1), prio = 2, tags = listOf("exam"), parentId = demoTask(4), projectId = PROJECT_EXAMS),
    Task(demoTask(14), ROTARACT, "Choose the vegetarian main", day = inDays(0), tags = listOf("dinner"), parentId = demoTask(2), projectId = PROJECT_DINNER),
    Task(demoTask(15), ROTARACT, "Confirm the dessert", day = inDays(0), tags = listOf("dinner"), parentId = demoTask(2), projectId = PROJECT_DINNER),
    Task(demoTask(16), ROTARACT, "Ask Luca for the tiramisù recipe", day = inDays(0), tags = listOf("dinner"), who = "Luca", parentId = demoTask(2), projectId = PROJECT_DINNER),
)

fun demoNotes() = listOf(
    Note(NOTE_THESIS, UNIVERSITY, "Thesis ideas", "- Federated learning on edge devices\n- Privacy budget **trade-offs**\n- [ ] Ask Prof. Rossi about datasets",
        pinned = true, tags = listOf("thesis", "research"), projectId = PROJECT_THESIS),
    Note(NOTE_DINNER, ROTARACT, "Charity dinner – menu", "- [x] Taste the starters with the caterer\n- [ ] Choose the vegetarian main\n\nDessert: **tiramisù** or fruit",
        pinned = true, tags = listOf("dinner"), projectId = PROJECT_DINNER),
    Note(NOTE_PASSPORT, PERSONAL, "Passport renewal", "Book the slot online. Bring **two photos** and the old passport.", projectId = PROJECT_PAPERWORK),
    Note(NOTE_ALGO, UNIVERSITY, "Algorithms – midterm topics", "1. Greedy and dynamic programming\n2. Shortest paths\n3. Max flow", tags = listOf("exam"), projectId = PROJECT_EXAMS),
    Note(NOTE_SPONSORS, ROTARACT, "Sponsors to contact", "- Bakery near the station\n- Bookshop on the main square\n- University bar", tags = listOf("sponsors", "dinner"), projectId = PROJECT_DINNER),
    Note(NOTE_GIFTS, PERSONAL, "Gift ideas for Marta", "- Film camera\n- Cooking class"),
    // close to "Charity dinner – menu", to show merging similar notes
    Note(NOTE_DINNER_IDEAS, ROTARACT, "Dinner menu ideas", "- Vegetarian main: mushroom risotto\n- [ ] Choose the vegetarian main\n- Dessert: tiramisù\n- Ask the caterer for a tasting", tags = listOf("dinner"), projectId = PROJECT_DINNER),
)

/** A store with the sample data, as after importing android/demo/pallino-demo.json. */
fun demoStore(persistence: Persistence? = null): DataEditor =
    editor(persistence).apply { replaceAll(demoTasks(), demoNotes(), null, demoSpaces(), demoProjects(), demoPlaces()) }

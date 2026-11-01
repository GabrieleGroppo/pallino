package com.gabriele.pallino.data

/**
 * The tests' sample data: three spaces with their prompts, projects, places, tasks (with subtasks and note links)
 * and notes. Days count from today. demo/pallino-demo.json is the same data, to import for a demo (DemoFileTest
 * keeps the two the same).
 */

fun demoSpaces() = listOf(
    Space("University", 0, "The thesis comes first. Exams matter in the weeks before them. Reading groups can wait."),
    Space("Personal", 1, "Health and paperwork with a deadline first. Shopping can wait."),
    Space("Rotaract", 2, "The charity dinner is the priority this month. Club meetings can wait.", people = listOf(Person("Luca", "Treasurer"), Person("Marta", "Secretary"))),
)

fun demoPlaces() = listOf(
    Place("9a1d2c3b-4e5f-4a6b-8c7d-0e1f2a3b4c01", "Home"),
    Place("9a1d2c3b-4e5f-4a6b-8c7d-0e1f2a3b4c02", "Campus"),
    Place("9a1d2c3b-4e5f-4a6b-8c7d-0e1f2a3b4c03", "Main library"),
)

// Fixed ids for the demo notes, so demo tasks can point at them.
const val NOTE_THESIS = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a01"
const val NOTE_DINNER = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a02"
const val NOTE_PASSPORT = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a03"
const val NOTE_ALGO = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a04"
const val NOTE_SPONSORS = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a05"
const val NOTE_GIFTS = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a06"
const val NOTE_DINNER_IDEAS = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a07"

const val PROJECT_THESIS = "0b6e3d52-8c1f-4a7e-a2d9-5f4c3b2a1e01"
const val PROJECT_EXAMS = "0b6e3d52-8c1f-4a7e-a2d9-5f4c3b2a1e02"
const val PROJECT_PAPERWORK = "0b6e3d52-8c1f-4a7e-a2d9-5f4c3b2a1e03"
const val PROJECT_DINNER = "0b6e3d52-8c1f-4a7e-a2d9-5f4c3b2a1e04"

fun demoProjects() = listOf(
    Project(PROJECT_THESIS, 0, "Thesis"),
    Project(PROJECT_EXAMS, 0, "Exams"),
    Project(PROJECT_PAPERWORK, 1, "Paperwork"),
    Project(PROJECT_DINNER, 2, "Charity dinner"),
)

fun demoTasks() = listOf(
    Task(1, 0, "Submit Machine Learning assignment", "Report + notebook, PDF only", inDays(0), "9:00 PM", deadline = inDays(2), deadlineTime = "11:59 PM", prio = 1, tags = listOf("ml"), projectId = PROJECT_EXAMS),
    Task(2, 2, "Finalize charity dinner menu", "Confirm vegetarian options with the caterer", inDays(0), "6:00 PM", prio = 1, tags = listOf("dinner"), who = "Luca", noteId = NOTE_DINNER, projectId = PROJECT_DINNER),
    Task(3, 1, "Call the dentist", day = inDays(0), time = "5:30 PM", prio = 3),
    Task(4, 0, "Study for Algorithms midterm", "Chapters 4–7 and past papers", inDays(1), "10:00 AM", deadline = inDays(3), prio = 2, tags = listOf("exam"), noteId = NOTE_ALGO, projectId = PROJECT_EXAMS),
    Task(5, 2, "Send sponsor reminder emails", day = inDays(1), prio = 2, tags = listOf("sponsors"), who = ME, noteId = NOTE_SPONSORS, projectId = PROJECT_DINNER),
    Task(6, 1, "Renew passport", "Book a slot online, bring two photos", inDays(4), prio = 2, tags = listOf("admin"), noteId = NOTE_PASSPORT, projectId = PROJECT_PAPERWORK),
    Task(7, 0, "Email Prof. Rossi about thesis topic", day = inDays(4), prio = 3, tags = listOf("thesis"), noteId = NOTE_THESIS, projectId = PROJECT_THESIS),
    Task(8, 1, "Buy a birthday gift for Marta", noteId = NOTE_GIFTS),
    Task(9, 2, "Book venue for club meeting", tags = listOf("meetings"), who = "Marta"),
    Task(17, 0, "Prepare slides for the reading group", day = inDays(3), tags = listOf("reading")),
    Task(10, 0, "Ask Prof. Rossi about datasets", day = inDays(2), prio = 3, noteId = NOTE_THESIS, projectId = PROJECT_THESIS),
    // subtasks (one level only): they take the parent's tags and project
    Task(11, 0, "Chapters 4–5", day = inDays(0), tags = listOf("exam"), done = true, parentId = 4, projectId = PROJECT_EXAMS),
    Task(12, 0, "Chapters 6–7", day = inDays(0), tags = listOf("exam"), parentId = 4, projectId = PROJECT_EXAMS),
    Task(13, 0, "Past papers 2022–2024", day = inDays(1), prio = 2, tags = listOf("exam"), parentId = 4, projectId = PROJECT_EXAMS),
    Task(14, 2, "Choose the vegetarian main", day = inDays(0), tags = listOf("dinner"), parentId = 2, projectId = PROJECT_DINNER),
    Task(15, 2, "Confirm the dessert", day = inDays(0), tags = listOf("dinner"), parentId = 2, projectId = PROJECT_DINNER),
    Task(16, 2, "Ask Luca for the tiramisù recipe", day = inDays(0), tags = listOf("dinner"), who = "Luca", parentId = 2, projectId = PROJECT_DINNER),
)

fun demoNotes() = listOf(
    Note(NOTE_THESIS, 0, "Thesis ideas", "- Federated learning on edge devices\n- Privacy budget ==trade-offs==\n- [ ] Ask Prof. Rossi about datasets",
        pinned = true, tags = listOf("thesis", "research"), projectId = PROJECT_THESIS),
    Note(NOTE_DINNER, 2, "Charity dinner – menu", "- [x] Taste the starters with the caterer\n- [ ] Choose the vegetarian main\n\nDessert: **tiramisù** or fruit",
        pinned = true, tags = listOf("dinner"), projectId = PROJECT_DINNER),
    Note(NOTE_PASSPORT, 1, "Passport renewal", "Book the slot online. Bring ==two photos== and the old passport.", projectId = PROJECT_PAPERWORK),
    Note(NOTE_ALGO, 0, "Algorithms – midterm topics", "1. Greedy and dynamic programming\n2. Shortest paths\n3. Max flow", tags = listOf("exam"), projectId = PROJECT_EXAMS),
    Note(NOTE_SPONSORS, 2, "Sponsors to contact", "- Bakery near the station\n- Bookshop on the main square\n- University bar", tags = listOf("sponsors", "dinner"), projectId = PROJECT_DINNER),
    Note(NOTE_GIFTS, 1, "Gift ideas for Marta", "- Film camera\n- Cooking class"),
    // close to "Charity dinner – menu", to show merging similar notes
    Note(NOTE_DINNER_IDEAS, 2, "Dinner menu ideas", "- Vegetarian main: mushroom risotto\n- [ ] Choose the vegetarian main\n- Dessert: tiramisù\n- Ask the caterer for a tasting", tags = listOf("dinner"), projectId = PROJECT_DINNER),
)

/** A store with the sample data, as after importing demo/pallino-demo.json. */
fun demoStore(persistence: Persistence? = null): AppStore =
    AppStore(persistence).apply { replaceAll(demoTasks(), demoNotes(), null, demoSpaces(), demoProjects(), demoPlaces()) }

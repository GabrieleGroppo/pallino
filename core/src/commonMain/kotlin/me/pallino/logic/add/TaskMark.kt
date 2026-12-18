// Adapted from Pallino Android (a591c29), AGPL-3.0-or-later. See LICENSE.
package me.pallino.logic.add

/** What a stretch of a task's text is read as ([TaskParse.marks]): Add shows each in its colour as it is typed. */
enum class TaskMark { Day, Time, Priority, Tag, Project, Person, Duration, Deadline, Reminder, Repeat, Place }

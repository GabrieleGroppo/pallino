package com.gabriele.pallino.data

import java.util.UUID

/*
 * Ids are opaque: a UUID for everything made on this phone, whatever an import kept. Nobody parses them, orders by
 * them or does arithmetic on them; a list's order is its own (the position of a row), so moving something never
 * changes what points to it.
 */

@JvmInline value class TaskId(val value: String) {
    companion object { fun new() = TaskId(UUID.randomUUID().toString()) }
}

@JvmInline value class NoteId(val value: String) {
    companion object { fun new() = NoteId(UUID.randomUUID().toString()) }
}

@JvmInline value class SpaceId(val value: String) {
    companion object { fun new() = SpaceId(UUID.randomUUID().toString()) }
}

@JvmInline value class ProjectId(val value: String) {
    companion object { fun new() = ProjectId(UUID.randomUUID().toString()) }
}

@JvmInline value class PlaceId(val value: String) {
    companion object { fun new() = PlaceId(UUID.randomUUID().toString()) }
}

/**
 * A small number standing for a task where Android needs an Int (a notification's id, a pending intent's request
 * code). Two tasks may share one in very rare cases: a notification then replaces the other's.
 */
val TaskId.notificationKey: Int get() = value.hashCode() and 0x0FFFFFFF

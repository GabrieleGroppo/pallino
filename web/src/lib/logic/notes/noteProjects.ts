import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import { tagKey } from '$lib/logic/pool/PoolLine';
import { projectSlug } from '$lib/logic/tasks/TaskLanguage';
import { replaceInProse } from './markdownBlocks';
import { isTagLine, noteTags } from './NoteLanguage';

/*
 * A note belongs to one project, or to none: the one it is in (Note.projectId), as a task; without it, the first of its
 * tags that calls up a project of its space, as "#" does everywhere. The other tags are left as they are, and say nothing.
 * Android has the same rules (logic/notes/NoteProjects.kt): core/contracts/note-projects.json is what both have to do.
 */

/** The one of [projects] a note of [space] is in: [chosen], or the first its [tags] call up. */
export function projectOfNote(space: SpaceId, chosen: ProjectId | null, tags: string[], projects: Project[]): Project | null {
	if (chosen == null && tags.length === 0) return null;
	const here = projects.filter((p) => p.space === space);
	const own = here.find((p) => p.id === chosen);
	if (own) return own;
	for (const key of tags.map(tagKey)) {
		const called = here.find((p) => tagKey(p.name) === key);
		if (called) return called;
	}
	return null;
}

/** Whether [tag] calls up one of [projects]: it is kept apart from a note's text, where no other tag is. */
export function callsUp(tag: string, projects: Project[]): boolean {
	const key = tagKey(tag);
	return projects.some((p) => tagKey(p.name) === key);
}

/** A note's project, tags and text, as its project is chosen. */
export type NotePlaces = Pick<Note, 'projectId' | 'tags' | 'body'>;

/** [places] in [project] alone: the tags kept apart from the text for others of [projects] go; what is written stays. */
export function inProject(places: NotePlaces, project: Project, projects: Project[]): NotePlaces {
	return { ...outOfProjects(places, projects), projectId: project.id };
}

/** [places] once the note leaves the space of [projects]: they stay there, and the text is as it was. */
export function outOfProjects(places: NotePlaces, projects: Project[]): NotePlaces {
	const written = new Set(noteTags(places.body).map(tagKey));
	return { body: places.body, projectId: null, tags: places.tags.filter((t) => written.has(tagKey(t)) || !callsUp(t, projects)) };
}

/**
 * [places] in none of [projects]. Where the text calls one up, only the "#" goes, so that the sentence stays; on a line
 * of tags alone, the tag does.
 */
export function inNoProject(places: NotePlaces, projects: Project[]): NotePlaces {
	const body = noteTags(places.body)
		.filter((t) => callsUp(t, projects))
		.reduce(withoutHash, places.body);
	return { projectId: null, tags: places.tags.filter((t) => !callsUp(t, projects)), body };
}

const escaped = (s: string) => s.replace(/[\\^$.*+?()[\]{}|/]/g, '\\$&');
const hashOf = (tag: string) => new RegExp(`(?<![\\w#&/])#(?=${escaped(tag)}(?![\\p{L}\\p{N}_-]))`, 'giu');
const wordOf = (tag: string) => new RegExp(`(?<![\\w#&/])#${escaped(tag)}(?![\\p{L}\\p{N}_-])`, 'giu');

function withoutHash(text: string, tag: string): string {
	const sentences = text.split('\n').filter((l) => !isTagLine(l));
	if (!noteTags(sentences.join('\n')).some((t) => t.toLowerCase() === tag.toLowerCase())) return withoutTagWritten(text, tag);
	return replaceInProse(text, hashOf(tag), () => '');
}

/**
 * [text] without #[tag], wherever it is written (logic/notes/NoteInserts.kt): the spaces it leaves collapse, and a line
 * that held only tags goes when it is left empty. The indent of a list item stays.
 */
export function withoutTagWritten(text: string, tag: string): string {
	// a #word in a link or a web address isn't the tag
	const without = replaceInProse(text, wordOf(tag), () => '').split('\n');
	return text
		.split('\n')
		.flatMap((line, i) => {
			if (without[i] === line) return [line];
			const indent = /^[ \t]*/.exec(line)![0];
			const rest = without[i].slice(indent.length).replace(/[ \t]{2,}/g, ' ').trim();
			return rest === '' ? [] : [indent + rest];
		})
		.join('\n')
		.replace(/\n{3,}/g, '\n\n')
		.trimEnd();
}

/** [note] once [old], a project it is in by a tag, is called [name]: its tag is the new name, in its text too. */
export function withProjectRenamed<N extends Pick<Note, 'tags' | 'body'>>(note: N, old: string, name: string): N {
	const key = tagKey(old);
	if (tagKey(name) === key || !note.tags.some((t) => tagKey(t) === key)) return note;
	const slug = projectSlug(name);
	const body = noteTags(note.body)
		.filter((t) => tagKey(t) === key)
		.reduce((text, tag) => replaceInProse(text, wordOf(tag), () => `#${slug}`), note.body);
	return { ...note, body, tags: note.tags.map((t) => (tagKey(t) === key ? slug : t)) };
}

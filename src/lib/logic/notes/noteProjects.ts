import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import { MAX_TAGS } from '$lib/data/tasks/Task';
import { tagKey } from '$lib/logic/pool/PoolLine';
import { projectSlug } from '$lib/logic/tasks/TaskLanguage';
import { replaceInProse } from './markdownBlocks';
import { isTagLine, noteTags } from './NoteLanguage';

/*
 * Port of logic/notes/NoteProjects.kt. A note belongs to one project or more. The first is the one it is in
 * (Note.projectId), as a task; the others are the tags that call up a project of its space, as "#" does everywhere:
 * written in its text, or kept apart from it. So nothing changes in the database, in the files and in what is synced.
 */

/** How many projects a note can be in: the one it is in, and one for each of its tags. */
export const MAX_NOTE_PROJECTS = 1 + MAX_TAGS;

/** The [projects] a note of [space] is in: [first], then those its [tags] call up. */
export function projectsOfNote(space: SpaceId, first: ProjectId | null, tags: string[], projects: Project[]): Project[] {
	if (first == null && tags.length === 0) return [];
	const here = projects.filter((p) => p.space === space);
	const own = here.find((p) => p.id === first);
	const others = tags.map(tagKey).flatMap((key) => here.find((p) => p.id !== first && tagKey(p.name) === key) ?? []);
	return [...new Set([...(own ? [own] : []), ...others])];
}

/** Whether [tag] calls up one of [projects]: it is kept apart from a note's text, where no other tag is. */
export function callsUp(tag: string, projects: Project[]): boolean {
	const key = tagKey(tag);
	return projects.some((p) => tagKey(p.name) === key);
}

/** A note's project, tags and text, after a project was added to it or taken away. */
export type NotePlaces = Pick<Note, 'projectId' | 'tags' | 'body'>;

/** [places] with [project] too; as they are when it is there already, or there is no room for one more. */
export function withProject(places: NotePlaces, project: Project): NotePlaces {
	if (places.projectId === project.id || callsUpAny(places.tags, project)) return places;
	if (places.projectId == null) return { ...places, projectId: project.id };
	if (places.tags.length >= MAX_TAGS) return places;
	return { ...places, tags: [...places.tags, projectSlug(project.name)] };
}

const callsUpAny = (tags: string[], project: Project) => tags.some((t) => callsUp(t, [project]));

/**
 * [places] without [project]; one of [others] called up by a tag takes the first place left empty. Where the text calls
 * it up, only the "#" goes, so that the sentence stays; on a line of tags alone, the tag does.
 */
export function withoutProject(places: NotePlaces, project: Project, others: Project[]): NotePlaces {
	const key = tagKey(project.name);
	const body = noteTags(places.body)
		.filter((t) => tagKey(t) === key)
		.reduce(withoutHash, places.body);
	const tags = places.tags.filter((t) => tagKey(t) !== key);
	if (places.projectId !== project.id) return { projectId: places.projectId, tags, body };
	const inText = new Set(noteTags(body).map(tagKey));
	// one written in the text is there by itself: only one kept apart can move up
	const next = tags.find((t) => !inText.has(tagKey(t)) && callsUp(t, others));
	const first = next == null ? null : (others.find((p) => tagKey(p.name) === tagKey(next))?.id ?? null);
	return { projectId: first, tags: tags.filter((t) => t !== next), body };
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

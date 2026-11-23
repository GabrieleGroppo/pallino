import { app } from '$lib/app/AppContainer';
import { lastSection, sectionOf } from '$lib/ui/navigation';

/**
 * Runs before the first page is drawn: the database worker starts, and the queries the first screen needs leave now,
 * while the page's code is still loading (the threshold is the first list with its data in under a second). The
 * frame needs counts, not the tasks or the notes; the screen opened needs its own list, and only that one.
 */
export function init() {
	const a = app();
	const keep = () => {};
	a.settings.observeValues().subscribe(keep);
	a.spaces.observeSpaces().subscribe(keep);
	a.projects.observeProjects().subscribe(keep);
	a.tasks.observeTaskCounts().subscribe(keep);
	a.notes.observeNoteCounts().subscribe(keep);
	const path = location.pathname;
	const section = path === '/' ? lastSection() : sectionOf(path);
	if (section === 'tasks') {
		a.places.observePlaces().subscribe(keep);
		a.tasks.observeTasks().subscribe(keep);
	} else if (section != null) {
		a.notes.observeNoteHeaders().subscribe(keep);
		a.notes.observeEdits().subscribe(keep);
	}
}

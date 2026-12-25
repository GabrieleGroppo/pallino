import { app } from '$lib/app/AppContainer';
import { sectionOf } from '$lib/ui/navigation';

/**
 * Runs before the first page is drawn: the database worker starts, and the queries the first screen needs leave now,
 * while the page's code is still loading (the threshold is the first list with its data in under a second). The frame
 * reads the tasks and counts the notes; Notes needs its own list too.
 */
export function init() {
	const a = app();
	const keep = () => {};
	a.settings.observeValues().subscribe(keep);
	a.spaces.observeSpaces().subscribe(keep);
	a.projects.observeProjects().subscribe(keep);
	a.tasks.observeTasks().subscribe(keep);
	a.notes.observeNoteCounts().subscribe(keep);
	if (sectionOf(location.pathname) === 'notes') {
		a.notes.observeNoteHeaders().subscribe(keep);
		a.notes.observeEdits().subscribe(keep);
	}
}

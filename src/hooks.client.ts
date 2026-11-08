import { app } from '$lib/app/AppContainer';

/**
 * Runs before the first page is drawn: the database worker starts, and the queries the first screen needs leave now,
 * while the page's code is still loading (the threshold is the Tasks list with its data in under a second).
 */
export function init() {
	const a = app();
	const keep = () => {};
	a.settings.observeValues().subscribe(keep);
	a.spaces.observeSpaces().subscribe(keep);
	a.projects.observeProjects().subscribe(keep);
	a.places.observePlaces().subscribe(keep);
	a.tasks.observeTasks().subscribe(keep);
}

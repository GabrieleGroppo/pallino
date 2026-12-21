/*
 * The parts of Home (data/settings/HomeSection.kt). A phone's are in the settings under the Android app's key, so a
 * backup moves them between the two; what only that app has (Pallino's card, the shortcuts, Focus) isn't drawn here, and
 * stays in the list it is saved in. A computer's Home has more room, and a choice of its own.
 */

/** A Home that is chosen apart: the key its parts are saved under, in their order and joined by commas, and those it starts with. */
export interface HomeLayout {
	key: string;
	usual: string;
}
export const PHONE_HOME: HomeLayout = { key: 'homeSections', usual: 'shortcuts,overdue,today,next,recent' };
export const DESKTOP_HOME: HomeLayout = { key: 'homeSectionsDesktop', usual: 'folders,today,recent' };

export type HomeSection = 'overdue' | 'today' | 'next' | 'recent' | 'unfinished';

/** The parts the web draws, as Home's sheet lists them. */
export const HOME_SECTION_LABELS: { key: HomeSection; label: string; detail: string }[] = [
	{ key: 'overdue', label: 'Overdue', detail: 'Open tasks whose day or deadline has gone' },
	{ key: 'today', label: 'Today', detail: 'What is due today' },
	{ key: 'next', label: 'Coming up', detail: 'The next six days' },
	{ key: 'recent', label: 'Recent notes', detail: 'The notes you wrote last' },
	{ key: 'unfinished', label: 'Notes to finish', detail: 'Notes with items still to tick' }
];

/** The folders over a computer's parts. */
export const HOME_FOLDERS = 'folders';

/** Every part, in the order they start in. */
const ORDER = ['pallino', HOME_FOLDERS, 'shortcuts', 'focus', 'overdue', 'today', 'next', 'recent', 'unfinished'];

/** The keys saved, all of them: none is a choice too. */
function saved(value: string): string[] {
	return [...new Set(value.split(',').map((k) => k.trim()).filter(Boolean))];
}

export const hasHomeFolders = (value: string) => saved(value).includes(HOME_FOLDERS);

/** The parts of [value] the web draws, in their order. */
export function readHomeSections(value: string): HomeSection[] {
	return saved(value).filter((k): k is HomeSection => HOME_SECTION_LABELS.some((s) => s.key === k));
}

/** [value] with [section] shown, or not: put back, it goes after the ones that come before it. */
export function withHomeSection(value: string, section: HomeSection | typeof HOME_FOLDERS, shown: boolean): string {
	const keys = saved(value).filter((k) => k !== section);
	if (shown) keys.splice(keys.findLastIndex((k) => ORDER.indexOf(k) >= 0 && ORDER.indexOf(k) < ORDER.indexOf(section)) + 1, 0, section);
	return keys.join(',');
}

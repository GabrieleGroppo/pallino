import type { ProjectIconKey } from '$lib/logic/projects/projectIcons';

/*
 * How a project's icon (Project.icon, one of PROJECT_ICONS) is drawn (ui/projects/ProjectIcons.kt and Icons.kt):
 * 24 × 24 with a 2 px stroke, as Icon.svelte's. Icon.svelte has each under "project-<key>"; a folder when it has none.
 */

const c = (cx: number, cy: number, r: number) => `<circle cx="${cx}" cy="${cy}" r="${r}"/>`;
const p = (d: string) => `<path d="${d}"/>`;

export const PROJECT_PATHS: Record<ProjectIconKey, string> = {
	book: p('M4 19.5A2.5 2.5 0 0 1 6.5 17H20V3H6.5A2.5 2.5 0 0 0 4 5.5zM4 19.5A2.5 2.5 0 0 0 6.5 22H20v-5'),
	school: p('M22 10L12 5 2 10l10 5zM6 12v5c3 2 9 2 12 0v-5M22 10v6'),
	briefcase: p('M4 8h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1zM8 8V5a1 1 0 0 1 1-1h6a1 1 0 0 1 1 1v3M3 13h18'),
	code: p('M8 7l-5 5 5 5M16 7l5 5-5 5M14 4l-4 16'),
	lab: p('M8.5 3h7M10 3v14.5a2 2 0 0 0 4 0V3M10 12h4'),
	idea: p('M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.5 1.1 1.3 1.1 2.2h5c0-.9.4-1.7 1.1-2.2A6 6 0 0 0 12 3z'),
	chart: p('M4 4v16h16M8 16v-4M12 16V8M16 16v-6'),
	money: c(12, 12, 9) + p('M15 9.5c-.5-1-1.6-1.5-3-1.5-1.7 0-3 .8-3 2s1.3 1.7 3 2 3 .8 3 2-1.3 2-3 2c-1.4 0-2.5-.5-3-1.5M12 6.5V8M12 16v1.5'),
	people: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c0-3.5 3-5.5 6.5-5.5s6.5 2 6.5 5.5"/><path d="M16 4.6a3.5 3.5 0 0 1 0 6.8M18 14.8c2 .6 3.5 2.3 3.5 5.2"/>',
	calendar: p('M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM4 10h16M8 3v4M16 3v4'),
	home: p('M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z'),
	heart: p('M12 20s-7.5-4.6-9.2-9.3A4.8 4.8 0 0 1 12 7.2a4.8 4.8 0 0 1 9.2 3.5C19.5 15.4 12 20 12 20z'),
	fitness: p('M6 7v10M18 7v10M3 10v4M21 10v4M6 12h12'),
	leaf: p('M5 21C5 12 10 5.5 20 4c-.5 10-6.5 16-15 17zM5 21l8-8'),
	music: p('M9 18V5l11-2v13') + c(6, 18, 3) + c(17, 16, 3),
	camera: p('M5 7h2l2-3h6l2 3h2a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z') + c(12, 13, 3.5),
	palette:
		p('M12 3a9 9 0 1 0 0 18c1 0 1.5-.7 1.5-1.5 0-1.1-1-1.4-1-2.4 0-1 .8-2.1 2-2.1H17a4 4 0 0 0 4-4c0-4.4-4-8-9-8z') +
		'<g fill="currentColor" stroke="none">' + c(7.5, 11, 1.3) + c(10.5, 7, 1.3) + c(15.5, 7.5, 1.3) + '</g>',
	travel: p('M21 3L10 14M21 3l-7 18-4-7-7-4z'),
	shopping: p('M3 4h2l2.5 11h11L21 7H6.4') + c(9, 19.5, 1.5) + c(17, 19.5, 1.5),
	gift: p('M4 11h16v10H4zM3 7h18v4H3zM12 7v14M12 7C11 4 7 3 7 5.5S10 7 12 7zM12 7c1-3 5-4 5-1.5S14 7 12 7z'),
	globe: c(12, 12, 9) + p('M3 12h18M12 3c2.4 2.5 3.5 5.5 3.5 9s-1.1 6.5-3.5 9c-2.4-2.5-3.5-5.5-3.5-9s1.1-6.5 3.5-9z'),
	rocket: p('M5 15c-1.5 1.5-2 5-2 5s3.5-.5 5-2M9 15l-3-3c1-4 5-9 13-9 0 8-5 12-9 13z') + c(15, 9, 1.5),
	trophy: p('M8 4h8v6a4 4 0 0 1-8 0zM8 6H5v1a3 3 0 0 0 3 3M16 6h3v1a3 3 0 0 1-3 3M12 14v4M8 21h8M9 18h6'),
	star: p('M12 3l2.8 5.7 6.2.9-4.5 4.4 1.1 6.2L12 17.3l-5.6 2.9 1.1-6.2L3 9.6l6.2-.9z')
};

/** The name Icon.svelte draws for a project's icon [key]: the folder for none, or for a key this version doesn't know. */
export function projectIconName(key: string | null | undefined): string {
	return key && key in PROJECT_PATHS ? `project-${key}` : 'folder';
}

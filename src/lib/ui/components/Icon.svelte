<script lang="ts" module>
	import { PROJECT_PATHS } from '$lib/ui/projects/projectIcons';
	/** The design's icons (24 × 24, drawn with a 2 px stroke). */
	export const PATHS: Record<string, string> = {
		plus: '<path d="M12 5v14M5 12h14"/>',
		cloud: '<path d="M7 18h10a4 4 0 0 0 .6-7.96A6 6 0 0 0 6.2 9.2 4.5 4.5 0 0 0 7 18z"/>',
		people: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c0-3.5 3-5.5 6.5-5.5s6.5 2 6.5 5.5"/><path d="M16 4.6a3.5 3.5 0 0 1 0 6.8M18 14.8c2.2.6 3.5 2.4 3.5 5.2"/>',
		copy: '<rect x="8" y="8" width="13" height="13" rx="2"/><path d="M16 8V5a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h3"/>',
		history: '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5M12 7v5l3 2"/>',
		logout: '<path d="M15 4h4a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1h-4M10 17l5-5-5-5M15 12H3"/>',
		menu: '<path d="M4 6h16M4 12h16M4 18h16"/>',
		home: '<path d="m3 10 9-7 9 7v10H3zM9 20v-6h6v6"/>',
		search: '<circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/>',
		tasks: '<path d="M3 6l2 2 3-3M3 13l2 2 3-3M11 6h10M11 13h10M11 19h10"/>',
		notes: '<path d="M14 3H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V9z"/><path d="M14 3v6h6M8 13h8M8 17h6"/>',
		lists: '<path d="M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01"/>',
		layers: '<path d="M12 3l9 5-9 5-9-5z"/><path d="M3 13l9 5 9-5"/>',
		inbox: '<path d="M3 13l3-8h12l3 8v5a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><path d="M3 13h5l1.5 3h5L16 13h5"/>',
		folder: '<path d="M3 6a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
		chevronDown: '<path d="M6 9l6 6 6-6"/>',
		chevronRight: '<path d="M9 6l6 6-6 6"/>',
		chevronLeft: '<path d="M15 6l-6 6 6 6"/>',
		chevronUp: '<path d="M6 15l6-6 6 6"/>',
		arrowDown: '<path d="M12 4v15M6 13l6 6 6-6"/>',
		arrowUp: '<path d="M12 20V5M6 11l6-6 6 6"/>',
		arrowLeft: '<path d="M20 12H5M11 6l-6 6 6 6"/>',
		arrowRight: '<path d="M4 12h15M13 6l6 6-6 6"/>',
		unfold: '<path d="M8 9l4-4 4 4M8 15l4 4 4-4"/>',
		send: '<path d="M12 20V5M6 11l6-6 6 6"/>',
		all: '<rect x="4" y="4" width="7" height="7" rx="2"/><rect x="13" y="4" width="7" height="7" rx="2"/><rect x="4" y="13" width="7" height="7" rx="2"/><rect x="13" y="13" width="7" height="7" rx="2"/>',
		template: '<path d="M8 3h9a2 2 0 0 1 2 2v11"/><rect x="4" y="7" width="11" height="14" rx="2"/><path d="M7 12h5M7 16h5"/>',
		taskCircle: '<circle cx="12" cy="12" r="9"/><path d="M8 12.5l2.7 2.7L16 9.5"/>',
		star: '<path d="M12 3l2.8 5.7 6.2.9-4.5 4.4 1.1 6.2L12 17.3l-5.6 2.9 1.1-6.2L3 9.6l6.2-.9z"/>',
		filters: '<path d="M4 7h16M7 12h10M10 17h4"/>',
		clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
		calendar: '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/>',
		flag: '<path d="M5 21V4h11l-1.5 4L16 12H5" fill="currentColor"/>',
		deadline: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1.6" fill="currentColor"/>',
		alarm: '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2 2M5 3L2 6M19 3l3 3"/>',
		bell: '<path d="M6 16v-5a6 6 0 0 1 12 0v5l2 2H4z"/><path d="M10 21h4"/>',
		hourglass: '<path d="M7 3h10M7 21h10M8 3c0 5 8 5 8 9s-8 4-8 9M16 3c0 5-8 5-8 9"/>',
		tag: '<path d="M3 12V4h8l10 10-8 8z"/><path d="M7.5 7.5h.01"/>',
		person: '<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 4-6 8-6s8 2 8 6"/>',
		repeat: '<path d="M17 2l4 4-4 4"/><path d="M3 11V9a3 3 0 0 1 3-3h15M7 22l-4-4 4-4"/><path d="M21 13v2a3 3 0 0 1-3 3H3"/>',
		note: '<path d="M14 3H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V9z"/><path d="M14 3v6h6"/>',
		archive: '<rect x="3" y="4" width="18" height="5" rx="1"/><path d="M5 9v10a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V9M10 13h4"/>',
		edit: '<path d="M4 20h4L19 9l-4-4L4 16z"/>',
		trash: '<path d="M4 7h16M9 7V4h6v3M6 7l1 14h10l1-14M10 11v6M14 11v6"/>',
		close: '<path d="M6 6l12 12M18 6L6 18"/>',
		check: '<path d="M5 12l5 5 9-10"/>',
		back: '<path d="M19 12H5M11 6l-6 6 6 6"/>',
		more: '<path d="M5 12h.01M12 12h.01M19 12h.01" stroke-width="3"/>',
		grip: '<path d="M9 6h.01M15 6h.01M9 12h.01M15 12h.01M9 18h.01M15 18h.01" stroke-width="3"/>',
		sidePanel: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M14 4v16"/>',
		centerPanel: '<rect x="3" y="4" width="18" height="16" rx="2"/><rect x="7" y="8" width="10" height="8" rx="1"/>',
		board: '<rect x="3" y="4" width="5" height="16" rx="1.5"/><rect x="9.5" y="4" width="5" height="10" rx="1.5"/><rect x="16" y="4" width="5" height="13" rx="1.5"/>',
		split: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M12 4v16"/>',
		expand: '<path d="M4 9V5h4M20 9V5h-4M4 15v4h4M20 15v4h-4"/>',
		reduce: '<path d="M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5"/>',
		sidebar: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M9 4v16"/>',
		sparkle: '<path d="M12 3v4M12 17v4M3 12h4M17 12h4M6 6l2.5 2.5M15.5 15.5L18 18M6 18l2.5-2.5M15.5 8.5L18 6"/>',
		eye: '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>',
		lock: '<rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V7.5a4 4 0 0 1 8 0V11"/>',
		unlock: '<rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V7.5a4 4 0 0 1 7.7-1.5"/>',
		diagram: '<rect x="3" y="3" width="7" height="6" rx="1.5"/><rect x="14" y="15" width="7" height="6" rx="1.5"/><path d="M6.5 9v3.5a2.5 2.5 0 0 0 2.5 2.5h5"/>',
		download: '<path d="M12 3v12M7 10l5 5 5-5M5 21h14"/>',
		upload: '<path d="M12 21V9M7 14l5-5 5 5M5 3h14"/>',
		undo: '<path d="M9 14L4 9l5-5"/><path d="M4 9h11a5 5 0 0 1 0 10h-3"/>',
		link: '<path d="M10 14a5 5 0 0 0 7 0l3-3a5 5 0 0 0-7-7l-1 1"/><path d="M14 10a5 5 0 0 0-7 0l-3 3a5 5 0 0 0 7 7l1-1"/>',
		subtask: '<path d="M6 4v10a3 3 0 0 0 3 3h9M15 14l3 3-3 3"/>',
		play: '<path d="M7 4v16l13-8z"/>',
		pause: '<path d="M8 5.5v13M16 5.5v13" stroke-width="3.2"/>',
		stop: '<path d="M7 5h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z" fill="currentColor"/>',
		skip: '<path d="M6 6l8 6-8 6zM18 6v12"/>',
		minus: '<path d="M5 12h14"/>',
		tomato: '<path d="M9.2 7.6C5.6 8.3 3 10.9 3 14.3c0 3.9 4 7 9 7s9-3.1 9-7c0-3.4-2.6-6-6.2-6.7M12 8.2 8 7.6M12 8.2l4-.6M12 8.2 9.6 11M12 8.2 14.4 11M12 8.2c0-1.8.5-3.1 1.7-4.2"/>',
		// the day's line, with a short task and a longer one hanging on it
		timeline: '<path d="M5 3v18M10 4h8.5a1.5 1.5 0 0 1 0 5H10a1.5 1.5 0 0 1 0-5zM10 12h5.5a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5H10a1.5 1.5 0 0 1-1.5-1.5v-4A1.5 1.5 0 0 1 10 12z"/>',
		// the bar of the note's editor
		heading: '<path d="M6 5v14M18 5v14M6 12h12"/>',
		bold: '<path d="M7 5h6a3.5 3.5 0 0 1 0 7H7zM7 12h7a3.5 3.5 0 0 1 0 7H7z" stroke-width="2.6"/>',
		italic: '<path d="M10 5h8M6 19h8M14.5 5l-5 14"/>',
		underline: '<path d="M7 4v7a5 5 0 0 0 10 0V4M5 20h14"/>',
		strike: '<path d="M4 12h16M16.5 7.5C16 5.5 14.3 4.5 12 4.5c-2.6 0-4.5 1.3-4.5 3.5 0 1.2.6 2.1 1.7 2.7M7.5 16c.5 2.2 2.3 3.5 4.7 3.5 2.7 0 4.6-1.4 4.6-3.6 0-.7-.2-1.3-.5-1.9"/>',
		highlighter: '<path d="M14.5 4.5l5 5L11 18H6v-5z"/><path d="M11.5 7.5l5 5M4 21.5h16"/>',
		code: '<path d="M8 7l-5 5 5 5M16 7l5 5-5 5"/>',
		codeBlock: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M9 9l-3 3 3 3M15 9l3 3-3 3"/>',
		formula: '<path d="M18 6V4H6l6 8-6 8h12v-2"/>',
		table: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M3 10h18M3 15h18M12 4v16"/>',
		rule: '<path d="M4 12h16"/>',
		image: '<rect x="3" y="4" width="18" height="16" rx="2"/><circle cx="8.5" cy="9.5" r="1.6"/><path d="M4 18l5.5-5.5 3.5 3.5 3-3 4.5 4.5"/>',
		checkbox: '<rect x="4" y="4" width="16" height="16" rx="3"/><path d="M8 12.5l2.7 2.7L16 9.5"/>',
		letters: '<path d="M10 6h10M10 12h10M10 18h10M6.4 5.2v3.1M6.4 6.7a1.4 1.5 0 1 1-2.8 0 1.4 1.5 0 0 1 2.8 0M3.7 13.6v6M3.7 18a1.4 1.5 0 1 0 2.8 0 1.4 1.5 0 0 0-2.8 0"/>',
		numbers: '<path d="M10 6h10M10 12h10M10 18h10M4 4.5l1.5-.5v4M3.8 11h2.4l-2.4 3h2.4M3.8 16.5h2.4L5 18.2c.8 0 1.3.5 1.3 1.1S5.7 20.5 5 20.5s-1-.2-1.2-.5"/>',
		indent: '<path d="M4 5h16M11 10h9M11 14h9M4 19h16M4 9l3 3-3 3"/>',
		outdent: '<path d="M4 5h16M11 10h9M11 14h9M4 19h16M7 9l-3 3 3 3"/>',
		redo: '<path d="M15 14l5-5-5-5"/><path d="M20 9H9a5 5 0 0 0 0 10h3"/>',
		// the callouts of a note ("> [!TIP]"), one for each kind of them (Icons.kt)
		info: '<path d="M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 11v5M12 8h.01"/>',
		lightbulb: '<path d="M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.5 1.1 1.3 1.1 2.2h5c0-.9.4-1.7 1.1-2.2A6 6 0 0 0 12 3z"/>',
		warning: '<path d="M12 3.5 2.5 20h19zM12 10v4M12 17h.01"/>',
		danger: '<path d="M8 3h8l5 5v8l-5 5H8l-5-5V8zM12 8v5M12 16h.01"/>',
		question: '<path d="M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.6v.6M12 17h.01"/>',
		important: '<path d="M4 5h16v11H9l-5 4zM12 8v4M12 14.5h.01"/>',
		success: '<path d="M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM8 12l3 3 5-6"/>',
		quote: '<path d="M10 7H6a2 2 0 0 0-2 2v3h6zM10 12c0 3-1.5 5-4 6M20 7h-4a2 2 0 0 0-2 2v3h6zM20 12c0 3-1.5 5-4 6"/>',
		noteDoc: '<path d="M6 3h9l4 4v14H6zM14 3v5h5M9 13h7M9 17h5"/>',
		grid: '<rect x="4" y="4" width="7" height="7" rx="1.5"/><rect x="13" y="4" width="7" height="7" rx="1.5"/><rect x="4" y="13" width="7" height="7" rx="1.5"/><rect x="13" y="13" width="7" height="7" rx="1.5"/>',
		rows: '<rect x="4" y="4" width="16" height="7" rx="1.5"/><rect x="4" y="13" width="16" height="7" rx="1.5"/>',
		listCheck: '<path d="M10 6h10M10 12h10M10 18h10M3.5 6l1.5 1.5L7.5 5M3.5 12l1.5 1.5L7.5 11M3.5 18l1.5 1.5L7.5 17"/>',
		printer: '<path d="M7 9V3h10v6M7 17H5a2 2 0 0 1-2-2v-4a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2h-2"/><path d="M7 14h10v7H7z"/>',
		settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.6 1.6 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.6 1.6 0 0 0-2.7 1.1V21a2 2 0 1 1-4 0v-.1a1.6 1.6 0 0 0-2.7-1.1l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.6 1.6 0 0 0-1.1-2.7H3a2 2 0 1 1 0-4h.1a1.6 1.6 0 0 0 1.1-2.7l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.6 1.6 0 0 0 2.7-1.1V3a2 2 0 1 1 4 0v.1a1.6 1.6 0 0 0 2.7 1.1l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.6 1.6 0 0 0 1.1 2.7H21a2 2 0 1 1 0 4h-.1a1.6 1.6 0 0 0-1.5 1.3z"/>'
	};
	// the icons of the projects, as "project-<key>" (ui/projects/projectIcons.ts)
	for (const [key, markup] of Object.entries(PROJECT_PATHS)) PATHS[`project-${key}`] = markup;
	export type IconName = keyof typeof PATHS;

	/** Each icon's paths, read once: an icon drawn again is a copy of them, not its markup read again. */
	const drawn = new Map<string, SVGSVGElement>();

	/** The paths of icon [name] in [svg] (an action): copied from the ones read the first time. */
	function paths(svg: SVGSVGElement, name: string) {
		const put = (n: string) => {
			let read = drawn.get(n);
			if (!read) {
				read = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
				// the paths are this file's own constants, never text from a note
				read.innerHTML = PATHS[n] ?? '';
				drawn.set(n, read);
			}
			svg.replaceChildren(...[...read.childNodes].map((c) => c.cloneNode(true)));
		};
		put(name);
		return { update: put };
	}
</script>

<script lang="ts">
	let { name, size = 20, strokeWidth = 2, label = undefined }: { name: string; size?: number; strokeWidth?: number; label?: string } = $props();
</script>

<svg
	class="ico"
	viewBox="0 0 24 24"
	width={size}
	height={size}
	stroke-width={strokeWidth}
	role={label ? 'img' : undefined}
	aria-label={label}
	aria-hidden={label ? undefined : 'true'}
	use:paths={name}
></svg>

<style>
	.ico {
		fill: none;
		stroke: currentColor;
		stroke-linecap: round;
		stroke-linejoin: round;
		flex: none;
	}
</style>

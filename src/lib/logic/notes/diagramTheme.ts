/*
 * The colours a diagram is drawn in, as Mermaid wants them: the same as the phone's (assets/diagrams/render.html of the
 * Android app; docs/DIAGRAMS.md there, «Stile uguale»). A change here is a change there.
 */

/**
 * The colours of the page a diagram is on, as "#rrggbb": [ink] for text and lines, [fill] for its shapes, [paper] for
 * what is behind it (the diagram itself is transparent, it covers the paper only under the labels on lines), [accent]
 * for the first of the colours that tell slices and branches apart.
 */
export interface DiagramLook {
	ink: string;
	fill: string;
	paper: string;
	accent: string;
}

/** Black on white, for a print. */
export const PRINT_LOOK: DiagramLook = { ink: '#111111', fill: '#f0f0f0', paper: '#ffffff', accent: '#6b8ec9' };

export function sameLook(a: DiagramLook | null, b: DiagramLook | null): boolean {
	return a?.ink === b?.ink && a?.fill === b?.fill && a?.paper === b?.paper && a?.accent === b?.accent;
}

/**
 * "#rrggbb" of a colour as the browser computes it: "rgb(20, 48, 122)", or "color(srgb 0.2 0.3 0.4)", which is what
 * color-mix gives. Null for any other.
 */
export function hexOf(css: string): string | null {
	const number = '([\\d.]+(?:e[+-]?\\d+)?)';
	const rgb = new RegExp(`^rgba?\\(${number}[, ]+${number}[, ]+${number}`).exec(css);
	const srgb = rgb ? null : new RegExp(`^color\\(srgb ${number} ${number} ${number}`).exec(css);
	const parts = rgb ? rgb.slice(1, 4).map(Number) : srgb?.slice(1, 4).map((p) => Number(p) * 255);
	if (!parts) return null;
	return '#' + parts.map((p) => Math.round(Math.min(255, p)).toString(16).padStart(2, '0')).join('');
}

const channels = (hex: string): [number, number, number] => {
	const p = parseInt(hex.slice(1), 16);
	return [(p >> 16) & 255, (p >> 8) & 255, p & 255];
};

/** "#rrggbb" of a colour mixed between two others, for the shades Mermaid needs besides ink, fill and paper. */
export function mix(a: string, b: string, t: number): string {
	const to = channels(b);
	return '#' + channels(a).map((c, i) => Math.round(c * (1 - t) + to[i] * t).toString(16).padStart(2, '0')).join('');
}

/** How light a "#rrggbb" is, 0 to 1. */
export function lightness(hex: string): number {
	const [r, g, b] = channels(hex);
	return (0.299 * r + 0.587 * g + 0.114 * b) / 255;
}

/** The hue of a "#rrggbb", 0 to 360. */
function hue(hex: string): number {
	const [r, g, b] = channels(hex).map((c) => c / 255);
	const max = Math.max(r, g, b);
	const d = max - Math.min(r, g, b);
	if (d === 0) return 0;
	const h = max === r ? ((g - b) / d) % 6 : max === g ? (b - r) / d + 2 : (r - g) / d + 4;
	return (h * 60 + 360) % 360;
}

/**
 * Twelve colours apart from each other, for pie slices, mind map branches and git branches: the space's accent first,
 * then hues around the circle, light on light paper and dark on dark paper, so the ink reads on all of them.
 */
export function palette(accent: string, dark: boolean): string[] {
	const start = hue(accent);
	return Array.from({ length: 12 }, (_, i) => {
		// the golden angle: neighbours far apart, however many are used
		const h = Math.round((start + i * 137.5) % 360);
		const l = dark ? (i % 2 ? 30 : 38) : i % 2 ? 80 : 70;
		return `hsl(${h}, 42%, ${l}%)`;
	});
}

/** Mermaid's theme variables from the colours of the page. */
export function themeOf(look: DiagramLook): Record<string, string | boolean> {
	const { ink, fill, paper } = look;
	const dark = lightness(paper) < 0.5;
	const soft = mix(fill, paper, 0.5);
	const line = mix(ink, paper, 0.25);
	const scale: Record<string, string> = {};
	palette(look.accent, dark).forEach((c, i) => {
		scale[`pie${i + 1}`] = c;
		scale[`cScale${i}`] = c;
		scale[`cScaleLabel${i}`] = ink;
		if (i < 8) {
			scale[`git${i}`] = c;
			scale[`gitBranchLabel${i}`] = ink;
		}
	});
	return {
		...scale,
		darkMode: dark,
		background: paper,
		fontFamily: 'sans-serif',
		fontSize: '16px',
		primaryColor: fill,
		primaryTextColor: ink,
		primaryBorderColor: line,
		secondaryColor: soft,
		secondaryTextColor: ink,
		secondaryBorderColor: line,
		tertiaryColor: paper,
		tertiaryTextColor: ink,
		tertiaryBorderColor: line,
		lineColor: line,
		textColor: ink,
		mainBkg: fill,
		nodeBorder: line,
		nodeTextColor: ink,
		clusterBkg: soft,
		clusterBorder: line,
		titleColor: ink,
		edgeLabelBackground: paper,
		actorBkg: fill,
		actorBorder: line,
		actorTextColor: ink,
		actorLineColor: line,
		signalColor: ink,
		signalTextColor: ink,
		labelBoxBkgColor: fill,
		labelBoxBorderColor: line,
		labelTextColor: ink,
		loopTextColor: ink,
		noteBkgColor: soft,
		noteBorderColor: line,
		noteTextColor: ink,
		activationBkgColor: soft,
		activationBorderColor: line,
		sequenceNumberColor: paper,
		pieTitleTextColor: ink,
		pieSectionTextColor: ink,
		pieLegendTextColor: ink,
		pieStrokeColor: paper,
		pieOuterStrokeColor: line,
		commitLabelColor: ink,
		commitLabelBackground: soft,
		taskTextColor: ink,
		taskTextOutsideColor: ink,
		taskTextDarkColor: ink,
		taskTextLightColor: ink,
		sectionBkgColor: soft,
		altSectionBkgColor: paper,
		gridColor: line,
		todayLineColor: ink,
		relationColor: line,
		relationLabelColor: ink,
		relationLabelBackground: paper,
		attributeBackgroundColorOdd: paper,
		attributeBackgroundColorEven: soft,
		labelColor: ink,
		stateLabelColor: ink,
		stateBkg: fill,
		errorBkgColor: soft,
		errorTextColor: ink
	};
}

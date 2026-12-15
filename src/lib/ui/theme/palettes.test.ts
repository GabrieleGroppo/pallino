import { describe, expect, it } from 'vitest';
import { PALETTES, spectrumStyle } from './palettes';

const vars = (style: string) => Object.fromEntries(style.split(/;(?=--)/).map((d) => d.split(/:(.*)/s).slice(0, 2)));

describe('the frame of all the spaces', () => {
	it('stays the charcoal with fewer than two colours', () => {
		expect(spectrumStyle([])).toBeNull();
		expect(spectrumStyle([{ palette: 3 }])).toBeNull();
		// two spaces of the same colour are one colour
		expect(spectrumStyle([{ palette: 3 }, { palette: 3 }])).toBeNull();
	});

	it('goes through their colours as their hues go, each once, as their dot', () => {
		// orange, blue, red, blue again: from blue, across the widest gap (between orange and blue) nothing is blended
		const v = vars(spectrumStyle([{ palette: 1 }, { palette: 0 }, { palette: 6 }, { palette: 0 }])!);
		expect(v['--spectrum']).toBe([PALETTES[0].main, PALETTES[6].main, PALETTES[1].main].join(','));
		expect(v['--spectrum-start']).toBe(PALETTES[0].main);
		// on the computer, the shade each space's own frame has
		expect(v['--spectrum-deep'].split('),')).toHaveLength(3);
		expect(v['--spectrum-start-deep']).toBe(`color-mix(in srgb,${PALETTES[0].dark} 46%,#241d17)`);
	});
});

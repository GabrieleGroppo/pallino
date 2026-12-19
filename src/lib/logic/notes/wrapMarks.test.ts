import { describe, expect, it } from 'vitest';
import { wrapSelection } from './wrapMarks';

/** [marked] with the selection between "⟨" and "⟩" wrapped in [open]/[close]; the words still selected shown as «…». */
function wrap(marked: string, open: string, close = open): string {
	const from = marked.indexOf('⟨');
	const to = marked.indexOf('⟩') - 1;
	const text = marked.replace('⟨', '').replace('⟩', '');
	const w = wrapSelection(text, from, to, open, close);
	if (!w) return text;
	const out = text.slice(0, from) + w.replacement + text.slice(to);
	return out.slice(0, from + w.start) + '«' + out.slice(from + w.start, from + w.end) + '»' + out.slice(from + w.end);
}

describe('marks around selected words', () => {
	it('goes around the words, which stay selected: a second mark stacks', () => {
		expect(wrap('a ⟨word⟩ here', '*')).toBe('a *«word»* here');
		expect(wrap('a *⟨word⟩* here', '*')).toBe('a **«word»** here');
		expect(wrap('⟨two words⟩', '==')).toBe('==«two words»==');
		expect(wrap('see ⟨docs⟩', '[', ']')).toBe('see [«docs»]');
	});

	it('leaves the spaces at the ends out, so the style holds', () => {
		expect(wrap('a ⟨word ⟩here', '**')).toBe('a **«word»** here');
		expect(wrap('a⟨ word⟩ here', '_')).toBe('a _«word»_ here');
	});

	it('wraps each line of a selection on several, after its list, to-do, quote or heading mark', () => {
		expect(wrap('⟨- milk\n- [ ] eggs\n> said\n## Title⟩', '**')).toBe('- **«milk**\n- [ ] **eggs**\n> **said**\n## **Title»**');
		expect(wrap('one ⟨two\n\nthree⟩ four', '`')).toBe('one `«two`\n\n`three»` four');
	});

	it('keeps callout markers and fold flags out of styled text', () => {
		expect(wrap('⟨> [!TIP]- Title\n> Words⟩', '**')).toBe('> [!TIP]- **«Title**\n> **Words»**');
	});

	it('changes nothing when only spaces are selected', () => {
		expect(wrap('a⟨   ⟩b', '*')).toBe('a   b');
	});
});

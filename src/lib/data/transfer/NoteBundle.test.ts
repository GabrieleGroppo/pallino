import { strFromU8, strToU8, unzipSync } from 'fflate';
import { describe, expect, it } from 'vitest';
import { bundleNote, zipNotes } from './NoteBundle';
import { parseNoteMarkdown, portableMarkdown } from './NoteFiles';

const hash = (c: string) => c.repeat(64);
const picture = (c: string) => `${hash(c)}.webp`;

describe('a note saved with its pictures', () => {
	it('is its file alone when it shows none', async () => {
		expect(await bundleNote('a.md', 'Words', async () => null)).toEqual({ name: 'a.md', data: 'Words', missing: 0 });
	});

	it('is a zip of the note and of img/, each picture once, where its text says', async () => {
		const text = `Words\n\n![The bridge](img/${picture('a')})\n- one\n  ![](img/${picture('b')})\n\n> [!TIP] In\n> ![](img/${picture('a')})`;
		const asked: string[] = [];
		const saved = await bundleNote('my.note.md', text, async (file) => (asked.push(file), strToU8(file[0])));
		expect(saved.name).toBe('my.note.zip');
		expect(saved.missing).toBe(0);
		expect(asked).toEqual([picture('a'), picture('b')]);
		const files = unzipSync(saved.data as Uint8Array);
		expect(Object.keys(files)).toEqual(['my.note.md', `img/${picture('a')}`, `img/${picture('b')}`]);
		expect(strFromU8(files['my.note.md'])).toBe(text);
		// every path of the text is a file of the zip
		for (const [, path] of text.matchAll(/\]\(([^)]+)\)/g)) expect(files[path]).toBeDefined();
	});

	it('goes without the ones that can’t be had, and says how many', async () => {
		const files = ['a', 'b', 'c', 'd', 'e', 'f', '0', '1', '2'].map(picture);
		const read = async (file: string) => {
			if (file.startsWith('b')) throw new Error('no network');
			return file.startsWith('c') ? null : strToU8(file[0]);
		};
		const { bytes, missing } = await zipNotes(new Map([['x.md', 'X']]), files, read);
		expect(missing).toBe(2);
		expect(Object.keys(unzipSync(bytes))).toEqual(['x.md', ...files.filter((f) => !/^[bc]/.test(f)).map((f) => `img/${f}`)]);
	});
});

describe('pictures as other apps read them', () => {
	it('have their caption and their path, not the width only Pallino reads', () => {
		const line = `![A \\[b\\]](img/${picture('a')})`;
		const wide = `${line} <!-- pallino: width=40% -->`;
		expect(portableMarkdown(`${wide}\n- x\n  ${wide}\n\n> [!NOTE] T\n> ${wide}`)).toBe(`${line}\n- x\n  ${line}\n\n> [!NOTE] T\n> ${line}`);
		// what is written in a code block stays
		expect(portableMarkdown(`\`\`\`\n${wide}\n\`\`\``)).toBe(`\`\`\`\n${wide}\n\`\`\``);
	});

	it('come back as they were written', () => {
		const text = `One\n\n![A \\[b\\] c](img/${picture('a')})\n\n- x\n  ![](img/${picture('b')})`;
		expect(parseNoteMarkdown(portableMarkdown(text), 'f').body).toBe(text);
	});
});

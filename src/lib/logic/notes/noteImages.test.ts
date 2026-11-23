import { describe, expect, it } from 'vitest';
import { parseBlocks } from './markdownBlocks';
import { imageFiles, imageHash, imageHashes, imageLine, pictureExtension, pictureName, pictureType, unescapeCaption, withoutImages } from './noteImages';

/* NoteImagesTest.kt and the pictures of MarkdownBlocksTest.kt. */

const H = 'ab'.repeat(32);

describe('pictures in a note', () => {
	it('is a block alone on its line, its words the caption and its path the marker', () => {
		const [b] = parseBlocks(`![A cat \\[asleep\\]](img/${H}.webp)`);
		expect(b).toMatchObject({ kind: 'Image', text: 'A cat [asleep]', marker: `img/${H}.webp` });
		expect(parseBlocks(`  ![](img/${H}.png)  `)[0]).toMatchObject({ kind: 'Image', text: '' });
	});

	it('stays words inside a sentence, or from the web, or with a name that is no hash', () => {
		expect(parseBlocks(`See ![cat](img/${H}.webp) here`)[0].kind).toBe('Paragraph');
		expect(parseBlocks('![cat](https://example.com/cat.webp)')[0].kind).toBe('Paragraph');
		expect(parseBlocks('![cat](img/cat.webp)')[0].kind).toBe('Paragraph');
		expect(parseBlocks(`![cat](img/${H}.svg)`)[0].kind).toBe('Paragraph');
	});

	it('names the files a text shows, each once', () => {
		expect(imageFiles(`![](img/${H}.webp)\n![x](img/${H}.webp)\nimg/${'c'.repeat(64)}.png`)).toEqual([`${H}.webp`, `${'c'.repeat(64)}.png`]);
		expect(imageFiles('no pictures')).toEqual([]);
		expect(imageHash(`${H}.webp`)).toBe(H);
		expect(pictureName(`img/${H}.webp`)).toBe(`${H}.webp`);
		expect(pictureType(`${H}.JPG`)).toBe('image/jpeg');
		expect(pictureType(`${H}.webp`)).toBe('image/webp');
	});

	it('reads as its words without the picture', () => {
		expect(withoutImages(`Look: ![a \\[big\\] cat](img/${H}.webp)!`)).toBe('Look: a [big] cat!');
		expect(unescapeCaption('\\\\ and \\[x\\]')).toBe('\\ and [x]');
	});
});

describe('a picture added to a note', () => {
	it('is a line that reads back as it was written', () => {
		expect(imageLine(`${H}.webp`)).toBe(`![](img/${H}.webp)`);
		const [b] = parseBlocks(imageLine(`${H}.jpg`, 'A cat [asleep] \\ dog'));
		expect(b).toMatchObject({ kind: 'Image', text: 'A cat [asleep] \\ dog', marker: `img/${H}.jpg` });
		expect(imageHashes(`${imageLine(`${H}.webp`)}\n${imageLine(`${H}.jpg`)}`)).toEqual([H]);
		expect(['image/webp', 'image/png', 'image/jpeg', 'image/gif'].map((t) => pictureType(`x.${pictureExtension(t)}`))).toEqual(['image/webp', 'image/png', 'image/jpeg', 'image/gif']);
	});
});

import type { Seg } from '$lib/logic/notes/markdownInline';

/**
 * A line's pieces as DOM nodes: the text is always a text node, never HTML. A link opens in a new tab, only for http(s),
 * mailto and tel (webAddress keeps no other).
 */
export function inlineNodes(segs: Seg[]): Node[] {
	return segs.map((s) => {
		let node: Node = document.createTextNode(s.text);
		const inside = (tag: string) => {
			const el = document.createElement(tag);
			el.append(node);
			node = el;
			return el;
		};
		if (s.code) inside('code');
		if (s.bold) inside('b');
		if (s.italic) inside('i');
		if (s.link) {
			const a = inside('a') as HTMLAnchorElement;
			a.href = s.link;
			a.target = '_blank';
			a.rel = 'noopener noreferrer nofollow';
		}
		return node;
	});
}

import type { ListStyle } from '$lib/logic/notes/NoteLanguage';

/** How a list's style is shown, on Add and in its page's menu: as the phone has them (ListEditor.listStyleLabel). */
export const LIST_STYLE_LABEL: Record<ListStyle, string> = { Checks: 'Checks', Bullets: 'Bullets', Numbers: 'Numbers' };

export const LIST_STYLE_ICON: Record<ListStyle, string> = { Checks: 'listCheck', Bullets: 'lists', Numbers: 'numbers' };

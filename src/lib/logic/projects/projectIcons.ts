/*
 * The icons a project can have (logic/projects/ProjectIconKeys.kt), by the key kept in Project.icon, in the order the
 * picker shows them; ui/projects/projectIcons.ts draws each one. A key is never renamed or reused: backups keep it.
 */

export const PROJECT_ICONS = [
	'book', 'school', 'briefcase', 'code', 'lab', 'idea', 'chart', 'money', 'people', 'calendar',
	'home', 'heart', 'fitness', 'leaf', 'music', 'camera', 'palette', 'travel', 'shopping', 'gift', 'globe',
	'rocket', 'trophy', 'star'
] as const;

export type ProjectIconKey = (typeof PROJECT_ICONS)[number];

// the words of a name that suggest an icon, in English and Italian; the first word that has one wins
const WORDS = new Map<string, ProjectIconKey>();
function icon(key: ProjectIconKey, ...words: string[]) {
	for (const w of words) WORDS.set(w, key);
}
icon('book', 'book', 'books', 'reading', 'read', 'library', 'libro', 'libri', 'lettura', 'biblioteca', 'notes', 'appunti');
icon('school', 'university', 'uni', 'school', 'exam', 'exams', 'thesis', 'course', 'courses', 'class', 'lesson', 'lessons',
	'study', 'studio', 'università', 'universita', 'scuola', 'esame', 'esami', 'tesi', 'corso', 'corsi', 'lezione', 'lezioni');
icon('briefcase', 'work', 'job', 'office', 'career', 'internship', 'client', 'clients', 'lavoro', 'ufficio', 'tirocinio', 'stage', 'clienti',
	'paperwork', 'documents', 'admin', 'documenti', 'pratiche', 'burocrazia');
icon('code', 'code', 'coding', 'app', 'dev', 'software', 'programming', 'website', 'web', 'programmazione', 'codice', 'sito');
icon('lab', 'lab', 'research', 'science', 'experiment', 'experiments', 'laboratorio', 'ricerca', 'scienza', 'esperimenti');
icon('idea', 'ideas', 'idea', 'brainstorm', 'idee');
icon('chart', 'data', 'analytics', 'stats', 'statistics', 'report', 'reports', 'dati', 'statistica', 'statistiche');
icon('money', 'money', 'budget', 'finance', 'finances', 'bills', 'taxes', 'soldi', 'finanze', 'bollette', 'tasse', 'spese');
icon('people', 'team', 'club', 'association', 'volunteering', 'family', 'friends', 'rotaract', 'associazione',
	'volontariato', 'famiglia', 'amici', 'squadra');
icon('calendar', 'events', 'event', 'meetings', 'planning', 'dinner', 'party', 'wedding', 'eventi', 'evento', 'riunioni',
	'cena', 'festa', 'matrimonio');
icon('home', 'home', 'house', 'chores', 'casa', 'faccende', 'trasloco');
icon('heart', 'health', 'love', 'doctor', 'charity', 'salute', 'medico', 'amore', 'beneficenza');
icon('fitness', 'gym', 'fitness', 'sport', 'sports', 'training', 'running', 'workout', 'palestra', 'allenamento', 'corsa');
icon('leaf', 'garden', 'plants', 'nature', 'gardening', 'giardino', 'piante', 'natura', 'orto');
icon('music', 'music', 'band', 'concert', 'guitar', 'piano', 'musica', 'concerto', 'chitarra');
icon('camera', 'photo', 'photos', 'photography', 'video', 'foto', 'fotografia');
icon('palette', 'art', 'design', 'drawing', 'painting', 'arte', 'disegno', 'pittura');
icon('travel', 'travel', 'trip', 'trips', 'holiday', 'holidays', 'vacation', 'viaggio', 'viaggi', 'vacanza', 'vacanze');
icon('shopping', 'shopping', 'groceries', 'spesa', 'acquisti');
icon('gift', 'gift', 'gifts', 'birthday', 'christmas', 'regalo', 'regali', 'compleanno', 'natale');
icon('globe', 'languages', 'language', 'english', 'erasmus', 'lingue', 'lingua', 'inglese');
icon('rocket', 'startup', 'launch', 'side', 'lancio');
icon('trophy', 'goals', 'goal', 'competition', 'obiettivi', 'obiettivo', 'gara');

/** The icon [name] suggests ("Exams" → "school", "Viaggio a Lisbona" → "travel"), or null. */
export function suggestProjectIcon(name: string): ProjectIconKey | null {
	for (const w of name.toLowerCase().split(/[^\p{L}\p{N}]+/u)) {
		const key = WORDS.get(w);
		if (key) return key;
	}
	return null;
}

/** Whether [key] is an icon this version knows (a backup from a later one can have others: they are kept, drawn as the folder). */
export function knowsProjectIcon(key: string): key is ProjectIconKey {
	return (PROJECT_ICONS as readonly string[]).includes(key);
}

'use strict';

/**
 * Italian UI strings for /it/, the same keys as strings.js.
 */
window.STRINGS = {
  locale: 'it',

  motion: {
    pause: 'Metti in pausa le animazioni',
    resume: 'Riprendi le animazioni'
  },

  viewer: {
    zoomLabel: caption => `Ingrandisci: ${caption}`,
    screenAlt: caption => `${caption}. Schermata dell’app Pallino.`
  },

  // Space palettes mirror Pallino's Colors.kt (main, container, background, dark ink).
  spaces: {
    blue: {
      name: 'Università', task: 'Mandare la bozza', project: '&Tesi', tag: '#tesi',
      main: '#2f5fd0', container: '#dce6fb', bg: '#f4f7fe', ink: '#14307a'
    },
    orange: {
      name: 'Personale', task: 'Rinnovare il passaporto', project: '&Casa', tag: '#personale',
      main: '#b25400', container: '#fde5cf', bg: '#fff8f2', ink: '#5e2c00'
    },
    pink: {
      name: 'Rotaract', task: 'Prenotare la sala', project: '&Cena', tag: '#cena',
      main: '#b3135f', container: '#fadcea', bg: '#fef6fa', ink: '#670a37'
    },
    green: {
      name: 'Progetti', task: 'Pianificare il viaggio', project: '&Viaggio', tag: '#idee',
      main: '#1b7f3b', container: '#d5f0dc', bg: '#f3fbf5', ink: '#0b4220'
    },
    purple: {
      name: 'Idee', task: 'Fare lo schema degli appunti', project: '&Studio', tag: '#ricerca',
      main: '#6a3fc8', container: '#e6ddfa', bg: '#f8f5fe', ink: '#341a73'
    }
  },

  // Interactive showcase (the four tabs in "Inside the app").
  screens: {
    capture: {
      number: '01 / Add',
      title: 'Un pensiero?<br>Prendilo al volo.',
      description: 'Task o nota: scegli come fermare quello che hai in testa. Scrivi come parli o detta una task, e lascia che le idee continuino ad arrivare.',
      points: [
        'Riconosce giorni, orari, scadenze e durata mentre scrivi',
        'Progetti (&), tag (#) e promemoria (;) in una sola frase',
        'Cambi spazio con un tocco o scorrendo i pallini'
      ],
      image: 'add',
      caption: 'Add · giorno, ora, priorità, tag, progetto e durata riconosciuti mentre scrivi'
    },
    tasks: {
      number: '02 / Tasks',
      title: 'Le tue task.<br>Giorni, progetti e sottotask.',
      description: 'Un’Inbox per le idee senza data, poi oggi e i giorni che arrivano. Ogni task ha il colore del suo spazio, la sua scadenza e le sue sottotask, rientrate sotto la principale.',
      points: [
        'Raggruppate per giorno, con cartelle degli spazi, In ritardo e Inbox senza data',
        'Due livelli di sottotask con l’avanzamento (es. 0/3)',
        'Filtri per spazio, priorità, progetto, scadenza o stato'
      ],
      image: 'tasks',
      caption: 'Tasks · per giorno, con cartelle degli spazi, Inbox e sottotask'
    },
    notes: {
      number: '03 / Notes',
      title: 'Idee sparse.<br>Finalmente insieme.',
      description: 'Le idee per la tesi, il menù della cena, i documenti da rinnovare. Tieni le note nei loro spazi colorati e ritrovale subito con cartelle e tag.',
      points: [
        'Scrivi in Markdown: formule, tabelle, callout e checklist',
        'Organizza con spazi colorati, progetti come cartelle e tag',
        'Estrai le task dalle note con regole o con l’AI, locale o cloud'
      ],
      image: 'notes',
      caption: 'Notes · cartelle degli spazi e note recenti, con evidenziazioni, checklist e tag'
    },
    focus: {
      number: '04 / Focus',
      title: 'Trova il tuo ritmo.<br>Il resto può aspettare.',
      description: 'Quando tutto sembra importante, Focus ti aiuta a scegliere. Le task sono divise in Adesso, Subito dopo e Più tardi, con il motivo di ogni scelta.',
      points: [
        'Priorità, scadenze, data e prompt dello spazio in una sola vista',
        'Tocca una task per vedere perché si trova in quella posizione',
        'Rivedi la giornata una task alla volta: fatta, domani, salta o scarta'
      ],
      image: 'focus',
      caption: 'Focus · task in ordine di importanza, con Review today'
    }
  },

  // Web app section: a desktop screenshot (web-*.webp, 2200×1375) and the installed PWA on a phone (pwa-*.webp).
  web: {
    home: {
      desktop: 'web-home', phone: 'pwa-home',
      caption: 'Le tue cartelle, le task di oggi e le note recenti, tutto in una pagina.',
      desktopAlt: 'Web app · Home con cartelle, task di oggi e note recenti',
      phoneAlt: 'Web app sul telefono · Home con le task di oggi e quelle in arrivo'
    },
    tasks: {
      desktop: 'web-tasks', phone: 'pwa-tasks',
      caption: 'Le tue giornate in una lista, con le cartelle degli spazi e una task aperta proprio sopra.',
      desktopAlt: 'Web app · task per giorno con cartelle degli spazi e una task aperta nel pannello',
      phoneAlt: 'Web app sul telefono · task per giorno con cartelle degli spazi e In ritardo'
    },
    add: {
      desktop: 'web-add', phone: 'pwa-add',
      caption: 'Basta una riga: date, priorità, progetto e tag si leggono mentre scrivi.',
      desktopAlt: 'Web app · una task scritta in una riga, con quello che Pallino ha capito',
      phoneAlt: 'Web app sul telefono · una task scritta in una riga, con quello che Pallino ha capito'
    },
    notes: {
      desktop: 'web-notes', phone: 'pwa-notes',
      caption: 'Gli spazi come cartelle, e subito sotto le ultime note modificate.',
      desktopAlt: 'Web app · cartelle degli spazi e note recenti',
      phoneAlt: 'Web app sul telefono · cartelle degli spazi e note recenti'
    },
    note: {
      desktop: 'web-note', phone: 'pwa-note',
      caption: 'Una pagina intera per la tua nota, con task collegate, formule, tabelle, callout e indice.',
      desktopAlt: 'Web app · una nota a pagina intera con task collegata, callout, formula, tabella e indice',
      phoneAlt: 'Web app sul telefono · una nota con task collegata, callout e formula'
    },
    spaces: {
      desktop: 'web-space', phone: 'pwa-space',
      caption: 'Apri uno spazio e i suoi progetti diventano cartelle, con il suo colore nella barra del percorso.',
      desktopAlt: 'Web app · uno spazio con le cartelle dei progetti e le sue task',
      phoneAlt: 'Web app sul telefono · uno spazio con la barra del percorso nel suo colore, progetti e task'
    },
    dark: {
      desktop: 'web-dark', phone: 'pwa-dark',
      caption: 'Riposa gli occhi: ogni tema ha il suo lato scuro, e può seguire il dispositivo.',
      desktopAlt: 'Web app · note nel tema scuro',
      phoneAlt: 'Web app sul telefono · note nel tema scuro'
    }
  }
};

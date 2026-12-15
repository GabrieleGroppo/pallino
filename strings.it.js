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
      description: 'Task, nota, lista o bookmark: scegli come fermare quello che hai in testa. Scrivi come parli o detta una task, e lascia che le idee continuino ad arrivare.',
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
        'Raggruppate per giorno, con un’Inbox per quelle senza data',
        'Due livelli di sottotask con l’avanzamento (es. 0/3)',
        'Filtri per spazio, priorità, progetto, scadenza o stato'
      ],
      image: 'tasks',
      caption: 'Tasks · per giorno, con Inbox, spazi e sottotask'
    },
    notes: {
      number: '03 / Notes',
      title: 'Idee sparse.<br>Finalmente insieme.',
      description: 'Le idee per la tesi, il menù della cena, i documenti da rinnovare. Tieni le note nei loro spazi colorati e ritrovale subito con i tag.',
      points: [
        'Scrivi in Markdown: formule, tabelle, callout e checklist',
        'Organizza con spazi colorati, tag, progetti e note fissate',
        'Estrai le task dalle note con regole o con l’AI, locale o cloud'
      ],
      image: 'notes',
      caption: 'Notes · griglia di note con spazi colorati, tag e note fissate'
    },
    focus: {
      number: '04 / Focus',
      title: 'Trova il tuo ritmo.<br>Il resto può aspettare.',
      description: 'Quando tutto sembra importante, Focus ti aiuta a scegliere. Le task sono divise in Adesso, Subito dopo e Più tardi, con il motivo di ogni scelta.',
      points: [
        'Priorità, scadenze, data e prompt dello spazio in una sola vista',
        'Un motivo chiaro sotto ogni task suggerita',
        'Rivedi la giornata una task alla volta: fatta, domani, salta o scarta'
      ],
      image: 'focus',
      caption: 'Focus · task in ordine di importanza, con il motivo di ogni scelta'
    }
  },

  // Web app section: a desktop screenshot (web-*.webp, 2200×1375) and the installed PWA on a phone (pwa-*.webp).
  web: {
    tasks: {
      desktop: 'web-tasks', phone: 'pwa-tasks',
      caption: 'Le tue giornate in una lista, e la task che hai aperto proprio lì accanto.',
      desktopAlt: 'Web app · task per giorno, con una task aperta accanto alla lista',
      phoneAlt: 'Web app sul telefono · task per giorno'
    },
    add: {
      desktop: 'web-add', phone: 'pwa-add',
      caption: 'Basta una riga: date, priorità, progetto e tag si leggono mentre scrivi.',
      desktopAlt: 'Web app · una task scritta in una riga, con quello che Pallino ha capito',
      phoneAlt: 'Web app sul telefono · una task scritta in una riga, con quello che Pallino ha capito'
    },
    notes: {
      desktop: 'web-notes', phone: 'pwa-notes',
      caption: 'Note e bookmark, ognuno nel suo spazio e progetto, le fissate in cima.',
      desktopAlt: 'Web app · griglia di note con le fissate in cima',
      phoneAlt: 'Web app sul telefono · note su due colonne'
    },
    split: {
      desktop: 'web-split', phone: 'pwa-note',
      caption: 'Sul computer, due note affiancate, con le task che contengono. Sul telefono, una nota e nient’altro.',
      desktopAlt: 'Web app · due note affiancate, ognuna con una task dentro',
      phoneAlt: 'Web app sul telefono · una nota con una formula, una tabella e dei callout'
    },
    spaces: {
      desktop: 'web-space', phone: 'pwa-space',
      caption: 'Con il tema Fireworks, scegli uno spazio e tutta la finestra prende il suo colore.',
      desktopAlt: 'Web app · uno spazio con le sue task, nel suo colore',
      phoneAlt: 'Web app sul telefono · uno spazio con le sue task e i progetti'
    },
    dark: {
      desktop: 'web-dark', phone: 'pwa-dark',
      caption: 'Riposa gli occhi: ogni tema ha il suo lato scuro, e può seguire il dispositivo.',
      desktopAlt: 'Web app · note nel tema scuro',
      phoneAlt: 'Web app sul telefono · note nel tema scuro'
    }
  }
};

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
      name: 'Università', task: 'Mandare la bozza', project: '#Tesi',
      main: '#2f5fd0', container: '#dce6fb', bg: '#f4f7fe', ink: '#14307a'
    },
    orange: {
      name: 'Personale', task: 'Rinnovare il passaporto', project: '#Casa',
      main: '#b25400', container: '#fde5cf', bg: '#fff8f2', ink: '#5e2c00'
    },
    pink: {
      name: 'Rotaract', task: 'Prenotare la sala', project: '#Cena',
      main: '#b3135f', container: '#fadcea', bg: '#fef6fa', ink: '#670a37'
    },
    green: {
      name: 'Progetti', task: 'Pianificare il viaggio', project: '#Viaggio',
      main: '#1b7f3b', container: '#d5f0dc', bg: '#f3fbf5', ink: '#0b4220'
    },
    purple: {
      name: 'Idee', task: 'Fare lo schema degli appunti', project: '#Studio',
      main: '#6a3fc8', container: '#e6ddfa', bg: '#f8f5fe', ink: '#341a73'
    }
  },

  // Interactive showcase (the four tabs in "Inside the app").
  screens: {
    capture: {
      number: '01 / Scrivi',
      title: 'Un pensiero?<br>Prendilo al volo.',
      description: 'Premi + e scrivila, oppure tocca i chip: data, ora, priorità, progetto, persona, promemoria. Il riquadro resta aperto per la prossima.',
      points: [
        'Legge giorni, orari, scadenze e durata mentre scrivi',
        'Progetti (#), persone (@) e promemoria (;) in una sola frase',
        'Nessun simbolo da imparare: ogni chip lo scrive per te'
      ],
      image: 'add',
      caption: 'Nuova task · giorno, ora, priorità, progetto e durata letti mentre scrivi'
    },
    tasks: {
      number: '02 / Tasks',
      title: 'Una lista.<br>Una riga.',
      description: 'Tutte le task di tutti gli spazi, sotto i titoli che scegli. La riga in basso trova quello che c’è e inizia quello che manca.',
      points: [
        'Per giorno, progetto, priorità o persona',
        'Ogni task nel colore e nella forma del suo spazio, con le sottotask contate (es. 0/3)',
        'Filtri per quando, priorità, stato e persona, da tenere con un nome'
      ],
      image: 'tasks',
      caption: 'Tasks · tutti gli spazi in una lista, per giorno'
    },
    notes: {
      number: '03 / Notes',
      title: 'Idee sparse.<br>Finalmente insieme.',
      description: 'A uno swipe dalle task. Le note sono elencate come loro, l’ultima scritta per prima, con i colori e i progetti che già usi.',
      points: [
        'Markdown semplice, scritto dove si legge, con checklist e immagini',
        'Una pagina per ogni giorno, a un tocco con Today',
        'Collega le task a una nota e vedile dalla sua testata'
      ],
      image: 'notes',
      caption: 'Notes · l’ultima scritta per prima, con spazio e progetto'
    },
    focus: {
      number: '04 / Focus',
      title: 'Trova il tuo ritmo.<br>Il resto può aspettare.',
      description: 'Quando tutto sembra importante, tira giù la lista a lungo. Resta solo quello che è urgente, scaduto o di oggi, finché non chiudi.',
      points: [
        'In ordine per priorità, scadenze, data e prompt di ogni spazio',
        'Le sottotask dicono di quale task fanno parte',
        'Rivedi la giornata una task alla volta: fatta, domani, salta o scarta'
      ],
      image: 'focus',
      caption: 'Focus · solo ciò che non può aspettare, con Review today'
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

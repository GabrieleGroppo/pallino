'use strict';

/**
 * UI strings that are rendered or updated by script.js.
 * Static copy lives in index.html; everything that JavaScript writes into the page
 * (space names, showcase tabs, ARIA labels, viewer labels) comes from here so it can be
 * edited or localised in one place.
 */
window.STRINGS = {
  locale: 'en',

  motion: {
    pause: 'Pause animations',
    resume: 'Resume animations'
  },

  viewer: {
    zoomLabel: caption => `Enlarge: ${caption}`,
    screenAlt: caption => `${caption}. Screenshot of the Pallino app.`
  },

  // Space palettes mirror Pallino's Colors.kt (main, container, background, dark ink).
  spaces: {
    blue: {
      name: 'University', task: 'Send the draft', project: '&Thesis', tag: '#thesis',
      main: '#2f5fd0', container: '#dce6fb', bg: '#f4f7fe', ink: '#14307a'
    },
    orange: {
      name: 'Personal', task: 'Renew the passport', project: '&Home', tag: '#personal',
      main: '#b25400', container: '#fde5cf', bg: '#fff8f2', ink: '#5e2c00'
    },
    pink: {
      name: 'Rotaract', task: 'Book the venue', project: '&Dinner', tag: '#dinner',
      main: '#b3135f', container: '#fadcea', bg: '#fef6fa', ink: '#670a37'
    },
    green: {
      name: 'Projects', task: 'Plan the road trip', project: '&Trip', tag: '#ideas',
      main: '#1b7f3b', container: '#d5f0dc', bg: '#f3fbf5', ink: '#0b4220'
    },
    purple: {
      name: 'Ideas', task: 'Outline the study notes', project: '&Study', tag: '#research',
      main: '#6a3fc8', container: '#e6ddfa', bg: '#f8f5fe', ink: '#341a73'
    }
  },

  // Interactive showcase (the four tabs in "Inside the app").
  screens: {
    capture: {
      number: '01 / Add',
      title: 'A thought?<br>Catch it on the fly.',
      description: 'Task or note: choose how to capture what is on your mind. Type naturally or dictate a task, and let the ideas keep coming.',
      points: [
        'Recognises dates, times, deadlines and duration as you type',
        'Projects (&), tags (#) and reminders (;) in a single sentence',
        'Switch spaces by tapping or swiping the dots'
      ],
      image: 'add',
      caption: 'Add · day, time, priority, tag, project and duration recognised as you type'
    },
    tasks: {
      number: '02 / Tasks',
      title: 'Your tasks.<br>Days, projects and subtasks.',
      description: 'An Inbox for undated ideas, then today and the days ahead. Every task carries its space colour, its deadline and its subtasks, indented under the parent.',
      points: [
        'Grouped by day, with space folders, Overdue and an Inbox for undated tasks',
        'Two levels of subtasks with progress (e.g. 0/3)',
        'Filter by space, priority, project, deadline or status'
      ],
      image: 'tasks',
      caption: 'Tasks · grouped by day, with space folders, Inbox and subtasks'
    },
    notes: {
      number: '03 / Notes',
      title: 'Scattered ideas.<br>Finally together.',
      description: 'Thesis ideas, the dinner menu, documents to renew. Keep your notes in their colourful spaces and find them again instantly with folders and tags.',
      points: [
        'Write in Markdown: formulas, tables, callouts and checklists',
        'Organise with coloured spaces, projects as folders and tags',
        'Extract tasks from notes with rules or with local/cloud AI'
      ],
      image: 'notes',
      caption: 'Notes · space folders and recent notes, with highlights, checklists and tags'
    },
    focus: {
      number: '04 / Focus',
      title: 'Find your rhythm.<br>The rest can wait.',
      description: 'When everything feels important, Focus helps you choose. Tasks are sorted into Do now, Up next and Later, with the reason behind every pick.',
      points: [
        'Priority, deadlines, date and space prompt in a single view',
        'Tap any task to see why it sits where it does',
        'Review today one task at a time: done, tomorrow, skip or discard'
      ],
      image: 'focus',
      caption: 'Focus · tasks ranked by importance, with Review today'
    }
  },

  // Web app section (“On every screen”): a desktop screenshot (web-*.webp, 2200×1375) and the installed PWA on a
  // phone (pwa-*.webp, 1080×2424) for each tab.
  web: {
    home: {
      desktop: 'web-home', phone: 'pwa-home',
      caption: 'Your folders, today’s tasks and recent notes, all on one page.',
      desktopAlt: 'Web app · Home with folders, today’s tasks and recent notes',
      phoneAlt: 'Web app on a phone · Home with today’s tasks and what is coming up'
    },
    tasks: {
      desktop: 'web-tasks', phone: 'pwa-tasks',
      caption: 'Your days in a list, with space folders and a task open right over it.',
      desktopAlt: 'Web app · tasks by day with space folders, and a task open in a panel',
      phoneAlt: 'Web app on a phone · tasks by day with space folders and Overdue'
    },
    add: {
      desktop: 'web-add', phone: 'pwa-add',
      caption: 'One line is enough: dates, priority, project and tags are read as you type.',
      desktopAlt: 'Web app · a task written in one line, with what Pallino understood',
      phoneAlt: 'Web app on a phone · a task written in one line, with what Pallino understood'
    },
    notes: {
      desktop: 'web-notes', phone: 'pwa-notes',
      caption: 'Spaces as folders, and the notes you touched last right underneath.',
      desktopAlt: 'Web app · space folders and recent notes',
      phoneAlt: 'Web app on a phone · space folders and recent notes'
    },
    note: {
      desktop: 'web-note', phone: 'pwa-note',
      caption: 'A full page for your note, with linked tasks, formulas, tables, callouts and an outline.',
      desktopAlt: 'Web app · a full-page note with a linked task, callout, formula, table and outline',
      phoneAlt: 'Web app on a phone · a note with a linked task, callout and formula'
    },
    spaces: {
      desktop: 'web-space', phone: 'pwa-space',
      caption: 'Open a space and its projects become folders, with its colour in the path bar.',
      desktopAlt: 'Web app · a space with its project folders and tasks',
      phoneAlt: 'Web app on a phone · a space with its path bar in its own colour, projects and tasks'
    },
    dark: {
      desktop: 'web-dark', phone: 'pwa-dark',
      caption: 'Easy on the eyes: every theme has its dark side, and it can follow your device.',
      desktopAlt: 'Web app · notes in the dark theme',
      phoneAlt: 'Web app on a phone · notes in the dark theme'
    }
  }
};

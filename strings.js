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
      name: 'University', task: 'Send the draft', project: '#Thesis',
      main: '#2f5fd0', container: '#dce6fb', bg: '#f4f7fe', ink: '#14307a'
    },
    orange: {
      name: 'Personal', task: 'Renew the passport', project: '#Home',
      main: '#b25400', container: '#fde5cf', bg: '#fff8f2', ink: '#5e2c00'
    },
    pink: {
      name: 'Rotaract', task: 'Book the venue', project: '#Dinner',
      main: '#b3135f', container: '#fadcea', bg: '#fef6fa', ink: '#670a37'
    },
    green: {
      name: 'Projects', task: 'Plan the road trip', project: '#Trip',
      main: '#1b7f3b', container: '#d5f0dc', bg: '#f3fbf5', ink: '#0b4220'
    },
    purple: {
      name: 'Ideas', task: 'Outline the study notes', project: '#Study',
      main: '#6a3fc8', container: '#e6ddfa', bg: '#f8f5fe', ink: '#341a73'
    }
  },

  // Interactive showcase (the four tabs in "Inside the app").
  screens: {
    capture: {
      number: '01 / Write',
      title: 'A thought?<br>Catch it on the fly.',
      description: 'Press + and write it, or tap the chips: date, time, priority, project, person, reminder. The sheet stays open for the next one.',
      points: [
        'Reads days, times, deadlines and duration as you write',
        'Projects (#), people (@) and reminders (;) in a single sentence',
        'No symbol to learn: every chip writes it for you'
      ],
      image: 'add',
      caption: 'New task · day, time, priority, project and duration read as you type'
    },
    tasks: {
      number: '02 / Tasks',
      title: 'One list.<br>One line.',
      description: 'Every task of every space, under the headings you choose. The line at the bottom finds what is there and starts what is missing.',
      points: [
        'By day, project, priority or person',
        'Each task in the colour and shape of its space, with its subtasks counted (e.g. 0/3)',
        'Filters for when, priority, status and person, kept under a name'
      ],
      image: 'tasks',
      caption: 'Tasks · every space in one list, by day'
    },
    notes: {
      number: '03 / Notes',
      title: 'Scattered ideas.<br>Finally together.',
      description: 'A swipe from your tasks. The notes are listed like them, the last written first, in the colours and projects you already use.',
      points: [
        'Plain Markdown, written where you read it, with checklists and pictures',
        'A page for each day, a tap away with Today',
        'Link tasks to a note and see them from its top'
      ],
      image: 'notes',
      caption: 'Notes · the last written first, with their space and project'
    },
    focus: {
      number: '04 / Focus',
      title: 'Find your rhythm.<br>The rest can wait.',
      description: 'When everything feels important, pull the list down for long. Only what is urgent, late or for today stays, until you close it.',
      points: [
        'Ranked by priority, deadlines, date and the prompt of each space',
        'Subtasks say which task they belong to',
        'Review today one task at a time: done, tomorrow, skip or discard'
      ],
      image: 'focus',
      caption: 'Focus · only what can’t wait, with Review today'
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

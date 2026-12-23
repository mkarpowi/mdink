<img src="logo/icon.svg" width="88" alt="">

# mdink

Reads and writes Markdown on Android phones, foldables and tablets. It opens as a reader; the pencil switches on writing, where the piece you tap shows its Markdown and the rest stays typeset.

- Formulas (`$…$`, `$$…$$`, `\(…\)`, `\[…\]`) with KaTeX, tables, tasks, footnotes, alerts, code with colours. Mermaid diagrams are shown as code.
- Open a folder: every note is listed by the title in its header, with search, an outline, and the previous and next note one tap away.
- Three text sizes for hand and three for desk, size and width by hand, paper, white and night; kept separately for each kind of screen.
- Changes are written when you save. Until then they are kept inside the app. If another program changes the file, the page follows, or asks.
- No permissions, not even the internet. Files that are not UTF-8 can be read but not changed.

Keys: Ctrl+S save, Ctrl+E write, Ctrl+F find, Ctrl+O open, Ctrl+N new, Ctrl+/ whole Markdown, Ctrl+B and Ctrl+I, Ctrl+Z and Ctrl+Y, Ctrl+P print, Ctrl+\ side panel, Ctrl+plus and minus size, Alt+left and right width, Alt+up and down the note before and after.

## Build and test

    ANDROID_JAR=/path/to/android-33/android.jar ./build.sh     # makes out/mdink.apk
    tests/run.sh OUT [list-of-markdown-files]                   # the core, on a JDK
    tests/page.sh OUT t_read.js                                 # the page, in mutool; also t_write.js, t_fix.js, t_random.js, t_real.js

`src/` holds the core in plain Java (`Markdown`, `Doc`, `Core`) and the Android layer (`Main`); `assets/` holds the page. The first build makes a signing key in `~/.config/mdink`. Keep a copy of it: Android only installs an update signed with the same key.

## Licence

MIT. The libraries and the typeface have their own licences, listed in `assets/notices.txt`.

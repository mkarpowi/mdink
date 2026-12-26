<img src="logo/icon.svg" width="88" alt="">

# Inkwell

*Until version 0.2.2 this app was called mdink. It is the same app: an update installs over it and keeps everything.*

Reads and writes Markdown on Android phones, foldables and tablets. It opens as a reader; the pencil switches on writing, where the piece you tap shows its Markdown and the rest stays typeset.

- Formulas (`$…$`, `$$…$$`, `\(…\)`, `\[…\]`) with KaTeX, tables, tasks, footnotes, alerts, code with colours.
- Diagrams written as text, in Mermaid's way, are drawn in the type and colours of the page: flowcharts, sequences, states, classes, entities, mind maps and pies. While you write one, the picture stands beside its text and follows it; a mistake is named with its line, and the last good picture stays. The button with three boxes starts one. Other kinds (Gantt, timeline and so on) are shown as code.
- The panel on the left slides in over the text, by its button or a swipe to the right, and goes away when a note opens, with a swipe to the left, a tap beside it, or Back. On a wide screen the pin keeps it open.
- Open a folder: its folders stand in one another with the number of notes in each, and every note is listed by the title in its header. By name or the newest first; an outline; and the previous and next note one tap away.
- Find a note by its title, name or folder, or by words in its text; a tap leads to the words.
- Make notes and folders in place, rename and delete with a long press, or with the three dots of the open note. A deleted note can be brought back from the message that says so.
- Three text sizes for hand and three for desk, size and width by hand, paper, white and night; kept separately for each kind of screen.
- Changes are written when you save. Until then they are kept inside the app. If another program changes the file, the page follows, or asks.
- Files that are not UTF-8 can be read but not changed.
- Talk about a passage, or the whole file, with ChatGPT, and see the text change as you speak or type. Optional: Inkwell is whole without it.

## Talk

Mark a passage and tap **Talk**, or tap the speech bubble for the whole file. Say what should change, or just ask. While you talk, highlight any words, also new ones, and what you say next is about those. The changes appear in their place, old words struck through and new ones marked; go on talking until it is right, then **Keep it** (one step to undo) or **Go back**. Nothing reaches the text before that.

It uses your own ChatGPT plan, Plus or Pro, within its limits. The first time, tap **Continue with ChatGPT** and sign in on OpenAI's page in your browser: there is no key to enter and nothing else to install. If you do not want it, **Leave it out** takes it off the screen, and Settings can bring it back.

Each document has a conversation of its own, which goes on when you come back to it, also another day: "as I said about the introduction" works. **Settings** (the sliders at the top) has your account and **Sign out**, the model, from the list that ChatGPT gives for your account, quick or careful answers, the language you speak, the voice that reads to you, and **Start a new conversation**.

By voice: tap **Voice** and speak. "Keep it", "go back", "read it", "mute" and "stop" are for Inkwell itself; the microphone button turns it off at once. The voices are those of your device, and each is heard when you choose it; **More voices** opens Android's own page, where others can be downloaded. One marked "uses the internet" sends the words it reads to its maker.

What goes where: when you ask something, and only then, the marked passage and, for context, the note it is in go to OpenAI, under your own account and its settings; Inkwell asks OpenAI not to store the answers. Inkwell makes no other connection, and the page that shows your documents is kept off the network. Inkwell never sees your password; the keys it gets instead are kept in its private folder, and signing out takes them back. Your words and ChatGPT's answers are kept there too, for each document, shortened and without the document, and are deleted when you sign out. Speech is turned into text by the device's own speech service, which may be an online one.

Keys: Ctrl+S save, Ctrl+E write, Ctrl+F find, Ctrl+Shift+F find in all notes, Ctrl+O open, Ctrl+N new, Ctrl+/ whole Markdown, Ctrl+B and Ctrl+I, Ctrl+Z and Ctrl+Y, Ctrl+K talk, Ctrl+Enter keep, Ctrl+M microphone, Ctrl+P print, Ctrl+\ side panel, Ctrl+plus and minus size, Alt+left and right width, Alt+up and down the note before and after.

## Build and test

    ANDROID_JAR=/path/to/android-33/android.jar ./build.sh     # makes out/inkwell.apk
    tests/run.sh OUT [list-of-markdown-files]                   # the core, on a JDK
    tests/page.sh OUT t_read.js                                 # the page, in mutool; also t_files.js, t_panel.js, t_diagram.js, t_write.js, t_talk.js, t_fix.js, t_again.js, t_again2.js, t_random.js, t_real.js

`src/` holds the core in plain Java (`Markdown`, `Doc`, `Core`, `Diff`, `Talk`, `Gpt`, `Account`) and the Android layer (`Main`, `Voice`, `Voices`); `assets/` holds the page. The first build makes a signing key in `~/.config/mdink`. Keep a copy of it: Android only installs an update signed with the same key.

## Licence

MIT. The libraries and the typeface have their own licences, listed in `assets/notices.txt`.

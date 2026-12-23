<img src="logo/icon.svg" width="88" alt="">

# mdink

Reads and writes Markdown on Android phones, foldables and tablets. It opens as a reader; the pencil switches on writing, where the piece you tap shows its Markdown and the rest stays typeset.

- Formulas (`$…$`, `$$…$$`, `\(…\)`, `\[…\]`) with KaTeX, tables, tasks, footnotes, alerts, code with colours. Mermaid diagrams are shown as code.
- Open a folder: every note is listed by the title in its header, with search, an outline, and the previous and next note one tap away.
- Three text sizes for hand and three for desk, size and width by hand, paper, white and night; kept separately for each kind of screen.
- Changes are written when you save. Until then they are kept inside the app. If another program changes the file, the page follows, or asks.
- Files that are not UTF-8 can be read but not changed.
- Talk about a passage, or the whole file, with Claude or Codex, and see the text change as you speak or type.

## Talk

Mark a passage and tap **Talk**, or tap the speech bubble for the whole file. Say what should change, or just ask. The changes appear in their place, old words struck through and new ones marked; go on talking until it is right, then **Keep it** (one step to undo) or **Go back**. Nothing reaches the text before that.

It uses the `claude` or `codex` program that you are signed in to in Termux on the same device, so there is no key to enter. Once:

    D=${PREFIX:-$HOME/.local}/bin; mkdir -p "$D" && curl -fsSL https://raw.githubusercontent.com/mkarpowi/mdink/main/mdink-talk -o "$D/mdink-talk" && chmod +x "$D/mdink-talk"

Then run `mdink-talk` whenever you want to talk, and leave Termux open. It opens mdink and connects it. `mdink-talk code` shows the code to enter by hand, `new` makes another, `stop` ends it. It needs Python 3.

Each document has a conversation of its own, which goes on when you come back to it, also another day: "as I said about the introduction" works. **Settings** (the sliders at the top) has the model to talk with, from the list that Claude Code and Codex give for your account, quick or careful answers, the language you speak, and **Start a new conversation**.

By voice: tap **Voice** and speak. "Keep it", "go back", "read it", "mute" and "stop" are for mdink itself; the microphone button turns it off at once.

What goes where: the marked passage and, for context, the note it is in go to mdink-talk on this device, and from there to Anthropic or OpenAI, under your own account. mdink itself makes no other connection. Android asks for the internet permission even for one inside the device; the page and the documents are kept off the network. The two sides prove to each other that they know the code before any text is sent. The agents are started without tools. Claude Code and Codex keep the conversations in their own folders in Termux, as they do with every other; mdink-talk notes only which one belongs to which document, by a number that does not tell its name. Speech is turned into text by the device's own speech service, which may be an online one.

Keys: Ctrl+S save, Ctrl+E write, Ctrl+F find, Ctrl+O open, Ctrl+N new, Ctrl+/ whole Markdown, Ctrl+B and Ctrl+I, Ctrl+Z and Ctrl+Y, Ctrl+K talk, Ctrl+Enter keep, Ctrl+M microphone, Ctrl+P print, Ctrl+\ side panel, Ctrl+plus and minus size, Alt+left and right width, Alt+up and down the note before and after.

## Build and test

    ANDROID_JAR=/path/to/android-33/android.jar ./build.sh     # makes out/mdink.apk
    tests/run.sh OUT [list-of-markdown-files]                   # the core, on a JDK
    tests/page.sh OUT t_read.js                                 # the page, in mutool; also t_write.js, t_talk.js, t_fix.js, t_random.js, t_real.js

`src/` holds the core in plain Java (`Markdown`, `Doc`, `Core`, `Talk`, `Pipe`, `Diff`) and the Android layer (`Main`, `Voice`); `assets/` holds the page. The first build makes a signing key in `~/.config/mdink`. Keep a copy of it: Android only installs an update signed with the same key.

## Licence

MIT. The libraries and the typeface have their own licences, listed in `assets/notices.txt`.

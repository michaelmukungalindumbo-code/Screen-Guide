# TapThere: read this first

Notes for a new Claude chat that works only on **TapThere**. For TapThere, this file takes the place of the repository's `CLAUDE.md`, which is for ScreenGuide's AI fixer. State on 30 December 2026.

## What TapThere is

An Android app with one job: someone you trust sees your screen and shows you where to tap. It came out of ScreenGuide's "Get help from someone", the part that worked best in testing.

- The person taps **Get help**, picks a helper, and the helper gets a link by WhatsApp or SMS. **The helper installs nothing.**
- The helper sees the screen (or only its words) and taps a place. A ring shows on the person's phone.
- Both can send voice notes. The person can also type (the owner asked for this on 30 December) or tap a quick answer.
- It never taps or types for the person.

Left out on purpose, they stay in ScreenGuide: teaching a guide, shared tasks, offline tasks, AI questions, ads, sign-in.

## How the owner works

- Solo developer in Zambia (UTC+2). **He works only on his phone.** No computer, no terminal.
- Short replies in plain English. One thing to do at a time. Give tests as a list with ⬜.
- He sends screen recordings and screenshots: look at every one carefully, find the cause, fix it.
- He wants work only when it is built and checked, not half-checked versions.
- Show him a picture of a new design before or with the test version.

## Rules

1. **Never merge or release anything without a message from him that names the pull request.** "I'm fine with it" is not a release.
2. Never change `.github/workflows/`. Never delete, skip or weaken a test to make it pass. Never change an older `screenguide-src-*.zip`.
3. The AI fixer (`ai-fix.yml`) is switched off on purpose. Leave it off.
4. Privacy. Never show the helper a password, PIN, bank or mobile money screen, or a `*115#`-type menu. Long numbers and codes are painted over on the phone before anything is sent. Nothing is sent before the helper opens the link. Voice notes stay in the server's memory only while help is on. A helper's name and number never leave the phone.
5. Never put real names, numbers, messages or anything from his recordings into code, tests, commits or issues. This repository is **public**. Tests use made-up names.
6. Keys and passwords live only in GitHub Secrets, Render or Cloudflare. Never ask him to paste one into a chat.
7. Never invent Bemba, Nyanja or other local-language wording. New wording is English until he gives the words.
8. It must work on Android 7 and up, on small cheap phones with a weak network.

## Where everything is

| What | Where |
|---|---|
| TapThere's source, unpacked | this branch, `tapthere-src`, folder `tapthere/` |
| Tools | this branch, `tapthere-tools/` |
| Throwaway build branch | `tapthere` (overwritten by each build, **never merged**: `release.yml` would publish it as ScreenGuide) |
| Server (Python, FastAPI, on Render) | repository `Screen-Guide-Server`, file `main.py`, addresses that start with `/live` |
| Privacy page | `/live/privacy` on the server (from version 1.28.9) |

Both repositories need to be added to the new chat, with push access.

### The code (`tapthere/app/src/main/java/zm/screenguide/`)

One source builds both apps. `gradle.properties` says which: `whichApp=tapthere` here, `whichApp=screenguide` in ScreenGuide. `App.kt` has `App.help` (true in TapThere) and `App.name`.

- **Only TapThere:** `HelpHome.kt` (every page of the app), `Helpers.kt` (the list of helpers), `app/src/help/` (manifest, icon, words).
- **Shared live help:** `GuideService.kt` (the ring, the side buttons, sending the screen), `LiveLook.kt` (which words go), `LiveShot.kt` (pictures, what is hidden), `LiveVoice.kt`, `ScreenShare.kt` (Android 10 and older), `AnswerActivity.kt` (speak, type, quick answers), `Server.kt`.
- **Tests:** `HelpAppTest`, `Live*Test` (unit); `TapThereTest`, `LiveGuideTest` (on a phone).

App id `zm.tapthere`, so it installs beside ScreenGuide. Colours: amber on a glass background, light and dark.

### Two chats, one source

The ScreenGuide chat works on the zips on `main`; this chat works on `tapthere/`. A fix in a **shared** file is needed in both. When you change one, tell the owner plainly, so that he can take it to the other chat. Before big work, compare the shared files with the newest zip on `main`.

## How to make a new test version

1. `git clone --filter=blob:none https://github.com/michaelmukungalindumbo-code/Screen-Guide.git` (`gh repo clone` does not work here), then `git checkout tapthere-src`. Change the code in `tapthere/`.
2. In `tapthere/app/build.gradle.kts`, in the line with `applicationId = "zm.tapthere"`, raise `versionCode` by 1 and `versionName` to the next `0.x`. Otherwise his phone may refuse the update.
3. `git commit` and push `tapthere-src`.
4. `tapthere-tools/build.sh "what changed"` (3 to 5 minutes): unit tests, bug finder, build. It prints a download link.
5. `tapthere-tools/phone.sh start`, then `tapthere-tools/phone.sh wait <folder>` until it is complete. Look at the pictures: `python3 tapthere-tools/sheet.py out.png 5 320 <folder>/tt-*.png`.
6. Send him the link, a picture and a short ⬜ list.

`build.sh` needs GitHub, not a local Android kit. Android's own tools are usually not available in the chat's workspace.

### The download link

- He must be **signed in to GitHub in Chrome**. The GitHub app may catch the link: tell him to copy it into Chrome's address bar.
- It gives `ScreenGuide-apk.zip`; inside is `app-debug.apk`, which is TapThere.
- The chat itself could not fetch the file (its storage host was blocked), so it could not be attached. A repository of TapThere's own, with its own release, would give a direct link. That is worth offering him.

### The server

- Clone `Screen-Guide-Server`. Run `bash tests/run.sh` (no keys needed); all must pass. Raise `SERVER_VERSION` with each change.
- A guard test keeps live help apart from the AI: live code may not use anything outside its own part of `main.py`. Do not loosen it.
- Everything for ScreenGuide's live help goes through the same code. A change must be right for both.

## Traps we already fell into

- GitHub's test phone is Android 11, 320x640, with no microphone and **no WhatsApp** (an SMS opens instead).
- The test robot and the app share one process. Do not type into our own text box with `input text`: both lock for 5 seconds. See `typingToTheHelper`.
- On Android 13 and up, an app from outside the Play Store may have a grey Accessibility switch until **Allow restricted settings** is tapped in App info. The app explains this.
- Kotlin: after a one-line `fun x() = …` inside a function, start a new line.
- If the phone test fails in under a minute with "Could not resolve", GitHub could not download a library. Run it again; it is not our code.
- The test phone's "Finished N tests" also counts the skipped ones. What matters: "completed success" and no FAILED lines.
- `gh pr create` does not work here; use `gh api repos/OWNER/REPO/pulls -f title=… -f head=… -f base=main -f body=…`.

## Where we are

**Done:** TapThere 0.1 is built. Its unit tests and phone tests pass, with a pretend helper and a pretend server. These tools were tried from a clean clone on 30 December, and everything passed. That build: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52689313205/artifacts/18216080936 (the same app as the link the owner already has).

**Waiting for the owner**, released from the ScreenGuide chat:
- Server 1.28.9, pull request 75 in `Screen-Guide-Server`: the helper's page says TapThere, and the privacy page exists. Until then the page says ScreenGuide and the privacy link does not open.
- ScreenGuide 0.183, pull request 183 in `Screen-Guide`: typing in ScreenGuide's live help.

Check whether they are merged before you say anything about them.

**Not tested yet with real people:**
- ⬜ WhatsApp opens with the link for the chosen contact
- ⬜ A real helper opens the link, and their ring shows on the phone
- ⬜ A typed message and a voice note arrive, both ways
- ⬜ After Stop, the helper is in the list with "Ask"
- ⬜ A helper in another town, on a slow network

**Before Google Play:** the declarations for accessibility and screen sharing, a contact address on TapThere's own privacy page, a release key, and the name. A quick web search found no app called exactly "TapThere", but that is not a legal check: he should check the name with PACRA too. The name can still change.

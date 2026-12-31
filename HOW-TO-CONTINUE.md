# How to continue with ScreenGuide

For whoever works on ScreenGuide next: a new chat with an AI, or a person. Read this file first, then `CLAUDE.md`.

**The owner, starting a new chat:** connect GitHub, then paste this:

> Work on my ScreenGuide app. The repository is michaelmukungalindumbo-code/Screen-Guide. Read HOW-TO-CONTINUE.md first, and follow it.

The owner works only on his phone, and is not a programmer. Write short messages in plain English. Give him test lists with ⬜ and one step on each line.

## What there is

| What | Where |
|---|---|
| ScreenGuide, the Android app | this repository, one zip for each version: `screenguide-src-v0.XX.zip`. The highest number is the newest |
| The server (it answers questions and decides the steps of AI guides) | repository `Screen-Guide-Server`, all in `main.py`; it runs on Render |
| Ngeya, the second app (help from a trusted person) | this repository, branch `tapthere-src`; read `TAPTHERE.md` there. It has a chat of its own |
| Installed versions | "Releases" of this repository. The app updates itself from there |
| Keys and passwords | only in GitHub Secrets, Render and Cloudflare. **Never** in code, a chat, an issue or a picture |

The server has a free plan and falls asleep. The first answer after that takes up to a minute. **The AI costs money** (prepaid credit); when it runs out, an issue "ScreenGuide's AI credit has run out" is written, and only the parts without AI go on working.

## Four kinds of guides

1. **Offline tasks** ("free guides", about 60). The phone does them alone: no AI, no server, no internet. The owner's most important feature. Files: `Roads.kt`, `RoadsMore.kt` (one function for each task: page in, answer out), `Ahead.kt` (what each task knows of its whole way, for pages of a new version), `Pages.kt` (windows any app can show, and the search of Settings: which word to type for each task), `Explore.kt` (the gallery and its search).
2. **Taught tasks**: a person shows a task once and the phone writes it down (`Teach…` in `Guides.kt`, `TeachWeb.kt`, `Tidy.kt`).
3. **Shared tasks**: a taught task posted for everyone (`Status.kt`, `Runs.kt`).
4. **AI guides** (Smart guide): the server decides each step. These cost money.

`GuideService.kt` reads the screen and shows the ring and the card (`GuideLook.kt`, `RingWindow.kt`). `roadLook` in it is the loop of the offline tasks.

**The rule since v0.186: an offline task never asks the server and never waits for it.** When a page is new to it, in this order: the task's own function, `Pages.kt`, `Ahead.kt` (the nearest next button of the way that is on this page), then "Next: … Not on this page? … tap Help." Help starts again from the first page of the app; in Settings it goes to the search of Settings (`Roads.again`).

## What a phone calls its rows

Every maker uses other words ("Set time automatically", "Auto-set Time"). So a Settings task knows a row in three ways: the names we have seen, the words that say what it is about (`like` in `RoadsMore.kt`), and what the phone itself knows (`roadFacts` in `GuideService.kt`: is the time set by the network, is the dark look on).

**To see how a phone does:** on that phone, ScreenGuide's menu, About ScreenGuide, "Check the Settings tasks". In about a minute it opens every page by itself and writes a report to copy (`SettingsCheck.kt`). A line with `??` is a page that the task does not know, with the names of its rows.

## Repairing an offline task

1. Write the page into a test exactly as the phone shows it: button names only, no names of people, no numbers. `AheadTest.kt` has examples (`hisInfinix`, the YouTube page). See the test fail.
2. Add the missing word to the task in `RoadsMore.kt` and to its list in `Ahead.kt`. Do not make a rule for one page only.
3. Run the quick tests (30 seconds, any computer with Java 17 and Gradle):

```
unzip -q screenguide-src-v0.187.zip -d /tmp/src
bash tools/local-tests/run.sh /tmp/src
bash tools/local-tests/run.sh /tmp/src FuzzTest     # every page it could not follow
```

`FuzzTest` takes every page in the tests and changes it on purpose (a row gone, strange rows added, half of the page). Its limits may go down, never up.

## A new version, from start to end

1. Unzip the newest zip. Change the code. Put `versionCode` + 1 and the next `versionName` in `app/build.gradle.kts` (the first ones in that file are ScreenGuide's, the others Ngeya's).
2. `bash tools/new-version.sh <folder> 0.188 v188 "App v0.188: …"`. GitHub builds it and runs about 600 tests ("Build APK", 3 minutes).
3. `gh workflow run screens.yml --ref v188`: the app on a small phone in GitHub (35 minutes). `bash tools/pictures.sh <run> <folder>` saves the pictures. **Look at them.**
4. If guides changed: `bash tools/robot.sh <folder> robot1 a1 a2 a3`, and again with `b1 b2 b3`, then `b4 c1`. The robot does the tasks as a person would. A line with `!!` in the `words-` files is a fault.
5. Open a pull request. Tell the owner in a few lines what changed, with a ⬜ list to try, and ask him to answer "Release app v0.188 (pull request N)".
6. **Merge only after he names that pull request.** The merge releases it to everyone: "Release APK" does the rest. Afterwards check that the newest release has the new file.

## Rules of the owner

- Never release without his message naming the pull request.
- Never guide inside banking or mobile-money apps. Never point at money, PIN or password screens.
- His recordings and pictures are private: nothing personal from them goes into code, tests, issues or commits.
- Never invent words in Nyanja or Bemba. New words are in English until he gives the translation.
- Never change an older zip or `.github/workflows/`. Never delete, skip or weaken a test.
- The AI fixer (`ai-fix.yml`) costs money and is switched off. It stays off until he says that testing is done.
- Say honestly what was tested and what was not. GitHub's phone has no WhatsApp and no Play Store, so those tasks are tested on written copies of the pages, and really only on his phones.

## Known and open (31 December 2026)

- AI guides wait for credit. Then: server pull request #66 (its own exam decides), and the reports #139, #126 to #129, #39 to #41.
- The search in shared tasks sees only the newest 80.
- Before a launch in Google Play: a developer account, the declaration for the accessibility service, and the "relay" key that must be the same in Cloudflare and Render.
- ScreenGuide has everything that it shares with Ngeya up to Ngeya 0.8. Ngeya 0.9 shows the helper whose network is slow; ScreenGuide's own "Get help from someone" does not yet.
- Files that Ngeya shares with ScreenGuide and that changed in v0.186 and v0.187: `GuideService.kt`, `GuideLook.kt`, `Guides.kt`, `StepNav.kt`.

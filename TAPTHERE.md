# Ngeya (called TapThere until 30 December): read this first

**The app is called Ngeya from version 0.4.** It is a **Mbunda** word, the owner's own choice; he says it means a light, like a lantern, that leads you somewhere. He confirmed the spelling, Ngeya, and the language in writing on 30 December. Only what people see was changed. This file, the folders, the branches, the test names and the app id `zm.tapthere` still say tapthere, and "TapThere" below means this app.

Notes for a new Claude chat that works only on **TapThere**. For TapThere, this file takes the place of the repository's `CLAUDE.md`, which is for ScreenGuide's AI fixer. State on 30 December 2026.

## What TapThere is

An Android app with one job: someone you trust sees your screen and shows you where to tap. It came out of ScreenGuide's "Get help from someone", the part that worked best in testing.

- The person taps **Get help**, picks a helper, and the helper gets a link by WhatsApp or SMS. **The helper installs nothing.**
- The helper sees the screen (or only its words) and taps a place. A ring shows on the person's phone.
- Both can send voice notes. The person can also type (the owner asked for this on 30 December) or tap a quick answer.
- The buttons at the side: Watching, Speak, Type, Stop. Type took the place of Repeat in 0.3 (his idea, 30 December). A tap on the helper's card, or on Watching, says it again.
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
| Throwaway build branch | `tapthere` (overwritten by each build, **never merged**: `release.yml` would publish it as ScreenGuide); `ngeya-release` is the same for a version that goes out |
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

**First test with a real helper, 30 December, his recording of 0.1.** It worked: the helper opened the link, the ring, a typed message and voice notes both ways. What was wrong, and is fixed in **0.2** (all but the first two in shared files):

| Seen | Cause | Fix |
|---|---|---|
| The helper had no WhatsApp: a dead end | only one way to send | `HelpHome`: Send in WhatsApp / Send as SMS / Copy; `Helpers.One.sms` remembers the way; `Live.sms()` fits in one SMS |
| The side buttons lay over the chat while he sent the link | 20 seconds were counted from the start only | `Live.sending` |
| "This link is for your helper, not for this phone", in his own chat; and "your helper is here" was not said | a chat shows the page's name under the link, and `LiveLook.ownPage` took that for the page. `Live.came` stayed false: the helper was not counted in the list, and help would have stopped after 15 minutes ("Nobody opened the link") | the name counts only as the title of a web page (WebView), or with the page's own words; a point, a word or a voice note also proves that somebody is there |
| "Tap ..." stayed after he had tapped, and the ring stayed on the search box | his phone's list of apps does not report taps | `LiveLook.left` and `LiveLook.inTheBox` |
| The side buttons came back 4 seconds after the answer panel | most likely Android's late `onStop` (not seen on GitHub's phone) | `AnswerActivity.onPause` when it is closing |
| "Watchin" | larger letters | `GuideLook.sideButton` makes the word fit |

**0.3** (his idea, 30 December): Type at the side in place of Repeat, Answer is now Speak, and the voice card says "Tap here to hear it again". He asked that the icons are uniform: `TapThereTest.theIconsAreAlike` measures them and keeps a large picture (`tt-24-side-buttons.png`). It has all of 0.2 and passed all its tests: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52704446066/artifacts/18221272390 (sent to him on 30 December).

0.2 passed all its unit and phone tests: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52697365874/artifacts/18218737727 (sent to the owner on 30 December).

ScreenGuide has the same faults in `LiveLook.kt`, `GuideService.kt`, `Guides.kt` (`Live`), `GuideLook.kt`, `AnswerActivity.kt` and `LiveVoice.kt`: its chat should take them over from here (commits of 30 December, "TapThere 0.2", "TapThere 0.3" and "Ngeya 0.6").

**0.4** (30 December): the new name, Ngeya, and nothing else. `HelpAppTest.oneNameEverywhere` guards that the manifest and `App.name` say the same word and that the old name is in no words of the app. It passed all its unit and phone tests: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52714244953/artifacts/18225267211 (sent to him on 30 December; it has all of 0.2 and 0.3).

**0.5** (his recording of 0.4, 30 December): his helper has no WhatsApp, and Ask opened WhatsApp by itself every time. Only WhatsApp knows who has it, and Ngeya may not read the contacts, so now the page asks the first time ("Does ... have WhatsApp?": yes, no, copy the link) and nothing opens by itself. After that the way that worked is used at once: an SMS always, WhatsApp only when that helper has come from there (`Helpers.way`, `HelpHome.waiting`). "Has not helped you yet" is gone (his words: "It's not necessary"). Only Ngeya's own files changed. All unit and phone tests passed: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52720965393/artifacts/18227988008 (sent to him on 30 December). In one earlier run `typingToTheHelper` failed because the robot held the phone for the same 5 seconds the test waits; it passed unchanged the next time.

**0.6** (two recordings of 0.5, 30 December). All unit and phone tests passed: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52726193211/artifacts/18231065992 (sent to him on 30 December). **The first whole task with a real helper worked**: he typed what he wanted, and she led him to the document scanner in Google Drive in under two minutes.

| Seen | Cause | Fix |
|---|---|---|
| 41 of 101 seconds, from the download to the message, went to switching Ngeya on | Android 13+ switches it off and locks the switch ("Restricted setting") with every version installed from a file; the way to open it is only there after the locked switch was tapped once; he looked for App info himself | `SwitchOn.kt`, `HelpHome.unlock`: three steps in order, the button opens the right place, and Ngeya comes back by itself when it is on. Not from Google Play |
| The hint under the list was cut off | Android 12+ shows two lines of a toast | short ones, tested |
| "Tap Drive" stayed 7 seconds over Drive, "Tap Scan" 3 | an app that is opening does not answer yet | `GuideService.liveOver`: the phone's own list of windows |
| "Tap Toggle menu" stayed 12 seconds after the tap | new apps (Compose) do not report taps, and the button was still there | `LiveLook.opened`, `LiveLook.otherPage` |
| "Toggle menu" is written nowhere: it is a "+" | the name is for screen readers | `LiveLook.say(icon)`, `livePictured`: "Tap here.", except for names everybody uses (Search, Back) |
| Her tap on "Scan" went to a file behind the menu; then the ring was only round the small picture | the button has no name of its own, only its picture and its words were sent | `liveWhole`: the whole button, on both sides |
| "Well done!" lay on the camera's button | the count of buttons under the card was not renewed in live help | `lastNodes` in `showLivePoint` |

Not explained: 35 seconds in Drive before her next ring. It needs a recording of the helper's phone. The lock itself could end with Google Play's testing track (apps from a store are not locked) or with ScreenGuide's own updater (`Updater.kt`), which Ngeya leaves out on purpose: his decision.

Shared files changed in 0.6, so ScreenGuide needs them too: `GuideService.kt`, `LiveLook.kt`.

**0.7 and server 1.29.0** (his two pictures of the helper's page on a tablet, 30 December: "It's not polished"). App, all unit and phone tests passed: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52749574693/artifacts/18239947675. Server: pull request 76 in `Screen-Guide-Server`, **released on 30 December** on his word (asked "Do you want me to release pull request 76?", he said "Go ahead"); `/version` on the server says 1.29.0. 0.7 works with the old server too; our buttons then stay in the picture.

| Seen on the helper's page | Cause | Fix |
|---|---|---|
| Grey slabs over whole rows, over the "+" and over the open menu (most likely the 35 seconds in Drive) | a file's row in Drive has only a name for screen readers; with a long number in it the whole row was painted over | `LiveShot.ink`: only what is not plain background is painted over, and a button drawn later with its own colour stays (`LiveTree`) |
| The person's card and side buttons lie over the screen | they are on the phone, so they are in its picture | `liveWithout`: the places under them come from the app's own window (Android 14+ only), and only when it is the same all round them. Then the page draws the ring (`clean`, `ring`) |
| Two rings, one a small square | the page's own mark and the ring in the picture | one ring, drawn by the page |
| Her tap on "Scan" did not find the button | a menu that slides in was remembered where it began | `liveFresh`; `liveSnap` |
| She had to scroll; the screen was higher than the page | drawn as wide as the page | server 1.29.0: all of it in sight, "Larger" when wanted; what to say in one row |

How to look at the helper's page here: Playwright and Chrome are in the workspace; serve `main._LIVE_PAGE` with a made-up `/view` and `/pic` and take pictures at 600x790 (his tablet), 360x640 and 412x790.

**Not tried on a real phone:** the app's own window (Android 14+): GitHub's test phone is Android 11, so a stand-in was used. When it does not fit, the old way is used. A second test phone with Android 14 needs a change in `.github/workflows/`, so his word.

Shared files changed in 0.7, so ScreenGuide needs them too: `GuideService.kt`, `LiveShot.kt`, `Guides.kt`, `Server.kt`, `MainActivity.kt`.

**0.8** (two recordings and a picture, 30 December). All unit and phone tests passed: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52764527176/artifacts/18247162330 (sent to him on 30 December).
- "why can't I pick how I share the link, why does it have to be automatic?" His phone was in flight mode with Wi-Fi on, and Ngeya opened an SMS by itself (the rule of 0.5: after the first time the way that worked). **Rule now: he chooses each time, nothing opens by itself.** Ask shows WhatsApp, SMS, Another app and Copy the link at once; the link is made while he chooses (two seconds, before he waited for it); "Last time" is only a word beside the way; "Flight mode: it may not go" stands beside SMS. The waiting page has one line for sending again. `HelpHome.ways`, `pick`, `send`; `HelpAppTest.nothingOpensByItself` guards it.
- Switching on took 77 seconds with 0.7, longer than before: **on his Infinix the page about Ngeya has no three dots when Ngeya opens it**; opened from the phone's list of apps it has them. Now the button opens that list on phones by Transsion and OPPO (`SwitchOn.byList`). Not tried on his phone yet.
- Only Ngeya's own files changed (`HelpHome.kt`, `Helpers.kt`, `SwitchOn.kt`).

**0.9 and server 1.30.0** (30 December, he said it aloud: "I've found it easier to use the app if I'm using the tablet's hotspot … when I tried using independent mobile networks, MTN and Airtel, the response time is taking forever"). All unit and phone tests passed: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52784710279/artifacts/18255672125 . The server part, pull request 77 of Screen-Guide-Server, was **released on his word on 31 December** (`/version` says 1.30.0, at both addresses).
- Measured with `tapthere-tools/slow.py` (the real server code and the real page in Chrome, a pretend phone, a pretend network; not on MTN or Airtel): the tap reached the phone in half a second on every network; **a new page took 10.5 seconds to reach the helper on a weak network (128 kbit/s up) and 16.5 on a poor one (64)**. Now 3.7 and 7.2, and its words after 1.2 and 1.9.
- Why: the picture was sent again for our own ring, so the next page waited behind it; it was heavy; the page asked for it in one more trip.
- App: the picture is as small as the network needs (`LiveShot.size`, 540 down to 260 wide); not sent again for our ring (`LiveShot.still`, Android 14 and later); the words of a new page first when it is slow (`liveWords`, `coming`); newer screens win (`seq`); a picture stuck for 15 seconds is given up (`Server.giveUp`); the two ways to the server are asked together and the quicker one is used (`Server.race`: one of his networks refuses the first one).
- Server: `same`, `coming`, `seq`, `took`, `/left`, the picture inside `/view`, a helper counts as gone after 20 seconds and not 8, a lost tap is sent again and is still one (`cid`), "Their network is slow" / "Your network is slow". `tests/test_v1300_slow.py`.
- The helper's link is on onrender.com, the address one of his mobile networks refused on 14 December. A helper on that network could not open it at all. Not solved: the relay's address has his full name in it; an own web address for Ngeya would be the answer (before Google Play).
- For ScreenGuide later: `GuideService.kt`, `LiveShot.kt`, `Server.kt`, `Guides.kt`, `MainActivity.kt`.

**0.10** (his picture of the front page, 31 December, a red box around the two lines at the bottom: "Some of this information should be in the tutorial"). All unit and phone tests passed: https://github.com/michaelmukungalindumbo-code/Screen-Guide/actions/runs/52938620965/artifacts/18319680112 (sent to him on 31 December).
- There was no tutorial. Now: three short pages with a drawing each, the first time Ngeya is opened (before the switch), and in the menu as "How Ngeya works" (`HowItWorks.kt`, `HelpHome.how`). Skip, Next, Start; the phone's back goes one page back.
- **Rule: the front page is for asking.** "They never see bank, PIN or password screens" and "They can never tap or type for you" are gone from it; "Long numbers are painted over" too. What they choose ("My screen", "Only words") is still explained under the choice. The two lines also stay on the page while a helper is there, and in short on the page where they agree (Google asks for that).
- Only Ngeya's own files changed.

**0.11 and 0.12: Ngeya updates itself** (31 December: "Why can't I update it like I update screen guide"; asked whether to add the updater, the new automation file and the public download page for each tested version, he answered "Go ahead").
- Ngeya's public page: https://github.com/michaelmukungalindumbo-code/Screen-Guide/releases/tag/ngeya . It is a **pre-release**, so ScreenGuide's updater (it asks for the latest release) never sees it: keep it that way. `version.json` there says which version is the newest.
- **How a version goes out from now on:** write one line in `tapthere/whatsnew.txt`, raise the version, `build.sh`, `phone.sh`, look at the pictures, then `tapthere-tools/release.sh`. He agreed to this for every tested version of Ngeya's app; tell him each time. **Pull requests (server, ScreenGuide) still need his word each time.**
- The automation file is `tapthere-tools/ngeya-test-version.yml`. `build.sh` puts it only in the throwaway branch; `release.sh` pushes the tested commit to the branch `ngeya-release`, which starts it. It refuses a commit that did not pass on the test phone, or that is not Ngeya. Nothing in `.github/workflows/` on main was changed. (A chat cannot push tags: 403.)
- App: `HelpUpdate.kt`, `HelpHome.updates`, `offer`, `update`; the download and the installing are ScreenGuide's (`Updater.kt`). Looks once an hour when Ngeya is opened, never while somebody helps, or while the switch is off. The permission is only in `src/help/debug`: the version for Google Play has none of it.
- Android 11 closes the app at the moment "Allow from this source" is switched on, so what it was about to do is written down (`HelpUpdate.waiting`). ScreenGuide forgets it there (`MainActivity.updateWaiting`): tell its chat.
- 0.12 is 0.11 with a new number, so that he can try the button.

**0.13** (his picture, 1 January: "Read the comment on the card"; on Ngeya's public page). The card said "Look for “Updates”. Your helper pointed at it, but it is not on this screen now", with the ring on Updates right under it, in WhatsApp.
- The button was not found at the moment the tap came and was found a little later: the ring came, the card stayed as it was. **Rule: the card and the ring always say the same.** Found later: the card is written again and moves out of the way (`liveCard`, `liveCardHere`). Before it says "not on this screen" it looks three times more, about a second (`LiveLook.TRIES`). "Look for …" stays 20 seconds and not 5, so that they have time to find it. Why it was not found at once in his case is not known.
- The ring lay on the letters, and the arrow on the button's own picture. While a button at the bottom has a badge, its name for screen readers is "Updates, New notification" (that is how Google's own buttons of this kind do it; not checked inside WhatsApp): Ngeya took that for another thing and ringed only the word. Now it is the same button (`LiveLook.same`, `inside`), the helper gets it once, with the short name, and small words get room inside the ring (`LiveLook.room`).
- For ScreenGuide later: `GuideService.kt`, `LiveLook.kt`. Phone test `aButtonFoundLater`.

**0.14 and server 1.31.0** (his test with a helper on a tablet, 1 January: two recordings and pictures of both, "What do you think"; 0.14 is on the public page; the server part, pull request 78 of Screen-Guide-Server, was **released on his word on 1 January**: `/version` says 1.31.0 at both addresses). The whole task worked: Drive, "+", Scan, one page scanned, in about a minute and a half; switching on took 35 seconds (77 before).
- **25 seconds lost:** the helper tapped Drive's "+" twice and the ring went to the three dots of the file under it. What lies under another button is now cut off or left out of what the helper can tap (`LiveLook.free`, `GuideService.liesOver`).
- **The scanner was never shown:** from the moment it opened (1:12) until the end (2:32) the helper saw Drive's old menu, with "They are in Google Play services" above it. Google's own part of the phone (`com.google.android.gms`) was always taken for a small window over an app. Now: on Android 14 and newer the window's own picture says whether anything shows through it (`liveOpaque`, `LiveShot.opaque`); on older phones the last page is compared with what is there (`liveBehind`), and an old page is never drawn behind something else. If too little of such a page can be read (fewer than four names, and not a scanner), it is not shown, because Google's pages also hold passwords and cards: the helper is told.
- **Rule: the helper never sees an old page as if it were the one that is open.** If another app is in front and nothing of it was sent for 8 seconds, the helper is told (`liveStuckNow`, `blind`, with a reason in `why`, which the server counts as `live_blind_…`).
- Not proved on his phone: why exactly only one small part of the scanner was known. The names on a page are now asked again every two seconds while there are fewer than four.
- "They are in Drive" stays while Google's or Android's own window is over it.
- Server: "This page cannot be shown" with a button "Ask what they see"; the thin second ring on the tablet is gone. `tests/test_v1310_blind.py`.
- Phone test `aPageOfGoogles`. Trap: `uiAutomation` without the flag restarts our service in the middle of a test.
- For ScreenGuide later: `GuideService.kt`, `LiveLook.kt`, `LiveShot.kt`.

**Ngeya's own web address** (1 January, his picture of the SMS with the link: "Why is it still showing screen guide? Isn't it supposed to be an independent app"; asked whether to prepare the free address, he answered "Yes, a free").
- The link came from the server both apps share, whose address has ScreenGuide's name. `tapthere-tools/address/` is a Cloudflare Pages site that passes Ngeya's requests on to it: `_worker.js` (only `/live/…`, `/health`, `/crash`, `/event`, `/config`, `/privacy`; the rest of the server cannot be reached by it) and `index.html`. It keeps nothing. Checks: `node tapthere-tools/address_test.mjs`. He uploads the two files as a zip (`zip -X ngeya-address.zip _worker.js index.html`, both at the top of the zip) under Workers & Pages, Create application, Pages, Drag and drop, project name `ngeya`. **Not a Worker: a Worker's address has his full name.**
- Tried with `slow.py` and the real page (`PAGE=`): as quick as without it; about 50 requests a minute for the helper. Free: 100,000 a day, shared with ScreenGuide's relay.
- Waiting: (1) he makes the site and tells the address it got; (2) the server change, branch `own-address` of Screen-Guide-Server (1.32.0, `_LIVE_HOMES`), becomes a pull request only when the address answers, and waits for his word; (3) Ngeya 0.15 uses the address in place of the relay and for the privacy policy.
- Before Google Play: `CONTACT_EMAIL` is not set on Render, so the privacy policies name no address to write to. Ask him which one; he sets it on Render.

**Released:** server 1.28.9, pull request 75 in `Screen-Guide-Server`, on 30 December, when the owner wrote "Release pull request 75". The helper's page says Ngeya for Ngeya 0.4 (an older TapThere still gets ScreenGuide's name), and `/live/privacy` was seen live.

**Waiting for the owner**, released from the ScreenGuide chat:
- ScreenGuide 0.183, pull request 183 in `Screen-Guide`: typing in ScreenGuide's live help.

Check whether they are merged before you say anything about them.

**Not tested yet with real people:**
- ⬜ 0.11 by hand (the last three steps), then 0.12 with the Update button: does the switch stay on, does Ngeya open again by itself;
- ⬜ 0.9 and newer on MTN and Airtel, after server 1.30.0: does the helper's page say whose network is slow, and how long does a new page take;
- ⬜ 0.8 on his phone: the list of apps, then Ngeya, then the three dots; how long it takes now;
- ⬜ 0.7 with server 1.29.0: a picture of the helper's page in Drive with the menu open;
- ⬜ 0.6 on his phone: the three steps, and back by itself; the words go soon after a tap; Ask puts the question, No opens the SMS with the link in it, and the next Ask opens the SMS at once; Type opens the keyboard at once; a tap on the voice card plays it again
- ⬜ Send as SMS, no false card in the chat, "Tap ..." goes after the tap, the side buttons come back at once
- ⬜ After Stop, the helper is in the list with "Helped you today"
- ⬜ WhatsApp opens with the link for a contact who has it
- ⬜ What the helper sees on their own phone (no recording of it yet)
- ⬜ A helper in another town, on a slow network

**Before Google Play:** the final app id (`zm.tapthere` was kept in 0.4 so that the test version updates in place and his helpers stay; change it in the last version before publishing, because it can never change after that; the phone then sees a new app, so the switch and the helpers must be set again), the declarations for accessibility and screen sharing, a contact address on TapThere's own privacy page, a release key, and the name.

**The name** (all checked on 30 December by web search only; not checked: PACRA, the Play Store's own search page, which does not allow our tools, and other countries):
- **Ngeya**: his choice. No app, company or trademark of this name was found; a singer has it as a surname. Close-sounding: Neya, Genaya. No dictionary page for the word was found either, so the meaning rests on his word. People outside Zambia will not know it: shop title idea "Ngeya: Phone Help" (30 letters at most).
- Why not TapThere: TapThere, Inc. (USA) had a live-video app of this name (closed; US trademark 5163777 cancelled), and "Tap Here: Phone Help with AI" does nearly the same job now.
- Looked free, if he ever wants another: SeeAndPoint, KinAid, CallKin, PointKin, LendAFinger, HelperRing, ViewAid, PhoneKin. KinGuide is used only in other fields (a surgery robot; KinForward's advisers).
- Used already: ScreenKin, NearHand, HelpRing, FarHelp, KinPoint, RingGuide, HelpKin, ShowMeWhere, PointForMe, GuideKin, KindRing, PointPal, PointMeRight, HelpApp, NearKin, ShowKin, ShowMe, CallPoint, CallAid, TapAid, TapKin, Tapit, TapKit, Seekin, SeeIt, Aidna, Ariadne.

# UHF TV for Android TV

The TV client for a UHF TV server. It is the web library, made for a remote: the same sidebar,
header and channel list, with full-screen playback and television controls on top.

It is a companion, not the library. Your UHF TV server holds the catalog (55,000+ items, live
channels, everything you add in the web app); this app reads `/api/library`, `/api/items` and
`/api/search` from it and plays what you pick. Add sources to the server and they appear here
without a new APK.

## What it looks like

![The library: the web sidebar, header and channel list](screenshots/library.jpg)

![The channel sidebar over full-screen playback](screenshots/sidebar.jpg)

![Playing full screen with the on-screen display](screenshots/playing.jpg)

The layout mirrors the web app at television size:

- **Sidebar** — the tuning-scale mark and UHF TV on top, sections grouped under red headings, counts
  at the right, and an active row in white. The active section's tags open beneath it, as on the
  web (`Films › All · Bollywood · Tollywood · Hollywood`), and **SETTINGS · MENU** sits at the
  bottom.
- **Header** — the search box (`SEARCH LIBRARY [/]`), the **UNDER 20 MIN** filter and the red
  **TUNE IN** button.
- **Channel list** — hairline rows: a 4dp signal-red keyline and lighter panel on the row in use, a
  16:9 thumbnail, the title over a mono capitals line with the `LIVE` badge, duration, channel and
  age, and a right-aligned count strip above.

Pick a section on the left, open its tags or the channel list on the right, press OK: it plays full
screen. Lists ask the server for the newest upload first, and **TUNE IN** drops you into a random
item from the section you are browsing, part-way through, like changing channel.

## Remote

| Button | Browse | Playing | Channel sidebar open |
| --- | --- | --- | --- |
| `↑` `↓` | Move through sections or channels | Next / previous channel | Move through sections, tags or channels |
| `←` | Move from the channel list to the sidebar | Open the channel sidebar | Close the sidebar (from the sidebar) |
| `→` | Move from the sidebar into the channel list | Forward 10 seconds (video) | Move from the sidebar into the channel list |
| `OK` | Select a section or tag; play a channel | Show or hide the on-screen display | Switch to the highlighted channel, in place |
| `CH+` `CH-` · `PAGE±` | Previous / next section | Next / previous channel | Previous / next section |
| `II` (play/pause) | — | Pause / resume | — |
| `REW` `FF` | — | Back / forward 10 seconds | — |
| `SEARCH` | Focus the search box (library, then YouTube) | Back to the library | Close the sidebar |
| `MENU` | Server settings | Server settings | Server settings |
| `BACK` | Leave search results, then exit | Back to the library | Close the sidebar |

Some TV firmwares (Xiaomi Mi TV among them) keep `CH+`/`CH-` for their own tuner and never pass
them to apps. `PAGE+`/`PAGE-` and the D-pad do the same thing, so the app still works there.

## Playing

- **The channel sidebar stays on top of the picture.** Press `←` while anything is playing: the
  sidebar and channel list slide over the dimmed video and audio keeps going. Browse a section or
  its tags, press `→` into the channel list, `↑↓` to a channel, `OK` — playback switches in place
  without leaving the player. `←` on the sidebar or `BACK` closes it. Channel up/down then keeps
  walking the section (and tag) you switched to.
- **A television OSD.** `OK` shows or hides it: section and `CH 003 / 277` across the top, the title,
  channel and `LIVE` or `AUTO NEXT` below, and for videos a progress bar with elapsed and total
  time. `PAUSED` sits in the middle while paused, and the OSD stays up until you resume.
- **Auto next.** Streams and YouTube videos move on to the next channel when they end.
- **HLS and MP4** play in ExoPlayer (Media3), so they use the TV's hardware decoder. Per-stream
  `Referer`/`User-Agent` and the server's proxy are honoured.
- **YouTube** plays in a WebView through the YouTube IFrame API, with its own chrome off: the
  picture is the whole screen and the remote drives it. If the owner has blocked embedding, the
  dial skips ahead.
- **Iframe embeds** load in a WebView.

## Search

`SEARCH` on the remote (or selecting the header box) focuses the search field and opens the
keyboard. Submit a query and `/api/search` runs the whole library — live channels included, films
first — and falls back to YouTube for what the library does not hold. Those come back as ordinary
items with `YouTube ·` in place of the channel name and play the same way. Results replace the list
and the count strip shows the totals; `BACK` clears the search and returns to the section you were
on.

## Build

Needs JDK 17+ and the Android SDK with `compileSdk 36` (`ANDROID_HOME` or `local.properties`).

```bash
cd android-tv
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease        # signed, when keystore.properties is present
```

Releases need a keystore. Create `android-tv/keystore.properties` (git-ignored):

```properties
storeFile=../uhf-tv-release.jks
storePassword=…
keyAlias=uhf-tv
keyPassword=…
```

Keep that keystore: updates must be signed with the same one, or Android refuses to install them
over the old app.

## Install

```bash
adb connect <tv-ip>:5555     # once, if your TV allows network debugging
adb install -r app-debug.apk
```

It appears in the TV launcher as **UHF TV**. First run asks for the server's address:
`http://192.168.1.10:3456` — the computer running the web app, on the same network or over
Tailscale. `MENU` gets you back to that screen.

## Talking to the server

The app needs a few things from your server:

- `GET /api/library` — the sections, their labels, groups, tags and counts. New sections appear here.
- `GET /api/items?category=…&tag=…&quick=…&order=newest&limit=…&offset=…` — the items in a section,
  paged.
- `GET /api/items?category=…&random=1` — one random item, for **TUNE IN**.
- `GET /api/search?q=…` — the library, then YouTube.

The server only answers to addresses listed in `UHF_ALLOWED_HOSTS`: put the **server's** address
there, exactly as you type it on the TV (without `http://` or the port). Set it in the server's
`.env.local` and restart, otherwise every request is answered with 403.

The server binds to `127.0.0.1` by default. For a TV you need it reachable on your network:

```bash
UHF_ALLOWED_HOSTS=192.168.1.106 npx next dev -H 0.0.0.0 -p 3456
```

### A TV in another house

[Tailscale](https://tailscale.com) connects the TV to the server without putting it on the internet.

1. Install Tailscale on the server and on the TV (it is in the Play Store), signed in to the same account.
2. In the server's `.env.local`, set `UHF_ALLOWED_HOSTS` to the server's Tailscale name, such as
   `home-server.tail1234.ts.net`, and restart.
3. On the server, run `npm run build && npm start`, then `tailscale serve --bg 3456`.
4. On the TV, enter `https://home-server.tail1234.ts.net`.

The server stays bound to `127.0.0.1`. Use `serve`, never `funnel`.

Over USB/adb you can sidestep the whole question for testing:

```bash
adb reverse tcp:3456 tcp:3456      # then point the app at http://127.0.0.1:3456
```

Note that the web app's README warns against exposing it to a network: `/api/proxy` will fetch any
URL it is given. Keep it on a network you trust, or put it behind Tailscale.

## Layout of the code

| File | What it does |
| --- | --- |
| `MainActivity.java` | The library: web-style sidebar with nested tags, header, channel list, search, Tune In, D-pad focus |
| `PlayerActivity.java` | Full screen playback, the OSD, auto-next and the channel sidebar overlay |
| `SetupActivity.java` | The one setting: the server address |
| `Library.java` | Models, JSON parsing, and the shared session (section, tag, quick, items, position) |
| `Api.java` | `HttpURLConnection` and a thread pool — no networking library |
| `ImageLoader.java` | Thumbnails with an `LruCache` — no image library |
| `Ui.java` | The design tokens and state drawables, mirroring `app/globals.css` and `components/ui.tsx` |

No AndroidX UI toolkit, no Kotlin, no Compose: plain views, so it installs on Android 5.0 and up
and runs comfortably on a 1 GB television.

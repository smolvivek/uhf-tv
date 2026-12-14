<p align="center">
  <img src=".github/banner.png" alt="UHF TV" width="100%">
</p>

<h3 align="center">A television for your own library</h3>

<p align="center">
  <a href="#quick-start">Quick start</a> ·
  <a href="#sections">Sections</a> ·
  <a href="#search">Search</a> ·
  <a href="#keyboard-and-remote">Keyboard</a> ·
  <a href="#configuration">Configuration</a> ·
  <a href="#self-hosting">Self-hosting</a> ·
  <a href="#android-tv">Android TV</a> ·
  <a href="#http-api">API</a>
</p>

<p align="center">
  <img alt="Next.js 16" src="https://img.shields.io/badge/NEXT.JS%2016-0a0a09?style=flat-square&logo=nextdotjs&logoColor=f4f4f0">
  <img alt="TypeScript" src="https://img.shields.io/badge/TYPESCRIPT-0a0a09?style=flat-square&logo=typescript&logoColor=f4f4f0">
  <img alt="SQLite" src="https://img.shields.io/badge/SQLITE-0a0a09?style=flat-square&logo=sqlite&logoColor=f4f4f0">
  <img alt="Docker, amd64 and arm64" src="https://img.shields.io/badge/DOCKER%20AMD64%20%2B%20ARM64-0a0a09?style=flat-square&logo=docker&logoColor=f4f4f0">
  <img alt="Runs locally" src="https://img.shields.io/badge/RUNS-LOCALLY-ff3b1f?style=flat-square&labelColor=0a0a09">
</p>

UHF TV is a television you run yourself. It keeps a catalog of videos and live channels in a single
SQLite file, plays that library in the browser, and serves a native Android TV app that works with a
remote.

- **Library** — about 56,000 videos across 19 sections, plus ~280 live channels, all searchable.
- **One search box** — the library first (full text, live channels included), YouTube behind it.
- **Films** — Bollywood, Tollywood and Hollywood features from channels that hold the rights, read as
  a release feed.
- **Sources** — YouTube, live HLS, M3U playlists, MP4, iframe embeds.
- **Playback** — autoplay, auto next, random tune-in, keyboard control, and a proxy for streams that
  refuse CORS.
- **Self-hosted** — one container image, `amd64` and `arm64`, or a Proxmox LXC. No account, no
  telemetry.

The website is <https://uhf-tv.vercel.app>.

## Quick start

Requires Node.js 22 or newer.

```bash
git clone https://github.com/smolvivek/uhf-tv.git
cd uhf-tv
npm install
npm run dev
```

Open <http://127.0.0.1:3456>. The catalogs download on first run and take a few minutes; the
interface is usable while they do. For a production build:

```bash
npm run build && npm start
```

To run it on a machine that is always on, see [self-hosting](#self-hosting).

## How it works

One Next.js process and one SQLite database. The database is the library: every section, channel and
video is a row in `items`, with an FTS5 trigram index beside it for substring search. Catalogs are
fetched in the background and written with an upsert, so a refresh never disturbs favourites or
anything you added by hand.

| Path | Role |
| --- | --- |
| `app/api/*` | The HTTP API — [see below](#http-api) |
| `app/`, `components/` | The web client: section rail, player, inspector |
| `lib/ingest.ts` | The refresh loop — download, normalise, upsert |
| `lib/db.ts`, `lib/migrate.ts` | Schema, indexes and in-place migrations |
| `android-tv/` | The Android TV client (Java, Media3, no UI toolkit) |

## Sections

Nineteen sections, grouped in the sidebar. Sections that carry tags show them as a second row —
Films reads **All Films · Bollywood · Tollywood · Hollywood · TV Shows · Documentaries · Anime** —
and **Live TV** gathers the live channels from every section into one dial of its own.

| Group | Section | Contents |
| --- | --- | --- |
| | Style | How to dress, tailoring, brands and culture, Japanese fashion channels |
| | Watches & Shoes | Watches, boots and shoes |
| | Design & Architecture | Buildings, homes and interiors, branding, Japanese design channels |
| **Sport** | Motorsport | Live TV, F1, MotoGP, motocross, rally, endurance, NASCAR, drag and drift |
| | Boxing & Football | Plus MMA, kickboxing and outdoor sport |
| | Training | Bodybuilding, calisthenics, mobility, Olympic weightlifting |
| **Tech** | Making | Workshop builds, machining, electronics, robots |
| | Science | Physics, chemistry, biology, space |
| | Code | Programming, systems, security, maths |
| | AI | Machine learning and data |
| | Games & Graphics | Game development, demoscene, visual design |
| | History & Ideas | Computing history, society, business |
| **Off Duty** | Cartoons | Classic toons, 90s action, anime channels |
| | Comedy & Classic TV | Comedy and Top Gear |
| | Culture | Arts, comedy, music, film |
| | Movies, Shows & Anime | Films, live film channels, TV shows, documentaries, anime, and the TMDB catalog with a key |
| | 15-Min Breaks | Short films, documentaries, sports highlights |
| | News | World news |
| | Ambient / PiP | Cab-view trains, space, nature |

The sidebar also links to [Lulu-fm](https://lulu-fm.vercel.app) (music). The channels behind Style,
Watches, Design and Training are listed in [`lib/picks.ts`](lib/picks.ts); edit that file to change
them.

## Search

Press `/` in the browser, or `SEARCH` on the TV app. One box answers both.

`GET /api/search?q=` runs the whole library through the index — live channels included — and lifts
films to the front. When the library has fewer than twenty answers, YouTube is asked as well and its
results come back as ordinary, playable items marked as external. The reply says where each answer
came from: *12 in library · 8 on YouTube*. YouTube results are cached for ten minutes and never
written to the library.

## Keyboard and remote

| Key | Action |
| --- | --- |
| `S` | Tune in: a random item, joined mid-broadcast |
| `↑` `↓` | Previous / next item (previous / next episode for a TMDB show) |
| `/` | Search |
| `←` `→` | Back / forward 5 seconds |
| `J` `L` | Back / forward 10 seconds |
| `Space` | Play / pause |
| `T` | Theatre mode (`Esc` leaves) |
| `F` | Fullscreen |
| `M` | Mute |

Shortcuts are off while you type. Mute cannot reach inside third-party embeds. Two switches sit
beside them: **Auto next** (play the next item when one ends) and **Under 20 min** (hide longer
videos).

## Adding content

**Add content** takes a single stream (`hls`, `mp4`, `youtube`, `iframe`), an M3U playlist (a URL or
pasted text), a YouTube playlist or RSS feed, or a bulk list of links or JSON. Paste a YouTube,
Vimeo, Dailymotion, Twitch, Reddit or Streamable link with type **Auto** and it plays in that site's
own player.

If an HLS or MP4 stream is blocked by CORS, use **Play through proxy**. A per-stream `Referer` and
`User-Agent` can be set while adding it. Embeds are sandboxed; the shield button turns that off for a
player you trust.

## Catalogs

Catalogs are downloaded on first run and refreshed from **Settings → Refresh** or `npm run ingest`.
Favourites and anything you added are kept.

| Source | What it adds |
| --- | --- |
| [TristanTube](https://karpathy.ai/tristan-tube/) | ~47,000 videos, read from the site's `videos.json` and filed into sections by channel (`lib/tech-sections.ts`) |
| [HackerTube](https://hackertube.org) | ~6,500 videos, from its official export (ODC-By 1.0, credit HackerTube) |
| Curated channels (`lib/picks.ts`) | 80 channels across style, watches, design and training; newest uploads every few hours |
| Motorsport (`lib/motorsport.ts`) | The newest uploads from 28 series' own YouTube channels, for events no TV channel carries |
| Films (`lib/movies.ts`) | Nine rights-holding film channels — Shemaroo, Goldmines, Rajshri, Ultra, Aditya, Volga, SriBalaji, FREE MOVIES and GhostHouse — with trailers, songs and clips filtered out |
| Live channels (`lib/iptv.ts`) | 63 hand-picked channels from [iptv-org](https://github.com/iptv-org/iptv) plus its sport, films and kids lists; every channel is tested on refresh and dropped if it does not answer |

Anything else: **Add content → M3U** with any iptv-org playlist URL.

## Configuration

Copy `.env.example` to `.env.local` and restart. Values prefixed `NEXT_PUBLIC_` are baked in at build
time, so rebuild after changing them.

| Variable | Default | What it does |
| --- | --- | --- |
| `UHF_ALLOWED_HOSTS` | localhost only | Hostnames the API answers to, comma separated. `*` accepts any, on a network you trust. |
| `UHF_DATA_DIR` | `./data` | Where `library.db` lives. |
| `TMDB_API_KEY` | — | Enables the TMDB catalog in Movies, Shows & Anime. |
| `NEXT_PUBLIC_MOVIE_EMBED_TEMPLATE` | — | Player URL for TMDB films. Placeholders: `{id}`, `{imdb}`. |
| `NEXT_PUBLIC_TV_EMBED_TEMPLATE` | — | Player URL for TMDB shows. Placeholders: `{id}`, `{imdb}`, `{season}`, `{episode}`. |
| `YOUTUBE_API_KEY` | — | Imports whole YouTube playlists instead of the latest 15 videos. |

## Self-hosting

The server listens on `0.0.0.0` inside a container or LXC and answers only the hostnames named in
`UHF_ALLOWED_HOSTS`. There is no login, so that list is what keeps another website's page from
reading the API through your browser. Leave it out and the API answers `localhost` only: the page
loads and the lists stay empty, and the 403 it returns names the hostname to add.

### Docker

The image is published for **linux/amd64** and **linux/arm64**:

```bash
docker run -d --name uhf-tv --restart unless-stopped \
  -p 3456:3456 -v uhf-data:/data \
  -e UHF_ALLOWED_HOSTS="$(hostname -I | awk '{print $1}')" \
  ghcr.io/smolvivek/uhf-tv:latest
```

Or with the included [`docker-compose.yml`](docker-compose.yml):

```bash
UHF_ALLOWED_HOSTS="$(hostname -I | awk '{print $1}')" docker compose up -d
```

To build from a checkout instead, uncomment `build: .` in the compose file or run
`docker build -t uhf-tv .`.

### Proxmox VE

One command on the Proxmox host creates an unprivileged Debian LXC and installs the app inside:

```bash
bash -c "$(curl -fsSL https://raw.githubusercontent.com/smolvivek/uhf-tv/main/packaging/proxmox/uhf-tv-proxmox.sh)"
```

It works out the container's address while it installs, writes it into the service's
`UHF_ALLOWED_HOSTS`, and prints it when it finishes. Run inside a Debian container or VM instead and
it installs in place. Variables (storage, cores, memory, branch, extra hostnames, unattended) are in
[`packaging/README.md`](packaging/README.md).

### Keeping the data

The library lives in `/data/library.db` — `/var/lib/uhf-tv/library.db` on Proxmox — outside the
source tree, so an update never touches it. Re-running the installer, or pulling a new image,
replaces the code and leaves the data where it is. To back it up, stop the server and copy that file.

## Other screens

The web client is a PWA: the browser's own menu installs it as a desktop app (Brave: *Install page
as app*, Safari: *Add to Dock*, iOS: **Add to Home Screen**), and it shows "No signal" while the
server is off. On macOS, `./scripts/autostart.sh install` starts the server at login.

A phone or a TV in another house reaches the same server over [Tailscale](https://tailscale.com):
serve it on the tailnet (`tailscale serve`, never `funnel`), add the tailnet name to
`UHF_ALLOWED_HOSTS`, and open it there.

## Android TV

The client lives in [`android-tv`](android-tv): the same sidebar, header and channel list as the web
app, sized for a television, with full-screen playback and a remote that behaves like a television.
Every release is a signed APK on the
[releases page](https://github.com/smolvivek/uhf-tv/releases); the current one is **0.4.0** and it
runs on Android 5.0 and newer.

**Install.** Put `app-release.apk` on the TV (Downloader, a USB stick, or `adb install -r`), open it
and enter the server's address — for example `http://192.168.1.246:3456`. That address has to appear
in the server's `UHF_ALLOWED_HOSTS` if you set one.

**It is a companion, not a second library.** The app reads `/api/library` for the sections,
`/api/items` for what is in them and `/api/search` for the search box, then plays what you choose.
Add a source, a film channel or a tag on the server and it appears on the TV without a new APK.

The library mirrors the web layout: sidebar with sections grouped under red headings, the active
section's tags nested beneath it, the active row in white, then the header (search, **Under 20 min**,
**Tune In**) and the hairline channel list with its signal-red keyline on the row in use. In the
player `←` opens the channel sidebar over the playing picture — browse a section or tag, press `→`
into its channel list and `OK` to switch channel in place, without leaving the player. Videos move on
to the next channel when they end, and the on-screen display shows a progress bar, elapsed and total
time, and a `PAUSED` badge.

| Button | Browse | Playing |
| --- | --- | --- |
| `↑` `↓` | Move through sections or channels | Next / previous channel |
| `←` `→` | Move between sidebar and channel list | `←` opens the channel sidebar; `→` seeks forward 10 seconds (video) |
| `OK` | Select a section or tag; play the highlighted channel | Show or hide the on-screen display; in the sidebar, switch channel |
| `CH+` `CH-` · `PAGE±` | Previous / next section | Next / previous channel |
| `SEARCH` | Focus the search box (library, then YouTube) | Back to the library |
| `II` (play/pause) | — | Pause / resume |
| `REW` `FF` | — | Back / forward 10 seconds |
| `BACK` | Leave search results, then exit | Back to the library (closes the sidebar first) |
| `MENU` | Server settings | Server settings |

Some firmwares (Xiaomi Mi TV among them) keep `CH+`/`CH-` for their own tuner; `PAGE±` and the D-pad
do the same thing. Build instructions, the full remote map and the code layout are in
[`android-tv/README.md`](android-tv/README.md).

## HTTP API

Every client — the web app and the TV app alike — is a consumer of this. Responses are JSON.

| Endpoint | Purpose |
| --- | --- |
| `GET /api/library` | Sections, labels, groups, tags and counts |
| `GET /api/items?category&tag&channel&q&order&limit&offset` | The items in a section; `order=newest` sorts by upload date, `q=` searches |
| `POST /api/items` | Add one stream |
| `GET` `PATCH` `DELETE /api/items/:id` | Read one, mark favourite / proxy / sandbox, or delete it |
| `GET /api/search?q=` | The library, then YouTube |
| `POST /api/import`, `/api/import/bulk`, `/api/import/youtube` | M3U, bulk links, YouTube playlists |
| `GET` `POST /api/ingest/curations` | Refresh the catalogs |
| `GET /api/playlists`, `DELETE /api/playlists/:id` | Playlists built by an import |
| `GET /api/now` | What is playing, for the desktop pet |
| `GET /api/proxy?url=&referer=&ua=` | Fetch a stream or manifest that refuses CORS |
| `GET /api/tmdb/search?q=`, `GET /api/tmdb/tv/:id` | TMDB lookups, with a key |

## Security model

UHF TV is built for a home network or a Tailscale tailnet, not the public internet.

- It binds `127.0.0.1` by default. The container and LXC listen on `0.0.0.0` and are meant to sit
  behind your router.
- Requests carrying a foreign `Host` header, or made cross-site from another page, are refused with
  403.
- `/api/proxy` refuses loopback, link-local and metadata addresses: every address a hostname
  resolves to is checked, and each redirect is checked before it is followed. Private LAN ranges stay
  allowed, because an IPTV playlist on the network is a normal source.
- Proxied content is served with `Content-Security-Policy: sandbox` and `nosniff`, and embeds load in
  a sandboxed iframe unless you turn that off for a player you trust.

There is no authentication. Keep the port on a network you trust, or put it behind Tailscale.

## Data

Everything is in `data/library.db` (SQLite, WAL mode). Streams added to the older
`data/streams.json` are imported on first run; that file is left as it was.

Only add streams you have the right to watch.

## Contributing

Read [CONTRIBUTING.md](CONTRIBUTING.md) first. The system design and the sections are fixed;
additions follow them.

## License

[MIT](LICENSE). The videos, channels and catalogs belong to their owners.

<div align="center">

# ☁️ Vespera

[![Version](https://img.shields.io/badge/version-1.1.0-c7a6ff?style=for-the-badge&logo=android&logoColor=white)]()
[![Channel](https://img.shields.io/badge/channel-Development%20Edition-f0a6c0?style=for-the-badge)]()
[![Server](https://img.shields.io/badge/server-Kotlin%20%2F%20Spring%20Boot-6db33f?style=for-the-badge&logo=springboot&logoColor=white)]()
[![Platform](https://img.shields.io/badge/platforms-Android%20%C2%B7%20Web-8f6bd6?style=for-the-badge&logo=android&logoColor=white)]()

</div>

**A private, self-hosted AI roleplay platform:** Vespera is one control server for your characters, chats, personas, and memories - with a native Android app and a web app on top.

Designed by one person for personal use: mobile-first chats, character cards, lorebooks, personas, image generation, and a serverless GPU worker that wakes only when you talk.

<details>
<summary><strong>Features</strong></summary>

## Features

- **Chats:** Streaming replies, swipe through alternate answers, edit messages, author notes, world info and rules per chat, and pinned core memories.
- **Search:** Find characters and search the text of all chat messages; tap a result to open that chat.
- **Sharing:** Create a public share link for a character. Other Vespera users can open the link and import a copy.
- **Templates:** Save reusable prompt notes and rules, then add them to any chat's world info.
- **Export:** Download all characters, personas, chats, messages, lorebooks and templates as one JSON file.
- **Characters:** Custom avatars, description, first message, scenario, tags, and lorebook entries with keyword triggers.
- **Personas:** Multiple roleplay profiles per user, with avatar and description.
- **Memory:** Rolling story summary plus pinned facts that the character never forgets.
- **Formatting:** `*text*` is cursive, `**text**` is bold, and `__text__` is underlined everywhere. Emoji and unicode symbol pickers are built into every long text field.
- **Images:** On-demand character and message images through Pollinations.ai.
- **Security:** Spring Security login with an `HttpOnly` cookie, revocable sessions per device, authenticator-app 2FA (TOTP, with QR code in the web app and an "Open in authenticator app" button on Android), and one-time recovery codes.
- **Connected devices:** See every logged-in device with its name, IP address, and last login. Log out any device from the list.
- **Chat cleanup:** Chats idle for more than 30 days are deleted permanently, unless the owner has the `premium` flag.
- **Automatic updates:** The Android app checks `vespera-version.json` at start and offers to download and install a newer APK. Local and GitHub builds use the same signing key (`android/vespera-release.jks`).
- **Push and check-ins:** FCM push notifications and scheduled character check-ins.

</details>

<details>
<summary><strong>Architecture</strong></summary>

## Architecture

```text
┌──────────────────────────────────────────────────────────┐
│        ANDROID APP (Kotlin, Compose)  ·  WEB APP         │
│  Swipeable chat UI, cookies, 2FA, devices, auto update   │
└────────────────────────────┬─────────────────────────────┘
                             │ HTTPS (Cloudflare Tunnel)
                             ▼
┌──────────────────────────────────────────────────────────┐
│        CONTROL SERVER (Spring Boot / Kotlin, VPS)        │
│  Auth · Characters · Chats · Prompt compiler · Cleanup   │
│  MongoDB (27018) · Redis + Redisson (6380) · Images      │
└────────────────────────────┬─────────────────────────────┘
                             │ OpenAI-compatible API
                             ▼
┌──────────────────────────────────────────────────────────┐
│       SERVERLESS GPU WORKER (RunPod / Modal, optional)   │
│  Scales to zero when idle · uncensored roleplay model    │
└──────────────────────────────────────────────────────────┘
```

- **Server:** Kotlin 2.x, Spring Boot 4, Spring Data MongoDB, Spring Security, Redisson.
- **Web app:** Static HTML, CSS, and JavaScript in `infra/web/app`, served by nginx.
- **Android app:** Kotlin, Jetpack Compose, Retrofit, OkHttp, Coil.
- **Hosts:** `api-vespera.mzcy.dev` (API), `vespera.mzcy.dev` and `web-vespera.mzcy.dev` (web app and APK), all behind a Cloudflare Tunnel.

</details>

<details>
<summary><strong>Hostnames and ports</strong></summary>

## Hostnames and ports

Vespera uses its own MongoDB and Redis so it never touches other services on the same host:

| Service | Host / port |
| --- | --- |
| Control API | `127.0.0.1:8080` |
| MongoDB | `127.0.0.1:27018` |
| Redis | `127.0.0.1:6380` |
| Web app (nginx) | `127.0.0.1:80` on `vespera.mzcy.dev` |

Host names stay one level deep (`api-vespera.mzcy.dev`, not `api.vespera.mzcy.dev`) so the free Cloudflare certificate covers them.

</details>

## User Guide

There is no stable release yet - this is the **Development Edition**. Install the newest APK from the web app or from `/vespera.apk`.

### Requirements

- Android 8.0 (API 26) or newer, or a modern browser
- A running Vespera control server

### Getting Started

> [!WARNING]
> Under active development, so expect breaking changes.

1. **Open the web app** at [vespera.mzcy.dev](https://vespera.mzcy.dev).
2. **Create the owner account** or log in.
3. **Install the Android app** with the **Get app** button in the web navbar, or open `/vespera.apk`.
4. **Connect:** the app uses `https://api-vespera.mzcy.dev/` by default. Change the server URL on the login screen if you host Vespera elsewhere.
5. **Create a character**, pick a persona, and start a chat.

<details>
<summary><strong>2FA and connected devices</strong></summary>

### 2FA and connected devices

Open **Profile** in the web app or the Android app.

- **Set up 2FA:** scan the QR code (web) or tap **Open in authenticator app** (Android), then enter the 6-digit code. Save the recovery codes - each one works once.
- **Connected devices:** every session shows the device name, IP address, and last login. Tap **Log out** on a device to end that session only.

</details>

<details>
<summary><strong>Server setup</strong></summary>

### Server setup

Requirements: JDK 21+, MongoDB, Redis, nginx (optional), Cloudflare Tunnel (optional).

```sh
# Infra (MongoDB on 27018, Redis on 6380)
./scripts/start-infra.sh

# Build and start the control server on 127.0.0.1:8080
./gradlew build --no-daemon
./scripts/start-api.sh

# Publish web app, landing page, APK, and nginx site
./scripts/start-proxy.sh

# Cloudflare Tunnel (HTTPS for the mzcy.dev hosts)
./scripts/start-tunnel.sh
```

Useful environment variables:

| Variable | Default | Purpose |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | API port |
| `MONGODB_URI` | `mongodb://127.0.0.1:27018/vespera` | MongoDB database |
| `REDIS_HOST` / `REDIS_PORT` | `127.0.0.1` / `6380` | Redis |
| `JWT_SECRET` | random per start | Set it to keep sessions valid across restarts |
| `COOKIE_SECURE` | `true` | Set `false` only for local HTTP tests |
| `GPU_STUB` | `true` | `true` uses the built-in stub reply |
| `GPU_BASE_URL` | RunPod endpoint | RunPod Serverless endpoint (`https://api.runpod.ai/v2/<id>`) or any OpenAI-compatible base URL |
| `GPU_API_KEY` / `RUNPOD_NEW` | - | RunPod API key |
| `GPU_MODEL` | `valdemardi/dolphin3.0-r1-mistral-24b-awq` | Model name (the server always sends it lowercase) |
| `GPU_COLD_WAIT_SECONDS` / `GPU_WARM_WAIT_SECONDS` | `240` / `30` | Max wait for a reply on a cold or warm worker |

`scripts/start-api.sh` loads `infra/vespera.env` when the file exists. Put `GPU_*`, `RUNPOD_NEW` and `JWT_SECRET` there. The file is not tracked by git.

</details>

<details>
<summary><strong>Development</strong></summary>

## Development

### Prerequisites

- JDK 21+
- Android SDK (compile SDK 35) for the Android app
- Git

### Commands

```sh
# Server: compile and test
./gradlew build --no-daemon

# Android: debug APK
cd android
ANDROID_HOME=/opt/android-sdk ./gradlew --no-daemon assembleDebug

# Check the web app script
node --check infra/web/app/app.js
```

### Project layout

```text
src/main/kotlin/com/vespera/control/   Spring Boot control server
infra/web/                             Landing page and web app (app/)
infra/nginx/                           nginx site config
infra/mongo/, infra/redis/             Local database configs
scripts/                               Start, stop, proxy, tunnel, backup
android/                               Native Android app
```

The local `assets/` folder (screenshots and design notes) is ignored and not tracked.

### References

- [TODO](TODO.md)

</details>

<div align="center">

<details>
<summary><strong>Versioning</strong></summary>

## Versioning

The footer shows `Vespera · <edition> · <branch>`:

- **Development Edition** - no release present yet
- **Alpha `<version>`** - pre-release (`RELEASE_CHANNEL=prerelease` or `alpha`)
- **Release `<version>`** - stable release (`RELEASE_CHANNEL=release`)

The Android app version is set in `android/app/build.gradle.kts`. Run `./scripts/start-proxy.sh` after a build so the web footer, APK link, and update manifest are current.

Branches: `stable` holds released code, and `development` is for work in progress. Pull requests run the CI workflow (server tests, Android build, web script check).

When CI passes on `development`, the Promote workflow opens a pull request to `stable`, waits for the PR checks, and squash-merges it. If the app version in `android/app/build.gradle.kts` has no tag yet, it pushes tag `v<version>` and the Release workflow builds the server JAR and Android APK and creates the release. Stable tags create `Release <version>`; tags with a suffix (`-alpha`, `-beta`, `-rc`) create `Alpha <version>` pre-releases. You can also push a tag by hand.

The Promote workflow needs the repository secret `AUTOMATION_TOKEN`: a PAT with Contents and Pull requests write access. CI starts temporary Redis and MongoDB service containers for the server tests.

</details>

#

### 📜 License

Private project - all rights reserved. No public license yet.

### 🤝 Community

Vespera is a personal project. Host it for yourself and the people you trust.

</div>

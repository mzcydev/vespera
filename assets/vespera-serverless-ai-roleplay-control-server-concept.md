# Vespera: Private, Uncensored Serverless AI Roleplay Platform

**Vespera** is a personal, mobile-first AI roleplay platform designed to deliver the instant, conversational feel of **Chai** while offering unrestricted NSFW freedom, deep narrative customization, cross-device persistence, and low monthly running costs.

Vespera uses a **Hybrid Two-Tier Backend**:

1. **Always-On Control & Sync Server (Pre-Configured VPS \~€5–€8/mo):** A JVM-backed (Spring Boot / Kotlin) control plane running **MongoDB** for flexible document storage and **Redis + Redisson** for ultra-fast active session state, caching, distributed locks, and background queues.
2. **Scale-to-Zero Serverless GPU Worker (RunPod / Modal \~€3–€5/mo):** Wakes up on demand in \~1–3 seconds to run heavy uncensored LLM inference at high speed and drops to **\$0.00/hr** when idle.

---

## 1. Hybrid System Architecture

```text
┌──────────────────────────────────────────────────────────┐
│                 ANDROID CLIENT ("VESPERA")               │
│  • Chai-Style Swipeable UI, Local Cache & Offline Drafts │
│  • Real-Time Token Streaming (SSE) & Voice Playback      │
└────────────────────────────┬─────────────────────────────┘
                             │ HTTPS + JWT / API Auth
                             ▼
┌──────────────────────────────────────────────────────────┐
│      ALWAYS-ON CONTROL SERVER (Pre-Configured VPS)       │
│  • Spring Boot / Kotlin API + Prompt/Lorebook Compiler   │
│  • MongoDB (Chats, V2 Cards, Lorebooks, Personas, Config)│
│  • Redis + Redisson (Hot Context Cache, Locks, Queues)   │
│  • Encrypted Cloud Backups & Optional TTS/Image Router   │
└────────────────────────────┬─────────────────────────────┘
                             │ OpenAI-Compatible API Call
                             ▼
┌──────────────────────────────────────────────────────────┐
│           SERVERLESS GPU ENDPOINT (RunPod / Modal)       │
│  • Scales to 0 workers when idle ($0.00/hr)              │
│  • FlashBoot + 20s Warm Idle Window + Persistent Volume  │
│  • Uncensored 12B–24B Roleplay Model (vLLM / KoboldCpp)  │
└──────────────────────────────────────────────────────────┘
```

### Why MongoDB + Redisson Fit Vespera Perfectly

* **MongoDB (Document Store):** Character Cards (V2 spec), nested branching swipe histories, dynamic lorebook trees, per-chat sampler overrides, and user personas are naturally hierarchical JSON documents. MongoDB stores and evolves these schemas natively without rigid migrations.
* **Redis + Redisson (In-Memory Data Grid & JVM Client):**
  * **Hot Context & Compiled Prompt Cache (`RMapCache`):** Keeps active chat windows and pre-compiled lorebook matches in RAM with automatic TTL eviction so assembling a prompt takes **<2ms** before hitting the GPU.
  * **Per-Chat Distributed Locks (`RLock`):** Prevents race conditions if you tap "Send" or "Swipe" rapidly on flaky mobile data while a stream or background memory summarizer is running.
  * **Background Job Queues (`RDelayedQueue` / `RBlockingQueue`):** Schedules asynchronous rolling memory summarization, proactive character check-in timers, and nightly MongoDB backup jobs cleanly.
  * **GPU Warm-State Tracker (`RBucket`):** Tracks the last GPU request timestamp so the Control Server knows whether the serverless worker is still inside its 20-second warm window or needs a lightweight pre-warm ping as you start typing.

---

## 2. Core Features (Chai UX + Full Control Suite)

### A. Mobile-First Chai Experience

* **Swipeable Discovery & Quick-Switch:** Clean card-based home feed with custom character avatars, tags, pinned favorites, and per-chat wallpapers.
* **Branching Swipe History & Rerolls:** Swipe horizontally on any character reply to generate or switch between alternate responses, or fork a conversation at any message node in MongoDB to explore a different storyline.
* **In-Place Message Editing & Director Mode:** Tap any message to edit wording directly (invalidating and rebuilding the Redisson context cache automatically), or insert out-of-character `[Director Notes]` to steer plot twists mid-scene.
* **Quick-Action Chips:** One-tap buttons above the keyboard for **Continue**, **Describe Action**, **Inner Thoughts**, and **Scene Shift**.

### B. Deep Customization & Worldbuilding

* **Character Cards (V2 Spec Compatible):** Full import/export for PNG and JSON character cards (compatible with Chub/CharacterTavern formats), stored as native MongoDB documents with multiple alternate opening greetings, example dialogues, and custom prompt templates.
* **Multi-Persona Vault:** Switchable user profiles (name, appearance, backstory, relationship dynamic, kinks/preferences) bound globally or per character.
* **Dynamic Lorebooks (World Info):** Recursive keyword-triggered entries for locations, rules, side characters, and lore cached in Redisson and injected into the active prompt *only* when triggered—keeping context compact and reply times under 5 seconds.
* **3-Tier Memory System:**
  1. **Hot Active Window (Redisson `RMapCache`):** Last \~15–25 messages cached in Redis for sub-millisecond prompt assembly.
  2. **Rolling Story Summary (MongoDB + Redisson Queue):** Background worker triggered via Redisson queue updates a concise "Story So Far" digest every \~20 messages.
  3. **Pinned Core Memories (MongoDB):** Manual bullet points you lock per chat (e.g., *"Met at the Neon Lounge; wears a silver ring"*) that the bot never forgets.

### C. Unfiltered NSFW & Live Scene Controls

* **Zero Guardrails:** Private self-hosted weights on your serverless GPU with zero external moderation filters or refusals.
* **Per-Chat Tuning Drawer (Synced via MongoDB & Cached in Redisson):**
  * **Reply Length Slider:** Slide from *Punchy Chai-style (1–2 sentences)* to *Detailed multi-paragraph*.
  * **Sampling Presets:** One-tap presets (*Consistent*, *Balanced*, *Unchained / Creative*) plus manual `Temperature`, `Min-P`, and `Repetition Penalty` sliders.
  * **Author's Note (Depth Injection):** Persistent hidden instruction injected 2–3 messages back in history to control pacing, tone, or explicit intensity without breaking character voice.

### D. Optional Multimedia & Quality-of-Life Add-Ons

* **Character Voice Messages (TTS):** Tap any reply to hear it spoken in a custom cloned voice via a lightweight TTS endpoint (e.g., Kokoro / XTTS / Fish Speech), with generated audio clips cached in Redisson/object storage.
* **On-Demand Scene Art:** Optional `/imagine` button that routes a prompt summary to a serverless Flux/SDXL worker to generate in-character scene selfies or illustrations.
* **Proactive Check-Ins (Redisson `RDelayedQueue`):** Configurable idle timer on your Control Server that lets favorite characters send a realistic push notification if you haven't messaged in 24 hours.
* **Encrypted Daily Backups:** Automated nightly `mongodump` snapshots encrypted and uploaded to private object storage (S3/Backblaze B2) with one-click restore.

---

## 3. Data & Caching Architecture (MongoDB + Redisson)

### MongoDB Collections

* `users_settings`: Global presets, default samplers, API keys, and active persona bindings.
* `personas`: User roleplay profiles (appearance, backstory, tags, preferences).
* `characters`: V2 character card definitions, avatars, alternate greetings, and default Author's Notes.
* `lorebooks`: Reusable or character-bound keyword trigger dictionaries.
* `chats`: Conversation metadata, active branch pointers, rolling summaries, pinned memories, and per-chat sampler overrides.
* `messages`: Tree-structured message documents (`parentId`, `swipes[]`, `activeSwipeIndex`, `tokenCount`) enabling instant branching and swiping.

### Redisson Structures (`org.redisson.api`)

* `RMapCache<String, CompiledContext>` (`vespera:ctx:{chatId}`): Caches recent messages + matched lorebook entries for instant SSE streaming startup.
* `RLock` (`vespera:lock:chat:{chatId}`): Serializes message generation, swipes, and edits per conversation.
* `RDelayedQueue<SummaryJob>` (`vespera:queue:summarize`): Triggers non-blocking background memory compression after every 20 turns.
* `RDelayedQueue<CheckInJob>` (`vespera:queue:checkin`): Schedules optional delayed character follow-up notifications.
* `RBucket<Long>` (`vespera:gpu:last_active`): Tracks serverless GPU warmth and triggers predictive wake-ups when you open a chat.

---

## 4. Implementation Roadmap

### Phase 1: Always-On Control Server Setup (Pre-Configured VPS)

1. **Provision EU VPS:** Use a pre-configured Docker-ready VPS with enough RAM for JVM + MongoDB + Redis (e.g., Hetzner CX33 / netcup VPS, 4 vCPU, 8 GB RAM, \~€6–€8/mo).
2. **Deploy Core Stack (`docker-compose`):**
   * **Vespera Control API:** Spring Boot (Kotlin/Java) service with **Spring Data MongoDB** and **Redisson (`redisson-spring-boot-starter`)**, handling JWT auth, prompt compilation, lorebook matching, and SSE streaming proxy.
   * **MongoDB 7/8:** Persistent volume with WiredTiger cache tuned (\~1.5–2 GB) and automated nightly encrypted backups.
   * **Redis 7 / Valkey:** Configured with AOF persistence and bounded `maxmemory` (\~512 MB–1 GB) backing Redisson.
   * **Reverse Proxy:** Caddy or Nginx with automatic HTTPS/SSL and Tailscale/WireGuard private access option.

### Phase 2: Serverless GPU Inference Engine

1. **Create Persistent Network Volume (25 GB):** Store quantized weights for an uncensored 12B–24B roleplay fine-tune (e.g., Mistral-Nemo or Qwen roleplay tune in AWQ/FP8).
2. **Deploy RunPod / Modal vLLM Endpoint:** Set `min_workers=0`, `max_workers=1`, `idle_timeout=20` seconds, and enable FlashBoot so consecutive messages reply in **1–2 seconds**.
3. **Link to Control Server:** Store endpoint credentials in MongoDB/env config—allowing live model swaps on the Control Server without updating your Android app.

### Phase 3: Vespera Android Client

1. **Native Android App (Kotlin / Jetpack Compose):** Connects exclusively to your Control Server's HTTPS API via Retrofit + OkHttp SSE.
2. **Local Cache + Offline Queue:** Reads cached chats from Room/SQLite instantly on launch and syncs settings, personas, and branching messages with MongoDB seamlessly.

---

## 5. Estimated Monthly Budget (Full Two-Tier Setup)

| Component | Specification | Estimated Monthly Cost |
| :--- | :--- | :--- |
| **Always-On Control Server** | Pre-configured EU VPS (4 vCPU, 8 GB RAM, 80 GB NVMe for JVM + MongoDB + Redis) | **\~€6.00 – €8.00 / mo** |
| **Serverless GPU Compute** | RTX 4090 / L40S (\~100 msgs/day @ \~2.5s active compute/msg) | **\~€1.50 – €2.50 / mo** |
| **Network Volume Storage** | 25 GB persistent storage for cached model weights | **\~€1.60 / mo** |
| **Encrypted Cloud Backups** | Backblaze B2 / S3 storage (\~5 GB `mongodump` snapshots) | **\~€0.05 / mo** |
| **Total** | **24/7 MongoDB + Redisson control server + \~1–5s GPU replies + hard NSFW** | **\~€9 – €12 / month** |
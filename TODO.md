# Vespera TODO

## GPU worker (deferred until a real GPU is available)
- [ ] Create a RunPod / Modal serverless endpoint with an OpenAI-compatible `/v1/chat/completions` API.
- [ ] Store an uncensored 12B–24B roleplay model on a 25 GB network volume (vLLM / KoboldCpp).
- [ ] Set `min_workers=0`, `max_workers=1`, `idle_timeout=20` seconds, and enable FlashBoot.
- [ ] Set `GPU_STUB=false`, `GPU_BASE_URL`, `GPU_API_KEY`, and `GPU_MODEL` in the server environment.
- [ ] Test streaming with a real endpoint.

The control server uses a built-in stub reply while `GPU_STUB=true` (the default).
The stub is in `src/main/kotlin/com/vespera/control/reply/GpuClient.kt`.

## Backups (deferred until object storage is available)
- [ ] Install `rclone` and configure a private S3 / Backblaze B2 remote.
- [ ] Set `BACKUP_REMOTE` (for example `b2:vespera-backups`) in the screen session that runs `scripts/start-backup.sh`.
- [ ] Copy `infra/backups/backup.key` to a safe place outside the VPS. Without it, backups cannot be restored.
- [ ] Test `scripts/restore-backup.sh <file> --drop` on a scratch database.

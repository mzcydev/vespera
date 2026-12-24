# Vespera TODO

## GPU worker (RunPod Serverless vLLM)
- [x] Create a RunPod Serverless vLLM endpoint (`aqi5rq2tyegd2u`) with async `/run` and `/status`.
- [x] Store model `valdemardi/dolphin3.0-r1-mistral-24b-awq` (24 GB VRAM, 8192 token limit).
- [x] Set `min_workers=1` and enable FlashBoot for fast replies (10-15 s).
- [x] Set `GPU_STUB=false`, `GPU_BASE_URL`, `RUNPOD_NEW`, and `GPU_MODEL` in `infra/vespera.env`.
- [x] Use async `/run` + `/status` polling in `GpuClient`.
- [ ] Test a reply from the web app or Android app against the live endpoint.

The control server uses a built-in stub reply while `GPU_STUB=true` (the default).
The client is in `src/main/kotlin/com/vespera/control/reply/GpuClient.kt`.

## Backups (deferred until object storage is available)
- [ ] Install `rclone` and configure a private S3 / Backblaze B2 remote.
- [ ] Set `BACKUP_REMOTE` (for example `b2:vespera-backups`) in the screen session that runs `scripts/start-backup.sh`.
- [ ] Copy `infra/backups/backup.key` to a safe place outside the VPS. Without it, backups cannot be restored.
- [ ] Test `scripts/restore-backup.sh <file> --drop` on a scratch database.

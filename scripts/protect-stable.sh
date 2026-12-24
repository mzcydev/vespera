#!/usr/bin/env bash
# Protects the stable branch: all CI checks must pass before a merge.
# Needs a GitHub token with admin rights on the repository.
# Usage: GITHUB_TOKEN=... ./scripts/protect-stable.sh [owner/repo]
set -euo pipefail

REPO="${1:-mzcydev/vespera}"
if [ -z "${GITHUB_TOKEN:-}" ]; then
  echo "Set GITHUB_TOKEN first (a fine-grained token with Administration read/write)."
  exit 1
fi

curl -fsS -X PUT \
  -H "Authorization: Bearer $GITHUB_TOKEN" \
  -H "Accept: application/vnd.github+json" \
  -H "X-GitHub-Api-Version: 2022-11-28" \
  "https://api.github.com/repos/$REPO/branches/stable/protection" \
  -d '{
    "required_status_checks": {
      "strict": true,
      "contexts": ["Server build and tests", "Android debug build", "Web app check"]
    },
    "enforce_admins": true,
    "required_pull_request_reviews": null,
    "restrictions": null
  }' > /dev/null

echo "Branch protection is on for stable in $REPO."

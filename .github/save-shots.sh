#!/bin/bash
# save-shots.sh <folder> [target] — replaces <target> (default shots/) on branch ci-logs with the folder's files.
set +e
SRC="$(cd "$1" 2>/dev/null && pwd)" || exit 0
DST="${2:-shots}"
TMP=$(mktemp -d); cd "$TMP"
git init -q logs && cd logs
git remote add origin "$(git -C "$GITHUB_WORKSPACE" config --get remote.origin.url)"
EXTRA=$(git -C "$GITHUB_WORKSPACE" config --get-regexp '^http\..*\.extraheader$' | head -1)
[ -n "$EXTRA" ] && git config "$(echo "$EXTRA" | cut -d' ' -f1)" "$(echo "$EXTRA" | cut -d' ' -f2-)"
for try in 1 2 3 4; do
  if git fetch -q --depth 1 origin ci-logs; then git checkout -q -f -B ci-logs FETCH_HEAD; else git checkout -q --orphan ci-logs; fi
  rm -rf "$DST" && mkdir -p "$DST" && cp -r "$SRC"/. "$DST"/
  echo "run: ${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${GITHUB_RUN_ID} $(date -u)" > "$DST"/RUN.txt
  git add -A "$DST" && git -c user.name=ci -c user.email=ci@noreply commit -qm "update $DST" -q
  git push -q origin ci-logs && exit 0
  sleep $((try * 4))
done
exit 0

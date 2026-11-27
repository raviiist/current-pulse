#!/bin/bash
# save-log.sh <name> <logfile...> — keeps the latest log of a workflow on branch "ci-logs"
# (logs/<name>.txt), so problems can be read without opening the Actions page.
set +e
NAME="$1"; shift
TMP=$(mktemp -d)
cat "$@" 2>/dev/null | tail -c 400000 > "$TMP/log.txt"
{ echo "run: ${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${GITHUB_RUN_ID}"; echo "time: $(date -u)"; echo "status: ${JOB_STATUS:-unknown}"; cat "$TMP/log.txt"; } > "$TMP/out.txt"
cd "$TMP"
git init -q logs && cd logs
git remote add origin "$(git -C "$GITHUB_WORKSPACE" config --get remote.origin.url)"
EXTRA=$(git -C "$GITHUB_WORKSPACE" config --get-regexp '^http\..*\.extraheader$' | head -1)
[ -n "$EXTRA" ] && git config "$(echo "$EXTRA" | cut -d' ' -f1)" "$(echo "$EXTRA" | cut -d' ' -f2-)"
git fetch -q --depth 1 origin ci-logs && git checkout -q -b ci-logs FETCH_HEAD || git checkout -q --orphan ci-logs
mkdir -p logs && cp "$TMP/out.txt" "logs/$NAME.txt"
git add logs && git -c user.name=ci -c user.email=ci@noreply commit -qm "log $NAME" && git push -q origin ci-logs
exit 0

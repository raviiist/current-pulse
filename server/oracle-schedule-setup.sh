#!/bin/bash
# Current Pulse — run ONCE on the existing Oracle server (the GovJob Radar one), as root:
#     sudo bash oracle-schedule-setup.sh            (re-uses the GovJob token if it also covers current-pulse)
#     sudo bash oracle-schedule-setup.sh NEW_TOKEN  (a token with "Actions: Read and write" on current-pulse)
#
# Makes the server start the GitHub jobs on time (GitHub's own timer is often hours late):
#   nightly digest every day at 23:11 IST, publish at :07 every hour.
# Light: each start is one small HTTPS call; the work itself runs on GitHub's servers.
set -euo pipefail
TOKEN="${1:-}"
if [ -z "$TOKEN" ] && [ -f /etc/govjob/token ]; then TOKEN="$(cat /etc/govjob/token)"; echo "Using the GovJob token from /etc/govjob/token"; fi
[ -n "$TOKEN" ] || { echo "Usage: sudo bash oracle-schedule-setup.sh YOUR_GITHUB_TOKEN"; exit 1; }

mkdir -p /etc/currentpulse
printf '%s' "$TOKEN" > /etc/currentpulse/token
chmod 600 /etc/currentpulse/token

cat > /usr/local/bin/currentpulse-dispatch <<'SCRIPT'
#!/bin/bash
# currentpulse-dispatch <workflow file> — asks GitHub to start a workflow now.
WF="$1"
CODE=$(curl -s -o /tmp/cp-dispatch.out -w "%{http_code}" -X POST \
  -H "Authorization: Bearer $(cat /etc/currentpulse/token)" -H "Accept: application/vnd.github+json" \
  "https://api.github.com/repos/raviiist/current-pulse/actions/workflows/${WF}/dispatches" -d '{"ref":"main"}')
echo "$(date '+%F %T') ${WF} -> HTTP ${CODE} $( [ "$CODE" = 204 ] || head -c 300 /tmp/cp-dispatch.out)" >> /var/log/currentpulse-dispatch.log
SCRIPT
chmod 755 /usr/local/bin/currentpulse-dispatch

timedatectl set-timezone Asia/Kolkata || true
cat > /etc/cron.d/currentpulse <<'CRON'
# Current Pulse schedule (server time = IST)
SHELL=/bin/bash
11 23 * * *   root /usr/local/bin/currentpulse-dispatch nightly.yml
7 * * * *     root /usr/local/bin/currentpulse-dispatch publish.yml
CRON
chmod 644 /etc/cron.d/currentpulse
systemctl restart cron || true

/usr/local/bin/currentpulse-dispatch publish.yml
tail -1 /var/log/currentpulse-dispatch.log
echo "DONE. If the line above says 'HTTP 204', the schedule works."
echo "If it says 403/404: the token does not cover current-pulse. Edit the token on GitHub (add the repo) or pass a new one."

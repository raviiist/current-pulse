#!/bin/bash
# Current Pulse — run ONCE on the existing Oracle server in Mumbai (the GovJob Radar one), as root:
#
#     sudo bash oracle-setup.sh RUNNER_TOKEN [DISPATCH_TOKEN]
#
# RUNNER_TOKEN   GitHub → raviiist/current-pulse → Settings → Actions → Runners → New self-hosted runner →
#                Linux → copy the value after "--token" (valid 1 hour).
# DISPATCH_TOKEN optional: a fine-grained token with "Actions: Read and write" on current-pulse. If left out,
#                the GovJob token in /etc/govjob/token is used (edit that token on GitHub to include current-pulse).
#
# Why: the Press Information Bureau (pib.gov.in) refuses servers outside India, so the nightly digest runs
# on this India server (a second, separate GitHub runner — GovJob Radar's runner is not touched).
# The server also starts the jobs on time: digest 23:11 IST, publish every hour (GitHub's timer is often late).
set -euo pipefail
RUNNER_TOKEN="${1:-}"
TOKEN="${2:-}"
[ -n "$RUNNER_TOKEN" ] || { echo "Usage: sudo bash oracle-setup.sh RUNNER_TOKEN [DISPATCH_TOKEN]"; exit 1; }
if [ -z "$TOKEN" ] && [ -f /etc/govjob/token ]; then TOKEN="$(cat /etc/govjob/token)"; echo "Using the GovJob token from /etc/govjob/token"; fi
[ -n "$TOKEN" ] || { echo "No DISPATCH_TOKEN given and /etc/govjob/token not found"; exit 1; }

export DEBIAN_FRONTEND=noninteractive
apt-get install -y -qq curl jq tar python3 python3-venv >/dev/null || true
id runner >/dev/null 2>&1 || useradd -m -s /bin/bash runner

# ---- 1. second GitHub runner, only for current-pulse ----
case "$(uname -m)" in aarch64) RA=arm64 ;; x86_64) RA=x64 ;; *) echo "unsupported CPU $(uname -m)"; exit 1 ;; esac
DIR=/home/runner/cp-runner
if [ ! -f "$DIR/.runner" ]; then
  VER=$(curl -fsSL https://api.github.com/repos/actions/runner/releases/latest | jq -r .tag_name | sed 's/^v//')
  mkdir -p "$DIR" && cd "$DIR"
  curl -fsSL -o runner.tgz "https://github.com/actions/runner/releases/download/v${VER}/actions-runner-linux-${RA}-${VER}.tar.gz"
  tar xzf runner.tgz && rm runner.tgz
  ./bin/installdependencies.sh >/dev/null || true
  chown -R runner:runner "$DIR"
  sudo -u runner ./config.sh --unattended --url https://github.com/raviiist/current-pulse --token "$RUNNER_TOKEN" \
      --name oracle-india-cp --labels india --replace
  ./svc.sh install runner
  ./svc.sh start
  echo "Runner installed (actions runner ${VER}, ${RA})"
else
  echo "Runner already installed in $DIR"
fi

# ---- 2. on-time schedule ----
mkdir -p /etc/currentpulse
printf '%s' "$TOKEN" > /etc/currentpulse/token
chmod 600 /etc/currentpulse/token
cat > /usr/local/bin/currentpulse-dispatch <<'SCRIPT'
#!/bin/bash
# currentpulse-dispatch <workflow file> [json inputs]
WF="$1"; IN="$2"; [ -n "$IN" ] || IN='{}' 
CODE=$(curl -s -o /tmp/cp-dispatch.out -w "%{http_code}" -X POST \
  -H "Authorization: Bearer $(cat /etc/currentpulse/token)" -H "Accept: application/vnd.github+json" \
  "https://api.github.com/repos/raviiist/current-pulse/actions/workflows/${WF}/dispatches" \
  -d "{\"ref\":\"main\",\"inputs\":${IN}}")
echo "$(date '+%F %T') ${WF} -> HTTP ${CODE} $( [ "$CODE" = 204 ] || head -c 300 /tmp/cp-dispatch.out)" >> /var/log/currentpulse-dispatch.log
SCRIPT
chmod 755 /usr/local/bin/currentpulse-dispatch
timedatectl set-timezone Asia/Kolkata || true
cat > /etc/cron.d/currentpulse <<'CRON'
# Current Pulse schedule (server time = IST)
SHELL=/bin/bash
11 23 * * *   root /usr/local/bin/currentpulse-dispatch nightly.yml '{"on_india":"true"}'
7 * * * *     root /usr/local/bin/currentpulse-dispatch publish.yml
CRON
chmod 644 /etc/cron.d/currentpulse
systemctl restart cron || true

/usr/local/bin/currentpulse-dispatch publish.yml
tail -1 /var/log/currentpulse-dispatch.log
echo
echo "DONE. The line above must say 'HTTP 204'. If it says 403/404, the token does not cover current-pulse:"
echo "edit the token on GitHub (add the repo) or run again with a new DISPATCH_TOKEN."
echo "On GitHub › Settings › Actions › Runners, 'oracle-india-cp' should show Idle."

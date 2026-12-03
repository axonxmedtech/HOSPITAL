#!/usr/bin/env bash
# Log retention for CERT-In (system logs kept 180 days, in India) and the DPDP Rules (processing
# logs kept at least one year). Runs ON the VPS, as a sudo-capable user.
#
#   bash scripts/ops/log-retention.sh check            read-only report (default)
#   bash scripts/ops/log-retention.sh apply [--dry-run] keep journald + nginx logs 400 days
#
# What it covers:
#   - journald  (the backend's logs: `journalctl -u <service>`): persistent storage, 400 days,
#               capped at 8 GB so a noisy day cannot fill the disk.
#   - nginx     (/var/log/nginx/*.log): rotated daily, 400 compressed files kept.
# The application's own audit_logs and patient_access_logs live in MySQL and are never purged;
# they are covered by the backups (docs/database/OFFSITE_BACKUPS.md).
# Safe to run again: every step checks first. Runbook: docs/security/INCIDENT_RESPONSE.md.
set -euo pipefail

MODE="${1:-check}"
DRY=0
[ "${2:-}" = "--dry-run" ] && DRY=1
DAYS=400
JOURNAL_CONF=/etc/systemd/journald.conf.d/hms-retention.conf
NGINX_ROTATE=/etc/logrotate.d/nginx

ok()   { printf '  [ok]   %s\n' "$*"; }
todo() { printf '  [todo] %s\n' "$*"; }
run()  { if [ "$DRY" = 1 ]; then echo "  [dry-run] $*"; else eval "$@"; fi; }

oldest_journal() {
  journalctl --output=short-iso --reverse=no -n 1 2>/dev/null | head -n 1 | awk '{print $1}'
}

check() {
  echo "Log retention (target: ${DAYS} days; CERT-In needs 180, DPDP Rules 365)"
  if [ -f "$JOURNAL_CONF" ] && grep -q "MaxRetentionSec=${DAYS}day" "$JOURNAL_CONF"; then
    ok "journald retention set ($JOURNAL_CONF)"
  else
    todo "journald retention not set — run: bash $0 apply"
  fi
  if [ -d /var/log/journal ]; then ok "journald is persistent (/var/log/journal)"; else todo "journald is volatile (logs lost on reboot)"; fi
  echo "  oldest journal entry: $(oldest_journal || echo unknown)"
  if [ -f "$NGINX_ROTATE" ] && grep -Eq "^\s*rotate\s+${DAYS}\b" "$NGINX_ROTATE"; then
    ok "nginx logs kept ${DAYS} rotations ($NGINX_ROTATE)"
  else
    todo "nginx logrotate keeps fewer than ${DAYS} days — run: bash $0 apply"
  fi
  oldest_nginx=$(ls -1tr /var/log/nginx/access.log* 2>/dev/null | head -n 1 || true)
  [ -n "$oldest_nginx" ] && echo "  oldest nginx log: $oldest_nginx ($(date -r "$oldest_nginx" +%F 2>/dev/null || echo ?))"
}

apply() {
  echo "Applying log retention (${DAYS} days)"
  run "sudo mkdir -p /etc/systemd/journald.conf.d /var/log/journal"
  if ! { [ -f "$JOURNAL_CONF" ] && grep -q "MaxRetentionSec=${DAYS}day" "$JOURNAL_CONF"; }; then
    run "printf '[Journal]\nStorage=persistent\nMaxRetentionSec=${DAYS}day\nSystemMaxUse=8G\n' | sudo tee $JOURNAL_CONF >/dev/null"
    run "sudo systemctl restart systemd-journald"
    ok "journald: persistent, ${DAYS} days, 8 GB cap"
  else
    ok "journald already configured"
  fi
  if [ -f "$NGINX_ROTATE" ]; then
    if ! grep -Eq "^\s*rotate\s+${DAYS}\b" "$NGINX_ROTATE"; then
      run "sudo cp $NGINX_ROTATE ${NGINX_ROTATE}.bak.\$(date +%Y%m%d%H%M%S)"
      run "sudo sed -i -E 's/^(\s*)rotate\s+[0-9]+/\1rotate ${DAYS}/; s/^(\s*)weekly/\1daily/' $NGINX_ROTATE"
      ok "nginx: daily rotation, ${DAYS} kept (backup of the old file next to it)"
    else
      ok "nginx logrotate already configured"
    fi
  else
    todo "no $NGINX_ROTATE — is nginx installed here?"
  fi
}

case "$MODE" in
  check) check ;;
  apply) apply; echo; check ;;
  *) echo "usage: $0 [check|apply [--dry-run]]" >&2; exit 2 ;;
esac

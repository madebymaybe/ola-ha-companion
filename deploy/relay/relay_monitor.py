#!/usr/bin/env python3
"""Health monitor for the S1Scope Relay VPS.

Runs from a systemd timer, checks the relay/nginx/TLS/disk/data-dir/backups,
and sends state-change alerts through ntfy (or logs only when no URL is set).
Only aggregate operational data is sent; no payloads, keys, or user data.
"""

from __future__ import annotations

import argparse
import json
import os
import shutil
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

STATE_FILE = Path(os.environ.get("MONITOR_STATE_FILE", "/var/lib/s1scope-relay-monitor/state.json"))
NTFY_URL = os.environ.get("ALERT_NTFY_URL", "").strip()
TELEGRAM_BOT_TOKEN = os.environ.get("ALERT_TELEGRAM_BOT_TOKEN", "").strip()
TELEGRAM_CHAT_ID = os.environ.get("ALERT_TELEGRAM_CHAT_ID", "").strip()
RELAY_SERVICE = os.environ.get("RELAY_SERVICE", "ola-relay")
NGINX_SERVICE = os.environ.get("NGINX_SERVICE", "nginx")
RELAY_HOST = os.environ.get("RELAY_HOST", "127.0.0.1")
RELAY_PORT = int(os.environ.get("RELAY_PORT", "50051"))
RELAY_DATA_DIR = Path(os.environ.get("RELAY_DATA_DIR", "/var/lib/ola-relay"))
TLS_CERT = os.environ.get("RELAY_TLS_CERT", "/etc/letsencrypt/live/85743642.xyz/fullchain.pem")
BACKUP_DIR = Path(os.environ.get("RELAY_BACKUP_DIR", "/root/relay-backups"))
DISK_PATH = os.environ.get("DISK_PATH", "/")
DISK_WARN_PCT = float(os.environ.get("DISK_WARN_PCT", "80"))
DISK_CRIT_PCT = float(os.environ.get("DISK_CRIT_PCT", "90"))
DATA_WARN_MIB = float(os.environ.get("DATA_WARN_MIB", "8192"))
DATA_CRIT_MIB = float(os.environ.get("DATA_CRIT_MIB", "9800"))
CERT_WARN_DAYS = float(os.environ.get("CERT_WARN_DAYS", "14"))
CERT_CRIT_DAYS = float(os.environ.get("CERT_CRIT_DAYS", "3"))
BACKUP_WARN_HOURS = float(os.environ.get("BACKUP_WARN_HOURS", "36"))
BACKUP_CRIT_HOURS = float(os.environ.get("BACKUP_CRIT_HOURS", "72"))
REMINDER_SECONDS = int(os.environ.get("REMINDER_SECONDS", str(6 * 3600)))


def log(message: str) -> None:
    stamp = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    print(f"{stamp} {message}", flush=True)


def load_state() -> dict:
    try:
        return json.loads(STATE_FILE.read_text(encoding="utf-8"))
    except Exception:
        return {}


def save_state(state: dict) -> None:
    try:
        STATE_FILE.parent.mkdir(parents=True, exist_ok=True)
        tmp = STATE_FILE.with_suffix(".tmp")
        tmp.write_text(json.dumps(state, indent=2, sort_keys=True), encoding="utf-8")
        os.chmod(tmp, 0o600)
        tmp.replace(STATE_FILE)
    except Exception as exc:  # noqa: BLE001 - monitor must not crash on state write
        log(f"state-write-error: {exc}")


def systemd_active(service: str) -> bool:
    try:
        result = subprocess.run(
            ["systemctl", "is-active", "--quiet", service],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            timeout=10,
            check=False,
        )
        return result.returncode == 0
    except Exception:
        return False


def tcp_open(host: str, port: int, timeout: float = 3.0) -> bool:
    try:
        with socket.create_connection((host, port), timeout=timeout):
            return True
    except OSError:
        return False


def directory_mib(path: Path) -> float:
    total = 0
    for root, _dirs, files in os.walk(path):
        for name in files:
            try:
                total += os.path.getsize(os.path.join(root, name))
            except OSError:
                pass
    return total / (1024 * 1024)


def cert_days_remaining(path: str) -> float:
    result = subprocess.run(
        ["openssl", "x509", "-in", path, "-noout", "-enddate"],
        capture_output=True,
        text=True,
        timeout=15,
        check=False,
    )
    if result.returncode != 0:
        raise RuntimeError(result.stderr.strip() or "openssl could not read certificate")
    line = result.stdout.strip()
    if not line.startswith("notAfter="):
        raise ValueError(f"unexpected openssl output: {line!r}")
    expiry = datetime.strptime(line.split("=", 1)[1], "%b %d %H:%M:%S %Y %Z").replace(tzinfo=timezone.utc)
    return (expiry.timestamp() - time.time()) / 86400.0


def latest_backup_age_hours(path: Path) -> float | None:
    if not path.is_dir():
        return None
    entries = [p for p in path.iterdir() if p.is_dir() and not p.name.startswith(".")]
    if not entries:
        return None
    latest = max(entries, key=lambda p: p.stat().st_mtime)
    return (time.time() - latest.stat().st_mtime) / 3600.0


def send_ntfy(full_title: str, title: str, message: str, priority: str, tags: str) -> bool:
    if not NTFY_URL:
        return False
    headers = {
        "Title": full_title,
        "Priority": priority,
        "Content-Type": "text/plain; charset=utf-8",
    }
    if tags:
        headers["Tags"] = tags
    request = urllib.request.Request(NTFY_URL, data=message.encode("utf-8"), headers=headers, method="POST")
    try:
        with urllib.request.urlopen(request, timeout=15) as response:
            if 200 <= response.status < 300:
                log(f"alert-sent ntfy {full_title} :: {message}")
                return True
            log(f"alert-send-failed ntfy status={response.status} {full_title}")
            return False
    except urllib.error.HTTPError as exc:
        body = ""
        try:
            body = exc.read().decode("utf-8", errors="replace")[:200]
        except Exception:
            pass
        log(f"alert-send-error ntfy {full_title}: HTTP {exc.code} {body}")
        return False
    except (urllib.error.URLError, OSError) as exc:
        log(f"alert-send-error ntfy {full_title}: {exc}")
        return False


def send_telegram(full_title: str, title: str, message: str, priority: str, tags: str) -> bool:
    if not (TELEGRAM_BOT_TOKEN and TELEGRAM_CHAT_ID):
        return False
    url = f"https://api.telegram.org/bot{TELEGRAM_BOT_TOKEN}/sendMessage"
    payload = urllib.parse.urlencode(
        {
            "chat_id": TELEGRAM_CHAT_ID,
            "text": f"{full_title}\n{message}",
            "disable_web_page_preview": "true",
        }
    ).encode("utf-8")
    request = urllib.request.Request(
        url,
        data=payload,
        headers={"Content-Type": "application/x-www-form-urlencoded"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=15) as response:
            body = response.read().decode("utf-8", errors="replace")
            if 200 <= response.status < 300 and '"ok":true' in body.replace(" ", ""):
                log(f"alert-sent telegram {full_title} :: {message}")
                return True
            log(f"alert-send-failed telegram status={response.status} {full_title}")
            return False
    except urllib.error.HTTPError as exc:
        # Do not log the request URL: it contains the bot token.
        body = ""
        try:
            body = exc.read().decode("utf-8", errors="replace")[:200]
        except Exception:
            pass
        log(f"alert-send-error telegram {full_title}: HTTP {exc.code} {body}")
        return False
    except (urllib.error.URLError, OSError, ValueError) as exc:
        log(f"alert-send-error telegram {full_title}: {type(exc).__name__}")
        return False


def send_alert(title: str, message: str, priority: str = "3", tags: str = "") -> bool:
    full_title = f"S1Scope Relay: {title}"
    channels = []
    if NTFY_URL:
        channels.append(("ntfy", send_ntfy))
    if TELEGRAM_BOT_TOKEN and TELEGRAM_CHAT_ID:
        channels.append(("telegram", send_telegram))
    if not channels:
        log(f"alert(no-channel) {full_title} :: {message}")
        return True
    any_sent = False
    for _name, sender in channels:
        try:
            if sender(full_title, title, message, priority, tags):
                any_sent = True
        except Exception as exc:  # noqa: BLE001 - one channel failure must not hide others
            log(f"alert-send-error {full_title}: {type(exc).__name__}: {exc}")
    return any_sent


def check_relay_service() -> tuple[str, str, str]:
    if systemd_active(RELAY_SERVICE):
        return "ok", f"{RELAY_SERVICE} is active", ""
    return "crit", f"{RELAY_SERVICE} is not active", f"systemctl status {RELAY_SERVICE}"


def check_nginx_service() -> tuple[str, str, str]:
    if systemd_active(NGINX_SERVICE):
        return "ok", f"{NGINX_SERVICE} is active", ""
    return "crit", f"{NGINX_SERVICE} is not active", f"systemctl status {NGINX_SERVICE}"


def check_relay_port() -> tuple[str, str, str]:
    if tcp_open(RELAY_HOST, RELAY_PORT):
        return "ok", f"relay port {RELAY_HOST}:{RELAY_PORT} accepts connections", ""
    # If the service itself is down, relay_service reports it; keep this as
    # a warning to avoid duplicate urgent pages for one outage.
    if not systemd_active(RELAY_SERVICE):
        return "warn", f"relay port {RELAY_HOST}:{RELAY_PORT} not listening (service inactive)", ""
    return "crit", f"relay port {RELAY_HOST}:{RELAY_PORT} not accepting connections", "check ola-relay logs and port"


def check_disk() -> tuple[str, str, str]:
    usage = shutil.disk_usage(DISK_PATH)
    pct = usage.used * 100.0 / usage.total if usage.total else 0.0
    detail = f"{DISK_PATH} disk {pct:.1f}% used ({usage.used / 1024**3:.1f}/{usage.total / 1024**3:.1f} GiB)"
    if pct >= DISK_CRIT_PCT:
        return "crit", detail, "free disk space on the VPS"
    if pct >= DISK_WARN_PCT:
        return "warn", detail, ""
    return "ok", detail, ""


def check_data_dir() -> tuple[str, str, str]:
    if not RELAY_DATA_DIR.is_dir():
        return "crit", f"relay data directory missing: {RELAY_DATA_DIR}", "check /var/lib/ola-relay"
    mib = directory_mib(RELAY_DATA_DIR)
    detail = f"relay data directory {mib:.1f} MiB"
    if mib >= DATA_CRIT_MIB:
        return "crit", detail, "relay storage is near the configured cap"
    if mib >= DATA_WARN_MIB:
        return "warn", detail, ""
    return "ok", detail, ""


def check_tls_cert() -> tuple[str, str, str]:
    if not Path(TLS_CERT).is_file():
        return "crit", f"TLS certificate missing: {TLS_CERT}", "check certbot/nginx configuration"
    try:
        days = cert_days_remaining(TLS_CERT)
    except Exception as exc:  # noqa: BLE001
        return "crit", f"TLS certificate unreadable: {exc}", "check certbot/nginx configuration"
    detail = f"TLS certificate expires in {days:.1f} days"
    if days <= CERT_CRIT_DAYS:
        return "crit", detail, "renew the certificate with certbot"
    if days <= CERT_WARN_DAYS:
        return "warn", detail, ""
    return "ok", detail, ""


def check_backups() -> tuple[str, str, str]:
    age = latest_backup_age_hours(BACKUP_DIR)
    if age is None:
        return "crit", f"no relay backups found in {BACKUP_DIR}", "run the backup service/timer"
    detail = f"newest relay backup is {age:.1f} hours old"
    if age >= BACKUP_CRIT_HOURS:
        return "crit", detail, "check s1scope-relay-backup.service"
    if age >= BACKUP_WARN_HOURS:
        return "warn", detail, ""
    return "ok", detail, ""


CHECKS = {
    "relay_service": check_relay_service,
    "nginx_service": check_nginx_service,
    "relay_port": check_relay_port,
    "disk": check_disk,
    "data_dir": check_data_dir,
    "tls_cert": check_tls_cert,
    "backups": check_backups,
}


def run() -> int:
    state = load_state()
    now = time.time()
    for name, fn in CHECKS.items():
        try:
            severity, detail, hint = fn()
        except Exception as exc:  # noqa: BLE001 - keep other checks running
            severity, detail, hint = "crit", f"check failed: {exc}", ""
        previous = state.get(name, {})
        previous_severity = previous.get("severity", "ok")
        message = detail + (f" ({hint})" if hint else "")
        if severity == "ok":
            if previous_severity in ("warn", "crit"):
                send_alert(f"recovered: {name}", message, priority="3", tags="white_check_mark")
            state[name] = {"severity": "ok", "last_alert": 0}
            log(f"{name}: ok - {detail}")
            continue

        should_alert = (
            previous_severity != severity
            or now - float(previous.get("last_alert", 0)) >= REMINDER_SECONDS
        )
        if should_alert:
            priority = "4" if severity == "crit" else "3"
            tags = "rotating_light" if severity == "crit" else "warning"
            sent = send_alert(name, message, priority=priority, tags=tags)
            if sent:
                state[name] = {"severity": severity, "last_alert": now}
            else:
                state[name] = {**previous, "severity": severity}
        else:
            state[name] = previous
        log(f"{name}: {severity} - {detail}")
    save_state(state)
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--test-alert", action="store_true", help="send a one-off test notification and exit")
    args = parser.parse_args()
    if args.test_alert:
        ok = send_alert(
            "monitor test",
            "S1Scope Relay monitoring alert test. No action is needed.",
            priority="3",
            tags="white_check_mark",
        )
        return 0 if ok else 1
    return run()


if __name__ == "__main__":
    sys.exit(main())

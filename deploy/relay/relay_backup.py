#!/usr/bin/env python3
"""Create a consistent local snapshot of the S1Scope Relay SQLite DB + queue.

Run from a systemd timer as root. The SQLite database is copied with the
SQLite backup API (including WAL state), ciphertext files are copied best-effort
(expiry may remove one mid-copy), and the finished snapshot is integrity-checked
and renamed into place. Old snapshots are pruned to BACKUP_RETENTION_COUNT.
"""

from __future__ import annotations

import hashlib
import json
import os
import shutil
import sqlite3
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

RELAY_DATA_DIR = Path(os.environ.get("RELAY_DATA_DIR", "/var/lib/ola-relay"))
BACKUP_ROOT = Path(os.environ.get("RELAY_BACKUP_ROOT", "/root/relay-backups"))
RETENTION_COUNT = int(os.environ.get("BACKUP_RETENTION_COUNT", "3"))
MIN_FREE_MIB = float(os.environ.get("BACKUP_MIN_FREE_MIB", "1024"))
COPY_CIPHERTEXT = os.environ.get("BACKUP_COPY_CIPHERTEXT", "1").strip().lower() not in ("0", "false", "no")


def log(message: str) -> None:
    stamp = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    print(f"{stamp} {message}", flush=True)


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def copy_ciphertext(source: Path, destination: Path) -> tuple[int, int]:
    files = 0
    total_bytes = 0
    if not source.is_dir():
        return files, total_bytes
    for root, dirs, names in os.walk(source):
        relative = Path(root).relative_to(source)
        target_dir = destination / relative
        target_dir.mkdir(parents=True, exist_ok=True)
        os.chmod(target_dir, 0o700)
        for name in names:
            src = Path(root) / name
            dst = target_dir / name
            try:
                shutil.copy2(src, dst)
                os.chmod(dst, 0o600)
                files += 1
                total_bytes += dst.stat().st_size
            except FileNotFoundError:
                # A batch expired or was delivered while the snapshot ran.
                continue
    return files, total_bytes


def main() -> int:
    source_db = RELAY_DATA_DIR / "relay.db"
    if not source_db.is_file():
        log(f"error: relay database not found at {source_db}")
        return 1
    BACKUP_ROOT.mkdir(parents=True, exist_ok=True)
    os.chmod(BACKUP_ROOT, 0o700)
    free_mib = shutil.disk_usage(BACKUP_ROOT).free / (1024 * 1024)
    if free_mib < MIN_FREE_MIB:
        log(f"error: refusing backup, only {free_mib:.0f} MiB free (< {MIN_FREE_MIB:.0f} MiB)")
        return 1

    stamp = datetime.now(timezone.utc).strftime("%Y%m%d-%H%M%S")
    final_dir = BACKUP_ROOT / stamp
    work_dir = BACKUP_ROOT / f".inprogress-{stamp}"
    if work_dir.exists():
        shutil.rmtree(work_dir)
    work_dir.mkdir(mode=0o700)
    try:
        # Consistent DB snapshot including any -wal contents.
        db_dest = work_dir / "relay.db"
        src = sqlite3.connect(str(source_db), timeout=30)
        try:
            dst = sqlite3.connect(str(db_dest))
            try:
                src.backup(dst)
            finally:
                dst.close()
        finally:
            src.close()
        os.chmod(db_dest, 0o600)

        verify = sqlite3.connect(str(db_dest))
        try:
            integrity = verify.execute("PRAGMA integrity_check").fetchone()
            integrity_value = integrity[0] if integrity else "failed"
        finally:
            verify.close()
        if integrity_value != "ok":
            raise RuntimeError(f"backup database integrity check failed: {integrity_value}")

        ciphertext_files = 0
        ciphertext_bytes = 0
        if COPY_CIPHERTEXT:
            ciphertext_files, ciphertext_bytes = copy_ciphertext(
                RELAY_DATA_DIR / "ciphertext", work_dir / "ciphertext"
            )

        manifest = {
            "created_at": datetime.now(timezone.utc).isoformat(),
            "host": os.uname().nodename if hasattr(os, "uname") else "",
            "db_integrity": integrity_value,
            "db_bytes": db_dest.stat().st_size,
            "db_sha256": sha256_file(db_dest),
            "ciphertext_included": COPY_CIPHERTEXT,
            "ciphertext_files": ciphertext_files,
            "ciphertext_bytes": ciphertext_bytes,
        }
        manifest_path = work_dir / "manifest.json"
        manifest_path.write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        os.chmod(manifest_path, 0o600)
        final_dir = BACKUP_ROOT / stamp
        if final_dir.exists():
            shutil.rmtree(final_dir)
        work_dir.rename(final_dir)
    except Exception:
        if work_dir.exists():
            shutil.rmtree(work_dir, ignore_errors=True)
        raise

    backups = sorted(
        p for p in BACKUP_ROOT.iterdir()
        if p.is_dir() and not p.name.startswith(".") and len(p.name) == 15 and p.name[8] == "-"
    )
    for old in backups[:-RETENTION_COUNT] if len(backups) > RETENTION_COUNT else []:
        shutil.rmtree(old, ignore_errors=True)
        log(f"pruned old backup {old.name}")

    log(
        f"backup complete: {final_dir.name} db={manifest['db_bytes']} bytes "
        f"ciphertext_files={ciphertext_files} ciphertext_bytes={ciphertext_bytes} "
        f"integrity={integrity_value} kept={min(len(backups), RETENTION_COUNT)}"
    )
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:  # noqa: BLE001
        log(f"backup failed: {exc}")
        sys.exit(1)

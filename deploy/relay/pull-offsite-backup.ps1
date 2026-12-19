param(
    [string]$KeyPath = "$HOME\.ssh\id_ed25519_s1scope_vps",
    [string]$VpsHost = "95.135.166.158",
    [string]$RemoteBackupRoot = "/root/relay-backups",
    [string]$LocalBackupRoot = "$HOME\relay-backups",
    [int]$Keep = 3
)

$ErrorActionPreference = "Stop"

function Invoke-Ssh([string]$Command) {
    $output = & ssh -i $KeyPath -o BatchMode=yes -o ConnectTimeout=15 "root@$VpsHost" $Command 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "ssh failed: $($output -join [Environment]::NewLine)"
    }
    return ($output | Out-String).Trim()
}

$latest = Invoke-Ssh "ls -1 $RemoteBackupRoot | grep -E '^[0-9]{8}-[0-9]{6}$' | sort | tail -1"
if (-not $latest) {
    throw "no relay backup snapshot found on $VpsHost"
}

New-Item -ItemType Directory -Force -Path $LocalBackupRoot | Out-Null
$destination = Join-Path $LocalBackupRoot $latest
if (-not (Test-Path (Join-Path $destination "manifest.json"))) {
    $staging = Join-Path $LocalBackupRoot ".inprogress-$latest"
    if (Test-Path $staging) { Remove-Item $staging -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $staging | Out-Null
    $remoteArchive = "/tmp/s1scope-relay-backup-$latest.tar.gz"
    $localArchive = Join-Path $staging "$latest.tar.gz"
    try {
        # Archive once on the VPS: copying thousands of small files one-by-one
        # over a high-latency link is much slower than one streamed tarball.
        Invoke-Ssh "tar -czf $remoteArchive -C $RemoteBackupRoot $latest && chmod 600 $remoteArchive" | Out-Null
        & scp -i $KeyPath -o BatchMode=yes "root@${VpsHost}:$remoteArchive" $localArchive 2>&1 | Out-Null
        if ($LASTEXITCODE -ne 0) {
            throw "scp failed while copying $latest archive"
        }
    } finally {
        try { Invoke-Ssh "rm -f $remoteArchive" | Out-Null } catch { }
    }
    & tar -xzf $localArchive -C $staging
    if ($LASTEXITCODE -ne 0) {
        throw "tar failed while extracting $latest archive"
    }
    Remove-Item $localArchive -Force
    $extracted = Join-Path $staging $latest
    $manifestPath = Join-Path $extracted "manifest.json"
    if (-not (Test-Path $manifestPath)) {
        throw "pulled backup $latest has no manifest.json"
    }
    $manifest = Get-Content $manifestPath -Raw | ConvertFrom-Json
    if ($manifest.db_integrity -ne "ok") {
        throw "pulled backup failed manifest integrity check"
    }
    if (Test-Path $destination) { Remove-Item $destination -Recurse -Force }
    Move-Item $extracted $destination
    Remove-Item $staging -Recurse -Force
    Write-Output "pulled new relay backup $latest"
} else {
    Write-Output "latest relay backup $latest is already present locally"
}

$snapshots = Get-ChildItem $LocalBackupRoot -Directory |
    Where-Object { $_.Name -match '^\d{8}-\d{6}$' } |
    Sort-Object Name
if ($snapshots.Count -gt $Keep) {
    $snapshots | Select-Object -First ($snapshots.Count - $Keep) | ForEach-Object {
        Remove-Item $_.FullName -Recurse -Force
        Write-Output "pruned local backup $($_.Name)"
    }
}
Write-Output "offsite backup complete: $destination"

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
    & scp -i $KeyPath -o BatchMode=yes -r "root@${VpsHost}:$RemoteBackupRoot/$latest" $staging 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "scp failed while copying $latest"
    }
    $manifest = Get-Content (Join-Path $staging "manifest.json") -Raw | ConvertFrom-Json
    if ($manifest.db_integrity -ne "ok") {
        Remove-Item $staging -Recurse -Force
        throw "pulled backup failed manifest integrity check"
    }
    if (Test-Path $destination) { Remove-Item $destination -Recurse -Force }
    Move-Item $staging $destination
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

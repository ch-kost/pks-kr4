$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
& (Join-Path $root 'setup-env.ps1')
Write-Host 'Starting PostgreSQL and KR3 through Docker Compose. Waiting for the Docker engine and container health checks...'
& docker compose --env-file (Join-Path $root '.env') -f (Join-Path $PSScriptRoot 'docker-compose.yml') up -d --build --wait --wait-timeout 600
if($LASTEXITCODE -ne 0){throw 'Docker Compose failed. Check Docker Desktop and container logs.'}
Write-Host 'Ready. Check the published port with docker compose ps.'

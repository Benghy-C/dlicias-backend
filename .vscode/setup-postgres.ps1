$ErrorActionPreference = 'Stop'
$statusPath = Join-Path $env:LOCALAPPDATA 'DliciasFastFood\postgres-dev.status'
$credentialPath = Join-Path $env:LOCALAPPDATA 'DliciasFastFood\postgres-dev.dpapi'
$psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe'
$secret = Read-Host 'Contraseña local de PostgreSQL (postgres)' -AsSecureString
try {
    $env:PGPASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
    $env:PGCONNECT_TIMEOUT = '5'
    $result = & $psql -X -w -h 127.0.0.1 -U postgres -d dlicias_fast_food -tAc 'SELECT count(*) FROM public.producto'
    if ($LASTEXITCODE -ne 0 -or $result -notmatch '^\d+$') {
        throw 'No se pudo verificar la contraseña con PostgreSQL.'
    }
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $credentialPath) | Out-Null
    $secret | ConvertFrom-SecureString | Set-Content -LiteralPath $credentialPath -Encoding ascii -NoNewline
    Write-Host 'Credencial cifrada y verificada. Ya puedes iniciar desde Spring Boot Dashboard.'
    Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    $env:DLICIAS_USE_WINDOWS_DB_CREDENTIAL = 'true'
    $env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:5432/dlicias_fast_food'
    $env:SPRING_DATASOURCE_USERNAME = 'postgres'
    Remove-Item Env:SPRING_DATASOURCE_PASSWORD -ErrorAction SilentlyContinue
    $env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
    Push-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
    try {
        & .\mvnw.cmd -o -B test
        "TEST_EXIT=$LASTEXITCODE" | Set-Content -LiteralPath $statusPath
    } finally {
        Pop-Location
    }
} catch {
    Write-Host $_.Exception.Message
} finally {
    Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    $secret.Dispose()
}
Read-Host 'Presiona Enter para cerrar' | Out-Null

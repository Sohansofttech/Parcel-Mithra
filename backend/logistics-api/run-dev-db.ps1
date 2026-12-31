param(
    [ValidateRange(1, 65535)]
    [int]$Port = 8080
)

$ErrorActionPreference = 'Stop'
$projectDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
$envFile = Join-Path $projectDirectory '.env'

if (-not (Test-Path -LiteralPath $envFile -PathType Leaf)) {
    throw "Missing backend .env file at $envFile. Copy .env.example and configure the local database connection."
}

foreach ($line in Get-Content -LiteralPath $envFile) {
    if ($line.TrimStart().StartsWith('#') -or $line -notmatch '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$') {
        continue
    }

    $name = $Matches[1]
    $value = $Matches[2]
    if ($value.Length -ge 2 -and
        (($value.StartsWith('"') -and $value.EndsWith('"')) -or
         ($value.StartsWith("'") -and $value.EndsWith("'")))) {
        $value = $value.Substring(1, $value.Length - 2)
    }
    Set-Item -Path "Env:$name" -Value $value
}

Write-Host ("Supabase environment presence: SUPABASE_URL={0}, SUPABASE_SERVICE_ROLE_KEY={1}" -f `
    (-not [string]::IsNullOrWhiteSpace($env:SUPABASE_URL)), `
    (-not [string]::IsNullOrWhiteSpace($env:SUPABASE_SERVICE_ROLE_KEY)))

$env:SPRING_PROFILES_ACTIVE = 'dev-db'
$env:LOCAL_SUPER_ADMIN_PREVIEW_ENABLED = 'true'
$env:AUTH_DEV_TEST_SHARED_PORTALS_ENABLED = 'true'
$env:AUTH_DEV_TEST_SHARED_PORTAL_PHONE = '8884176048'
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = "$Port"

Set-Location $projectDirectory
Write-Host "Starting the local dev-db profile on port $Port with read-only loopback preview enabled."
& mvn spring-boot:run "-Dspring-boot.run.jvmArguments=-Djava.net.preferIPv4Stack=true"
exit $LASTEXITCODE

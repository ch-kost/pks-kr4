$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
& .\setup-env.ps1
foreach($line in Get-Content -LiteralPath '.env' -Encoding UTF8){if($line -match '^([^#=]+)=(.*)$'){[Environment]::SetEnvironmentVariable($matches[1],$matches[2],'Process')}}
$env:SPRING_DATASOURCE_URL=$env:LOCAL_DB_URL
if (!$env:SPRING_DATASOURCE_URL) { throw 'Set LOCAL_DB_URL in .env to a prepared PostgreSQL database.' }
$env:SPRING_DATASOURCE_USERNAME=$env:LOCAL_DB_USER
$env:SPRING_DATASOURCE_PASSWORD=$env:LOCAL_DB_PASSWORD
if ($env:LOCAL_DB_URL -match '^jdbc:postgresql://127\.0\.0\.1:55433/') {
    & .\start-local-db.ps1
}
if ($env:LOCAL_APP_PORT) { $env:APP_PORT=$env:LOCAL_APP_PORT }
$env:SERVER_ADDRESS='127.0.0.1'
$env:CORS_ALLOWED_ORIGINS="http://localhost:$($env:APP_PORT)"
Write-Host "Starting local KR3 at http://localhost:$($env:APP_PORT)/"
$jdk=Get-ChildItem "$env:ProgramFiles\Java" -Directory -Filter 'jdk-*' | Sort-Object Name -Descending | Select-Object -First 1
if(!$env:JAVA_HOME -and $jdk){$env:JAVA_HOME=$jdk.FullName}
$mvn=Get-Command mvn -ErrorAction SilentlyContinue
if($mvn){$maven=$mvn.Source}else{$maven=Get-ChildItem "$env:USERPROFILE\.m2\wrapper\dists" -Recurse -Filter mvn.cmd -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName}
if(!$maven){throw 'Install Maven 3.9 and JDK 21.'}
& $maven -B -ntp spring-boot:run
exit $LASTEXITCODE

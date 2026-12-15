$ErrorActionPreference = 'Stop'
$surveyState = Join-Path $env:USERPROFILE 'Documents\SurveySystem'
$surveyData = Join-Path $surveyState 'pgdata'
if (!(Test-Path -LiteralPath (Join-Path $surveyData 'PG_VERSION'))) {
    throw 'Local survey database is not initialized. Follow README.md to connect or create the database.'
}
$pgCtlCommand = Get-Command pg_ctl -ErrorAction SilentlyContinue
$pgCtl = if ($pgCtlCommand) { $pgCtlCommand.Source } else {
    Get-ChildItem "$env:ProgramFiles\PostgreSQL\*\bin\pg_ctl.exe" -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
}
if (!$pgCtl) { throw 'PostgreSQL tools not found. Install PostgreSQL or add its bin folder to PATH.' }
& $pgCtl -D $surveyData status *> $null
if ($LASTEXITCODE -eq 0) { return }
$surveyLog = Join-Path $surveyState 'postgres.log'
$starter = Start-Process -FilePath $pgCtl -ArgumentList @(
    '-D', ('"' + $surveyData + '"'), '-l', ('"' + $surveyLog + '"'), '-w', 'start'
) -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $surveyState 'pg-start.log') -RedirectStandardError (Join-Path $surveyState 'pg-start-error.log')
$starter.WaitForExit()
& $pgCtl -D $surveyData status *> $null
if ($LASTEXITCODE -ne 0) { throw "Could not start PostgreSQL. See $surveyState\pg-start-error.log" }

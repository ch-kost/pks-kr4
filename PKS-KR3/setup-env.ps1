$ErrorActionPreference='Stop'
$file=Join-Path $PSScriptRoot '.env'
if(Test-Path -LiteralPath $file){return}
$rng=[Security.Cryptography.RandomNumberGenerator]::Create()
$key=New-Object byte[] 64;$rng.GetBytes($key)
$pass=New-Object byte[] 20;$rng.GetBytes($pass)
$text=Get-Content -LiteralPath (Join-Path $PSScriptRoot '.env.example') -Raw
$tag=[guid]::NewGuid().ToString('N').Substring(0,8)
$text=$text.Replace('survey-kr3-instance',('survey-kr3-'+$tag))
$text=$text.Replace('replace-with-random-password',[Convert]::ToBase64String($pass)).Replace('replace-with-random-64-byte-base64',[Convert]::ToBase64String($key)).Replace('replace-with-strong-temporary-password',('Adm1!'+[guid]::NewGuid().ToString('N')))
[IO.File]::WriteAllText($file,$text,[Text.UTF8Encoding]::new($false))
$rng.Dispose()
Write-Host 'Created .env. Administrator credentials are in BOOTSTRAP_ADMIN_*.'

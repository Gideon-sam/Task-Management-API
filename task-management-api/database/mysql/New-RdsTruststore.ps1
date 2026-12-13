param(
    [string]$OutputPath = (Join-Path $PSScriptRoot '../../data/rds-truststore.p12'),
    [string]$BundleFile
)

$ErrorActionPreference = 'Stop'
$keytool = (Get-Command keytool -ErrorAction Stop).Source
$destination = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputPath)
if (Test-Path -LiteralPath $destination) {
    throw "A truststore already exists at $destination. Use a new output path."
}

if ($BundleFile) {
    $bundle = Get-Content -LiteralPath $BundleFile -Raw
} else {
    $bundle = (Invoke-WebRequest -UseBasicParsing -Uri 'https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem').Content
    if ($bundle -is [byte[]]) { $bundle = [Text.Encoding]::ASCII.GetString($bundle) }
}
$certificates = [regex]::Matches($bundle, '(?s)-----BEGIN CERTIFICATE-----.*?-----END CERTIFICATE-----')
if ($certificates.Count -eq 0) {
    throw 'No PEM certificates were found in the bundle.'
}

New-Item -ItemType Directory -Path (Split-Path -Parent $destination) -Force | Out-Null
$certificateFile = [IO.Path]::GetTempFileName()
$stagedStore = "$destination.$([guid]::NewGuid().ToString('N')).tmp"
$count = 0
try {
    foreach ($certificate in $certificates) {
        $base64 = $certificate.Value -replace '-----BEGIN CERTIFICATE-----|-----END CERTIFICATE-----|\s', ''
        $parsed = [Security.Cryptography.X509Certificates.X509Certificate2]::new([Convert]::FromBase64String($base64))
        try {
            if ($parsed.Subject -ne $parsed.Issuer) { continue }
        } finally {
            $parsed.Dispose()
        }

        $count++
        Set-Content -LiteralPath $certificateFile -Value $certificate.Value -Encoding ASCII
        & $keytool -importcert -noprompt -storetype PKCS12 -keystore $stagedStore -storepass changeit -alias "rds-ca-$count" -file $certificateFile
        if ($LASTEXITCODE -ne 0) { throw "Could not import certificate $count." }
    }
    if ($count -eq 0) { throw 'The bundle contained no root CA certificates.' }
    Move-Item -LiteralPath $stagedStore -Destination $destination
} finally {
    Remove-Item -LiteralPath $certificateFile -ErrorAction SilentlyContinue
    if (Test-Path -LiteralPath $stagedStore) { Remove-Item -LiteralPath $stagedStore }
}

Write-Output "RDS_TRUSTSTORE_URL=$([Uri]::new($destination).AbsoluteUri)"
Write-Output 'RDS_TRUSTSTORE_PASSWORD=changeit'

# Runs the JMeter load test in non-GUI mode, prints a latency summary and
# generates the JMeter HTML dashboard under jmeter/results/<timestamp>/.
#
# Usage (the API must be running):
#   .\run-load-test.ps1 -JMeterHome "C:\tools\apache-jmeter-5.6.3"
#   .\run-load-test.ps1 -JMeterHome "C:\tools\apache-jmeter-5.6.3" -Threads 100 -RampUp 1 -Loops 20

param(
    [string]$JMeterHome = $env:JMETER_HOME,
    [int]$Threads = 100,
    [int]$Loops = 5,
    [int]$RampUp = 10,
    [string]$TargetHost = "localhost",
    [int]$Port = 8081
)

$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

if (-not $JMeterHome) { throw "Pass -JMeterHome or set the JMETER_HOME environment variable." }
$jmeterJar = Join-Path $JMeterHome "bin\ApacheJMeter.jar"
if (-not (Test-Path $jmeterJar)) { throw "JMeter not found at $jmeterJar" }

$runFolder = Join-Path "results" (Get-Date -Format "yyyy-MM-dd_HH-mm-ss")
New-Item -ItemType Directory -Force $runFolder | Out-Null
$jtl = Join-Path $runFolder "results.jtl"

Write-Host "Running $($Threads * $Loops * 2) requests against http://${TargetHost}:$Port ..." -ForegroundColor Cyan
java -jar $jmeterJar -n -t task-management-api-load-test.jmx `
    "-Jthreads=$Threads" "-Jloops=$Loops" "-Jrampup=$RampUp" "-Jhost=$TargetHost" "-Jport=$Port" `
    -l $jtl -e -o (Join-Path $runFolder "html-report") | Out-Null
if (-not (Test-Path $jtl)) { throw "JMeter produced no results. Is Java on the PATH?" }

function Get-Percentile([double[]]$sorted, [double]$p) {
    $index = [Math]::Ceiling($p / 100 * $sorted.Count) - 1
    return $sorted[[Math]::Max(0, $index)]
}

$rows = Import-Csv $jtl | Where-Object { $_.label -notlike "Setup*" }
$elapsed = [double[]]($rows | ForEach-Object { [double]$_.elapsed } | Sort-Object)
$errors = ($rows | Where-Object { $_.success -ne "true" }).Count
$startMs = ($rows | ForEach-Object { [double]$_.timeStamp } | Measure-Object -Minimum).Minimum
$endMs = ($rows | ForEach-Object { [double]$_.timeStamp + [double]$_.elapsed } | Measure-Object -Maximum).Maximum
$durationSec = ($endMs - $startMs) / 1000
$maxActive = ($rows | ForEach-Object { [int]$_.allThreads } | Measure-Object -Maximum).Maximum

Write-Host ""
Write-Host "================ Load test summary ================" -ForegroundColor Green
"Requests       : {0}" -f $elapsed.Count
"Errors         : {0} ({1:P2})" -f $errors, ($errors / $elapsed.Count)
"Duration       : {0:N1} s" -f $durationSec
"Throughput     : {0:N1} requests/second" -f ($elapsed.Count / $durationSec)
"Peak users     : {0} active at the same time" -f $maxActive
"Latency avg    : {0:N1} ms" -f (($elapsed | Measure-Object -Average).Average)
"Latency p50    : {0} ms" -f (Get-Percentile $elapsed 50)
"Latency p90    : {0} ms" -f (Get-Percentile $elapsed 90)
"Latency p95    : {0} ms" -f (Get-Percentile $elapsed 95)
"Latency p99    : {0} ms" -f (Get-Percentile $elapsed 99)
"Latency max    : {0} ms" -f $elapsed[-1]
Write-Host ""
Write-Host "Per request:" -ForegroundColor Green
$rows | Group-Object label | ForEach-Object {
    $times = [double[]]($_.Group | ForEach-Object { [double]$_.elapsed } | Sort-Object)
    "  {0,-24} count={1,5}  avg={2,6:N1} ms  p95={3,5} ms  p99={4,5} ms" -f $_.Name, $times.Count,
        (($times | Measure-Object -Average).Average), (Get-Percentile $times 95), (Get-Percentile $times 99)
}
Write-Host ""
Write-Host "HTML dashboard: $(Join-Path $PSScriptRoot $runFolder)\html-report\index.html"

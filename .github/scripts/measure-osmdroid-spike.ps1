param(
    [Parameter(Mandatory = $true)]
    [string]$Serial,
    [ValidateSet('speed', 'verify')]
    [string]$CompilationMode = 'speed',
    [ValidateRange(1, 10)]
    [int]$Iterations = 3,
    [string]$Package = 'com.example.travelgo.benchmark'
)

$ErrorActionPreference = 'Stop'
$adb = Join-Path $env:LOCALAPPDATA 'Android/Sdk/platform-tools/adb.exe'

$results = @()
& $adb -s $Serial emu avd name
& $adb -s $Serial shell getprop ro.build.version.sdk
& $adb -s $Serial shell cmd package compile -m $CompilationMode -f $package
if ($LASTEXITCODE -ne 0) { throw 'ART compilation failed.' }

for ($run = 1; $run -le $Iterations; $run++) {
    & $adb -s $Serial shell am force-stop $package
    & $adb -s $Serial shell am start -W -n "$Package/com.example.travelgo.spike.OsmSpikeActivity"
    if ($LASTEXITCODE -ne 0) { throw 'Spike launch failed.' }
    Start-Sleep -Seconds 15
    $appPid = ((& $adb -s $Serial shell pidof $package) -join '').Trim()
    if (-not $appPid) { throw 'Spike process exited.' }
    $logs = & $adb -s $Serial logcat -d "--pid=$appPid" -s OsmSpike:I AndroidRuntime:E
    $logs | Write-Output
    $timing = [regex]::Match(($logs -join [Environment]::NewLine), 'first_valid_tile_draw_ms=(\d+)')
    if (-not $timing.Success) { throw 'First valid tile timing missing.' }
    $results += [pscustomobject]@{
        Run = $run
        Serial = $Serial
        Compilation = $CompilationMode
        FirstTileMs = [int]$timing.Groups[1].Value
    }
}
$results | Format-Table -AutoSize
if ($results | Where-Object { $_.FirstTileMs -gt 3000 }) {
    throw 'First valid tile exceeded 3000 ms.'
}

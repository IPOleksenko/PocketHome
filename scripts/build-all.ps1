<#
.SYNOPSIS
    Dynamically discovers ALL official Minecraft Java Edition releases and ALL available mod loaders
    from live Internet APIs (Mojang, Fabric, Quilt, Legacy Fabric, Ornithe, Forge, NeoForge),
    maps each version to its architectural era (eras/eras.json), skips already-published assets,
    compiles missing targets, and optionally uploads each newly built JAR straight into an
    existing GitHub Release.
#>
param(
    [string[]]$McVersions = @(),
    [string]$FromVersion = '',
    [string]$ToVersion = '',
    [string[]]$Loaders = @('fabric', 'quilt', 'neoforge', 'forge', 'legacyfabric', 'ornithe', 'rift'),
    [switch]$CheckpointsOnly,
    [switch]$ListOnly,
    [switch]$CollectDist,
    [switch]$Offline,
    [switch]$NewestFirst,
    [string[]]$SkipAssets = @(),
    [string]$SkipAssetsFile = '',
    [string]$OnBuiltReleaseTag = '',
    [string]$ReleaseTitle = 'PocketHome',
    [string]$ReleaseNotes = 'Unified PocketHome release for Minecraft Java Edition. Compatible releases and loaders are compiled and appended automatically.',
    [int]$MaxMinutes = 0,
    [int]$MaxBuilds = 0,
    [string]$SummaryFile = '',
    [switch]$FailOnLatestFailure,
    [switch]$FailOnError
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$erasPath = Join-Path (Join-Path $root 'eras') 'eras.json'
$eras = (Get-Content $erasPath -Raw | ConvertFrom-Json).eras
$cacheDir = Join-Path $root '.resolved-versions'
New-Item -ItemType Directory -Force -Path $cacheDir | Out-Null

function Join-RelPath {
    param([string]$Base, [string]$Rel)
    $result = $Base
    foreach ($seg in ($Rel -split '[\\/]' | Where-Object { $_ })) {
        $result = Join-Path $result $seg
    }
    return $result
}

function Compare-SemVerLike {
    param([string]$A, [string]$B)
    $pa = [regex]::Matches($A, '\d+') | ForEach-Object { [long]$_.Value }
    $pb = [regex]::Matches($B, '\d+') | ForEach-Object { [long]$_.Value }
    $len = [Math]::Max($pa.Count, $pb.Count)
    for ($i = 0; $i -lt $len; $i++) {
        $va = if ($i -lt $pa.Count) { $pa[$i] } else { 0L }
        $vb = if ($i -lt $pb.Count) { $pb[$i] } else { 0L }
        if ($va -ne $vb) { return $va.CompareTo($vb) }
    }
    return [string]::CompareOrdinal($A, $B)
}

function Get-VersionSortKey {
    param([string]$Id)
    $p = [regex]::Matches($Id, '\d+') | ForEach-Object { '{0:D5}' -f [long]$_.Value }
    return ($p -join '.')
}

function Get-MavenVersionsSafe {
    param([string]$Url)
    try {
        $xml = (Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 25).Content
        return @(([regex]::Matches($xml, '<version>([^<]+)</version>')) | ForEach-Object { $_.Groups[1].Value })
    } catch {
        Write-Warning "Failed fetching $Url : $($_.Exception.Message)"
        return @()
    }
}

function Get-EraFor {
    param([string]$Mc)
    foreach ($era in $eras) {
        $ge = (Compare-SemVerLike -A $Mc -B $era.minVersion) -ge 0
        $le = ($era.maxVersion -eq 'latest') -or ((Compare-SemVerLike -A $Mc -B $era.maxVersion) -le 0)
        if ($ge -and $le) { return $era }
    }
    return $eras[$eras.Count - 1]
}

function Normalize-McId {
    param([string]$Id)
    if ($Id -eq '1.0') { return '1.0.0' }
    return $Id
}

$skipSet = New-Object System.Collections.Generic.HashSet[string]([System.StringComparer]::OrdinalIgnoreCase)
foreach ($name in $SkipAssets) {
    $trimmed = $name.Trim()
    if ($trimmed) { $null = $skipSet.Add($trimmed) }
}
if ($SkipAssetsFile -and (Test-Path $SkipAssetsFile)) {
    foreach ($line in (Get-Content $SkipAssetsFile)) {
        $trimmed = $line.Trim()
        if ($trimmed) { $null = $skipSet.Add($trimmed) }
    }
}

Write-Host '[build-all] Querying live Mojang release manifest & loader APIs...'
$manifest = Invoke-RestMethod -Uri 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json' -TimeoutSec 25
$latestRelease = Normalize-McId ([string]$manifest.latest.release)
$allReleases = @($manifest.versions | Where-Object { $_.type -eq 'release' } | ForEach-Object { [string]$_.id })

$fabricGames = New-Object System.Collections.Generic.HashSet[string]
try {
    $fg = Invoke-RestMethod -Uri 'https://meta.fabricmc.net/v2/versions/game' -TimeoutSec 25
    foreach ($g in $fg) { if ($g.stable) { $null = $fabricGames.Add([string]$g.version) } }
} catch { Write-Warning "Fabric Meta unavailable: $($_.Exception.Message)" }

$quiltGames = New-Object System.Collections.Generic.HashSet[string]
try {
    $qg = Invoke-RestMethod -Uri 'https://meta.quiltmc.org/v3/versions/game' -TimeoutSec 25
    foreach ($g in $qg) { if ($g.stable) { $null = $quiltGames.Add([string]$g.version) } }
} catch { Write-Warning "Quilt Meta unavailable: $($_.Exception.Message)" }

$legacyFabricGames = New-Object System.Collections.Generic.HashSet[string]
try {
    $lfg = Invoke-RestMethod -Uri 'https://meta.legacyfabric.net/v2/versions/game' -TimeoutSec 25
    foreach ($g in $lfg) { if ($g.stable) { $null = $legacyFabricGames.Add([string]$g.version) } }
} catch { Write-Warning "Legacy Fabric Meta unavailable: $($_.Exception.Message)" }

$forgeAll = Get-MavenVersionsSafe 'https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml'
$forgeGames = New-Object System.Collections.Generic.HashSet[string]
foreach ($v in $forgeAll) { if ($v -match '^([^-]+)-') { $null = $forgeGames.Add($Matches[1]) } }

$nfAll = Get-MavenVersionsSafe 'https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml'
$nfLegacyAll = Get-MavenVersionsSafe 'https://maven.neoforged.net/releases/net/neoforged/forge/maven-metadata.xml'
$nfGames = New-Object System.Collections.Generic.HashSet[string]
foreach ($v in $nfAll) {
    if ($v -match '^(\d+)\.(\d+)\.') {
        $maj = [int]$Matches[1]; $min = [int]$Matches[2]
        if ($maj -ge 26) { $null = $nfGames.Add("$maj.$min") }
        elseif ($v -match '^(\d+)\.(\d+)\.(\d+)') {
            $null = $nfGames.Add("1.$maj.$min")
            if ($min -eq 0) { $null = $nfGames.Add("1.$maj") }
        }
    }
}
foreach ($v in $nfLegacyAll) { if ($v -match '^([^-]+)-') { $null = $nfGames.Add($Matches[1]) } }

$featherAll = Get-MavenVersionsSafe 'https://maven.ornithemc.net/releases/net/ornithemc/feather-gen2/maven-metadata.xml'
$ornitheGames = New-Object System.Collections.Generic.HashSet[string]
foreach ($v in $featherAll) { if ($v -match '^([^+]+)\+build\.') { $null = $ornitheGames.Add($Matches[1]) } }

function Test-LoaderAvailable {
    param([string]$Mc, [string]$Loader)
    $norm = Normalize-McId $Mc
    switch ($Loader) {
        'fabric'       { return $fabricGames.Contains($norm) }
        'quilt'        { return $quiltGames.Contains($norm) }
        'forge'        { return $forgeGames.Contains($norm) }
        'neoforge'     { return $nfGames.Contains($norm) -or ($nfAll | Where-Object { $_ -like "$norm.*" }).Count -gt 0 }
        'legacyfabric' { return $legacyFabricGames.Contains($norm) }
        'ornithe'      { return $ornitheGames.Contains($norm) }
        default        { return $false }
    }
}

$expandedVersions = @($McVersions | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })
$expandedLoaders = @($Loaders | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })

if ($CheckpointsOnly) {
    $selectedVersions = @(Get-ChildItem (Join-Path $root 'versions') -Directory | ForEach-Object { $_.Name -replace '^mc-', '' })
} elseif ($expandedVersions.Count -gt 0) {
    $selectedVersions = @($expandedVersions | ForEach-Object { if ($_ -eq 'latest') { $latestRelease } else { $_ } })
} else {
    $fromNorm = if ($FromVersion) { if ($FromVersion -eq 'latest') { $latestRelease } else { $FromVersion } } else { '1.0.0' }
    $toNorm = if ($ToVersion) { if ($ToVersion -eq 'latest') { $latestRelease } else { $ToVersion } } else { $latestRelease }
    $selectedVersions = @($allReleases | Where-Object {
        $n = Normalize-McId $_
        ((Compare-SemVerLike -A $n -B $fromNorm) -ge 0) -and ((Compare-SemVerLike -A $n -B $toNorm) -le 0)
    })
}

$selectedVersions = @($selectedVersions | Sort-Object -Property { Get-VersionSortKey (Normalize-McId $_) } -Descending:$NewestFirst)

$matrix = @()
foreach ($rawMc in $selectedVersions) {
    $mc = Normalize-McId $rawMc
    $era = Get-EraFor $mc
    $availableLoaders = @()
    foreach ($ld in $expandedLoaders) {
        if (-not $era.templates.$ld) { continue }
        $exactDir = Join-RelPath -Base $root -Rel "versions/mc-$mc/$ld"
        if ((Test-Path $exactDir) -or (Test-LoaderAvailable -Mc $mc -Loader $ld)) {
            $availableLoaders += $ld
        }
    }
    $matrix += [ordered]@{
        mcVersion = $mc
        era = $era.id
        loaders = $availableLoaders
    }
}

$matrixFile = Join-Path $cacheDir 'discovered-matrix.json'
[System.IO.File]::WriteAllText($matrixFile, (($matrix | ConvertTo-Json -Depth 5) + "`n"), (New-Object System.Text.UTF8Encoding($false)))

$totalPairs = 0
$pendingPairs = 0
$skippedInit = 0
Write-Host "=== DISCOVERED LIVE MATRIX (latest=$latestRelease, releases=$($matrix.Count), existingAssets=$($skipSet.Count)) ==="
foreach ($row in $matrix) {
    $totalPairs += $row.loaders.Count
    $missingLoaders = @()
    foreach ($ld in $row.loaders) {
        $assetName = "pockethome-mc$($row.mcVersion)-$ld.jar"
        if ($skipSet.Contains($assetName)) {
            $skippedInit++
        } else {
            $missingLoaders += $ld
            $pendingPairs++
        }
    }
    $statusNote = if ($missingLoaders.Count -eq 0) { 'all already published' } else { "pending: $($missingLoaders -join ', ')" }
    Write-Host ("{0,-10} | era={1,-18} | loaders={2} | {3}" -f $row.mcVersion, $row.era, ($row.loaders -join ', '), $statusNote)
}
Write-Host "TOTAL_TARGETS=$totalPairs ALREADY_PUBLISHED=$skippedInit PENDING_BUILD=$pendingPairs (saved to $matrixFile)"

if ($ListOnly) { exit 0 }

$distDir = Join-Path $root 'dist'
if ($CollectDist -or $OnBuiltReleaseTag) {
    New-Item -ItemType Directory -Force -Path $distDir | Out-Null
}

$releaseExists = $false
if ($OnBuiltReleaseTag) {
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    & gh release view $OnBuiltReleaseTag 1>$null 2>$null
    $releaseExists = ($LASTEXITCODE -eq 0)
    $global:LASTEXITCODE = 0
    $ErrorActionPreference = $prevEap
}

$reportFile = Join-Path $distDir 'build-report.json'
$reportMap = New-Object 'System.Collections.Generic.Dictionary[string, object]' ([System.StringComparer]::OrdinalIgnoreCase)
$commitSha = ''
try { $commitSha = (git rev-parse --short HEAD 2>$null).Trim() } catch { $commitSha = 'unknown' }

if ($OnBuiltReleaseTag -and $releaseExists) {
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $prevBodyJson = & gh release view $OnBuiltReleaseTag --json body 2>$null
    $dlRc = $LASTEXITCODE
    $ErrorActionPreference = $prevEap
    if ($dlRc -eq 0 -and $prevBodyJson) {
        try {
            $prevBody = [string](($prevBodyJson | ConvertFrom-Json).body)
            foreach ($line in ($prevBody -split "`r?`n")) {
                # Match OK rows: | `mc` | `loader` | `era` | `file` | 12.3s | `2026-...` |
                if ($line -match '^\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*`([^`]+\.jar)`\s*\|\s*([^|]+?)\s*\|\s*`([^`]+)`\s*\|\s*$') {
                    $pmc = $Matches[1]; $pld = $Matches[2]; $pera = $Matches[3]; $pfile = $Matches[4]
                    $psecRaw = $Matches[5].Trim() -replace 's$',''
                    $psec = 0.0
                    [void][double]::TryParse($psecRaw, [System.Globalization.NumberStyles]::Any, [System.Globalization.CultureInfo]::InvariantCulture, [ref]$psec)
                    $pupd = $Matches[6]
                    $reportMap["$pmc|$pld"] = [ordered]@{
                        mc = $pmc; loader = $pld; era = $pera; status = 'UPLOADED'
                        seconds = $psec; error = ''; artifact = $pfile; updatedUtc = $pupd; commitSha = ''
                    }
                }
                # Match FAIL rows: | `mc` | `loader` | `era` | `error` |
                elseif ($line -match '^\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*$') {
                    $pmc = $Matches[1]; $pld = $Matches[2]; $pera = $Matches[3]; $perr = $Matches[4]
                    if (-not $reportMap.ContainsKey("$pmc|$pld")) {
                        $reportMap["$pmc|$pld"] = [ordered]@{
                            mc = $pmc; loader = $pld; era = $pera; status = 'FAIL'
                            seconds = 0; error = $perr; artifact = ''; updatedUtc = ''; commitSha = ''
                        }
                    }
                }
            }
            Write-Host "[report] Parsed $($reportMap.Count) prior entry(ies) from release '$OnBuiltReleaseTag' description."
        } catch {
            Write-Warning "[report] Could not parse prior release body: $($_.Exception.Message)"
        }
    }
    $global:LASTEXITCODE = 0
}

function Extract-ErrorSummary {
    param([string[]]$Lines)
    if (-not $Lines -or $Lines.Count -eq 0) { return 'Build failed (no output captured)' }
    $patterns = @(
        'No Legacy Fabric Yarn mappings[^`]*',
        'Could not (find|resolve|get resource) [^\r\n]+',
        'Received status code \d+[^\r\n]*',
        '\[WARN\]\s+(METHODs|FIELDs)\s+[^\r\n]+',
        'Exception in thread [^\r\n]+',
        'error:\s+[^\r\n]+',
        'GradleException:\s*[^\r\n]+',
        'UnsupportedClassVersionError[^\r\n]*',
        'Build threw exception[^\r\n]+',
        'TIMEOUT after[^\r\n]+'
    )
    foreach ($pat in $patterns) {
        foreach ($l in $Lines) {
            if ($l -match $pat) {
                return ($Matches[0].Trim())
            }
        }
    }
    for ($i = 0; $i -lt ($Lines.Count - 1); $i++) {
        if ($Lines[$i] -match '\* What went wrong:') {
            return ($Lines[$i + 1].Trim())
        }
    }
    $nonEmpty = @($Lines | Where-Object { $_ -and $_.Trim() -and $_ -notmatch '^-{3,}' })
    if ($nonEmpty.Count -gt 0) {
        return ($nonEmpty[[Math]::Max(0, $nonEmpty.Count - 1)].Trim())
    }
    return 'Build failed (see workflow logs)'
}

function Publish-JarToRelease {
    param([string]$Tag, [string]$JarPath)
    if (-not $script:releaseExists) {
        Write-Host "[release] Creating unified release '$Tag'..."
        & gh release create $Tag --title $ReleaseTitle --notes $ReleaseNotes --latest
        if ($LASTEXITCODE -ne 0) {
            throw "gh release create $Tag failed with exit code $LASTEXITCODE"
        }
        $script:releaseExists = $true
    }
    Write-Host "[release] Uploading $(Split-Path -Leaf $JarPath) to existing release '$Tag'..."
    & gh release upload $Tag $JarPath --clobber
    if ($LASTEXITCODE -ne 0) {
        throw "gh release upload failed for $JarPath with exit code $LASTEXITCODE"
    }
}

$overallWatch = [System.Diagnostics.Stopwatch]::StartNew()
$okCount = 0
$failCount = 0
$skipCount = 0
$deferredCount = 0
$latestFailed = $false
$results = @()
$budgetHit = $false

foreach ($row in $matrix) {
    $mc = $row.mcVersion
    $era = Get-EraFor $mc
    foreach ($ld in $row.loaders) {
        $assetName = "pockethome-mc$mc-$ld.jar"
        $reportKey = "$mc|$ld"
        if ($skipSet.Contains($assetName)) {
            $skipCount++
            if (-not $reportMap.ContainsKey($reportKey)) {
                $reportMap[$reportKey] = [ordered]@{
                    mc = $mc
                    loader = $ld
                    era = $era.id
                    status = 'UPLOADED'
                    seconds = 0
                    error = ''
                    artifact = $assetName
                    updatedUtc = 'pre-existing'
                    commitSha = ''
                }
            }
            continue
        }
        if (($MaxBuilds -gt 0 -and ($okCount + $failCount) -ge $MaxBuilds) -or ($MaxMinutes -gt 0 -and $overallWatch.Elapsed.TotalMinutes -ge $MaxMinutes)) {
            $deferredCount++
            if (-not $budgetHit) {
                $budgetHit = $true
                Write-Host "[build-all] Run budget reached (builds=$($okCount + $failCount), elapsed=$([Math]::Round($overallWatch.Elapsed.TotalMinutes, 1))m). Remaining targets deferred to next run."
            }
            continue
        }

        Write-Host "`n>>> BUILDING $mc / $ld (era=$($era.id)) ..."
        $sw = [System.Diagnostics.Stopwatch]::StartNew()
        $rc = 1
        $capturedLines = New-Object System.Collections.Generic.List[string]
        $errSummary = ''
        try {
            $buildParams = @{
                McVersion = $mc
                Loader    = $ld
            }
            if ($Offline) { $buildParams.Offline = $true }
            $buildScript = Join-Path (Join-Path $root 'scripts') 'build-for-version.ps1'
            $prevEap = $ErrorActionPreference
            $ErrorActionPreference = 'Continue'
            & $buildScript @buildParams 2>&1 | ForEach-Object {
                $lineStr = [string]$_
                Write-Host $lineStr
                if ($capturedLines.Count -ge 250) { $capturedLines.RemoveAt(0) }
                $capturedLines.Add($lineStr)
            }
            $rc = if ($null -eq $LASTEXITCODE) { 0 } else { $LASTEXITCODE }
            $ErrorActionPreference = $prevEap
        } catch {
            $msg = "Build threw exception for $mc / $ld : $($_.Exception.Message)"
            Write-Warning $msg
            $capturedLines.Add($msg)
            $errSummary = $msg
            $rc = 1
        }
        $sw.Stop()

        $status = 'FAIL'
        if ($rc -eq 0) {
            $exactRel = "versions/mc-$mc/$ld"
            $exactDir = Join-RelPath -Base $root -Rel $exactRel
            $adapterDir = if (Test-Path $exactDir) { $exactDir } else { Join-RelPath -Base $root -Rel ([string]$era.templates.$ld) }
            $libsDir = Join-RelPath -Base $adapterDir -Rel 'build/libs'
            $jar = Get-ChildItem -File $libsDir -Filter "pockethome-mc$mc-$ld-*.jar" -ErrorAction SilentlyContinue |
                Where-Object { $_.Name -notmatch 'sources|dev|all|intruder|verify' } |
                Sort-Object LastWriteTime -Descending | Select-Object -First 1
            if ($jar) {
                $destJar = Join-Path $distDir $assetName
                Copy-Item -Force $jar.FullName $destJar
                if ($OnBuiltReleaseTag) {
                    try {
                        Publish-JarToRelease -Tag $OnBuiltReleaseTag -JarPath $destJar
                        $status = 'UPLOADED'
                        $okCount++
                        $null = $skipSet.Add($assetName)
                    } catch {
                        $errSummary = "Upload failed for $assetName : $($_.Exception.Message)"
                        Write-Warning $errSummary
                        $failCount++
                    }
                } else {
                    $status = 'PASS'
                    $okCount++
                }
            } else {
                $errSummary = "No built JAR matched pockethome-mc$mc-$ld-*.jar in $libsDir"
                Write-Warning $errSummary
                $failCount++
            }
        } else {
            if (-not $errSummary) { $errSummary = Extract-ErrorSummary -Lines $capturedLines.ToArray() }
            $failCount++
            if ($env:GITHUB_ACTIONS -eq 'true') {
                Write-Host "::warning::PocketHome build failed for $mc / $ld (era=$($era.id)) : $errSummary"
            }
            if ($mc -eq $latestRelease) {
                $latestFailed = $true
            }
        }
        $nowStr = (Get-Date).ToUniversalTime().ToString('yyyy-MM-dd HH:mm:ss') + 'Z'
        $entryObj = [ordered]@{
            mc = $mc
            loader = $ld
            era = $era.id
            status = $status
            seconds = [Math]::Round($sw.Elapsed.TotalSeconds, 1)
            error = if ($status -eq 'FAIL') { $errSummary } else { '' }
            artifact = if ($status -in @('UPLOADED', 'PASS')) { $assetName } else { '' }
            updatedUtc = $nowStr
            commitSha = $commitSha
        }
        $reportMap[$reportKey] = $entryObj
        $results += $entryObj
    }
}

Write-Host "`n=== BUILD-ALL SUMMARY ==="
foreach ($r in $results) {
    Write-Host ("{0,-10} {1,-13} era={2,-18} {3,-8} ({4}s)" -f $r.mc, $r.loader, $r.era, $r.status, $r.seconds)
}
Write-Host "SKIPPED=$skipCount BUILT_OR_UPLOADED=$okCount FAILED=$failCount DEFERRED=$deferredCount TOTAL_TARGETS=$totalPairs"

if ($CollectDist -or $OnBuiltReleaseTag) {
    $allReportEntries = @($reportMap.Values)
    [System.IO.File]::WriteAllText($reportFile, (($allReportEntries | ConvertTo-Json -Depth 5) + "`n"), (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "[report] Saved $($allReportEntries.Count) entry(ies) to $reportFile"
    if ($OnBuiltReleaseTag -and $releaseExists) {
        $reportScript = Join-Path $PSScriptRoot 'update-release-report.ps1'
        & $reportScript -Tag $OnBuiltReleaseTag -Title $ReleaseTitle -ReportJsonPath $reportFile -CommitSha $commitSha -MinMc '1.0.0' -MaxMc $latestRelease -DeferredCount $deferredCount
    }
}

if ($SummaryFile) {
    $lines = @(
        "## PocketHome Daily Release Check",
        "",
        "- **Latest Mojang release:** ``$latestRelease``",
        "- **Total discovered targets:** $totalPairs",
        "- **Already published (skipped):** $skipCount",
        "- **Newly compiled/uploaded:** $okCount",
        "- **Failed:** $failCount",
        "- **Deferred (budget):** $deferredCount",
        ""
    )
    if ($results.Count -gt 0) {
        $lines += "| Minecraft | Loader | Era | Status | Duration | Error |"
        $lines += "|---|---|---|---|---|---|"
        foreach ($r in $results) {
            $errCell = if ($r.error) { "``" + (($r.error -replace '[\r\n]+',' ' -replace '\|','\|' -replace '`','''').Trim()) + "``" } else { '' }
            $lines += "| ``$($r.mc)`` | ``$($r.loader)`` | ``$($r.era)`` | $($r.status) | $($r.seconds)s | $errCell |"
        }
    } else {
        $lines += "All discovered targets are already present in the release."
    }
    Add-Content -Path $SummaryFile -Value ($lines -join "`n") -Encoding UTF8
}

if ($FailOnError -and $failCount -gt 0) { exit 1 }
if ($FailOnLatestFailure -and $latestFailed) { exit 1 }
exit 0

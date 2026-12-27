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
    [string]$PriorReportFile = '',
    [string]$BaseCommitSha = '',
    [switch]$ForceRebuild,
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

function Select-LatestMatch {
    param([string[]]$Versions, [string]$Pattern, [switch]$AllowPreRelease)
    $filtered = @($Versions | Where-Object { $_ -match $Pattern })
    if (-not $AllowPreRelease) {
        $stable = @($filtered | Where-Object { $_ -notmatch '(alpha|beta|rc|snapshot|pre|build\.\d+-rc)' })
        if ($stable.Count -gt 0) { $filtered = $stable }
    }
    if ($filtered.Count -eq 0) { return $null }
    $best = $filtered[0]
    for ($i = 1; $i -lt $filtered.Count; $i++) {
        if ((Compare-SemVerLike -A $filtered[$i] -B $best) -gt 0) {
            $best = $filtered[$i]
        }
    }
    return $best
}

function Get-UpstreamLoaderVersion {
    param([string]$Mc, [string]$Loader)
    $norm = Normalize-McId $Mc
    switch ($Loader) {
        'forge' {
            return Select-LatestMatch -Versions $forgeAll -Pattern ("^" + [regex]::Escape($norm) + '-')
        }
        'neoforge' {
            $prefix = if ($norm -match '^1\.(\d+)\.(\d+)$') { "$($Matches[1])\.$($Matches[2])\." }
                      elseif ($norm -match '^1\.(\d+)$') { "$($Matches[1])\.0\." }
                      elseif ($norm -match '^(\d+)\.(\d+)$' -and [int]$Matches[1] -ge 26) { "$($Matches[1])\.$($Matches[2])\.0\." }
                      else { [regex]::Escape($norm) + '\.' }
            $ver = Select-LatestMatch -Versions $nfAll -Pattern "^$prefix" -AllowPreRelease
            if (-not $ver -and $norm -match '^(\d+)\.(\d+)$') {
                $ver = Select-LatestMatch -Versions $nfAll -Pattern ("^" + [regex]::Escape($norm) + '\.') -AllowPreRelease
            }
            if (-not $ver) {
                $ver = Select-LatestMatch -Versions $nfLegacyAll -Pattern ("^" + [regex]::Escape($norm) + '-')
            }
            return $ver
        }
        'ornithe' {
            $full = Select-LatestMatch -Versions $featherAll -Pattern ("^" + [regex]::Escape($norm) + '\+build\.\d+$') -AllowPreRelease
            if ($full -match 'build\.(\d+)$') { return $Matches[1] }
            return $full
        }
        default {
            return $null
        }
    }
}

$script:rootNorm = ([System.IO.Path]::GetFullPath($root)).TrimEnd('\', '/')
$script:textExts = New-Object System.Collections.Generic.HashSet[string]([System.StringComparer]::OrdinalIgnoreCase)
foreach ($ext in @('.java', '.gradle', '.json', '.mcmeta', '.toml', '.ps1', '.yml', '.yaml', '.properties', '.txt', '.lang', '.cfg')) {
    $null = $script:textExts.Add($ext)
}
$script:fileHashCache = @{}
$script:dirFilesCache = @{}
$script:targetDepsCache = @{}
$script:targetHashCache = @{}
$script:sha256 = [System.Security.Cryptography.SHA256]::Create()

function Get-RepoRelPath {
    param([string]$FullPath)
    $norm = [System.IO.Path]::GetFullPath($FullPath)
    if ($norm.StartsWith($script:rootNorm, [System.StringComparison]::OrdinalIgnoreCase)) {
        return ($norm.Substring($script:rootNorm.Length).TrimStart('\', '/') -replace '\\', '/')
    }
    return ($norm -replace '\\', '/')
}

function Get-NormalizedFileHash {
    param([string]$FullPath)
    $key = [System.IO.Path]::GetFullPath($FullPath)
    if ($script:fileHashCache.ContainsKey($key)) { return $script:fileHashCache[$key] }
    $ext = [System.IO.Path]::GetExtension($key)
    if ($script:textExts.Contains($ext)) {
        $txt = [System.IO.File]::ReadAllText($key, [System.Text.Encoding]::UTF8) -replace "`r`n", "`n" -replace "`r", "`n"
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($txt)
    } else {
        $bytes = [System.IO.File]::ReadAllBytes($key)
    }
    $hash = [System.BitConverter]::ToString($script:sha256.ComputeHash($bytes)).Replace('-', '').ToLowerInvariant()
    $script:fileHashCache[$key] = $hash
    return $hash
}

function Get-DirFilesCached {
    param([string]$DirPath)
    $key = [System.IO.Path]::GetFullPath($DirPath)
    if ($script:dirFilesCache.ContainsKey($key)) { return $script:dirFilesCache[$key] }
    if (-not (Test-Path $key -PathType Container)) {
        $script:dirFilesCache[$key] = @()
        return @()
    }
    $files = @(Get-ChildItem -Path $key -Recurse -File -ErrorAction SilentlyContinue |
        Where-Object {
            $rel = Get-RepoRelPath $_.FullName
            $rel -notmatch '(^|/)(build|\.gradle|\.resolved-versions|dist)(/|$)'
        } |
        ForEach-Object { $_.FullName } |
        Sort-Object)
    $script:dirFilesCache[$key] = $files
    return $files
}

function Get-TargetInputPaths {
    param([string]$Mc, [string]$Loader, $Era)
    $exactRel = "versions/mc-$Mc/$Loader"
    $exactDir = Join-RelPath -Base $root -Rel $exactRel
    $adapterDir = if (Test-Path $exactDir) { $exactDir } else { Join-RelPath -Base $root -Rel ([string]$Era.templates.$Loader) }
    $cacheKey = "$($Era.id)|$Loader|$(Get-RepoRelPath $adapterDir)"
    if ($script:targetDepsCache.ContainsKey($cacheKey)) { return $script:targetDepsCache[$cacheKey] }

    $dirSet = New-Object System.Collections.Generic.HashSet[string]([System.StringComparer]::OrdinalIgnoreCase)
    $fileSet = New-Object System.Collections.Generic.HashSet[string]([System.StringComparer]::OrdinalIgnoreCase)
    foreach ($gd in @('core', 'assets-shared')) {
        $p = Join-RelPath -Base $root -Rel $gd
        if (Test-Path $p -PathType Container) { $null = $dirSet.Add([System.IO.Path]::GetFullPath($p)) }
    }
    foreach ($gf in @('gradle/dynamic-versions.gradle', 'scripts/build-for-version.ps1')) {
        $p = Join-RelPath -Base $root -Rel $gf
        if (Test-Path $p -PathType Leaf) { $null = $fileSet.Add([System.IO.Path]::GetFullPath($p)) }
    }
    $null = $dirSet.Add([System.IO.Path]::GetFullPath($adapterDir))

    $gradlePath = Join-Path $adapterDir 'build.gradle'
    if (Test-Path $gradlePath -PathType Leaf) {
        $gradleTxt = [System.IO.File]::ReadAllText($gradlePath, [System.Text.Encoding]::UTF8)
        $matches = [regex]::Matches($gradleTxt, '[''"]((?:\.\./)+[^''"]+)[''"]')
        foreach ($m in $matches) {
            $rawRel = $m.Groups[1].Value
            try {
                $candidate = [System.IO.Path]::GetFullPath((Join-Path $adapterDir $rawRel))
                $repoRel = Get-RepoRelPath $candidate
                if ($repoRel -match '^(versions|shared-mc)/') {
                    if (Test-Path $candidate -PathType Container) {
                        $null = $dirSet.Add($candidate)
                    } elseif (Test-Path $candidate -PathType Leaf) {
                        $null = $fileSet.Add($candidate)
                    }
                }
            } catch {}
        }
    }

    $result = [ordered]@{
        Dirs = @($dirSet | ForEach-Object { Get-RepoRelPath $_ } | Sort-Object -Unique)
        Files = @($fileSet | ForEach-Object { Get-RepoRelPath $_ } | Sort-Object -Unique)
        FullDirs = @($dirSet | Sort-Object -Unique)
        FullFiles = @($fileSet | Sort-Object -Unique)
    }
    $script:targetDepsCache[$cacheKey] = $result
    return $result
}

function Get-TargetSourceHash {
    param([string]$Mc, [string]$Loader, $Era)
    $deps = Get-TargetInputPaths -Mc $Mc -Loader $Loader -Era $Era
    $eraJson = ($Era | ConvertTo-Json -Depth 10 -Compress)
    $cacheKey = "$($Era.id)|$Loader|" + ($deps.Dirs -join ';') + '|' + ($deps.Files -join ';')
    if ($script:targetHashCache.ContainsKey($cacheKey)) { return $script:targetHashCache[$cacheKey] }

    $sb = New-Object System.Text.StringBuilder
    [void]$sb.Append("era:").Append($eraJson).Append("`n")
    $allFiles = New-Object System.Collections.Generic.HashSet[string]([System.StringComparer]::OrdinalIgnoreCase)
    foreach ($f in $deps.FullFiles) { $null = $allFiles.Add($f) }
    foreach ($d in $deps.FullDirs) {
        foreach ($f in (Get-DirFilesCached -DirPath $d)) { $null = $allFiles.Add($f) }
    }
    foreach ($f in ($allFiles | Sort-Object { Get-RepoRelPath $_ })) {
        $rel = Get-RepoRelPath $f
        [void]$sb.Append($rel).Append(':').Append((Get-NormalizedFileHash -FullPath $f)).Append("`n")
    }
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($sb.ToString())
    $hex = [System.BitConverter]::ToString($script:sha256.ComputeHash($bytes)).Replace('-', '').ToLowerInvariant().Substring(0, 16)
    $script:targetHashCache[$cacheKey] = $hex
    return $hex
}

function Get-RebuildReason {
    param([string]$Mc, [string]$Loader, $Era, [string]$AssetName, [string]$SourceHash, [string]$LoaderVersion)
    if ($ForceRebuild) { return 'force_rebuild' }
    if (-not $skipSet.Contains($AssetName)) { return 'missing_asset' }

    $reportKey = "$Mc|$Loader"
    $prior = if ($reportMap.ContainsKey($reportKey)) { $reportMap[$reportKey] } else { $null }
    if ($prior -and $prior.status -eq 'FAIL') { return 'prior_failed' }

    if ($prior -and $prior.sourceHash) {
        if ([string]$prior.sourceHash -ne $SourceHash) { return 'source_changed' }
        if ($LoaderVersion -and $prior.loaderVersion -and ([string]$prior.loaderVersion -ne $LoaderVersion)) {
            return "loader_updated:$($prior.loaderVersion)->$LoaderVersion"
        }
        return ''
    }

    if ($script:gitChangedFiles.Count -gt 0) {
        if ($script:gitChangedFiles.Contains('eras/eras.json')) { return 'git_diff:eras/eras.json' }
        $deps = Get-TargetInputPaths -Mc $Mc -Loader $Loader -Era $Era
        foreach ($changed in $script:gitChangedFiles) {
            foreach ($f in $deps.Files) {
                if ($changed -ieq $f) { return "git_diff:$changed" }
            }
            foreach ($d in $deps.Dirs) {
                $prefix = $d.TrimEnd('/') + '/'
                if ($changed.StartsWith($prefix, [System.StringComparison]::OrdinalIgnoreCase) -or $changed -ieq $d) {
                    return "git_diff:$changed"
                }
            }
        }
    }
    return ''
}

function Load-PriorReportState {
    param([string]$Tag)
    if ($PriorReportFile -and (Test-Path $PriorReportFile)) {
        try {
            $parsed = Get-Content $PriorReportFile -Raw | ConvertFrom-Json
            $arr = if ($parsed -is [array]) { $parsed } elseif ($null -ne $parsed) { @($parsed) } else { @() }
            foreach ($e in $arr) {
                if (-not $e.mc -or -not $e.loader) { continue }
                $k = "$($e.mc)|$($e.loader)"
                $reportMap[$k] = [ordered]@{
                    mc = [string]$e.mc
                    loader = [string]$e.loader
                    era = [string]$e.era
                    status = [string]$e.status
                    seconds = if ($null -ne $e.seconds) { [double]$e.seconds } else { 0.0 }
                    error = [string]$e.error
                    artifact = [string]$e.artifact
                    updatedUtc = [string]$e.updatedUtc
                    commitSha = [string]$e.commitSha
                    sourceHash = if ($e.PSObject.Properties['sourceHash']) { [string]$e.sourceHash } else { '' }
                    loaderVersion = if ($e.PSObject.Properties['loaderVersion']) { [string]$e.loaderVersion } else { '' }
                }
            }
            Write-Host "[report] Loaded $($reportMap.Count) prior entry(ies) from $PriorReportFile."
        } catch {
            Write-Warning "[report] Could not parse prior report file $PriorReportFile : $($_.Exception.Message)"
        }
    }

    if ($Tag -and $script:releaseExists -and $reportMap.Count -eq 0) {
        $prevEap = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        $prevBodyJson = & gh release view $Tag --json body 2>$null
        $dlRc = $LASTEXITCODE
        $ErrorActionPreference = $prevEap
        if ($dlRc -eq 0 -and $prevBodyJson) {
            try {
                $prevBody = [string](($prevBodyJson | ConvertFrom-Json).body)
                if (-not $script:effectiveBaseCommit -and $prevBody -match '\|\s*\*\*Commit\*\*\s*\|\s*`([0-9a-fA-F]{7,40})`\s*\|') {
                    $script:effectiveBaseCommit = $Matches[1]
                }
                foreach ($line in ($prevBody -split "`r?`n")) {
                    if ($line -match '^\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*`([^`]+\.jar)`\s*\|\s*([^|]+?)\s*\|\s*`([^`]+)`\s*\|\s*$') {
                        $pmc = $Matches[1]; $pld = $Matches[2]; $pera = $Matches[3]; $pfile = $Matches[4]
                        $psecRaw = $Matches[5].Trim() -replace 's$',''
                        $psec = 0.0
                        [void][double]::TryParse($psecRaw, [System.Globalization.NumberStyles]::Any, [System.Globalization.CultureInfo]::InvariantCulture, [ref]$psec)
                        $pupd = $Matches[6]
                        $reportMap["$pmc|$pld"] = [ordered]@{
                            mc = $pmc; loader = $pld; era = $pera; status = 'UPLOADED'
                            seconds = $psec; error = ''; artifact = $pfile; updatedUtc = $pupd
                            commitSha = $script:effectiveBaseCommit; sourceHash = ''; loaderVersion = ''
                        }
                    }
                    elseif ($line -match '^\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*`([^`]+)`\s*\|\s*$') {
                        $pmc = $Matches[1]; $pld = $Matches[2]; $pera = $Matches[3]; $perr = $Matches[4]
                        if (-not $reportMap.ContainsKey("$pmc|$pld")) {
                            $reportMap["$pmc|$pld"] = [ordered]@{
                                mc = $pmc; loader = $pld; era = $pera; status = 'FAIL'
                                seconds = 0; error = $perr; artifact = ''; updatedUtc = ''
                                commitSha = ''; sourceHash = ''; loaderVersion = ''
                            }
                        }
                    }
                }
                Write-Host "[report] Parsed $($reportMap.Count) prior entry(ies) from release '$Tag' description (baseCommit='$($script:effectiveBaseCommit)')."
            } catch {
                Write-Warning "[report] Could not parse prior release body: $($_.Exception.Message)"
            }
        }
        $global:LASTEXITCODE = 0
    }

    if ($script:effectiveBaseCommit) {
        $prevEap = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        $diffOut = & git -C $root diff --name-only "$($script:effectiveBaseCommit)..HEAD" 2>$null
        $diffRc = $LASTEXITCODE
        $ErrorActionPreference = $prevEap
        $global:LASTEXITCODE = 0
        if ($diffRc -eq 0 -and $diffOut) {
            foreach ($line in $diffOut) {
                $norm = ($line.Trim() -replace '\\', '/')
                if ($norm) { $null = $script:gitChangedFiles.Add($norm) }
            }
            Write-Host "[report] Loaded $($script:gitChangedFiles.Count) changed path(s) from git diff $($script:effectiveBaseCommit)..HEAD."
        } else {
            Write-Warning "[report] Could not compute git diff from '$($script:effectiveBaseCommit)..HEAD' (rc=$diffRc)."
        }
    }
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

$reportMap = New-Object 'System.Collections.Generic.Dictionary[string, object]' ([System.StringComparer]::OrdinalIgnoreCase)
$script:effectiveBaseCommit = $BaseCommitSha.Trim()
$script:gitChangedFiles = New-Object System.Collections.Generic.HashSet[string]([System.StringComparer]::OrdinalIgnoreCase)
$script:releaseExists = $false
if ($OnBuiltReleaseTag) {
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    & gh release view $OnBuiltReleaseTag 1>$null 2>$null
    $script:releaseExists = ($LASTEXITCODE -eq 0)
    $global:LASTEXITCODE = 0
    $ErrorActionPreference = $prevEap
}
Load-PriorReportState -Tag $OnBuiltReleaseTag

$totalPairs = 0
$pendingPairs = 0
$skippedInit = 0
Write-Host "=== DISCOVERED LIVE MATRIX (latest=$latestRelease, releases=$($matrix.Count), existingAssets=$($skipSet.Count), priorReport=$($reportMap.Count)) ==="
foreach ($row in $matrix) {
    $era = Get-EraFor $row.mcVersion
    $totalPairs += $row.loaders.Count
    $pendingLoaders = @()
    $rowReasons = @{}
    $rowHashes = @{}
    $rowLoaderVers = @{}
    foreach ($ld in $row.loaders) {
        $assetName = "pockethome-mc$($row.mcVersion)-$ld.jar"
        $sHash = Get-TargetSourceHash -Mc $row.mcVersion -Loader $ld -Era $era
        $lVer = Get-UpstreamLoaderVersion -Mc $row.mcVersion -Loader $ld
        $reason = Get-RebuildReason -Mc $row.mcVersion -Loader $ld -Era $era -AssetName $assetName -SourceHash $sHash -LoaderVersion ([string]$lVer)
        $rowHashes[$ld] = $sHash
        $rowLoaderVers[$ld] = if ($lVer) { [string]$lVer } else { '' }
        $rowReasons[$ld] = $reason
        if ($reason) {
            $pendingLoaders += "$ld($reason)"
            $pendingPairs++
        } else {
            $skippedInit++
        }
    }
    $row.sourceHashes = $rowHashes
    $row.loaderVersions = $rowLoaderVers
    $row.reasons = $rowReasons
    $statusNote = if ($pendingLoaders.Count -eq 0) { 'up to date' } else { "pending: $($pendingLoaders -join ', ')" }
    Write-Host ("{0,-10} | era={1,-18} | loaders={2} | {3}" -f $row.mcVersion, $row.era, ($row.loaders -join ', '), $statusNote)
}
Write-Host "TOTAL_TARGETS=$totalPairs UP_TO_DATE=$skippedInit PENDING_BUILD=$pendingPairs (saved to $matrixFile)"

if ($ListOnly) { exit 0 }

$distDir = Join-Path $root 'dist'
if ($CollectDist -or $OnBuiltReleaseTag) {
    New-Item -ItemType Directory -Force -Path $distDir | Out-Null
}

$reportFile = Join-Path $distDir 'build-report.json'
$commitSha = ''
try { $commitSha = (git rev-parse --short HEAD 2>$null).Trim() } catch { $commitSha = 'unknown' }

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
        $sHash = [string]$row.sourceHashes[$ld]
        $lVer = [string]$row.loaderVersions[$ld]
        $rebuildReason = [string]$row.reasons[$ld]
        if (-not $rebuildReason) {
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
                    sourceHash = $sHash
                    loaderVersion = $lVer
                }
            } else {
                $existingEntry = $reportMap[$reportKey]
                if (-not $existingEntry.sourceHash) { $existingEntry.sourceHash = $sHash }
                if (-not $existingEntry.loaderVersion -and $lVer) { $existingEntry.loaderVersion = $lVer }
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

        Write-Host "`n>>> BUILDING $mc / $ld (era=$($era.id), reason=$rebuildReason) ..."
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
            sourceHash = if ($status -in @('UPLOADED', 'PASS')) { $sHash } else { '' }
            loaderVersion = if ($status -in @('UPLOADED', 'PASS')) { $lVer } else { '' }
            reason = $rebuildReason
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
        & $reportScript -Tag $OnBuiltReleaseTag -Title $ReleaseTitle -ReportJsonPath $reportFile -CommitSha $commitSha -MinMc '1.0.0' -MaxMc $latestRelease -DeferredCount $deferredCount -UploadReportAsset
    }
}

if ($SummaryFile) {
    $lines = @(
        "## PocketHome Daily Release Check",
        "",
        "- **Latest Mojang release:** ``$latestRelease``",
        "- **Total discovered targets:** $totalPairs",
        "- **Up to date (skipped):** $skipCount",
        "- **Newly compiled/uploaded:** $okCount",
        "- **Failed:** $failCount",
        "- **Deferred (budget):** $deferredCount",
        ""
    )
    if ($results.Count -gt 0) {
        $lines += "| Minecraft | Loader | Era | Reason | Status | Duration | Error |"
        $lines += "|---|---|---|---|---|---|---|"
        foreach ($r in $results) {
            $errCell = if ($r.error) { "``" + (($r.error -replace '[\r\n]+',' ' -replace '\|','\|' -replace '`','''').Trim()) + "``" } else { '' }
            $lines += "| ``$($r.mc)`` | ``$($r.loader)`` | ``$($r.era)`` | ``$($r.reason)`` | $($r.status) | $($r.seconds)s | $errCell |"
        }
    } else {
        $lines += "All discovered targets are up to date."
    }
    Add-Content -Path $SummaryFile -Value ($lines -join "`n") -Encoding UTF8
}

if ($FailOnError -and $failCount -gt 0) { exit 1 }
if ($FailOnLatestFailure -and $latestFailed) { exit 1 }
exit 0

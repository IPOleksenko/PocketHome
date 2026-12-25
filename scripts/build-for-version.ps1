param(
    [string]$McVersion = 'latest',
    [Parameter(Mandatory = $true)]
    [ValidateSet('fabric', 'neoforge', 'quilt', 'forge', 'legacyfabric', 'ornithe', 'rift')]
    [string]$Loader,
    [string]$AdapterDir = '',
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$cacheDir = Join-Path $root '.resolved-versions'
New-Item -ItemType Directory -Force -Path $cacheDir | Out-Null

function Get-MavenVersions {
    param([string]$Url)
    $xml = (Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 20).Content
    return @(([regex]::Matches($xml, '<version>([^<]+)</version>')) | ForEach-Object { $_.Groups[1].Value })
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

function Resolve-EraForVersion {
    param([string]$Mc, [string]$TargetLoader)
    $erasPath = Join-Path (Join-Path $root 'eras') 'eras.json'
    $eras = (Get-Content $erasPath -Raw | ConvertFrom-Json).eras
    foreach ($era in $eras) {
        $geMin = (Compare-SemVerLike -A $Mc -B $era.minVersion) -ge 0
        $leMax = ($era.maxVersion -eq 'latest') -or ((Compare-SemVerLike -A $Mc -B $era.maxVersion) -le 0)
        if ($geMin -and $leMax) {
            return $era
        }
    }
    return $eras[$eras.Count - 1]
}

function Resolve-FirstExistingPath {
    param([string[]]$Candidates)
    foreach ($c in $Candidates) {
        if ($c -and (Test-Path $c)) {
            return $c
        }
    }
    return ''
}

function Resolve-GradleExe {
    param([string]$DesiredVersion)
    if ($DesiredVersion -eq '8.10') {
        $found = Resolve-FirstExistingPath @(
            $env:GRADLE_810,
            'C:\Users\IPOleksenko\.gradle\wrapper\dists\gradle-8.10-bin\deqhafrv1ntovfmgh0nh3npr9\gradle-8.10\bin\gradle.bat'
        )
        if ($found) { return $found }
    } elseif ($DesiredVersion -eq '9.9.3') {
        $found = Resolve-FirstExistingPath @(
            $env:GRADLE_993,
            'C:\Users\IPOleksenko\.gradle\wrapper\dists\gradle-9.9.3-bin\190gi9k6l4f1fob4sut7oct5\gradle-9.9.3\bin\gradle.bat'
        )
        if ($found) { return $found }
    } else {
        $found = Resolve-FirstExistingPath @(
            $env:GRADLE_941,
            'C:\Users\IPOleksenko\.gradle\wrapper\dists\gradle-9.4.1-bin\arn2x92ynaizyzdaamcbpbhtj\gradle-9.4.1\bin\gradle.bat'
        )
        if ($found) { return $found }
    }
    $cmd = Get-Command gradle -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "Gradle $DesiredVersion not found. Set GRADLE_810 / GRADLE_941 / GRADLE_993 or add gradle to PATH."
}

function Resolve-JavaHome {
    param([int]$Major)
    if ($Major -ge 25) {
        $found = Resolve-FirstExistingPath @(
            $env:JAVA_HOME_25_X64,
            $env:JAVA_HOME_25,
            'D:\Java\jdk-25.0.4',
            $env:JAVA_HOME
        )
        if ($found) { return $found }
    } else {
        $found = Resolve-FirstExistingPath @(
            $env:JAVA_HOME_21_X64,
            $env:JAVA_HOME_21,
            'D:\Java\jdk-21.0.12.1',
            $env:JAVA_HOME
        )
        if ($found) { return $found }
    }
    return ''
}

function Join-RelPath {
    param([string]$Base, [string]$Rel)
    $result = $Base
    foreach ($seg in ($Rel -split '[\\/]' | Where-Object { $_ })) {
        $result = Join-Path $result $seg
    }
    return $result
}

function Resolve-DynamicVersions {
    param([string]$Mc, [string]$TargetLoader)

    if ($Mc -eq 'latest') {
        $manifest = Invoke-RestMethod -Uri 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json' -TimeoutSec 20
        $Mc = $manifest.latest.release
        Write-Host "[resolve] Latest Mojang release resolved dynamically: $Mc"
    }

    $resolved = [ordered]@{
        mcVersion = $Mc
        loader = $TargetLoader
        resolvedAtUtc = (Get-Date).ToUniversalTime().ToString('o')
    }

    switch ($TargetLoader) {
        'fabric' {
            $loaders = Invoke-RestMethod -Uri "https://meta.fabricmc.net/v2/versions/loader/$Mc" -TimeoutSec 20
            $bestLoader = ($loaders | Where-Object { $_.loader.stable } | Select-Object -First 1)
            if (-not $bestLoader) { $bestLoader = ($loaders | Select-Object -First 1) }
            $resolved.loaderVersion = $bestLoader.loader.version

            $fapiAll = Get-MavenVersions 'https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml'
            $fapi = Select-LatestMatch -Versions $fapiAll -Pattern ("\+" + [regex]::Escape($Mc) + '$')
            if (-not $fapi -and $Mc -match '^(\d+\.\d+)\.(\d+)$') {
                $minorBase = $Matches[1]
                $fapi = Select-LatestMatch -Versions $fapiAll -Pattern ("\+" + [regex]::Escape($minorBase) + '$')
            }
            $resolved.apiVersion = $fapi

            $loomAll = Get-MavenVersions 'https://maven.fabricmc.net/net/fabricmc/fabric-loom/net.fabricmc.fabric-loom.gradle.plugin/maven-metadata.xml'
            $resolved.loomVersion = Select-LatestMatch -Versions $loomAll -Pattern '^\d+\.\d+\.\d+$'

            $encMc = [uri]::EscapeDataString('["' + $Mc + '"]')
            $encLd = [uri]::EscapeDataString('["fabric"]')
            try {
                $ccList = Invoke-RestMethod -Uri "https://api.modrinth.com/v2/project/cloth-config/version?loaders=$encLd&game_versions=$encMc" -TimeoutSec 20
                if ($ccList -and $ccList.Count -gt 0) {
                    $resolved.clothVersion = ($ccList[0].version_number -replace '\+fabric$', '' -replace '\+neoforge$', '')
                }
            } catch {}
            try {
                $mmList = Invoke-RestMethod -Uri "https://api.modrinth.com/v2/project/modmenu/version?loaders=$encLd&game_versions=$encMc" -TimeoutSec 20
                if ($mmList -and $mmList.Count -gt 0) {
                    $resolved.modMenuVersion = [string]$mmList[0].version_number
                }
            } catch {}
        }
        'quilt' {
            $loaders = Invoke-RestMethod -Uri "https://meta.quiltmc.org/v3/versions/loader/$Mc" -TimeoutSec 20
            $bestLoader = ($loaders | Where-Object { $_.loader.version -notmatch '(beta|alpha|rc)' } | Select-Object -First 1)
            if (-not $bestLoader) { $bestLoader = ($loaders | Select-Object -First 1) }
            $resolved.loaderVersion = $bestLoader.loader.version

            $fapiAll = Get-MavenVersions 'https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml'
            $fapi = Select-LatestMatch -Versions $fapiAll -Pattern ("\+" + [regex]::Escape($Mc) + '$')
            if (-not $fapi -and $Mc -match '^(\d+\.\d+)\.(\d+)$') {
                $fapi = Select-LatestMatch -Versions $fapiAll -Pattern ("\+" + [regex]::Escape($Matches[1]) + '$')
            }
            $resolved.apiVersion = $fapi
        }
        'neoforge' {
            $nfAll = Get-MavenVersions 'https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml'
            $prefix = if ($Mc -match '^1\.(\d+)\.(\d+)$') { "$($Matches[1])\.$($Matches[2])\." } elseif ($Mc -match '^1\.(\d+)$') { "$($Matches[1])\.0\." } elseif ($Mc -match '^(\d+)\.(\d+)$' -and [int]$Matches[1] -ge 26) { "$($Matches[1])\.$($Matches[2])\.0\." } else { [regex]::Escape($Mc) + '\.' }
            $ver = Select-LatestMatch -Versions $nfAll -Pattern "^$prefix" -AllowPreRelease
            if (-not $ver -and $Mc -match '^(\d+)\.(\d+)$') {
                $ver = Select-LatestMatch -Versions $nfAll -Pattern ("^" + [regex]::Escape($Mc) + '\.') -AllowPreRelease
            }
            if (-not $ver) {
                $legacyNfAll = Get-MavenVersions 'https://maven.neoforged.net/releases/net/neoforged/forge/maven-metadata.xml'
                $ver = Select-LatestMatch -Versions $legacyNfAll -Pattern ("^" + [regex]::Escape($Mc) + '-')
            }
            $resolved.loaderVersion = $ver
            $mdgAll = Get-MavenVersions 'https://maven.neoforged.net/releases/net/neoforged/moddev/net.neoforged.moddev.gradle.plugin/maven-metadata.xml'
            $resolved.pluginVersion = Select-LatestMatch -Versions $mdgAll -Pattern '^\d+\.\d+\.\d+$'
        }
        'forge' {
            $fgAll = Get-MavenVersions 'https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml'
            $resolved.loaderVersion = Select-LatestMatch -Versions $fgAll -Pattern ("^" + [regex]::Escape($Mc) + '-')
        }
        'legacyfabric' {
            $loaders = Invoke-RestMethod -Uri "https://meta.legacyfabric.net/v2/versions/loader/$Mc" -TimeoutSec 20
            $bestLoader = ($loaders | Where-Object { $_.loader.stable } | Select-Object -First 1)
            if (-not $bestLoader) { $bestLoader = ($loaders | Select-Object -First 1) }
            $resolved.loaderVersion = $bestLoader.loader.version

            $yarnList = $null
            try { $yarnList = Invoke-RestMethod -Uri "https://meta.legacyfabric.net/v2/versions/yarn/$Mc" -TimeoutSec 20 } catch {}
            if ($yarnList -and $yarnList.Count -gt 0) {
                $resolved.yarnVersion = [string]$yarnList[0].build
            } elseif (Test-Path (Join-RelPath -Base $root -Rel "versions/mc-$Mc/legacyfabric")) {
                $resolved.yarnVersion = 'bridged'
            } else {
                throw "No Legacy Fabric Yarn mappings published for $Mc"
            }

            try {
                $apiAll = Get-MavenVersions 'https://maven.legacyfabric.net/net/legacyfabric/legacy-fabric-api/legacy-fabric-api/maven-metadata.xml'
                $apiFound = Select-LatestMatch -Versions $apiAll -Pattern ("\+" + [regex]::Escape($Mc) + '$')
                if ($apiFound) { $resolved.apiVersion = $apiFound }
            } catch {}
        }
        'ornithe' {
            try {
                $loaders = Invoke-RestMethod -Uri "https://meta.fabricmc.net/v2/versions/loader/$Mc" -TimeoutSec 20
                $resolved.loaderVersion = ($loaders | Where-Object { $_.loader.stable } | Select-Object -First 1).loader.version
            } catch {
                $loaders = Invoke-RestMethod -Uri 'https://meta.fabricmc.net/v2/versions/loader' -TimeoutSec 20
                $resolved.loaderVersion = ($loaders | Where-Object { $_.stable } | Select-Object -First 1).version
            }
            $featherAll = Get-MavenVersions 'https://maven.ornithemc.net/releases/net/ornithemc/feather-gen2/maven-metadata.xml'
            $fullFeather = Select-LatestMatch -Versions $featherAll -Pattern ("^" + [regex]::Escape($Mc) + '\+build\.\d+$')
            $resolved.featherVersion = if ($fullFeather -match 'build\.(\d+)$') { $Matches[1] } else { $fullFeather }
            $ploceusAll = Get-MavenVersions 'https://maven.ornithemc.net/releases/ploceus/ploceus.gradle.plugin/maven-metadata.xml'
            $resolved.ploceusVersion = Select-LatestMatch -Versions $ploceusAll -Pattern '^\d+\.\d+\.\d+$'
        }
        'rift' {
            $resolved.loaderVersion = 'v1.0.4-106'
        }
    }
    return $resolved
}

$cacheKey = "$($McVersion -replace '[^a-zA-Z0-9._-]','_')-$Loader.json"
$cacheFile = Join-Path $cacheDir $cacheKey
if ($Offline -and (Test-Path $cacheFile)) {
    $resolved = Get-Content $cacheFile -Raw | ConvertFrom-Json
    if (-not $resolved.mcVersion) {
        $resolved | Add-Member -NotePropertyName mcVersion -NotePropertyValue $McVersion -Force
    }
    Write-Host "[resolve] Loaded cached versions from $cacheFile"
} else {
    $resolved = Resolve-DynamicVersions -Mc $McVersion -TargetLoader $Loader
    $json = $resolved | ConvertTo-Json -Depth 4
    [System.IO.File]::WriteAllText($cacheFile, $json + "`n", (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "[resolve] Saved live resolution cache to $cacheFile"
}

$era = Resolve-EraForVersion -Mc $resolved.mcVersion -TargetLoader $Loader
$resolved | Add-Member -NotePropertyName era -NotePropertyValue $era.id -Force
Write-Host ($resolved | ConvertTo-Json -Depth 4)

if (-not $AdapterDir) {
    $exact = Join-RelPath -Base $root -Rel "versions/mc-$($resolved.mcVersion)/$Loader"
    if (Test-Path $exact) {
        $AdapterDir = $exact
    } elseif ($era.templates.$Loader) {
        $AdapterDir = Join-RelPath -Base $root -Rel ([string]$era.templates.$Loader)
        Write-Host "[resolve] Using era '$($era.id)' template for $($resolved.mcVersion)/$Loader -> $AdapterDir"
    } else {
        throw "Era '$($era.id)' has no adapter template for loader '$Loader'"
    }
}

$desiredGradle = if ($Loader -eq 'rift') { '8.10' } elseif ($era.gradle) { [string]$era.gradle } elseif ($Loader -eq 'ornithe') { '9.9.3' } else { '9.4.1' }
if ($Loader -eq 'ornithe' -and $desiredGradle -eq '9.4.1') { $desiredGradle = '9.9.3' }
if ($era.loaderGradle -and $era.loaderGradle.$Loader) { $desiredGradle = [string]$era.loaderGradle.$Loader }
$gradleExe = Resolve-GradleExe -DesiredVersion $desiredGradle

# Rift packager remaps the MC-version Ornithe JAR and official merged jar from Loom's cache
if ($Loader -eq 'rift') {
    $ornLibs = Join-RelPath -Base $root -Rel "versions/mc-$($resolved.mcVersion)/ornithe/build/libs"
    $ornReady = Get-ChildItem -File $ornLibs -Filter "pockethome-mc$($resolved.mcVersion)-ornithe-*.jar" -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'sources|dev' } | Select-Object -First 1
    $gradleUserHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $HOME '.gradle' }
    $mergedJar = Join-RelPath -Base $gradleUserHome -Rel "caches/fabric-loom/$($resolved.mcVersion)/minecraft-merged.jar"
    if (-not $ornReady -or -not (Test-Path $mergedJar)) {
        Write-Host "[resolve] Rift prerequisite missing for $($resolved.mcVersion); building ornithe first..."
        $prereqParams = @{ McVersion = $resolved.mcVersion; Loader = 'ornithe' }
        if ($Offline) { $prereqParams.Offline = $true }
        & $PSCommandPath @prereqParams
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
}
# Legacy Fabric bridged version (e.g. 1.7.9 without upstream Yarn) verifies against intermediary using compiled 1.7.10 base JAR
if ($Loader -eq 'legacyfabric' -and $resolved.yarnVersion -eq 'bridged') {
    $lfBaseLibs = Join-RelPath -Base $root -Rel 'versions/mc-1.7.10/legacyfabric/build/libs'
    $lfBaseReady = Get-ChildItem -File $lfBaseLibs -Filter 'pockethome-mc1.7.10-legacyfabric-*.jar' -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'sources|dev' } | Select-Object -First 1
    if (-not $lfBaseReady) {
        Write-Host "[resolve] Legacy Fabric bridged prerequisite missing; building 1.7.10/legacyfabric first..."
        $prereqParams = @{ McVersion = '1.7.10'; Loader = 'legacyfabric' }
        if ($Offline) { $prereqParams.Offline = $true }
        & $PSCommandPath @prereqParams
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
}

$desiredJava = if ($era.javaBuild -ge 25 -or $Loader -eq 'ornithe' -or ($Loader -eq 'forge' -and $era.id -in @('legacy-numeric', 'legacy-blockstate'))) { 25 } else { 21 }
if ($desiredGradle -eq '8.10' -and $desiredJava -ge 25) { $desiredJava = 21 }
$javaHome = Resolve-JavaHome -Major $desiredJava

$gradleArgs = @('build', "-PmcVersion=$($resolved.mcVersion)")
if ($resolved.loaderVersion) { $gradleArgs += "-PloaderVersion=$($resolved.loaderVersion)" }
if ($resolved.apiVersion) { $gradleArgs += "-PapiVersion=$($resolved.apiVersion)" }
if ($resolved.yarnVersion) { $gradleArgs += "-PyarnVersion=$($resolved.yarnVersion)" }
if ($resolved.loomVersion) { $gradleArgs += "-PloomVersion=$($resolved.loomVersion)" }
if ($resolved.pluginVersion) { $gradleArgs += "-PpluginVersion=$($resolved.pluginVersion)" }
if ($resolved.featherVersion) { $gradleArgs += "-PfeatherVersion=$($resolved.featherVersion)" }
if ($resolved.ploceusVersion) { $gradleArgs += "-PploceusVersion=$($resolved.ploceusVersion)" }
if ($resolved.clothVersion) { $gradleArgs += "-PclothVersion=$($resolved.clothVersion)" }
if ($resolved.modMenuVersion) { $gradleArgs += "-PmodMenuVersion=$($resolved.modMenuVersion)" }

Write-Host "[resolve] Invoking safe build (era=$($era.id)): $AdapterDir"
$safeScript = Join-Path (Join-Path $root 'scripts') 'run-gradle-safe.ps1'
& $safeScript -ProjectDir $AdapterDir -GradleExe $gradleExe -GradleArgs $gradleArgs -JavaHome $javaHome -TimeoutSeconds 1200
exit $LASTEXITCODE

<#
.SYNOPSIS
    Generates and applies a complete, readable Markdown build report as a GitHub Release body,
    persisting structured results in build-report.json on the release so incremental daily runs
    retain full history across all compiled and failed targets.
#>
param(
    [string]$Tag = 'latest',
    [string]$Title = 'PocketHome',
    [Parameter(Mandatory = $true)][string]$ReportJsonPath,
    [string]$CommitSha = '',
    [string]$MinMc = '',
    [string]$MaxMc = '',
    [int]$DeferredCount = 0,
    [switch]$UploadReportAsset,
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'

function Sanitize-Cell {
    param([string]$Text, [int]$MaxLen = 220)
    if (-not $Text) { return '' }
    $clean = ($Text -replace '[\r\n\t]+', ' ' -replace '\s{2,}', ' ' -replace '\|', '\|' -replace '`', '''').Trim()
    if ($clean.Length -gt $MaxLen) {
        $clean = $clean.Substring(0, $MaxLen - 3) + '...'
    }
    return $clean
}

function Get-VersionSortKey {
    param([string]$Id)
    $p = [regex]::Matches([string]$Id, '\d+') | ForEach-Object { '{0:D5}' -f [long]$_.Value }
    return ($p -join '.')
}

if (-not (Test-Path $ReportJsonPath)) {
    throw "Report JSON not found: $ReportJsonPath"
}

$rawParsed = Get-Content $ReportJsonPath -Raw | ConvertFrom-Json
$entries = @()
if ($rawParsed -is [array]) {
    $entries = $rawParsed
} elseif ($null -ne $rawParsed) {
    $entries = @($rawParsed)
}
if (-not $CommitSha) {
    try { $CommitSha = (git rev-parse --short HEAD 2>$null).Trim() } catch { $CommitSha = 'unknown' }
}
$nowUtc = (Get-Date).ToUniversalTime().ToString('yyyy-MM-dd HH:mm:ss') + 'Z'

$okEntries = @($entries | Where-Object { $_.status -in @('UPLOADED', 'PASS') } | Sort-Object -Property @{Expression={ Get-VersionSortKey $_.mc }; Descending=$true}, @{Expression={ [string]$_.loader }; Ascending=$true})
$failEntries = @($entries | Where-Object { $_.status -eq 'FAIL' } | Sort-Object -Property @{Expression={ Get-VersionSortKey $_.mc }; Descending=$true}, @{Expression={ [string]$_.loader }; Ascending=$true})
$totalTargets = $okEntries.Count + $failEntries.Count + $DeferredCount

if (-not $MinMc -or -not $MaxMc) {
    $allMcs = @($entries | ForEach-Object { [string]$_.mc } | Where-Object { $_ } | Sort-Object -Property { Get-VersionSortKey $_ } -Unique)
    if ($allMcs.Count -gt 0) {
        if (-not $MinMc) { $MinMc = $allMcs[0] }
        if (-not $MaxMc) { $MaxMc = $allMcs[$allMcs.Count - 1] }
    }
}

$rangeText = if ($MinMc -and $MaxMc) { "``$MinMc`` - ``$MaxMc``" } else { 'dynamic' }

$sb = New-Object System.Text.StringBuilder
[void]$sb.AppendLine('# PocketHome — Unified Release')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('Unified multi-version release of **PocketHome** by **IPOleksenko** for Minecraft Java Edition.')
[void]$sb.AppendLine('Compatible releases and loaders are discovered dynamically from live Mojang and loader APIs and compiled automatically.')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('## Build Summary')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('| Metric | Value |')
[void]$sb.AppendLine('| --- | --- |')
[void]$sb.AppendLine("| **Total Targets** | **$totalTargets** |")
[void]$sb.AppendLine("| ✅ **Compiled & Uploaded** | **$($okEntries.Count)** |")
[void]$sb.AppendLine("| ❌ **Failed** | **$($failEntries.Count)** |")
if ($DeferredCount -gt 0) {
    [void]$sb.AppendLine("| ⏳ **Deferred** | **$DeferredCount** |")
}
[void]$sb.AppendLine("| **Minecraft Range** | $rangeText |")
[void]$sb.AppendLine("| **Commit** | ``$CommitSha`` |")
[void]$sb.AppendLine("| **Last Updated (UTC)** | ``$nowUtc`` |")
[void]$sb.AppendLine('')

if ($failEntries.Count -gt 0) {
    [void]$sb.AppendLine("## ❌ Failed Builds ($($failEntries.Count))")
    [void]$sb.AppendLine('')
    [void]$sb.AppendLine('| Minecraft | Loader | Era | Error |')
    [void]$sb.AppendLine('| --- | --- | --- | --- |')
    foreach ($f in $failEntries) {
        $err = Sanitize-Cell -Text ([string]$f.error) -MaxLen 220
        if (-not $err) { $err = 'Build failed (see workflow logs for details)' }
        [void]$sb.AppendLine("| ``$($f.mc)`` | ``$($f.loader)`` | ``$($f.era)`` | ``$err`` |")
    }
    [void]$sb.AppendLine('')
} else {
    [void]$sb.AppendLine('## ✅ Status: 0 Failed Builds')
    [void]$sb.AppendLine('')
}

[void]$sb.AppendLine("## ✅ Compiled & Uploaded Builds ($($okEntries.Count))")
[void]$sb.AppendLine('')
[void]$sb.AppendLine("<details>")
[void]$sb.AppendLine("<summary>Click to expand all $($okEntries.Count) compiled builds</summary>")
[void]$sb.AppendLine('')
[void]$sb.AppendLine('| Minecraft | Loader | Era | File | Time | Updated (UTC) |')
[void]$sb.AppendLine('| --- | --- | --- | --- | --- | --- |')
foreach ($ok in $okEntries) {
    $file = if ($ok.artifact) { "``$($ok.artifact)``" } else { "``pockethome-mc$($ok.mc)-$($ok.loader).jar``" }
    $secs = if ($null -ne $ok.seconds -and [double]$ok.seconds -gt 0) { "$($ok.seconds)s" } else { '-' }
    $upd = if ($ok.updatedUtc) { "``$($ok.updatedUtc)``" } else { '-' }
    [void]$sb.AppendLine("| ``$($ok.mc)`` | ``$($ok.loader)`` | ``$($ok.era)`` | $file | $secs | $upd |")
}
[void]$sb.AppendLine('')
[void]$sb.AppendLine('</details>')

$markdown = $sb.ToString()
$maxChars = 120000
if ($markdown.Length -gt $maxChars) {
    $cut = $markdown.Substring(0, $maxChars)
    $lastNl = $cut.LastIndexOf("`n")
    if ($lastNl -gt 0) { $cut = $cut.Substring(0, $lastNl) }
    $markdown = $cut + "`n`n</details>`n`n_Truncated to fit GitHub Release description limit._`n"
}

$notesFile = [System.IO.Path]::GetTempFileName()
[System.IO.File]::WriteAllText($notesFile, $markdown, (New-Object System.Text.UTF8Encoding($false)))

try {
    if ($DryRun) {
        Write-Host "[report] DryRun markdown length: $($markdown.Length) chars"
        Write-Host $markdown.Substring(0, [Math]::Min(1800, $markdown.Length))
        return
    }
    if ($UploadReportAsset) {
        Write-Host "[report] Uploading $(Split-Path -Leaf $ReportJsonPath) to release '$Tag'..."
        & gh release upload $Tag $ReportJsonPath --clobber
        if ($LASTEXITCODE -ne 0) {
            Write-Warning "Failed uploading build-report.json to release '$Tag' (exit $LASTEXITCODE)"
        }
    }
    Write-Host "[report] Updating release '$Tag' description ($($markdown.Length) chars, ok=$($okEntries.Count), fail=$($failEntries.Count))..."
    & gh release edit $Tag --title $Title --notes-file $notesFile
    if ($LASTEXITCODE -ne 0) {
        throw "gh release edit '$Tag' failed with exit code $LASTEXITCODE"
    }
} finally {
    Remove-Item -Path $notesFile -Force -ErrorAction SilentlyContinue
}

param(
    [Parameter(Mandatory = $true)][string]$ProjectDir,
    [Parameter(Mandatory = $true)][string]$GradleExe,
    [Parameter(Mandatory = $true)][string[]]$GradleArgs,
    [string]$JavaHome = '',
    [string]$GradleUserHome = '',
    [int]$TimeoutSeconds = 240,
    [string]$LogFile = ''
)

$ErrorActionPreference = 'Stop'
$isWin = ($PSVersionTable.PSEdition -ne 'Core') -or $IsWindows

if (-not $GradleUserHome) {
    if ($env:GRADLE_USER_HOME) {
        $GradleUserHome = $env:GRADLE_USER_HOME
    } elseif ($isWin) {
        $repoRoot = Split-Path -Parent $PSScriptRoot
        $GradleUserHome = Join-Path $repoRoot '.gradle-cache'
    } else {
        $GradleUserHome = Join-Path $env:HOME '.gradle'
    }
}

$env:GRADLE_USER_HOME = $GradleUserHome
if ($JavaHome) {
    $env:JAVA_HOME = $JavaHome
}

$resolvedProjectDir = (Resolve-Path $ProjectDir).Path
$escapedDir = [regex]::Escape($resolvedProjectDir.TrimEnd('\', '/'))

function Close-ProjectJavaWindows {
    param([string]$Reason)
    if ($isWin) {
        $procs = Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='javaw.exe'" -ErrorAction SilentlyContinue |
            Where-Object { $_.CommandLine -and ($_.CommandLine -match $escapedDir) }
        foreach ($p in $procs) {
            try {
                $gp = Get-Process -Id $p.ProcessId -ErrorAction SilentlyContinue
                if ($gp -and $gp.MainWindowHandle -ne 0) {
                    $null = $gp.CloseMainWindow()
                    Start-Sleep -Milliseconds 300
                }
                if ($gp -and -not $gp.HasExited) {
                    Write-Host "[run-gradle-safe] Auto-closing JVM/window PID=$($p.ProcessId) ($Reason)"
                    Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue
                }
            } catch {
            }
        }
    } else {
        try {
            & pkill -f $resolvedProjectDir 2>$null
        } catch {
        }
    }
}

$stdoutFile = if ($LogFile) { $LogFile } else { [System.IO.Path]::GetTempFileName() }
$stderrFile = $stdoutFile + '.err'
$exitCode = 1
$maxAttempts = 3
$transientPattern = 'status code (429|502|503|504)|Too Many Requests|Connection reset|Read timed out'

$repoRoot = Split-Path -Parent $PSScriptRoot
$mirrorInit = Join-Path (Join-Path $repoRoot 'gradle') 'maven-central-mirror.init.gradle'

for ($attempt = 1; $attempt -le $maxAttempts; $attempt++) {
    $proc = $null
    $aborted = $false
    $exitCode = 1
    $retryTransient = $false
    try {
        if (Test-Path $stderrFile) { Remove-Item -Path $stderrFile -Force -ErrorAction SilentlyContinue }
        if (-not $LogFile -and (Test-Path $stdoutFile)) { Remove-Item -Path $stdoutFile -Force -ErrorAction SilentlyContinue }

        $allArgs = @($GradleArgs)
        if (Test-Path $mirrorInit) {
            $allArgs += '--init-script'
            $allArgs += $mirrorInit
        }
        if ($JavaHome) {
            $allArgs += "-Dorg.gradle.java.home=$JavaHome"
        }
        $allArgs += '--no-daemon'
        $quotedArgs = $allArgs | ForEach-Object { if ($_ -match '\s') { '"' + $_ + '"' } else { $_ } }
        Write-Host "[run-gradle-safe] Running in $resolvedProjectDir : $GradleExe $($quotedArgs -join ' ')"
        $startParams = @{
            FilePath               = $GradleExe
            ArgumentList           = $quotedArgs
            WorkingDirectory       = $resolvedProjectDir
            RedirectStandardOutput = $stdoutFile
            RedirectStandardError  = $stderrFile
            PassThru               = $true
        }
        if ($isWin) {
            $startParams.NoNewWindow = $true
        }
        $proc = Start-Process @startParams
        $null = $proc.Handle

        $start = Get-Date
        $crashPattern = 'Crash report saved to|EXCEPTION_ACCESS_VIOLATION|Process .* finished with non-zero exit value|FAILURE: Build failed with an exception|Failed to remap mods!|Quilt Loader: Failed to load|Duplicate mandatory mod ids|Mod Loading has failed|Cowardly refusing to send event .* to a broken mod state|has mods that were not found|Minecraft has crashed!'
        $realCrashHeader = '---- Minecraft Crash Report ----'
        $benignSplashBanner = 'THIS IS NOT A ERROR|Loading screen debug info'
        while (-not $proc.HasExited) {
            Start-Sleep -Seconds 2
            $elapsed = ((Get-Date) - $start).TotalSeconds
            if ($elapsed -gt $TimeoutSeconds) {
                Write-Host "[run-gradle-safe] TIMEOUT after ${TimeoutSeconds}s - auto-closing JVM processes."
                $aborted = $true
                break
            }
            if (Test-Path $stdoutFile) {
                $tail = Get-Content -Path $stdoutFile -Tail 40 -ErrorAction SilentlyContinue
                $tailText = if ($tail) { $tail -join "`n" } else { '' }
                $hasCrashBanner = ($tailText -match $realCrashHeader) -and ($tailText -notmatch $benignSplashBanner)
                if ($tailText -and (($tailText -match $crashPattern) -or $hasCrashBanner)) {
                    Start-Sleep -Seconds 2
                    Write-Host "[run-gradle-safe] ERROR/CRASH detected - auto-closing JVM processes."
                    $aborted = $true
                    break
                }
            }
        }

        if ($aborted -and $proc -and -not $proc.HasExited) {
            Close-ProjectJavaWindows -Reason 'error-or-timeout'
            Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
            $exitCode = 1
        } else {
            $proc.WaitForExit()
            $exitCode = if ($aborted -or $null -eq $proc.ExitCode) { 1 } else { $proc.ExitCode }
        }

        if ($exitCode -ne 0 -and $attempt -lt $maxAttempts) {
            $errText = if (Test-Path $stderrFile) { (Get-Content -Path $stderrFile -Raw -ErrorAction SilentlyContinue) } else { '' }
            $outText = if (Test-Path $stdoutFile) { (Get-Content -Path $stdoutFile -Tail 80 -ErrorAction SilentlyContinue) -join "`n" } else { '' }
            if (("$errText`n$outText") -match $transientPattern) {
                $retryTransient = $true
            }
        }
    } finally {
        if ($aborted -or $exitCode -ne 0) {
            Close-ProjectJavaWindows -Reason "cleanup-exit-$exitCode"
        }
        if (-not $retryTransient) {
            if (Test-Path $stdoutFile) {
                Get-Content -Path $stdoutFile -Tail 120
            }
            if (Test-Path $stderrFile) {
                $errContent = Get-Content -Path $stderrFile -Tail 60 -ErrorAction SilentlyContinue
                if ($errContent) {
                    Write-Host '--- STDERR ---'
                    $errContent
                }
                Remove-Item -Path $stderrFile -Force -ErrorAction SilentlyContinue
            }
            if (-not $LogFile -and (Test-Path $stdoutFile)) {
                Remove-Item -Path $stdoutFile -Force -ErrorAction SilentlyContinue
            }
        }
    }

    if ($exitCode -eq 0 -or -not $retryTransient) {
        break
    }
    $waitSec = $attempt * 20
    Write-Host "[run-gradle-safe] Transient HTTP/network error detected (attempt $attempt/$maxAttempts); retrying in ${waitSec}s..."
    Start-Sleep -Seconds $waitSec
}

exit $exitCode

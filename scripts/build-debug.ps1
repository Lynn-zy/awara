<#
.SYNOPSIS
    构建 Awara Debug 安装包并自动同步至仓库根目录 apk/ 文件夹。

.DESCRIPTION
    在任意工作目录运行均可自动定位仓库根目录，执行 Gradle assembleDebug，
    并将最新生成的全架构 Debug APK 复制到 apk/ 目录供真机安装验证。

.PARAMETER Clean
    构建前先执行 clean 任务。

.PARAMETER WithTests
    在构建 Debug APK 前同时运行 testDebugUnitTest 单元测试。

.PARAMETER OpenDir
    构建完成后自动在 Windows 资源管理器中打开 apk/ 目录。

.PARAMETER Pause
    结束前等待按键确认，便于双击脚本时查看输出。

.EXAMPLE
    .\scripts\build-debug.ps1
.EXAMPLE
    .\scripts\build-debug.ps1 -WithTests -OpenDir
#>
[CmdletBinding()]
param(
    [switch]$Clean,
    [switch]$WithTests,
    [switch]$OpenDir,
    [switch]$Pause
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$gradlewPath = Join-Path $repoRoot 'gradlew.bat'
$gradlePropertiesPath = Join-Path $repoRoot 'gradle.properties'
$buildApkDir = Join-Path $repoRoot 'app\build\outputs\apk\debug'
$outputApkDir = Join-Path $repoRoot 'apk'

function Wait-IfRequested {
    if ($Pause) {
        Write-Host ''
        Read-Host '按 Enter 键退出' | Out-Null
    }
}

if (-not (Test-Path -LiteralPath $gradlewPath)) {
    Write-Error "未在仓库根目录找到 gradlew.bat：$gradlewPath"
    Wait-IfRequested
    exit 1
}

$gradleArgs = New-Object System.Collections.Generic.List[string]

# 若 gradle.properties 锁定的固定 JDK 路径在本机不存在，自动回退至环境变量 JAVA_HOME
if (Test-Path -LiteralPath $gradlePropertiesPath) {
    $javaHomeLine = Select-String -Path $gradlePropertiesPath -Pattern '^\s*org\.gradle\.java\.home\s*=\s*(.+)\s*$' | Select-Object -First 1
    if ($javaHomeLine) {
        $configuredJavaHome = $javaHomeLine.Matches[0].Groups[1].Value.Trim()
        if (-not (Test-Path -LiteralPath $configuredJavaHome)) {
            if (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME) -and (Test-Path -LiteralPath $env:JAVA_HOME)) {
                Write-Host "[Awara] 配置的 JDK 路径不存在，已改用 JAVA_HOME: $env:JAVA_HOME" -ForegroundColor Yellow
                $gradleArgs.Add("-Dorg.gradle.java.home=$($env:JAVA_HOME)")
            } else {
                Write-Warning "gradle.properties 中的 JDK 路径不存在且未设置有效 JAVA_HOME：$configuredJavaHome"
            }
        }
    }
}

if ($Clean) { $gradleArgs.Add('clean') }
if ($WithTests) { $gradleArgs.Add('testDebugUnitTest') }
$gradleArgs.Add('assembleDebug')

$stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
Write-Host "[Awara] 开始构建: gradlew.bat $($gradleArgs -join ' ')" -ForegroundColor Cyan

Push-Location $repoRoot
try {
    & $gradlewPath @gradleArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle 构建失败（退出码 $LASTEXITCODE）"
    }

    $builtApks = Get-ChildItem -LiteralPath $buildApkDir -Filter '*.apk' -File -ErrorAction Stop
    if (-not $builtApks) {
        throw "构建完成但未在 $buildApkDir 找到任何 APK 产物"
    }

    New-Item -ItemType Directory -Force -Path $outputApkDir | Out-Null
    foreach ($apk in $builtApks) {
        Copy-Item -LiteralPath $apk.FullName -Destination (Join-Path $outputApkDir $apk.Name) -Force
    }

    $stopwatch.Stop()
    Write-Host ''
    Write-Host ("[Awara] 构建完成（耗时 {0:N1}s），已输出到 {1}：" -f $stopwatch.Elapsed.TotalSeconds, $outputApkDir) -ForegroundColor Green

    Get-ChildItem -LiteralPath $outputApkDir -Filter 'app-*-debug.apk' -File |
        Sort-Object Name |
        Select-Object Name, @{ Name = 'SizeMB'; Expression = { [math]::Round($_.Length / 1MB, 2) } }, LastWriteTime |
        Format-Table -AutoSize

    if ($OpenDir) {
        Start-Process explorer.exe $outputApkDir
    }
} catch {
    $stopwatch.Stop()
    Write-Host "[Awara] 失败: $($_.Exception.Message)" -ForegroundColor Red
    Wait-IfRequested
    exit 1
} finally {
    Pop-Location
}

Wait-IfRequested

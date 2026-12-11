<#
.SYNOPSIS
    启动「搭一下」本地开发环境的前后端。

.DESCRIPTION
    默认同时打开两个 PowerShell 窗口：
      - 后端：读取仓库根目录 .env 后执行 mvn install（可跳过）+ spring-boot:run
      - 前端：执行 pnpm install（可跳过）+ pnpm dev

    .env 中的同名变量不会覆盖当前 shell 已有的环境变量，便于临时用 shell 变量联调。

.PARAMETER Target
    all（默认）同时启动前后端；backend / frontend 只启动指定一端，并在当前窗口运行。

.PARAMETER SkipInstall
    跳过 mvn install 和 pnpm install，适合依赖未变动的二次启动。

.EXAMPLE
    .\start-dev.ps1
    同时启动前后端。

.EXAMPLE
    .\start-dev.ps1 -SkipInstall
    跳过依赖安装，直接启动。

.EXAMPLE
    .\start-dev.ps1 -Target backend
    只启动后端，日志输出在当前窗口。
#>
[CmdletBinding()]
param(
    [ValidateSet('all', 'backend', 'frontend')]
    [string]$Target = 'all',

    [switch]$SkipInstall
)

$ErrorActionPreference = 'Stop'

$scriptDir = $PSScriptRoot
$repoRoot = (Resolve-Path (Join-Path $scriptDir '..\..')).Path
$backendDir = Join-Path $repoRoot 'backend'
$frontendDir = Join-Path $repoRoot 'frontend'
$envFile = Join-Path $repoRoot '.env'

function Write-Step {
    param([string]$Message)
    Write-Host "[dev] $Message" -ForegroundColor Cyan
}

function Write-Fail {
    param([string]$Message)
    Write-Host "[dev] $Message" -ForegroundColor Red
}

function Assert-Tool {
    param(
        [string]$Name,
        [string]$Hint
    )

    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "未找到 $Name。$Hint"
    }
}

function ConvertFrom-DotEnvValue {
    param([string]$Value)

    $value = $Value.Trim()

    if ($value.Length -ge 2 -and $value[0] -eq $value[-1] -and ($value[0] -eq '"' -or $value[0] -eq "'")) {
        return $value.Substring(1, $value.Length - 2)
    }

    # 未闭合的引号按字面值处理，避免把整行悄悄吞掉。
    if ($value.StartsWith('"') -or $value.StartsWith("'")) {
        $end = $value.IndexOf($value[0], 1)
        if ($end -gt 0) {
            return $value.Substring(1, $end - 1)
        }
    }

    # 未加引号的值：去掉空白后的行内注释，例如 KEY=value # note。
    return ($value -replace '\s+#.*$', '').Trim()
}

function Read-DotEnv {
    param([string]$Path)

    $values = [ordered]@{}
    $lineNumber = 0

    foreach ($rawLine in (Get-Content -LiteralPath $Path -Encoding UTF8)) {
        $lineNumber++
        $line = $rawLine.Trim()

        if ($line.Length -eq 0 -or $line.StartsWith('#')) {
            continue
        }

        if ($line -match '^export\s+(.+)$') {
            $line = $Matches[1].Trim()
        }

        $separator = $line.IndexOf('=')
        if ($separator -lt 1) {
            Write-Warning ".env 第 $lineNumber 行缺少 KEY=VALUE 结构，已忽略：$rawLine"
            continue
        }

        $key = $line.Substring(0, $separator).Trim()
        if ($key -notmatch '^[A-Za-z_][A-Za-z0-9_]*$') {
            Write-Warning ".env 第 $lineNumber 行的变量名不合法，已忽略：$key"
            continue
        }

        if ($values.Contains($key)) {
            Write-Warning ".env 第 $lineNumber 行重复定义 $key，以最后一行为准。"
        }

        $values[$key] = ConvertFrom-DotEnvValue -Value $line.Substring($separator + 1)
    }

    return $values
}

function Import-DotEnv {
    param([string]$Path)

    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        throw "未找到根目录环境变量文件：$Path`n请先复制 .env.example 为 .env，并填写 JWT_SECRET、AI_CONFIG_SECRET 等必填项。"
    }

    $values = Read-DotEnv -Path $Path
    $applied = 0
    $kept = 0

    foreach ($key in $values.Keys) {
        if (Test-Path -LiteralPath "Env:$key") {
            $kept++
            continue
        }

        Set-Item -LiteralPath "Env:$key" -Value $values[$key]
        $applied++
    }

    Write-Step "已从 .env 载入 $applied 个环境变量（$kept 个同名变量沿用当前 shell）。"
}

function Assert-BackendEnvironment {
    $jwtSecret = [Environment]::GetEnvironmentVariable('JWT_SECRET')
    if ([string]::IsNullOrWhiteSpace($jwtSecret)) {
        throw '缺少 JWT_SECRET。请在根目录 .env 中填写不少于 32 字符的令牌签名密钥。'
    }
    if ($jwtSecret.Length -lt 32) {
        throw "JWT_SECRET 长度不足 32 字符（当前 $($jwtSecret.Length) 字符）。"
    }

    $aiSecret = [Environment]::GetEnvironmentVariable('AI_CONFIG_SECRET')
    if ([string]::IsNullOrWhiteSpace($aiSecret)) {
        throw '缺少 AI_CONFIG_SECRET。请在根目录 .env 中填写 Base64 编码的 32 字节密钥。'
    }

    try {
        $aiSecretBytes = [Convert]::FromBase64String($aiSecret)
    }
    catch {
        throw 'AI_CONFIG_SECRET 不是合法的 Base64 字符串。'
    }

    if ($aiSecretBytes.Length -ne 32) {
        throw "AI_CONFIG_SECRET 解码后必须是 32 字节（当前 $($aiSecretBytes.Length) 字节）。"
    }
}

function Invoke-Backend {
    Assert-Tool -Name 'mvn' -Hint '请安装 Maven 3.6+ 并加入 PATH。'
    Assert-Tool -Name 'java' -Hint '请安装 JDK 17+ 并加入 PATH。'

    Import-DotEnv -Path $envFile
    Assert-BackendEnvironment

    Push-Location $backendDir
    try {
        if (-not $SkipInstall) {
            Write-Step '安装后端各模块到本地仓库（跳过测试与集成用例）...'
            & mvn -DskipTests '-DskipITs' install
            if ($LASTEXITCODE -ne 0) {
                throw "后端模块安装失败（退出码 $LASTEXITCODE），请查看上方 Maven 日志。"
            }
        }
        else {
            Write-Step '已跳过后端模块安装（-SkipInstall）。'
        }

        Write-Step '启动后端：mvn -pl dayixia-server spring-boot:run'
        & mvn -pl dayixia-server spring-boot:run
        if ($LASTEXITCODE -ne 0) {
            Write-Fail "后端进程已退出（退出码 $LASTEXITCODE）。"
        }
    }
    finally {
        Pop-Location
    }
}

function Invoke-Frontend {
    Assert-Tool -Name 'node' -Hint '请安装 Node 20+ 并加入 PATH。'
    Assert-Tool -Name 'pnpm' -Hint '请先安装 pnpm（npm install -g pnpm）。'

    Push-Location $frontendDir
    try {
        if (-not $SkipInstall) {
            Write-Step '同步前端依赖：pnpm install'
            & pnpm install
            if ($LASTEXITCODE -ne 0) {
                throw "前端依赖安装失败（退出码 $LASTEXITCODE），请查看上方 pnpm 日志。"
            }
        }
        else {
            Write-Step '已跳过前端依赖安装（-SkipInstall）。'
        }

        Write-Step '启动前端：pnpm dev'
        & pnpm dev
        if ($LASTEXITCODE -ne 0) {
            Write-Fail "前端进程已退出（退出码 $LASTEXITCODE）。"
        }
    }
    finally {
        Pop-Location
    }
}

function Quote-Argument {
    param([string]$Value)

    if ($Value -match '[\s"]') {
        return '"' + ($Value -replace '"', '\"') + '"'
    }

    return $Value
}

function Start-RoleWindow {
    param([ValidateSet('backend', 'frontend')][string]$Role)

    $shellPath = (Get-Process -Id $PID).Path
    $arguments = @(
        '-NoExit'
        '-NoProfile'
        '-ExecutionPolicy', 'Bypass'
        '-File', (Quote-Argument $PSCommandPath)
        '-Target', $Role
    )

    if ($SkipInstall) {
        $arguments += '-SkipInstall'
    }

    Start-Process -FilePath $shellPath -WorkingDirectory $repoRoot -ArgumentList ($arguments -join ' ') | Out-Null
}

if ($Target -eq 'all') {
    # 先在当前进程校验一遍，避免两个窗口都打开后才发现 .env 或工具链有问题。
    Import-DotEnv -Path $envFile
    Assert-BackendEnvironment
    Assert-Tool -Name 'mvn' -Hint '请安装 Maven 3.6+ 并加入 PATH。'
    Assert-Tool -Name 'java' -Hint '请安装 JDK 17+ 并加入 PATH。'
    Assert-Tool -Name 'node' -Hint '请安装 Node 20+ 并加入 PATH。'
    Assert-Tool -Name 'pnpm' -Hint '请先安装 pnpm（npm install -g pnpm）。'

    Write-Step "仓库根目录：$repoRoot"
    Start-RoleWindow -Role 'backend'
    Start-RoleWindow -Role 'frontend'

    Write-Host ''
    Write-Host '已打开前后端窗口：' -ForegroundColor Green
    Write-Host '  后端  http://localhost:8080'
    Write-Host '  前端  http://localhost:5173'
    Write-Host '关闭对应窗口或按 Ctrl+C 即可停止。'
    return
}

if ($Target -eq 'backend') {
    Invoke-Backend
    return
}

Invoke-Frontend

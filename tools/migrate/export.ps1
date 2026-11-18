<#
.SYNOPSIS
    把当前机器上的 RAG 系统导出成一个可搬走的目录（数据库备份 + 迁移清单）。

.DESCRIPTION
    做的事只有三件：
      1. 确认数据库容器在跑（没跑就起）；
      2. pg_dump 成自定义格式（-Fc，已压缩、可选择性恢复）；
      3. 生成 MANIFEST.txt，写清还得搬哪些目录、各多大、新机器要装什么版本。

    不做的事：不打包 5.5G 的模型目录，也不打包 node_modules——前者用资源管理器/
    robocopy 直接拷更快，后者在新机器 npm install 更干净。

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\migrate\export.ps1
    powershell -ExecutionPolicy Bypass -File tools\migrate\export.ps1 -Out D:\migrate_out
#>
param(
    # 默认落到 Demo\migrate_out —— 与 docker-compose.yml 里 postgres 的 /dump 挂载点是同一个目录，
    # 导出完直接把整个 Demo 拷到新机器，docker compose up 会自动恢复，不用再手工搬文件。
    [string]$Out = (Join-Path $PSScriptRoot "..\..\migrate_out"),
    [string]$Container = "rag-postgres",
    [string]$Database = "student_rag",
    [string]$DbUser = "postgres"
)

$ErrorActionPreference = "Stop"
$Out = [IO.Path]::GetFullPath($Out)
$ProjectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot "..\.."))
New-Item -ItemType Directory -Force -Path $Out | Out-Null

function Step($msg) { Write-Host "[$((Get-Date).ToString('HH:mm:ss'))] $msg" -ForegroundColor Cyan }
function Fail($msg) { Write-Host "[失败] $msg" -ForegroundColor Red; exit 1 }

function Wait-Db([int]$Seconds) {
    $deadline = (Get-Date).AddSeconds($Seconds)
    while ((Get-Date) -lt $deadline) {
        docker exec $Container pg_isready -U $DbUser *> $null
        if ($LASTEXITCODE -eq 0) { return $true }
        Start-Sleep -Milliseconds 500
    }
    docker exec $Container pg_isready -U $DbUser *> $null
    return ($LASTEXITCODE -eq 0)
}

# ---------------------------------------------------------------- 1. 数据库就绪
$status = docker ps --filter "name=^$Container$" --format "{{.Status}}"
if (-not $status) {
    Step "容器 $Container 未运行，尝试启动"
    docker compose -f (Join-Path $ProjectRoot "docker-compose.yml") up -d postgres
    if ($LASTEXITCODE -ne 0) { Fail "docker compose up 失败，请先打开 Docker Desktop" }
}
if (-not (Wait-Db 90)) { Fail "数据库 90 秒内未就绪（docker logs $Container 看原因）" }

# ---------------------------------------------------------------- 2. 统计口径
Step "读取库内统计"
$stats = docker exec $Container psql -U $DbUser -d $Database -t -A -F "|" -c ("SELECT " +
    "(SELECT count(*) FROM documents WHERE deleted = 0), " +
    "(SELECT count(*) FROM document_chunks), " +
    "(SELECT count(*) FROM document_chunks WHERE content_tsv IS NOT NULL), " +
    "pg_size_pretty(pg_database_size('$Database'));")
if ($LASTEXITCODE -ne 0) { Fail "查询统计失败，确认库名 $Database 存在" }
$docCount, $chunkCount, $tsvCount, $dbSize = ($stats -split "\|")

# ---------------------------------------------------------------- 3. 导出
# 不用 shell 重定向（PowerShell 的 > 是文本流，会破坏二进制），
# 走「容器内落盘 → docker cp 取出」，也顺便避开了 Windows 路径编码问题。
$remote = "/tmp/migrate_export.dump"
$local = Join-Path $Out "student_rag.dump"
docker exec $Container rm -f $remote *> $null
Step "导出数据库（当前 $dbSize，约 1~3 分钟）"
docker exec $Container pg_dump -U $DbUser -d $Database -Fc -f $remote
if ($LASTEXITCODE -ne 0) { Fail "pg_dump 返回 $LASTEXITCODE" }
docker cp "$Container`:$remote" $local
if ($LASTEXITCODE -ne 0) { Fail "docker cp 取备份失败" }
docker exec $Container rm -f $remote *> $null

$dumpMB = [math]::Round((Get-Item $local).Length / 1MB, 0)
Step "数据库备份完成：$local（$dumpMB MB）"

# ---------------------------------------------------------------- 4. 清单
function DirSize-MB($path) {
    if (-not (Test-Path $path)) { return "-" }
    $sum = (Get-ChildItem $path -Recurse -File -ErrorAction SilentlyContinue | Measure-Object -Property Length -Sum).Sum
    if (-not $sum) { return "0" }
    return [math]::Round($sum / 1MB, 0)
}

$ollamaMB = DirSize-MB (Join-Path $ProjectRoot "ollama_data\models")
$rerankMB = DirSize-MB (Join-Path $ProjectRoot "models\bge-reranker-base")
$jarPath = Join-Path $ProjectRoot "target\Demo-0.0.1-SNAPSHOT.jar"
$jarMB = if (Test-Path $jarPath) { [math]::Round((Get-Item $jarPath).Length / 1MB, 0) } else { "-" }

# 版本探测统一走 cmd /c 包一层：
# java / ollama 的 --version 都写在 stderr，而脚本开了 $ErrorActionPreference="Stop"，
# 直接 & 调用会被当成 NativeCommandError 抛出来（第一次跑就是这么挂的）
function Get-CmdOutput([string]$cmdline) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $out = & cmd /c "$cmdline 2>&1"
    } finally {
        $ErrorActionPreference = $prev
    }
    if ($null -eq $out) { return "" }
    $text = ($out | Out-String).Trim()
    if ($text -match "不是内部或外部命令|is not recognized|无法将") { return "" }
    return $text
}

function Get-FirstLine([string]$text) {
    if (-not $text) { return "" }
    $first = ($text -split "`r?`n" | Where-Object { $_.Trim() } | Select-Object -First 1)
    if (-not $first) { return "" }
    return $first.Trim()
}

function Get-JavaVersion {
    $exe = $null
    if (Get-Command java -ErrorAction SilentlyContinue) {
        $exe = "java"
    } elseif ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        $exe = Join-Path $env:JAVA_HOME "bin\java.exe"
    }
    if (-not $exe) { return "未安装或不在 PATH" }
    $line = Get-FirstLine (Get-CmdOutput "`"$exe`" -version")
    if (-not $line) { return "版本未知" }
    return ($line -replace '.*?"(.*)".*', '$1')
}

$javaVer = Get-JavaVersion
$nodeVer = Get-FirstLine (Get-CmdOutput "node -v"); if (-not $nodeVer) { $nodeVer = "未安装" }
$pythonVer = Get-FirstLine (Get-CmdOutput "python --version"); if (-not $pythonVer) { $pythonVer = "未安装" } else { $pythonVer = $pythonVer -replace '^Python\s+', '' }
$ollamaVer = Get-FirstLine (Get-CmdOutput "ollama --version"); if (-not $ollamaVer) { $ollamaVer = "未安装" } else { $ollamaVer = $ollamaVer -replace '^ollama version is\s+', '' }
$dockerVer = Get-FirstLine (Get-CmdOutput "docker version --format {{.Server.Version}}"); if (-not $dockerVer) { $dockerVer = "未就绪" }

# 用数组 join 而不是 here-string：脚本是 UTF-8 + LF 存的，
# PowerShell 5.1 解析 LF 的 here-string 时会把空行吃掉，清单会黏成一坨
$lines = @(
    "RAG 毕业设计项目 —— 迁移清单",
    "导出时间：$((Get-Date).ToString('yyyy-MM-dd HH:mm:ss'))",
    "导出位置：$Out",
    "",
    "【数据库备份】",
    "  student_rag.dump          $dumpMB MB（pg_dump 自定义格式，已压缩）",
    "  文档数（未删除）          $docCount",
    "  分块数                    $chunkCount",
    "  content_tsv 已回填        $tsvCount",
    "  库大小（导出前）          $dbSize",
    "",
    "【还需要一起搬的目录】整个 Demo 目录拷过去最省事，下面标了各占多少",
    "  ollama_data\models\       $ollamaMB MB    必须。Ollama 的 bge-m3 与 qwen2.5:7b",
    "  models\bge-reranker-base\ $rerankMB MB    必须。重排模型 ONNX",
    "  frontend\                 源码 + package.json 即可，node_modules 到新机器重装",
    "  target\                   $jarMB MB       含已打好的 jar，带上就不必在新机器 mvn package",
    "",
    "【本机运行时版本】新机器照这个装，至少保证大版本一致",
    "  JDK        $javaVer      需要 21（pom 里 java.version=21）",
    "  Node.js    $nodeVer      需要 18+（Vite 5）",
    "  Python     $pythonVer    rerank_server.py 用，需要 3.10+",
    "  Ollama     $ollamaVer",
    "  Docker     $dockerVer    需要能跑 compose v2",
    "",
    "【模型清单】新机器 ollama list 里要有这两个",
    "  bge-m3",
    "  qwen2.5:7b",
    "",
    "【下一步】",
    "  1. 把整个 Demo 目录（含 ollama_data、models、target）拷到新机器；",
    "  2. 在新机器的 Demo 目录下执行：",
    "     powershell -ExecutionPolicy Bypass -File tools\migrate\import.ps1 -From `"$Out`"",
    "  3. 直接启动：java -jar target\Demo-0.0.1-SNAPSHOT.jar"
)
$manifest = $lines -join "`r`n"

$manifestPath = Join-Path $Out "MANIFEST.txt"
$manifest | Out-File -FilePath $manifestPath -Encoding UTF8

Write-Host ""
Write-Host $manifest
Write-Host "清单已写到 $manifestPath" -ForegroundColor Green

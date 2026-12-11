<#
.SYNOPSIS
    在新机器上恢复 RAG 系统：起数据库容器 → 灌回备份 → 校验数据完整性。

.DESCRIPTION
    只负责「数据」这一半。代码、模型、jar 都是随目录拷过来的，不在这里处理。
    恢复前会问你一句，因为会 DROP 掉现有库（-Force 可跳过询问，供脚本化调用）。

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\migrate\import.ps1 -From D:\migrate_out
    powershell -ExecutionPolicy Bypass -File tools\migrate\import.ps1 -From D:\migrate_out -Force
#>
param(
    [Parameter(Mandatory = $true)][string]$From,
    [string]$Container = "rag-postgres",
    [string]$Database = "student_rag",
    [string]$DbUser = "postgres",
    [int]$Jobs = 4,
    [switch]$Force
)

$ErrorActionPreference = "Stop"
$From = [IO.Path]::GetFullPath($From)
$ProjectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot "..\.."))
$dump = Join-Path $From "student_rag.dump"

function Step($msg) { Write-Host "[$((Get-Date).ToString('HH:mm:ss'))] $msg" -ForegroundColor Cyan }
function Fail($msg) { Write-Host "[失败] $msg" -ForegroundColor Red; exit 1 }
function Warn($msg) { Write-Host "[注意] $msg" -ForegroundColor Yellow }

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

# psql 的 NOTICE 走 stderr，而脚本开着 Stop——直接调会被当成 NativeCommandError 抛出来
# （DROP DATABASE 遇到「库不存在」就报一条，看着像失败其实没事）。
# 用 PGOPTIONS 把 NOTICE 关到 warning 以下，并统一收走 stderr，只看退出码。
function Invoke-Psql([string]$sql, [string]$db, [switch]$Soft) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $out = & docker exec -e "PGOPTIONS=-c client_min_messages=warning" $Container `
            psql -U $DbUser -d $db -v ON_ERROR_STOP=1 -t -A -F "|" -c $sql 2>&1
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prev
    }
    if ($code -ne 0) {
        if ($Soft) { return $null }
        Fail "SQL 执行失败（$db）：$sql`n$($out -join ' / ')"
    }
    if ($null -eq $out) { return "" }
    return (($out | Out-String).Trim())
}

# ---------------------------------------------------------------- 0. 前置检查
if (-not (Test-Path $dump)) {
    Fail "找不到备份文件 $dump。确认 -From 指向 export.ps1 的输出目录"
}
$dumpMB = [math]::Round((Get-Item $dump).Length / 1MB, 0)
Step "备份文件 $dump（$dumpMB MB）"

# 同 export.ps1：java/ollama 的版本打在 stderr，在 Stop 模式下会被当成异常抛出来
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
    if (-not $exe) { return "" }
    $line = Get-FirstLine (Get-CmdOutput "`"$exe`" -version")
    if (-not $line) { return "" }
    return ($line -replace '.*?"(.*)".*', '$1')
}

$issues = @()
$tools = [ordered]@{
    "docker" = { Get-FirstLine (Get-CmdOutput "docker version --format {{.Server.Version}}") }
    "java"   = { Get-JavaVersion }
    "node"   = { Get-FirstLine (Get-CmdOutput "node -v") }
    "npm"    = { Get-FirstLine (Get-CmdOutput "npm -v") }
    "ollama" = { Get-FirstLine (Get-CmdOutput "ollama --version") }
}
Write-Host ""
Write-Host "环境自检：" -ForegroundColor Cyan
foreach ($name in $tools.Keys) {
    try {
        $ver = & $tools[$name]
        if ([string]::IsNullOrWhiteSpace($ver)) { throw "空" }
        Write-Host ("  {0,-8} {1}" -f $name, $ver) -ForegroundColor Green
    } catch {
        Write-Host ("  {0,-8} 未找到" -f $name) -ForegroundColor Yellow
        $issues += $name
    }
}
if ($issues -contains "docker") { Fail "没有 docker 无法恢复数据库，先装 Docker Desktop" }
if ($issues -contains "java") { Warn "没检测到 JDK 21，恢复数据没问题，但应用起不来" }

# Ollama 与 rerank 的模型是否跟着目录搬过来了
$ollamaModels = Join-Path $ProjectRoot "ollama_data\models\manifests"
$rerankModel = Join-Path $ProjectRoot "models\bge-reranker-base\model.onnx"
if (-not (Test-Path $ollamaModels)) { Warn "ollama_data\models 不在项目里，启动后会找不到 bge-m3（要么拷过来，要么 ollama pull）" }
if (-not (Test-Path $rerankModel)) { Warn "models\bge-reranker-base 不在项目里，重排会降级为特征重排" }

# ---------------------------------------------------------------- 1. 起容器
$status = docker ps --filter "name=^$Container$" --format "{{.Status}}"
if (-not $status) {
    Step "容器 $Container 未运行，尝试启动"
    docker compose -f (Join-Path $ProjectRoot "docker-compose.yml") up -d postgres
    if ($LASTEXITCODE -ne 0) { Fail "docker compose up 失败，请先打开 Docker Desktop" }
}
if (-not (Wait-Db 120)) { Fail "数据库 120 秒内未就绪（docker logs $Container 看原因）" }
Step "数据库容器就绪"

# ---------------------------------------------------------------- 2. 确认覆盖
$current = Invoke-Psql "SELECT 1 FROM pg_database WHERE datname = '$Database'" "postgres"
if ($current -eq "1") {
    $cnt = Invoke-Psql "SELECT count(*) FROM documents" $Database -Soft
    if (-not $cnt) { $cnt = "未知" }
    if (-not $Force) {
        Write-Host ""
        Warn "库 $Database 已存在（文档 $cnt 篇），恢复会用备份覆盖它，现有数据不可找回。"
        $answer = Read-Host "继续？输入 yes 确认"
        if ($answer -ne "yes") { Write-Host "已取消"; exit 0 }
    }
}

# ---------------------------------------------------------------- 3. 建空库
Step "重建数据库 $Database"
Invoke-Psql "DROP DATABASE IF EXISTS $Database WITH (FORCE)" "postgres" | Out-Null
Invoke-Psql "CREATE DATABASE $Database" "postgres" | Out-Null

# ---------------------------------------------------------------- 4. 灌数据
$remote = "/tmp/migrate_restore.dump"
docker cp $dump "$Container`:$remote"
if ($LASTEXITCODE -ne 0) { Fail "docker cp 拷贝备份失败" }

Step "pg_restore 开始（-j $Jobs 并行，98571 个分块含向量索引，预计 5~15 分钟）"
docker exec $Container pg_restore -U $DbUser -d $Database --no-owner --no-privileges -j $Jobs $remote
$restoreExit = $LASTEXITCODE
docker exec $Container rm -f $remote *> $null
# pg_restore 对「对象已存在」这类可忽略问题也返回 1，不能直接判死
if ($restoreExit -ne 0) { Warn "pg_restore 返回 $restoreExit（多为已存在对象的告警，以下面的校验为准）" }

# ---------------------------------------------------------------- 5. ANALYZE
# 索引建完不 ANALYZE，首查会慢到 10 秒——规划器以为表是空的，走顺序扫。
# 这一步失败不终止：数据已经在库里了，统计信息可以手动补。
Step "ANALYZE（刷新统计信息，不做的话首次查询会慢一个数量级）"
if ($null -eq (Invoke-Psql "ANALYZE" $Database -Soft)) {
    Warn "ANALYZE 失败，可手动执行：docker exec $Container psql -U $DbUser -d $Database -c ANALYZE"
}

# ---------------------------------------------------------------- 6. 校验
Step "校验恢复结果"
$sql = "SELECT (SELECT count(*) FROM documents WHERE deleted = 0), (SELECT count(*) FROM document_chunks), " +
       "(SELECT count(*) FROM document_chunks WHERE content_tsv IS NOT NULL), " +
       "(SELECT count(*) FROM pg_extension WHERE extname = 'vector'), " +
       "(SELECT count(*) FROM pg_indexes WHERE tablename = 'document_chunks' AND indexdef ILIKE '%hnsw%'), " +
       "pg_size_pretty(pg_database_size('$Database'));"
$verify = Invoke-Psql $sql $Database
$docCount, $chunkCount, $tsvCount, $hasVector, $hasHnsw, $dbSize = ($verify -split "\|")

Write-Host ""
Write-Host "恢复结果：" -ForegroundColor Cyan
Write-Host ("  文档数（未删除）    {0}" -f $docCount)
Write-Host ("  分块数              {0}" -f $chunkCount)
Write-Host ("  content_tsv 已回填  {0}" -f $tsvCount)
Write-Host ("  pgvector 扩展       {0}" -f $(if ($hasVector -eq "1") { "已安装" } else { "缺失！" }))
Write-Host ("  HNSW 向量索引       {0}" -f $(if ($hasHnsw -ge "1") { "已重建" } else { "缺失！" }))
Write-Host ("  库大小              {0}" -f $dbSize)

$fail = @()
if ([int]$docCount -lt 1000) { $fail += "文档数异常偏少" }
if ([int]$tsvCount -lt [int]$chunkCount) { $fail += "content_tsv 有缺口，关键词通道会漏召回" }
if ($hasVector -ne "1") { $fail += "pgvector 扩展缺失" }
if ([int]$hasHnsw -lt 1) { $fail += "HNSW 索引缺失，向量检索会退化为全表扫" }

Write-Host ""
if ($fail.Count -eq 0) {
    Write-Host "校验通过。接下来直接启动：" -ForegroundColor Green
    Write-Host "  java -jar target\Demo-0.0.1-SNAPSHOT.jar"
    Write-Host "（数据库 / Ollama / 重排 / 前端会由 DemoApplication 自己拉起来）"
} else {
    Write-Host ("校验未通过：" + ($fail -join "；")) -ForegroundColor Red
    Write-Host "常见原因：备份不完整、pg_restore 中途失败、或 Docker 内存不足导致 HNSW 建索引中断。" -ForegroundColor Yellow
    exit 1
}

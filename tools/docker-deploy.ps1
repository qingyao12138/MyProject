<#
.SYNOPSIS
    全 Docker 部署：容器跑 PG / 后端 / 重排 / 前端，Ollama 由宿主机单独提供。

.DESCRIPTION
    为什么 Ollama 不在容器里：
    7B 模型要 5GB 左右常驻内存，Docker Desktop 的 WSL2 默认只给宿主机一半
    （16GB 机器 → 7.4GB），叠上 PG + 后端 + 重排根本装不下，会报
    "error loading model: Cannot allocate memory"。放到宿主机跑，直接吃物理内存，
    GPU 也不用额外配 nvidia-container-toolkit。

    所以目标机需要两样东西：Docker Desktop + Ollama（模型只需一次，5.5GB 跟着项目走）。
    JDK / Node / Python 全都不需要装了。

.PARAMETER Action
    up      构建并启动容器，等后端健康后打印访问地址（默认）
    down    停止并删除容器（数据卷保留）
    restart 重启容器（不重新构建）
    build   只重新构建镜像，不启动
    logs    跟踪后端日志
    status  查看容器与 Ollama 状态
    reset   停止并删除数据库数据卷，下次 up 重新初始化（危险）

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\docker-deploy.ps1
#>
param(
    [ValidateSet('up', 'down', 'restart', 'build', 'logs', 'status', 'reset')]
    [string]$Action = 'up'
)

# 刻意用 Continue 而不是 Stop：本脚本大量调用 docker 这类 native 命令，
# PowerShell 5.1 在 Stop 模式下会把它们的 stderr（哪怕只是提示）当成致命错误抛出。
# 需要中断的地方都在下面显式判断 $LASTEXITCODE 后 exit。
$ErrorActionPreference = 'Continue'
# Invoke-WebRequest 默认会画进度条，在等后端健康时刷一屏噪音
$ProgressPreference = 'SilentlyContinue'
$root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
Set-Location $root

function Write-Step($text) { Write-Host "==> $text" -ForegroundColor Cyan }
function Write-Ok($text) { Write-Host "    $text" -ForegroundColor Green }
function Write-Warn($text) { Write-Host "    $text" -ForegroundColor Yellow }
function Write-Err($text) { Write-Host "    $text" -ForegroundColor Red }

function Test-Http([string]$url, [int]$timeoutSec = 3) {
    try {
        $r = Invoke-WebRequest -Uri $url -TimeoutSec $timeoutSec -UseBasicParsing -ErrorAction Stop
        return $r.StatusCode -eq 200
    }
    catch { return $false }
}

function Assert-Docker {
    Write-Step '检查 Docker'
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        Write-Err '未找到 docker 命令，请先安装 Docker Desktop：https://www.docker.com/products/docker-desktop/'
        exit 1
    }
    # 注意：这里不能用 2>&1 —— PowerShell 5.1 会把 native 命令的 stderr 当成
    # NativeCommandError 抛出，即使退出码是 0。只在 $LASTEXITCODE 上判断。
    docker info --format '{{.ServerVersion}}' > $null
    if ($LASTEXITCODE -ne 0) {
        Write-Err 'Docker 引擎未响应。请从开始菜单启动 Docker Desktop，等左下角显示 Engine running 后重试。'
        exit 1
    }
    # docker version 的组织结构和 docker info 不同：版本号在 .Server.Version 下
    $ver = docker version --format '{{.Server.Version}}'
    Write-Ok "Docker $ver"
}

function Assert-Ollama {
    Write-Step '检查宿主机 Ollama'
    $ok = $true

    # 1) 端口要在监听
    $listening = Get-NetTCPConnection -LocalPort 11434 -State Listen -ErrorAction SilentlyContinue
    if (-not $listening) {
        Write-Err 'Ollama 没在运行（11434 端口未监听）'
        Write-Warn '启动方式：开始菜单打开 Ollama，或命令行执行 ollama serve'
        Write-Warn '启动后重新跑本脚本'
        return $false
    }

    # 2) 必须监听 0.0.0.0，只监听 127.0.0.1 时容器连不进来
    $wildcard = $listening | Where-Object { $_.LocalAddress -eq '0.0.0.0' -or $_.LocalAddress -eq '::' }
    if (-not $wildcard) {
        Write-Err 'Ollama 只监听 127.0.0.1，容器访问不到（会报连接被拒）'
        Write-Warn '设置用户环境变量后重启 Ollama：'
        Write-Warn '  [Environment]::SetEnvironmentVariable("OLLAMA_HOST","0.0.0.0:11434","User")'
        $hostEnv = [Environment]::GetEnvironmentVariable('OLLAMA_HOST', 'User')
        if ($hostEnv) {
            Write-Warn "  当前已设置 OLLAMA_HOST=$hostEnv，但进程还没重新加载——重启 Ollama 即可"
        }
        $ok = $false
    }
    else {
        Write-Ok '监听 0.0.0.0:11434（容器可访问）'
    }

    # 3) 模型要在
    try {
        $tags = Invoke-RestMethod -Uri 'http://localhost:11434/api/tags' -TimeoutSec 5
        $names = @($tags.models | ForEach-Object { $_.name })
        foreach ($need in @('bge-m3', 'qwen2.5')) {
            # @(...) 不能省：Where-Object 只命中一条时返回的是字符串而不是数组，
            # 直接 $hit[0] 会取到首字符（表现为打印「模型 b」「模型 q」）
            $hit = @($names | Where-Object { $_ -like "$need*" })
            if ($hit.Count -gt 0) { Write-Ok "模型 $($hit[0])" }
            else {
                Write-Warn "缺少模型 $need，执行：ollama pull $need"
                $ok = $false
            }
        }
    }
    catch {
        Write-Warn '读取 /api/tags 失败，模型列表无法确认'
        $ok = $false
    }

    return $ok
}

function Assert-Assets {
    Write-Step '检查部署所需文件'

    $rerankModel = 'models\bge-reranker-base\model.onnx'
    if (Test-Path $rerankModel) {
        $size = [math]::Round((Get-Item $rerankModel).Length / 1MB)
        Write-Ok "重排模型  $rerankModel ($size MB)"
    }
    else {
        Write-Warn "缺少 $rerankModel —— 重排服务会启动失败，问答降级为特征重排，指标会悄悄掉"
    }

    $dump = 'migrate_out\student_rag.dump'
    if (Test-Path $dump) {
        $size = [math]::Round((Get-Item $dump).Length / 1MB)
        Write-Ok "数据库备份  $dump ($size MB)，首次启动会自动恢复"
    }
    else {
        Write-Warn "未发现 $dump"
        Write-Warn '数据库会建成空表：能登录、能看界面，但知识库里没有内容'
        Write-Warn '要带数据，先在旧机器跑 tools\migrate\export.ps1，把产物放到 migrate_out\ 下'
    }
}

function Assert-Ports {
    Write-Step '检查端口占用'
    # 8080/5173 被别的进程占住会导致容器起不来；5432 本来就被本项目旧容器占着，不算冲突
    foreach ($p in @(8080, 5173)) {
        $conn = Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($conn) {
            $procId = $conn.OwningProcess
            $name = (Get-Process -Id $procId -ErrorAction SilentlyContinue).ProcessName
            Write-Warn "端口 $p 已被 $name (PID $procId) 占用"
            if ($name -match 'java') { Write-Warn '看起来是本地 java -jar 起的后端，请先关掉它' }
            if ($name -match 'node') { Write-Warn '看起来是前端 vite dev server，请先关掉它' }
        }
    }
    Write-Ok '端口检查完成'
}

function Wait-Backend {
    param([int]$TimeoutSeconds = 300)
    Write-Step '等待后端就绪（首次启动要建连接池、加载索引，约 30 秒）'
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $dot = 0
    while ((Get-Date) -lt $deadline) {
        try {
            Invoke-WebRequest -Uri 'http://localhost:8080/api/auth/login' -Method Post `
                -Body '{}' -ContentType 'application/json' -TimeoutSec 5 -UseBasicParsing -ErrorAction Stop | Out-Null
            Write-Ok '后端已就绪'
            return $true
        }
        catch {
            # 400/401/403/405 都说明 Spring 已经在处理请求了，这就是「就绪」
            $code = $null
            if ($_.Exception.Response) { $code = [int]$_.Exception.Response.StatusCode }
            if ($code -in @(400, 401, 403, 405)) {
                Write-Ok '后端已就绪（8080 在响应请求）'
                return $true
            }
        }
        $dot++
        if ($dot % 10 -eq 0) { Write-Host "    仍在启动，已等待 $([int](300 - ($deadline - (Get-Date)).TotalSeconds))s" -ForegroundColor DarkGray }
        Start-Sleep -Seconds 2
    }
    Write-Warn "等待超时（$TimeoutSeconds 秒）。用下面这条看它卡在哪："
    Write-Warn '  docker compose logs --tail 80 backend'
    return $false
}

function Assert-BackendDeps {
    # 容器的 TCP 探活只能说明 JVM 活着，说明不了它能不能答问题。
    # 这个系统有四处依赖在容器外，任何一处缺失的表现都是「问什么都答不上来」，
    # 而且 Ollama 缺模型时并不会启动失败——它只是 /api/tags 为空，检索侧静默 400。
    # 所以部署完必须问一次 /api/health，把四个组件逐个打出来。
    Write-Step '后端依赖自检'
    try {
        $r = Invoke-RestMethod -Uri 'http://localhost:8080/api/health' -TimeoutSec 15 -ErrorAction Stop
    }
    catch {
        # 503 也会走到这里：响应体仍是我们需要的 JSON，取出来看
        $response = $_.Exception.Response
        if (-not $response) {
            Write-Warn '健康检查接口不可达，跳过依赖自检'
            return
        }
        $reader = New-Object System.IO.StreamReader($response.GetResponseStream())
        $r = $reader.ReadToEnd() | ConvertFrom-Json
        $reader.Close()
    }
    $data = $r.data
    foreach ($c in $data.components) {
        $line = "{0,-18} {1,-6} {2}" -f $c.name, $c.status, $c.detail
        switch ($c.status) {
            'UP' { Write-Ok $line }
            default {
                if ($c.critical) { Write-Host "  $line" -ForegroundColor Red }
                else { Write-Warn $line }
            }
        }
    }
    switch ($data.status) {
        'UP' { Write-Ok '依赖自检通过：问答链路完整' }
        'DEGRADED' { Write-Warn '依赖降级：能答，但效果会打折（见上方 DOWN 项）' }
        default { Write-Warn '关键依赖不可用，问答会失败。修好上面的 DOWN 项后重跑本脚本' }
    }
}

function Show-Containers {
    foreach ($svc in @('rag-postgres', 'rag-rerank', 'rag-ocr', 'rag-backend', 'rag-frontend')) {
        $state = docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' $svc 2>$null
        if ($LASTEXITCODE -eq 0 -and $state) {
            $color = if ($state -match 'healthy|running') { 'Green' } else { 'Yellow' }
            Write-Host ("  {0,-14} {1}" -f $svc, $state) -ForegroundColor $color
        }
        else { Write-Host ("  {0,-14} 未创建" -f $svc) -ForegroundColor DarkGray }
    }
}

function Show-Result {
    # 空行前置在字符串里，而不是先写一次 Write-Host ''：
    # native 命令（docker compose ps）的输出末尾不带换行，单独的空行容易被并进上一行
    Write-Host "`r`n---------------- 访问地址 ----------------" -ForegroundColor Cyan
    Write-Host '  前端页面    http://localhost:5173'
    Write-Host '  后端接口    http://localhost:8080/api'
    Write-Host '  依赖自检    http://localhost:8080/api/health  （DB/模型/重排/OCR 四项）'
    Write-Host '  重排服务    http://localhost:8010/health'
    Write-Host '  OCR 服务    http://localhost:8011/health   （上传扫描件时才用到）'
    Write-Host '  Ollama      http://localhost:11434   （宿主机进程）'
    Write-Host '------------------------------------------' -ForegroundColor Cyan
    Write-Host '  查看状态    docker compose ps'
    Write-Host '  查看日志    docker compose logs -f backend'
    Write-Host '  停止服务    powershell -ExecutionPolicy Bypass -File tools\docker-deploy.ps1 -Action down'
    Write-Host ''
}

switch ($Action) {
    'up' {
        Assert-Docker
        $ollamaOk = Assert-Ollama
        if (-not $ollamaOk) {
            Write-Host ''
            Write-Err 'Ollama 未就绪，先把它处理好再启动容器（否则能检索但生成会 500）'
            exit 1
        }
        Assert-Assets
        Assert-Ports

        # 镜像齐了就直接起（30 秒）；缺哪个才构建。
        # 以前无条件 --build，导致每次开机都要重跑 mvn / npm，平白多等几分钟。
        $need = @('student-rag-backend:latest', 'student-rag-frontend:latest', 'student-rag-rerank:latest')
        $existing = @(docker images --format '{{.Repository}}:{{.Tag}}' 2>$null)
        $missing = @($need | Where-Object { $existing -notcontains $_ })

        # 2>&1 + ForEach-Object：docker 的进度行是走 stderr 的，直接调用会被
        # PowerShell 当成 ErrorRecord 打成红色错误，看着像失败了其实一切正常。
        if ($missing.Count -eq 0) {
            Write-Step '启动容器（镜像已就绪，直接起）'
            docker compose up -d 2>&1 | ForEach-Object { Write-Host $_ }
        }
        else {
            Write-Step '构建并启动容器'
            Write-Warn "缺少镜像：$($missing -join '、')"
            Write-Warn '首次构建要下载 Maven / npm / pip 依赖，10~20 分钟；之后启动只要十几秒'
            docker compose up -d --build 2>&1 | ForEach-Object { Write-Host $_ }
        }
        if ($LASTEXITCODE -ne 0) {
            Write-Err 'docker compose up 失败，看上面的输出定位；常见原因是镜像拉取超时或端口冲突'
            exit 1
        }

        Wait-Backend | Out-Null
        Write-Host '容器状态：'
        Show-Containers
        Assert-BackendDeps
        Show-Result
    }

    'down' {
        Assert-Docker
        Write-Step '停止容器（数据卷保留，Ollama 是宿主进程不受影响）'
        docker compose down
        Write-Ok '已停止。下次 -Action up 直接接着用'
    }

    'restart' {
        Assert-Docker
        Write-Step '重启容器（不重新构建）'
        docker compose restart
        Wait-Backend | Out-Null
        Assert-BackendDeps
        Show-Result
    }

    'build' {
        Assert-Docker
        Write-Step '重新构建镜像（不启动）'
        docker compose build
        Write-Ok '构建完成'
    }

    'logs' { docker compose logs -f --tail 100 backend }

    'status' {
        Assert-Docker
        Write-Host '容器状态：'
        # 不用 docker compose ps：它的 IMAGE / COMMAND 列会挤在一起换行，
        # 命令列还会被截断成乱码。这里只打容器名 + 健康状态。
        Show-Containers
        Assert-Ollama | Out-Null
        Write-Host "`r`n端到端连通性："
        foreach ($t in @(
                @{ n = '前端 5173'; u = 'http://localhost:5173/' },
                @{ n = '重排 8010'; u = 'http://localhost:8010/health' },
                @{ n = 'OCR 8011'; u = 'http://localhost:8011/health' },
                @{ n = '后端依赖 8080'; u = 'http://localhost:8080/api/health' },
                @{ n = 'Ollama 11434'; u = 'http://localhost:11434/api/tags' })) {
            $r = if (Test-Http $t.u) { 'OK' } else { '不通' }
            $c = if ($r -eq 'OK') { 'Green' } else { 'Red' }
            Write-Host ("  {0,-16} {1}" -f $t.n, $r) -ForegroundColor $c
        }
    }

    'reset' {
        Assert-Docker
        Write-Host ''
        Write-Warn '这会删除数据卷 demo_postgres_data，知识库内容全部丢失。'
        Write-Warn '只有在「想用 migrate_out 里的 dump 重新初始化」时才需要这么做。'
        $answer = Read-Host '确认输入 yes 继续'
        if ($answer -ne 'yes') { Write-Ok '已取消'; exit 0 }
        docker compose down -v
        Write-Ok '已清空。下次 -Action up 会重新建库并按 dump 恢复'
    }
}

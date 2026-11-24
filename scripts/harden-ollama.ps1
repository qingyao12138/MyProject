# 限制 Ollama 11434 只允许本机与 Docker 访问（测评 SEC-06）
#
# 为什么不能简单地把 OLLAMA_HOST 改成 127.0.0.1：
#   后端跑在 Docker 容器里，通过 host.docker.internal 访问宿主机的 Ollama。
#   容器到宿主机走的是 vEthernet（WSL/Hyper-V）虚拟网卡，不是回环地址；
#   Ollama 只听 127.0.0.1 时，容器连不上，问答会全部降级为 503。
#
# 所以这里用 Windows 防火墙做"按接口隔离"：
#   - 阻断 Wi-Fi 接口上的 11434 入站（同网段的人打不开）
#   - 阻断"公用网络"配置文件上的 11434 入站
#   容器流量走 vEthernet（通常是"专用网络"、非无线接口），不受影响。
#
# 用法（必须管理员权限）：
#   pwsh -NoProfile -File .\scripts\harden-ollama.ps1
# 撤销：
#   pwsh -NoProfile -File .\scripts\harden-ollama.ps1 -Remove
#
# 复测：用另一台同 Wi-Fi 的设备访问 http://<本机WLAN IP>:11434/api/tags
#       应连接失败/超时；本机容器内问答仍正常。

param(
    [switch]$Remove
)

$ErrorActionPreference = 'Stop'

$isAdmin = ([Security.Principal.WindowsPrincipal] [Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole(
    [Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $isAdmin) {
    Write-Host '[FAIL] 需要管理员权限。请右键 PowerShell 7 -> 以管理员身份运行，再执行本脚本。' -ForegroundColor Red
    exit 1
}

$rules = @('RAG-Block-Ollama-WiFi', 'RAG-Block-Ollama-Public')

foreach ($name in $rules) {
    $existing = Get-NetFirewallRule -DisplayName $name -ErrorAction SilentlyContinue
    if ($existing) {
        Remove-NetFirewallRule -DisplayName $name -ErrorAction SilentlyContinue
    }
}

if ($Remove) {
    Write-Host '[OK] 已移除 Ollama 防火墙限制规则' -ForegroundColor Green
    exit 0
}

# 1) 无线接口入站阻断：同 Wi-Fi 的设备无法直连 11434
New-NetFirewallRule -DisplayName 'RAG-Block-Ollama-WiFi' `
    -Description '阻止同网段设备直连 Ollama 11434（容器走 vEthernet，不受影响）' `
    -Direction Inbound -Action Block -Protocol TCP -LocalPort 11434 `
    -InterfaceType Wireless -Profile Any | Out-Null

# 2) 公用网络配置阻断：咖啡厅/机场等不可信网络下也不暴露
New-NetFirewallRule -DisplayName 'RAG-Block-Ollama-Public' `
    -Description '公用网络下阻止访问 Ollama 11434' `
    -Direction Inbound -Action Block -Protocol TCP -LocalPort 11434 `
    -Profile Public | Out-Null

Write-Host '[OK] 已添加两条阻断规则：' -ForegroundColor Green
Write-Host '     - RAG-Block-Ollama-WiFi   （无线接口入站 11434）'
Write-Host '     - RAG-Block-Ollama-Public （公用网络入站 11434）'
Write-Host ''
Write-Host '请复测：' -ForegroundColor Cyan
Write-Host '  1) 另一台同 Wi-Fi 设备访问 http://<本机WLAN IP>:11434/api/tags 应失败'
Write-Host '  2) 本机浏览器/容器问答仍正常（后端经 host.docker.internal 访问）'
Write-Host ''
Write-Host '如需回滚：pwsh -NoProfile -File .\scripts\harden-ollama.ps1 -Remove'

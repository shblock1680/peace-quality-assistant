# 一键推送到 GitHub（在 PowerShell 里运行）
# 用法：  powershell -ExecutionPolicy Bypass -File D:\PeaceAssistantRepo\push.ps1 -User 你的GitHub用户名
param(
    [Parameter(Mandatory = $true)]
    [string]$User
)

$git = 'D:\Tools\MinGit\cmd\git.exe'
$repo = 'D:\PeaceAssistantRepo'
$url = "https://github.com/$User/peace-quality-assistant.git"

Write-Host "仓库目录: $repo" -ForegroundColor Cyan
Write-Host "远程地址: $url" -ForegroundColor Cyan
Write-Host ""
Write-Host "如果还没在 GitHub 上创建仓库，请先打开 https://github.com/new 创建空仓库：" -ForegroundColor Yellow
Write-Host "  名字 peace-quality-assistant，public，不要勾选 Add a README file" -ForegroundColor Yellow
Write-Host ""
Read-Host "确认已创建空仓库后按回车继续"

& $git -C $repo remote remove origin 2>$null
& $git -C $repo remote add origin $url
& $git -C $repo push -u origin main

Write-Host ""
Write-Host "推送完成。如果提示 Authentication failed：" -ForegroundColor Yellow
Write-Host "  Username 填 GitHub 用户名，Password 填 Personal Access Token（不是账号密码）" -ForegroundColor Yellow
Write-Host "  Token 生成地址: https://github.com/settings/personal-access-tokens/new" -ForegroundColor Yellow

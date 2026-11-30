# Push this repository to GitHub
# Usage:
#   powershell -ExecutionPolicy Bypass -File D:\PeaceAssistantRepo\push.ps1 -User YOUR_GITHUB_USERNAME
param(
    [Parameter(Mandatory = $true)]
    [string]$User
)

$git = 'D:\Tools\MinGit\cmd\git.exe'
$repo = 'D:\PeaceAssistantRepo'
$url = "https://github.com/$User/peace-quality-assistant.git"

Write-Host "Repo dir : $repo"
Write-Host "Remote   : $url"
Write-Host ""
Write-Host "If the empty repo does not exist yet, create it first:"
Write-Host "  https://github.com/new"
Write-Host "  name: peace-quality-assistant, Public, do NOT add README"
Write-Host ""
Read-Host "Press Enter when the empty repo is ready"

& $git -C $repo remote remove origin 2>$null
& $git -C $repo remote add origin $url
& $git -C $repo push -u origin main

Write-Host ""
Write-Host "If authentication fails:"
Write-Host "  Username = your GitHub username"
Write-Host "  Password = Personal Access Token (NOT your account password)"
Write-Host "  Create token: https://github.com/settings/personal-access-tokens/new"
Write-Host "  Permissions: Contents = Read and write, Metadata = Read-only"
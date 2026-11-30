# 上传到 GitHub 的操作说明

本目录已经是一个完整的 git 仓库（已 commit，分支 `main`）。
因为推送需要你的 GitHub 账号授权，最后一步需要你来执行。

## 方式一：命令行（推荐）

1. 在已登录的 Edge 里打开 <https://github.com/new>
   - Repository name：`peace-quality-assistant`
   - 选择 Public / Private
   - **不要**勾选 "Add a README file"（保持空仓库）
   - 点 Create repository

2. 在 PowerShell 里执行（把 `<你的用户名>` 换成你的 GitHub 用户名）：

```powershell
$git = 'D:\Tools\MinGit\cmd\git.exe'
& $git -C D:\PeaceAssistantRepo remote add origin https://github.com/<你的用户名>/peace-quality-assistant.git
& $git -C D:\PeaceAssistantRepo push -u origin main
```

3. 推送时会提示登录：
   - Username：你的 GitHub 用户名
   - Password：**Personal Access Token**（不是账号密码）

   没有 Token 的话：GitHub → Settings → Developer settings →
   Personal access tokens → Fine-grained tokens → Generate new token
   - Repository access：选 `peace-quality-assistant`
   - Permissions：Contents = Read and write，Metadata = Read-only

## 方式二：GitHub Desktop

1. 安装 GitHub Desktop，用已登录的账号 Sign in；
2. File → Add local repository → 选择 `D:\PeaceAssistantRepo`；
3. 右上角 Publish repository，填名字 `peace-quality-assistant`，选是否 Private，发布。

## 说明

- 仓库约 260MB，主要是 `releases/` 里的 42 个历史 APK，首次推送会比较慢；
- 如果只想保留关键版本，可以删掉 `releases/` 里部分文件后再推送；
- 推送完成后可以在仓库 Releases 页把最新 APK 挂成发行版。

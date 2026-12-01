# Peace画质助手

> 作者：**shblock1680** · 安卓端 Shizuku 免 root 游戏画质/帧率注入 + AI 助手 + 内置浏览器

一个自用的安卓工具：用 Shizuku 的 shell 身份向游戏配置目录写入 UE4 配置，解锁画质与帧率选项；
内置 AI 助手（可调用 shell 工具）、浏览器、多会话聊天、下载管理与主题定制。

## 功能

- **画质注入**：向 `Saved/Config/Android/EnjoyCJZC.ini` 写入 `[FansSwitcher]` 配置（画质上限 / 8 档帧率索引 / MSAA / LDR），写入后 `chmod 644`
- **root / Shizuku 双通道**：有 root 用 root 执行，否则退回 Shizuku shell；状态栏显示当前身份
- **AI 助手**：兼容任意 OpenAI 兼容接口（DeepSeek / 通义 / OpenRouter 等），支持拉取模型列表、切换模型
  - **纯聊天 / Agent** 两种工作区；Agent 可调用 `shell`、`read_file`、`write_file`、`list_files`、`app_action`（含导出安装包）
  - API Key 用 **Android Keystore AES-256-GCM** 加密落盘
- **多会话聊天**：会话列表（☰）切换、新建、删除；退出后回答继续并保存
- **内置浏览器**：Material You 首页（图标 + 搜索框）、网页浏览、下载
- **下载管理**：6 路分片并行、断点续传、暂停 / 继续 / 取消、实时速度；完成后发布到手机公共「下载」目录
- **主题**：Material You 动态取色（Android 12+）、6 种预设主题色、壁纸与卡片透明度、深浅色跟随系统
- **其他**：开屏公益广告（可关）、新手引导、Shizuku 激活教程视频、快捷启动游戏

## 截图

| 主界面 | 聊天 | 浏览器 | 下载 |
|---|---|---|---|
| ![](screenshots/main.png) | ![](screenshots/chat.png) | ![](screenshots/browser.png) | ![](screenshots/downloads.png) |

## 安装

1. 下载 `releases/` 里最新的 APK（或 Releases 页），侧载安装；
2. 安装 [Shizuku](https://shizuku.rikka.app/)，用无线调试启动；
3. 打开应用，授予 Shizuku 权限；
4. 完全退出目标游戏 → 点「一键提升画面」→ 启动游戏查看效果。

> 仅支持和平精英 / PUBGM 各服；Android 11+；无需 root（有 root 会优先使用）。

## 构建

- JDK 17、Gradle 8.13、AGP 8.13.2
- Android SDK Platform 35 / Build-Tools 35.0.0
- 依赖：appcompat 1.8.0、material 1.14.0、Shizuku API 13.1.5

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleDebug
```

## 版本历史

见 [CHANGELOG.md](CHANGELOG.md)，历史安装包在 [`releases/`](releases/)。

## 免责声明

本项目仅用于个人学习与技术研究。修改游戏配置可能违反游戏用户协议并带来封号风险，使用后果自负。
内置的 Shizuku 教程视频版权归 **bilibili@Oiiaio Cat** 所有，如有侵权请联系删除。

## License

MIT © shblock1680

## 致谢

- 液态玻璃折射算法思路来自 [shuding/liquid-glass](https://github.com/shuding/liquid-glass)（MIT）与
  [xiaofangstudio/liquid-glass-web](https://github.com/xiaofangstudio/liquid-glass-web)；
  本项目为原生 Android 的独立实现，未包含其源码。

## 第三方组件

- 液态玻璃折射着色器：Kyant0/AndroidLiquidGlass（Apache-2.0），见 [NOTICE](NOTICE)

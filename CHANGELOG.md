# 更新日志 · Peace画质助手

> 作者：**shblock1680**
> 项目最初名为「PUBG 画质助手」，v4.5 起更名为「Peace画质助手」。
> 历史安装包都在 [`releases/`](releases/) 目录，按版本号命名。

---

## v5.1

- 应用内署名作者 `shblock1680`（设置 → 帮助卡片底部）
- 整理并发布源代码与全部历史安装包

## v5.0 — Material You 系统风格

- 所有页面启用 `DynamicColors.applyToActivityIfAvailable()`，Android 12+ 跟随系统壁纸取色、跟随系统深浅色
- 卡片改用 M3 `colorSurfaceContainer` + `colorOutlineVariant` 1dp 描边、圆角 16dp
- 按钮恢复 M3 默认胶囊形状（Filled / Tonal）
- Android 12 以下退回应用内预设主题
- 主界面 AI 按钮保持固定蓝色

## v4.9 — API Key 加密存储

- 使用 Android Keystore 的 AES-256-GCM 加密 API Key，落盘只有 `api_key_enc` 密文
- 旧版明文 `api_key` 启动时自动迁移为密文并删除
- 加密失败时拒绝保存，绝不退回明文
- 修复 Keystore 不允许调用方自带 IV 的问题（改为由 Keystore 生成 IV）

## v4.8 — 会话删除 / 后台回答 / 开屏广告 / 教程视频

- 会话列表支持单条删除（打开 / 删除该会话）
- 聊天请求改用全局线程池，退出聊天页后继续回答，回来能看到结果
- 设置 → 帮助 → 清除全部聊天记录
- root / Shizuku 双通道：有 root 用 root，否则退回 Shizuku shell
- 内置 Shizuku 激活教程视频（版权：bilibili@Oiiaio Cat，如有侵权请联系删除）
- 开屏公益广告：反诈 / 节水 / 护眼 三个画面循环，右上角可跳过，设置可关闭
- Agent 新增 `export_apk`：把当前安装包导出到 `/sdcard/Download/`

## v4.7 — 多会话 + 下载到公共目录

- 会话存储改为 `files/chats/`（每会话一个 JSON + index.json）
- 左上角 ☰ 打开会话列表，可切换会话
- 「新会话」保留旧会话
- 下载完成后通过 MediaStore 发布到手机公共「下载」目录，记录 `content://` URI
- 旧版单文件聊天记录自动迁移

## v4.6 — 聊天记录持久化

- 聊天记录写入本地文件，进出聊天页自动恢复
- 新增「新会话」按钮（清空并重新开始）
- 修复退出聊天页后记录丢失的问题

## v4.5 — 更名

- 应用名由「PUBG 画质助手」改为「Peace画质助手」
- 主界面标题、浏览器首页标题同步更新

## v4.4

- 主界面 AI 按钮固定为蓝色（#5B9BFF），不随主题色变化

## v4.3

- 桌面图标上的「AI」徽章改为蓝色

## v4.2

- 新桌面图标：头盔图 + 右下角 AI 徽章（5 个密度 + 圆形图标）

## v4.1 — 新手引导

- 首次启动自动弹出 5 步引导：AI 助手 → 浏览器 → 目标游戏 → 一键提升画面 → 设置
- 遮罩高亮目标控件，支持上一步 / 下一步 / 跳过
- 设置 → 帮助 → 重看新手引导

## v4.0 — 浏览器首页重做

- 首页改为：顶部 App 图标 + 居中圆角搜索框 + 下载管理/设置入口
- 进入网页后切换为紧凑工具条（返回 / 地址 / 首页 / 下载）
- 返回键：能后退就后退，否则回首页

## v3.9 — 修复应用安装器无响应

- 补上 `REQUEST_INSTALL_PACKAGES` 权限
- 打开 APK 时显式 `grantUriPermission` 给目标安装器
- 修复不支持 Range 的服务器重试时重复写文件导致文件变大的问题

## v3.8 — 下载完成可打开

- 已完成任务新增「打开」按钮，点卡片也可
- FileProvider + 自建「选择打开方式」列表（系统 chooser 单目标时会直接进入）

## v3.7 — 多连接分片下载

- 探测 `Accept-Ranges` 后切分 6 段并行下载
- 每段独立进度，支持按段续传；失败自动重试
- 缓冲区 128KB → 256KB，请求头使用浏览器 UA
- 实测本地 128MB 文件 4.77 秒完成（约 28MB/s）

## v3.6 — 下载性能与兼容

- 缓冲区 32KB → 128KB
- 浏览器 UA / Accept / Accept-Encoding: identity / keep-alive
- 任务存盘频率降低

## v3.5 — 下载管理器

- 自研前台下载服务，支持进度、速度、暂停、继续、取消
- 系统 DownloadManager 不支持暂停，因此自研
- 列表只在状态变化时重建，修复按钮点击落空的问题

## v3.4 — 内置浏览器

- WebView 浏览器：地址栏、返回、进度、下载监听
- 支持 http/https、外链交给系统处理

## v3.3 — 工作区（纯聊天 / Agent）

- 输入框左侧「工作区」切换纯聊天 / Agent
- Agent 可调用工具：shell、read_file、write_file、list_files、app_action
- 工具调用过程在对话中实时显示

## v3.2

- 聊天页右上角新增「切换模型」，复用模型列表拉取逻辑

## v3.1

- 主界面左上角新增 AI 入口；未配置 API Key 时跳转设置页

## v3.0

- 模型列表拉取结果以状态行显示，支持选择模型

## v2.9

- 设置页新增「拉取模型列表」，支持任意 OpenAI 兼容接口

## v2.8

- 修复自己消息气泡文字颜色（蓝色气泡上几乎看不见）

## v2.7 — AI 接口与聊天

- 设置页配置接口地址 / API Key / 模型
- 新增聊天页（OpenAI 兼容 chat/completions）

## v2.6 — 深浅色与透明度

- 外观：跟随系统 / 浅色 / 深色
- 卡片不透明度滑块 40%–100%（壁纸模式生效）

## v2.5 — 壁纸

- 支持选择图片作为背景、移除壁纸
- 大图降采样、浅色模式白色蒙版

## v2.4

- 界面颜色改用主题属性，修复切换主题色不生效

## v2.3 — 设置页

- 新增设置页：6 种主题色、壁纸

## v2.2

- 注入状态行精简为「权限 · 属主 · 大小」

## v2.1

- 目标游戏卡片新增「启动游戏」快捷启动

## v2.0 — 精简版

- 移除「自定义参数」整块（画质/帧率/MSAA/LDR 面板）
- 仅保留一键提升画面、删除注入、自定义编辑
- APK 体积 7.69MB → 6.44MB

## v1.9

- 重写主界面布局，修复保存配置卡片位置错误

## v1.8

- 新增保存/载入配置方案

## v1.7

- 按钮文案改为「一键提升画面」

## v1.6

- 修正默认档位与按钮文案

## v1.5 — 关键修复

- payload 改为与实测生效文件完全一致的 10 行
- 帧率改为索引（1–8），画质上限只能写 4
- 移除多余的 `r.UserQualitySetting` 与 10KB `[FansCustom]`

## v1.4

- 内置工具完整 148 条 CVar payload（10KB）

## v1.3

- 写入后 `chmod 644`，修复游戏进程读不到 660 文件的问题

## v1.2

- 画质改为六档（流畅/均衡/高清/HDR高清/超高清/极清）
- 帧率改为五档（90/120/144/165/185）

## v1.1

- 新增自定义参数面板（画质 / 帧率 / MSAA / LDR）

## v1.0 — 初始版本

- 通过 Shizuku 向游戏 `Saved/Config/Android` 写入 `EnjoyCJZC.ini`
- 一键提升画面、删除注入、自定义编辑、运行日志

## v5.4 — 底栏全局化

- 液态玻璃底栏改为所有页面常驻（首页 / 浏览器 / AI / 设置 四个 tab）
- 移除主界面左上角「AI」「浏览器」与右上角「设置」按钮，统一从底栏进入
- 新手引导第 1、2、5 步的锚点改为底栏 tab

## v5.3 — root 通道

- 新增 root 桥机制：支持无 su 管理器但能拿到 root shell 的环境（userdev 模拟器 adb root）
- RootShell 降级顺序：`su -c` → root 桥 → Shizuku
- 主界面有 root 时显示「已获得 root 权限 · 可直接注入」

## v5.2 — 液态玻璃底栏

- 自绘 GlassBar：半透明玻璃渐变 + 左上柔光 + 1.2dp 渐变描边 + 投影 + 选中胶囊
- 底部 4 个入口：首页 / 浏览器 / AI / 设置，跟随 Material You 主题色

## v5.5 — 左右滑动切换

- 主界面支持左右滑动切换页面：左滑进入浏览器，右滑进入设置
- 滑动在 Activity 层用 GestureDetector 拦截，不影响内容滚动和按钮点击
- 切换时带滑动转场动画

## v5.6 — 全页面滑动切换

- 浏览器 / AI / 设置 / 下载页也支持左右滑动切换页面
- 滑动在 `Window.Callback` 层拦截，不受 WebView 横滑、输入框、列表手势影响
- 环形顺序：首页 → 浏览器 → AI → 设置 → 首页；右滑反向

## v5.7 — 跟手翻页 + 底栏固定

- 翻页改为跟手：拖动时内容随手指横向位移，松手按距离（22% 屏宽）或速度（700px/s）决定翻页/回弹
- 移除窗口层滑动转场，翻页动画只作用于内容层，**底栏始终固定不动**
- 新页面入场带偏移动画，衔接更自然

## v5.8 — 切换流畅度优化

- 底栏移除 `LAYER_TYPE_SOFTWARE` 与 `BlurMaskFilter` 阴影，改为两层低透明度圆角绘制，降低每帧开销
- 会话记录读取、崩溃日志读取移到后台线程，避免切页时主线程阻塞
- 松手立即启动目标页，不再等待出场动画；目标页入场动画改为 `post` 后执行
- 去掉边界阻尼与 VelocityTracker 未回收的问题

## v5.9 — 液态玻璃底栏（原生折射）

- 参考 [shuding/liquid-glass](https://github.com/shuding/liquid-glass)（MIT）与
  [xiaofangstudio/liquid-glass-web](https://github.com/xiaofangstudio/liquid-glass-web) 的 SDF 位移思路，
  在原生端重写（未直接移植网页代码）
- Android 13+ 使用 `RuntimeShader`(AGSL)：抓取底栏背后内容 → 圆角矩形 SDF → 沿法线边缘位移采样 → RGB 色散 + 内阴影 + 顶部高光
- Android 12 及以下退回渐变毛玻璃
- 背景抓取按滚动/布局节流（90ms 防抖 + 700ms 补抓），避免影响滑动性能

## v6.0 — 采用 AndroidLiquidGlass 折射着色器

- 底栏折射改用 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0）的
  `RoundedRectRefractionWithDispersion` AGSL 着色器：SDF + 圆角半径场 + 七通道色散
- 叠加纯 CSS 液态玻璃风格的高光条、内阴影、双层描边
- 新增 NOTICE 保留 Apache-2.0 版权声明
- Android 12 及以下仍退回渐变毛玻璃

## v6.1 — 叠加角度高光着色器

- 从 Catalog APK 的 `classes.dex` 中提取 `DefaultHighlightShaderString`（AGSL 常量），
  在底栏上加一层角度高光（angle=-0.85rad，falloff=2.2，白色 50%）
- 与 v6.0 的折射+色散组合，接近 Backdrop Catalog 的 Bottom tabs 效果
- 说明：APK 里的液态玻璃是编译后的 Compose 代码，无法直接复制；可复用的是其中的 AGSL 着色器字符串（Apache-2.0）

## v6.2 — 液态玻璃卡片（对照 Catalog 风格）

- 新增 `GlassCard`：自绘半透明玻璃（底色 + 顶部柔光 + 45° 高光条 + 内阴影 + 白色细边 + 外描边）
- 主界面 4 张卡片、设置页 5 张卡片全部换成玻璃卡片
- 主界面默认背景改为柔和渐变（无壁纸时也能衬托玻璃层次）
- 修复 `applyWallpaper` 把卡片强转 `MaterialCardView` 导致的启动崩溃

## v6.3 — 玻璃按钮 / 气泡 / 下载卡片 / 对话框

- 新增 `GlassButton`（继承 MaterialButton）：自绘玻璃底 + 45° 高光 + 内阴影 + 细边，按下 0.94 缩放、松手回弹（OvershootInterpolator）
- 全部布局按钮（主界面/设置/聊天/浏览器/下载/引导）换成 GlassButton
- 聊天气泡改为半透明玻璃（用户蓝 / AI 白，带 1dp 描边）
- 下载页卡片改为 GlassCard，操作按钮改为 GlassButton
- 新增 `GlassDialog`：玻璃确认框，替换「新会话 / 删除会话 / 清除聊天记录」的系统对话框

## v6.4 — 底栏果冻按压 + 选中胶囊滑动

- 点击底栏 tab 增加果冻动画：0.92 → 1.06 → 1.0（OvershootInterpolator 1.8）
- 选中胶囊在切页时从上一页的位置滑到新位置（340ms，OvershootInterpolator 1.2），跨 Activity 通过静态 lastTab 保持连续
- 胶囊位置改为跟随动画值绘制，不再瞬移

## v6.5 — 底栏滑动切页

- 在底栏区域左右滑动即可切换页面：松手后按位移（40dp）或速度（600px/s）判定
- 底栏起手时不拖动内容，避免页面在底栏下滑动造成割裂；内容区滑动仍保持跟手
- 与 tab 点击共用同一套胶囊滑动动画

## v6.6 — 流畅度专项优化

- 底栏玻璃层（折射/高光/描边/阴影）预渲染到位图，滑动时只贴图，不再每帧走 RuntimeShader
- 关闭 AGSL 折射着色器（软件位图缓存不支持，且是主要卡顿源），改用分层玻璃绘制
- GlassCard / GlassButton 的玻璃层同样缓存为位图，滚动时只贴图
- 壁纸解码加内存缓存（尺寸 or 修改时间不变则复用），并从 1600px 降到 1080px
- 底栏背景抓取关闭（250ms 防抖 + 1s 最小间隔仍太重），减少滚动时主线程负载

## v6.7 — 修复底栏滑动方向

- 底栏手势从窗口层（SwipePager）移到 GlassBar 内部：横向拖动时拦截事件、取消子 View 点击
- 左滑切下一个、右滑切上一个，位移不足 40dp 不触发（避免误触直接跳设置）
- SwipePager 遇到底栏起手的手势直接忽略，不再重复处理

## v6.8 — 切页滑入动画 + 取消环形滑动

- 底栏/点击切页时，新页面内容从对应方向滑入（底栏保持不动），用静态 pendingOffset 传递，Activity 复用时也生效
- 底栏滑动不再环形：首页右滑不动、设置左滑不动，避免"一右滑就跳到设置"
- 滑动判定仍为 40dp；点击 tab 与滑动手势互斥（拦截时子 View 收到 CANCEL）

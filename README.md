# AnimalChess（斗兽棋）

一个基于 Android + Jetpack Compose 开发的斗兽棋小游戏项目，支持人机对战、难度选择、卡通棋盘与音效体验。

## 项目简介

`AnimalChess` 是一个面向移动端的斗兽棋实现，目标是做出“规则完整 + 易上手 + 儿童友好”的游戏体验：

- 规则引擎按经典斗兽棋实现（河流、陷阱、兽穴、跳河、吃子克制等）
- 提供 AI 对手与多难度模式
- 采用卡通风棋盘与动物棋子素材
- 支持背景音乐与基础动画反馈（移动、吃子、待机）

## 当前功能

- **棋盘与地形**
  - 7 列 x 9 行棋盘
  - 双河道、双兽穴、双三陷阱布局
- **规则系统**
  - 基础走法：上下左右一格
  - 特殊规则：狮/虎跳河、鼠可下水、不能进己方兽穴
  - 吃子规则：大吃小、同级互吃、鼠吃象、象不能吃鼠、陷阱降级等
- **AI 对战**
  - 儿童 / 青少年 / 成人 三档难度
  - 成人模式使用更深层的搜索策略
- **视觉与交互**
  - 草地/河流/陷阱/兽穴贴图化渲染
  - 卡通动物棋子图标（象、狮、虎、豹、狼、狗、猫、鼠）
  - 移动脉冲、吃子闪烁与冲击波、棋子待机微动
- **音频**
  - 游戏内循环背景音乐（欢快儿童风）

## 技术栈

- Kotlin
- Android Gradle Plugin `7.4.2`
- Jetpack Compose（Material 3）
- MVVM（`ViewModel` + `GameUiState`）
- 自定义规则引擎 + AI 决策模块

## 运行环境

- Android Studio（建议 Giraffe / Hedgehog 及以上）
- JDK 11
- Android SDK 33
- 设备系统要求：Android 13+（`minSdk = 33`）

## 本地运行

1. 克隆仓库并使用 Android Studio 打开项目根目录。
2. 等待 Gradle 同步完成。
3. 选择模拟器或真机（Android 13+）。
4. 运行 `app` 模块。

命令行构建（Windows / PowerShell）：

```powershell
.\gradlew.bat assembleDebug
```

## 项目结构（核心）

```text
app/src/main/java/com/example/animalchess/
├─ game/                 # 棋盘模型、地形定义、规则与状态流转
├─ ai/                   # AI 选点与评估
├─ ui/game/              # Compose 界面与交互
└─ MainActivity.kt       # 应用入口（含背景音乐播放）
```

## 素材与版权

项目使用了外部图片与音频素材，来源与许可已整理在：

- `ASSET_ATTRIBUTION.md`

如需发布到应用市场，建议在应用“关于页”或仓库首页保留该版权说明。

## 后续可迭代方向

- 棋子改为真正的逐帧 sprite 动画（idle / walk / attack）
- 增加音效（落子、吃子、胜负）
- 新增双人本地对战模式
- 增加规则开关（自定义玩法）


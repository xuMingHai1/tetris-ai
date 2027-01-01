# Tetris AI

用 Java 27 和 JavaFX 27 实现的桌面俄罗斯方块。可以手动玩、让本地 AI 建议下一步，或按 F2 切换自动玩。默认离线运行，无需 API key。

## 快速开始

安装 JDK 27，在项目根目录运行以下命令。仓库自带 Maven Wrapper，首次构建会下载 Maven 3.9.16、JavaFX 27 和项目依赖。

Linux / macOS：

```bash
./mvnw javafx:run
```

Windows：

```bat
mvnw.cmd javafx:run
```

## 开始对局

| 操作 | 用法 |
| --- | --- |
| 开始或暂停 | 按 Esc，或在棋盘上按 Space |
| 调整等级 | 按 + 或 −，支持数字键盘 |
| 查看 AI 建议 | 手动对局中点击右侧「开启 AI 建议」，查看虚线落点和预计消行数 |
| 只执行一步 | 点击「按建议放这一块」，下一块仍由你控制 |
| 切换自动玩 | 按 F2，默认使用本地启发式策略 |

手动输入可打断 AI 动作。教练与自动玩互斥。更多设置见 [AI 模式与诊断](docs/ai.md)。

## 桌面设置

展开「设置与快捷键」可分别开关背景音乐、游戏音效和「减少界面动效」。点击右上角语言按钮或按 Ctrl + Tab 切换中英文。设置立即生效，正常退出时通过 JDK Preferences 保存到当前系统用户，下次启动自动恢复。首次启动使用中文，默认开启音乐和音效，保留完整动效。

若系统无法初始化音频库，游戏会禁用两个音频选项，保留之前的选择。自动化采集和基准测试不读取或写入个人设置。

## 项目结构

| Java 包 | 职责 |
| --- | --- |
| `core` | 方块、旋转、棋盘规则与 7-bag 生成器 |
| `game` | 对局状态、重力、计分、输入与 AI 动作执行 |
| `view` | JavaFX 棋盘、控制面板和动画 |
| `ai` | 读取快照、枚举可达动作、选择落点并生成计划 |
| `ai.benchmark` | 复用游戏规则，在无界面环境中比较策略 |

- [AI 决策架构](docs/architecture/ai-engine.md)
- [本地基准与 GitHub Actions](docs/benchmark.md)
- [UI V1 设计与交互](docs/design/ui-v1/README.md)

## 构建与测试

Linux / macOS：

```bash
./mvnw --batch-mode --no-transfer-progress verify
```

Windows：

```bat
mvnw.cmd --batch-mode --no-transfer-progress verify
```

## 质量检查

格式检查：

```bash
./mvnw spotless:check
```

SpotBugs：

```bash
./mvnw --batch-mode --no-transfer-progress -Pci-quality -DskipTests verify
```

PIT mutation testing：

```bash
./mvnw --batch-mode --no-transfer-progress -Pci-mutation verify
```

PIT 仅评估 `core` 包及其测试，mutation score 与 mutated-class line coverage 均要求至少 95%。
当前基线、存活变异分类和验证边界见 [核心变异测试说明](docs/testing/core-mutation.md)。

GitHub Actions 使用 GitHub 托管的 `ubuntu-24.04` Linux x64 runner 执行构建、SpotBugs、Gitleaks、PIT 和依赖安全检查。

本项目是开源的，不会写入和创建额外业务数据。

## 桌面应用打包

项目使用 JDK 27 自带的 `jpackage` 生成自包含桌面应用，不使用 GraalVM Native Image。原生安装包必须在目标操作系统上构建，不能跨平台生成。

Linux / macOS 默认生成 application image：

```bash
./scripts/package-app.sh
```

Linux 还可以在安装了相应系统打包工具后生成：

```bash
./scripts/package-app.sh deb
./scripts/package-app.sh rpm
```

macOS：

```bash
./scripts/package-app.sh dmg
./scripts/package-app.sh pkg
```

Windows：

```bat
scripts\package-app.cmd
scripts\package-app.cmd exe
scripts\package-app.cmd msi
```

产物位于 `target/jpackage/dist`。GitHub CI 在 GitHub 托管的 `ubuntu-24.04` runner 上验证 `app-image`，Windows/macOS 原生格式应在对应平台构建。

打包脚本显式覆盖 JDK 默认的 jlink options，不执行 `--strip-debug`，因此 Linux 构建不依赖额外安装 `binutils/objcopy`。

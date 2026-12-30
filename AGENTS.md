# Tetris AI Agent Guide

## Project Mission

本仓库当前是基于 Java 27 + JavaFX 27 的桌面俄罗斯方块项目。现有实现先保证游戏规则、状态和 UI 行为稳定；后续引入 AI 能力时，应建立清晰的游戏状态/决策边界，而不是把搜索、评估或自动控制逻辑直接耦合到 JavaFX View。

项目使用 Java Module System，模块名为 `xyz.xuminghai.tetris`。

## Source of Truth

GitHub 当前 default branch 是源码事实来源，不假设主分支名称固定。

开始新的开发或 Review 工作前：
- 先确认 repository 当前 default branch、最新 SHA 和相关 PR 状态。
- 已 merged / closed 的旧 PR branch 不再继续使用；从最新 default branch 新建短生命周期 branch。
- 历史聊天、旧代码片段、旧 ZIP、旧 branch 和旧 PR 仅作背景参考，不能覆盖当前源码。
- 如果源码、README、AGENTS 或未来的 architecture / ADR 文档冲突，必须明确指出，不静默猜测。

## Current Structure

- `xyz.xuminghai.tetris.core`：俄罗斯方块领域模型，包括 Cell、七种方块、移动、旋转、复制、共享 `BoardRules`，以及可注入的 `PieceGenerator` / deterministic `BagPieceGenerator`。这里应尽量保持与 JavaFX Scene/View 无关；当前颜色仍使用 JavaFX `Color`，修改该边界前需要评估兼容性和 AI/测试影响。
- `xyz.xuminghai.tetris.ai`：headless 决策边界。只消费不可变 `GameSnapshot`；snapshot 可携带运行时已知的 preview piece。`BoardSimulator` 统一生成合法 `PlacementCandidate`（动作、落地后棋盘和客观指标），并负责从真实 post-spawn gravity 边界计算 preview piece 的 deterministic one-piece outlook；具体 `TetrisAgent` 只负责从这些确定性事实中选择 `AiMove`。不得依赖 JavaFX Property、Animation、Audio、Robot 或 View。当前包含本地 `HeuristicTetrisAgent`、用于评估 deterministic next-piece 收益的 `NextPieceHeuristicTetrisAgent`，以及 opt-in 的 `JevTetrisAgent`；Jev 只在本地 heuristic 排序后的前 5 个合法候选中选择，并接收下一块的合法落点数量和本地最佳下一步 metrics，避免把全部合法落点或第二套游戏规则交给远程模型；`TypeSafeSystemOneClient` 只负责官方 HTTP API、JSON、认证和 429/529 重试；`AiDecisionExecutor` 负责在 virtual thread 上执行可能阻塞的 Agent、提供 heuristic fallback，并用 generation 标识最新请求。它不是通用 Agent/Plugin 框架。
- `xyz.xuminghai.tetris.ai.benchmark`：headless evaluation 工具。使用 seeded `BagPieceGenerator` 和生产 `BoardSimulator` / `PlacementCandidate` 推进状态；新方块在生成 AI snapshot 前必须先执行与 `GameWorld` 相同的一次初始自动 `downMove()`，保证候选可达性从相同坐标边界开始。记录 gameplay outcome、decision latency、fallback、board health 和 objective telemetry。BUILD_SHAPE 还记录逐局最佳 visual error / zero-forbidden required coverage / full-required forbidden intrusion；独立 `ShapeFeasibilityApplication` 可对固定 7-bag 序列执行 bounded construction search，并在找到 clean completion 时输出真实 `AiPlan` witness。clean witness 还会由 `ShapeWitnessConstraintAudit` 逐步对照 runtime top-5、Risk Controller、Safety Budget 与 greedy selection，以定位已知成功路径的第一阻断层。telemetry、feasibility search 和 audit 只用于评估，不能反向影响 gameplay decision。benchmark 不启动 JavaFX runtime，也不复制游戏规则或重新计算这些指标。
- `xyz.xuminghai.tetris.game`：游戏规则和运行状态，包括网格、计分、等级、时间线、输入动作和动画协作。规则变化应优先在这里表达，不把规则复制到 View。
- `xyz.xuminghai.tetris.view`：JavaFX 展示层。负责观察状态并渲染，不应成为游戏规则的第二事实来源。
- `xyz.xuminghai.tetris.util`：音频和版本等辅助能力。不要把业务规则沉淀为通用 util。
- `TetrisApplication` / `GameInputBindings`：JavaFX 应用启动和顶层输入装配。保持 bootstrap 职责，不把核心游戏算法堆积到入口类。
- `src/main/resources`：CSS、图片、音频和版本等运行资源。WAV 和图片按二进制资源处理。中英文界面文案由 `DashboardView` 维护。

AI 已通过 `GameSnapshot -> TetrisAgent -> AiMove` 建立最小边界。新增搜索深度、look-ahead 或其他算法时应复用该状态/动作契约，不把 JavaFX runtime 引入搜索路径，也不提前建立通用 Agent/Plugin/DSL 框架。

可选 AI 教练模式由 `GameWorld` 使用独立的本地 SURVIVAL heuristic 执行器生成建议，`ActionPlanSimulator` 提供消行前落点与消行后的客观事实；View 不重算规则。建议绑定当前方块 identity、rotation、坐标及请求 generation，状态改变即失效。单块执行复用原动作播放，保持自动玩关闭；重力改变后剩余动作若不再到达推荐落点则取消并更新建议，不能悄悄改放其它位置。教练与自动玩互斥，人工输入、暂停、关提示和关闭窗口清理对应工作。

## Build and Tooling

- JDK: 27
- JavaFX: 27
- Maven: 通过 Maven Wrapper 固定为 3.9.16
- 标准验证：
  `./mvnw --batch-mode --no-transfer-progress verify`
- SpotBugs：
  `./mvnw --batch-mode --no-transfer-progress -Pci-quality -DskipTests verify`
- PIT：
  `./mvnw --batch-mode --no-transfer-progress -Pci-mutation verify`

Windows 对应使用 `mvnw.cmd`。

Linux 的 `GoalWindowPreflightTest` 还需要 Git/Python 3：从当前提交建立独立干净 checkout，
嵌套执行 Wrapper `clean test-compile` 后运行普通 JVM verify-only，不执行游戏。
浅 checkout 缺少原协议 base 时只 fetch 固定 public commit；非 Linux 跳过该进程监督测试。

不要依赖开发机全局 Maven 版本；CI 和文档应优先使用 Wrapper。

## Development and Review Rules

- 未经用户明确授权，不直接 push default branch。
- 默认使用短生命周期 branch，并通过 Draft PR 交付。
- 一个 PR 尽量只处理一个主要问题，不混入无关重构、格式化或资源清理。
- PR 仍 open 且属于同一问题时，可以继续使用当前 branch；PR merged / closed 后停止使用旧 branch。
- 在用户已授权的连续 PR 开发循环中，最终提交的必需 CI 成功、独立 Review 无阻断、diff 范围正确且 GitHub 保护规则允许时，可正常 squash merge；不绕过保护规则或启用 auto-merge。其他范围仍须用户授权。
- GitHub inline comment 视为正式 Review 意见。接受则修改并说明；不接受则给出技术原因。用户已于 2026-10-22 授权：已修复、经最终提交独立复审确认且相关 CI 通过的讨论，可由 Codex 自行 Resolve；有争议或尚未完成验证的讨论保留。
- 创建或更新 PR 后检查最终 `default-branch...head` diff，确认没有 unrelated changes、误删资源或遗漏测试/文档。
- CI 失败先定位真实原因，不为让 CI 变绿而关闭检查或修改无关代码。

### 连续研究的自主决策（2026-10-27 用户授权）

- 在当前项目目标内，Codex 可自主比较、选择并接受有明确预算、仅限 test-only、无新增外部费用的离线研究设计。设计以 PR 记录证据、替代方案、推荐理由、实现范围、预算、成功与停止条件；最终独立设计 Review、适用 CI 通过并正常合并后，可继续实施，无须逐个新假设重复询问用户。实现的最终 revision 同样须独立 Review、适用 CI 通过，才可执行已登记诊断。
- 每项研究执行前冻结适用的节点/枚举/内存/墙钟预算、遍历与停止规则。预算耗尽、超时或负面结果按该项协议停止该假设，不自动追加投入、改排序/参数或换名重跑。结果完整性错误与正常 bounded miss 分开记录。
- 生产 API、默认玩法、通用 safety、冻结协议/原 guard、reserved 样本、新 population 或新增付费外部调用不在此授权内，须另行授权；已有专门授权仍按其原范围与协议执行。离线证书和 CI 通过不授予在线策略、#95/#96 或 runtime/default adoption 权限。
- 一个候选停止后，继续已有证据分析、替代研究设计或下一个已获准里程碑，不把候选停止当成项目暂停。只有确实越界或有外部阻塞且独立可做工作已完成时，才提交具体可评审结果和所需决策；无新输入时不重复发布报告、创建重复 PR 或重跑已通过检查。

## Design Principles

- 优先保持游戏规则与 UI 表现分离。View 可以订阅状态，但不要复制碰撞、计分、消行或方块状态转换规则。
- 优先使用 JDK / JavaFX 原生能力；已有项目能力能表达需求时，不增加只替代几行代码的新依赖或抽象。
- 小功能保持简单。只有存在真实复用、独立语义、复杂失败边界或测试价值时才提取 helper / abstraction。
- 修改 `core` 或 `game` 的状态语义时，必须考虑已有测试以及未来 AI 消费游戏状态的影响。
- 远程或可能阻塞的 AI 实现可以实现 placement-oriented `TetrisAgent` 或 action-native `AiPlanningAgent`，但都必须通过 `AiDecisionExecutor` 执行；不要在 JavaFX application thread 或 `GameWorld` 内直接进行网络 I/O。
- 远程 AI 的结果只能作用于它读取的原始 snapshot：应用前必须校验当前方块坐标仍完全一致；下一次自动下落若先到达，则必须先废弃远程 generation 并在状态变化前执行本地 fallback。手动输入优先并取消该方块的 pending remote decision。
- 人工键盘和 AI `AiPlan` 共用 `GameWorld` 的移动/旋转/下落方法；`GameKeyCodeAction` 只适配人工按住/连发，不是 AI 的键盘模拟入口。输入来源保留人工优先和音效语义。在重力前由 JavaFX 回调接收的 AI 计划逐步播放，重力仍可推进；如果活方块上的后续动作失效，从最新状态重新决策。玩家输入、暂停或关 AI 要取消剩余动作；hard drop 到底后仍走正常锁定/消行动画。只有重力 tick 上首次处理完成结果或执行本地 fallback 时，继续同步执行整套计划以保持既有 deadline 契约。
- 方块还在可见棋盘上方时，四格全不可见的合法移动/旋转也要按共享 `BoardRules` 接受；网格为空不意味着动作非法。被碰撞拒绝的旋转必须恢复内部方向与坐标，避免下一次 AI 重算在错误状态上继续。
- AI 策略不得自行重新实现碰撞、旋转、下落或消行规则；placement 候选合法性来自 `BoardSimulator`，action-native 路径合法性来自 `ActionStateSearch`，落地事实统一复用 `PlacementCandidate`/`BoardRules`。策略可以改变评分或选择方式，但不能建立第二套游戏规则。
- AI objective 层只能改变 deterministic reachable plan 的偏好，不能自行定义移动合法性、碰撞或消行。
- `BUILD_SHAPE` 必须基于生产 `resultingBoard` 的 post-row-clear occupancy 评分，不能维护第二套棋盘或伪造 settled-piece color。REQUIRED / FORBIDDEN / SUPPORT_ALLOWED 必须分开；clean completion 要求 REQUIRED 全命中且 FORBIDDEN 全空。当前 fixed HEART 单步 greedy 不代表颜色目标、自定义图案或 Jev 指令创作。
- 常规 BUILD_SHAPE 保留 heuristic top-5 与 SURVIVAL top-1 风险 baseline；所有非 baseline creative 候选必须通过相对 top-1 的 `ObjectiveSafetyBudget`。`ObjectiveRiskController` 只从 SURVIVAL top-1 结果选择风险档，不能由 objective candidate 反向调整 budget。STRICT / CONSERVATIVE / BALANCED 都保持 `additional holes == 0`，RISKY 仅用于 benchmark；DANGER 停止 creative deviation。
- creative safety policy 必须与 SURVIVAL/TUCK_HUNTER 通用 safety boundary 分开评估。不得从 feasibility beam search 复制 runtime planner、直接扩大 runtime reachable envelope、盲目增加 lookahead 深度、微调被否决的 continuation-count 比例，或凭 warning persistence / rank cap / aggregate 净收益直接采用 recovery policy。机会缺失或超出 budget 时回退 SURVIVAL。
- [研究索引](docs/research/README.md) 与 [详细记录](docs/research/ai-experiment-history.md) 保存已完成实验及否决证据。观测 extrema、hole 分类、continuation horizon、AUC 和 headless latency 不是 runtime 阈值或桌面保证。eventual baseline game result 仅作 evaluation label；候选 discriminator 必须冻结语义再做 fresh out-of-sample 验证，runtime adoption 同时通过 construction improvement 与 survival regression gate。
- Jev 必须通过 `TETRIS_AI_AGENT=jev` 或 `TETRIS_AI_AGENT=jev-action` 显式启用，`TYPESAFE_API_KEY` 仅作为凭据，不得因为 key 存在就自动开启远程调用；secret 不写入仓库、不输出到日志。远程 Choice 只能接收 deterministic reachability 之后的本地 heuristic shortlist（当前最多 5 个）；shortlist 复用 `HeuristicTetrisAgent` 的既有评分，不复制第二套权重。
- TypeSafe 当前没有 Java SDK，Java 集成使用 JDK `HttpClient` 调用官方 System One HTTP API；JSON 使用 Jackson 3，不手写 JSON parser。
- Benchmark 默认必须完全本地且 deterministic；真实 Jev benchmark 只能显式选择并使用环境变量 secret，CI 默认不得调用外部模型或消耗 provider quota。
- Benchmark 状态推进必须复用生产规则：placement 策略通过 `BoardSimulator`，action-native 策略通过 `ActionPlanSimulator`/`ActionStateSearch`，最终统一使用 `PlacementCandidate`/`BoardRules` 的结果；不得为 benchmark 单独实现旋转、碰撞、下落或消行规则。
- 不重新引入 GraalVM / GluonFX Native Image 的二进制和配置，除非出现明确的新打包需求并单独评审。
- 不把生成文件、IDE 状态、日志或本地环境文件提交到仓库。

## Tests and Quality

- 修改纯游戏规则时优先补充无 UI 的单元测试，使测试可以稳定运行且适合 PIT。
- 不为了覆盖率数字编写只验证 getter/setter 的低价值测试；重点覆盖移动、旋转、碰撞、消行、计分、状态转换和边界条件。
- JavaFX UI/动画测试只有在行为风险值得时才引入；避免为了测试而启动完整 UI Toolkit。
- SpotBugs 是静态质量门禁；发现问题时先判断真实缺陷或合理 false positive，再决定修代码或做最小范围排除。
- PIT 用于衡量核心规则测试是否能发现行为改变。不要通过扩大 excludes 来掩盖缺少测试。
- 修改 dependencies / build plugins 时检查 CI 的 dependency security 流程是否仍适用。

## CI / GitHub-hosted Runner

GitHub Actions 统一使用 GitHub 托管的 `ubuntu-24.04` Linux x64 runner，不依赖 Azure 自托管主机。

`Desktop AI Timing` 对同仓库、以 default branch 为目标且修改生产 AI / 游戏运行相关路径的 PR 自动进行 120 秒 JavaFX headless 采集；新的 revision 取消旧 run。它运行真实 `GameWorld` / `DashboardView`，在专用采集入口关闭音频，开启 AI 决策诊断，并上传原始日志、汇总、就绪／运行截图以及首次有上方格下移的消行中途截图（若发生）。自动 PR 固定 7-bag seed `1000`；手动 `workflow_dispatch` 可指定 1–900 秒及 signed 64-bit seed。专用入口通过 `GameWorld` 构造器注入独立的 `BagPieceGenerator`，`TETRIS_AI_TRACE_SEED` 默认 `1000`，seed 写入 `AI_TRACE_SESSION` 和解析摘要；普通游戏仍随机。相同 seed 保证方块序列，不保证 JavaFX 时序或最终轨迹相同。runner 的软件渲染和时钟只提供 Linux 观察值，不能视为 Windows 桌面重力 deadline 或显示缩放的保证。
该采集入口通过生产 `PreviewRescueActionPlanningAgent` 的 observer 记录 computed preview rescue；其计数可能包含已取消或重力回退后丢弃的计划，必须与 JavaFX 线程输出的实际 `AI_DECISION` outcome 区分。无 `AI_PREVIEW_RESCUE` 行的旧日志代表不可得，不代表 0 次。
采集前，专用 `UiInteractionApplication` 通过与普通入口共用的 `GameInputBindings` 验证真实 JavaFX control skin / Scene 按键分发、焦点恢复、按住快捷键、暂停提示和 AI 计划更新时的按钮位置，分别覆盖 950×850、750×700、1024×950。此检查使用独立 seeded world、关闭音频，失败直接阻止采集；事件分发检查不能替代操作系统实际键盘、输入法或屏幕缩放验证。
UI 采集还保存移动／落地中途、暂停（若未结束）、手动与展开快捷键后的底部截图，并用 750×700、减少动效和 1024×950 参考尺寸做独立短采集。固定版本的中文字体只加载到专用采集入口，普通应用继续使用系统字体；短采集日志不合并进 120 秒 AI timing 汇总。CSS 变更也触发此流程。
`AI_PLAYBACK` 仅在逐步播放计划到达终态时记录完成或打断原因；它与计划接收时的 `AI_DECISION` 是两个阶段。软下落与逐格硬下落同为 20 毫秒间隔，但最后一个软下落之后的终结 `HARD_DROP` 不再空等下一间隔，直接按正常路径锁定；重力先触底且剩余只有下落动作时记录 `gravity-landed` 并走正常锁定，它与 `completed` 一起计入完成比例。采集末尾未结束的播放和重力 tick 内同步执行的计划均不进入播放完成率分母。

运行时 preview rescue 仅作为 `TETRIS_AI_AGENT=action`、`TETRIS_AI_OBJECTIVE=build-shape`、`TETRIS_AI_PREVIEW_RESCUE=true` 三条件同时成立的显式 opt-in；默认行为不变。PREVIEW_ONLY benchmark 必须调用同一个生产 planner，并共用 SURVIVAL 候选排序与 preview 可达性事实；STRICT 仍是独立的 frozen-warning benchmark arm。异步结果的 snapshot/generation 与重力前 fallback 继续由 `AiDecisionExecutor` / `GameWorld` 负责；headless 延迟不等同桌面实时保证。

`.github/workflows/ai-benchmark.yml` 是手动/reusable benchmark 命令、参数校验和 artifact 收集的唯一维护位置；`.github/workflows/ai-benchmark-pr.yml` 是自动选择顺序与固定协议的事实来源。每个 revision 最多选一个 deterministic benchmark，新 push 取消旧 run；自动路径只接受以当前 default branch 为目标的 same-repository PR，不调用 Jev、不读取 provider secret。PR shape-feasibility 保持 viability depth 4 / beam 32 / greedy depth 24，深校准走手动 workflow。feasibility depth/beam 必须独立于 gameplay piece limit。保留各模式的逐 decision / game / witness / audit / recovery CSV artifact，不提交生成结果；target-aware counterfactual 必须显式标记。实验导航见 [研究索引](docs/research/README.md)。固定 HEART 阶段的 [验收协议](docs/research/heart-acceptance-v1.md) / [数值](docs/research/heart-acceptance-v1.json) 先于采集提交；自动 `heart-baseline` 在采集前 fetch 协议的 `production_base_sha`，拒绝除 `ai/benchmark` 测量层外的生产源码、资源与构建输入差异，并保存校验 SHA 证据；测量入口、runner、协议、解析器及共享 workflow 变更均选择此路径。它仅运行开发/校准 80 局并验证数据完整性，不以新候选的目标判定旧 baseline 失败。独立 validation 必须等设计与候选冻结、前置任务被接受，不得让 seed/最终结果进入在线策略。Jev 手动 workflow（含 compare）必须显式确认外部调用成本并存在 repository secret，单次最多 200 个潜在 decision。

GoalWindow 的 `scripts/*goal_window*.py`（包括对应测试）、test-only `GoalWindow*.java` 和固定 config 选择 `heart-terminal-paired`，专属与共享/其他路径混合时也只选此模式。仅共享测量/workflow/HEART 协议改动仍选择原 `heart-baseline`。两条路径在原生产 guard 前执行 HEART 与 GoalWindow 两套 Python 测试，任一失败即停止。
`heart-terminal-paired` 在 PR 和默认手动调用中仅执行完整 driver 的 clean-build/普通 JVM verify-only，不启动 warmup/population。最终整体 revision 的独立 Review、适用 CI 和冻结前置全部满足后，才可在当前 default branch 手动显式设置 `goal_window_collect=true`，固定 `games=80/max_pieces=1000/seed=20000`，由单直接 JVM 执行2700秒上限的双臂 session。失败不重试/不切 seed；checkout 外的完整目录（包括 INCOMPLETE/失败前缀、raw、manifest、环境、bundle、两份 envelope、原 baseline 与 prototype report）由 always artifact 保存。预检或原型门通过均不提供 runtime 权限。

由于仓库是 public repository：
- 自动 PR 工作流继续只接受同仓库 PR；迁移 runner 不扩大外部 fork PR 的执行范围。
- 保留 workflow 中对同仓库 PR 的限制，除非安全模型被明确重新设计。
- `ubuntu-24.04` 托管镜像提供 Docker（Gitleaks / OSV）、Python 3 和基本 Unix 工具；每个 job 使用独立临时环境，不依赖前一个 job 的本地文件。
- Java 由 `actions/setup-java` 安装；Maven 使用仓库 Wrapper。

## Source Code Comments

注释应解释职责、约束和非显然原因，而不是逐行翻译代码。

- 新增或修改核心类型时，检查类/方法 Javadoc 是否准确描述职责和重要行为。
- 旋转状态、网格边界、计分、动画/线程约束、JavaFX thread 要求等不容易从代码直接看出的语义，应在必要位置说明原因。
- 修改行为时同步更新失效注释。
- 不要求简单 getter、明显赋值都写模板注释。

## Documentation Impact

UI 改版采用用户已确认的 [UI V1 设计基准](docs/design/ui-v1/README.md)。该目录是开发交接资料，HTML 使用示例状态；不得将其碰撞、计分、按键或 AI 模式示意当作当前生产契约。实施前核对文档中的能力差异，并保持已确认的浅灰靛蓝与三栏方向。

Any change that alters architectural understanding must also evaluate its documentation impact.

判断标准：是否会改变后来者对系统结构、职责、依赖关系、运行方式或关键设计决策的理解？

- 普通 bugfix / 小型测试补充通常无需额外 architecture 文档。
- 包职责、AI 边界、游戏状态模型、运行方式、打包策略或关键依赖关系变化时，至少评估 README / AGENTS 是否需要同步。
- 只有重要、长期且需要保存决策背景的变化才考虑 ADR，不为了流程机械创建文档。

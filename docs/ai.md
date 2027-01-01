# AI 模式与诊断

## AI 教练：手动玩，获取本地建议

开始手动对局后，在右侧点击“开启 AI 建议”。靛蓝色填充虚线标出推荐落点，灰蓝色细框仍表示当前姿态的直落投影；右侧显示建议动作与模拟得到的预计消行数。建议使用本地生存 heuristic，不联网、不需要 API key，也不保证最优。

点击“按建议放这一块”仅播放当前块的动作，正常落地后下一块继续由你控制。人工操作随时打断播放；移动、旋转、重力推进后旧建议失效并更新，暂停、关闭建议、切换自动玩或关闭窗口都会清理建议。同一方块重算期间，棋盘上的虚线最多保留上次落点约 150 毫秒，新建议到达即替换。若重力使剩余动作无法到达原推荐位置，播放停止并重新建议，不悄悄改放其它位置。没有有效建议时按钮不可用。

Windows 包解压后启动 `Tetris.exe` 即可使用。验收顺序：手动开始 → 开启建议 → 核对虚线落点、动作和预计消行 → 单块执行 → 下一块手动移动；另检查执行中人工抢占、暂停／继续、关闭建议及 F2 切换自动玩。自动 JavaFX 检查与人工桌面验收分开记录，CI 通过不表示真实 Windows 显示缩放已验收。

## AI 自动玩

游戏运行后按 `F2` 切换 AI 自动玩。默认使用本地 one-ply heuristic agent；它在独立状态快照上枚举合法候选，并根据消行、堆叠高度、空洞和表面起伏评分。

项目还提供 `NextPieceHeuristicTetrisAgent` 作为纯本地 two-ply evaluation baseline：它使用与 Jev 相同的 top-5 当前候选和同一套 deterministic next-piece outlook，但不进行任何远程调用。该策略目前主要用于 benchmark，用来验证收益究竟来自 look-ahead 事实本身，还是来自 Jev 在这些事实之上的选择能力。

项目也支持 TypeSafe AI 的 Jev。`jev` 保留原有 placement-oriented 模式：`BoardSimulator` 生成合法 `PlacementCandidate`，本地 heuristic 只保留前 5 个安全候选，再由 Jev 做二次选择。`jev-action` 则使用 `ActionStateSearch` 先生成真实可达的 `AiPlan`，同样只把 heuristic 排名前 5 的安全候选交给 Jev，因此模型可以利用 `SOFT_DROP`、横移和双向旋转的组合路径，但仍不负责碰撞、旋转、下落或消行规则。两种 Jev 模式都会接收 deterministic next-piece outlook。远程结果只在方块仍保持原 snapshot 坐标时生效；如果下一次自动下落先发生，游戏会在状态变化前废弃远程结果并立即使用本地 heuristic fallback。手动输入会取消该方块尚未完成的远程决策。

远程 Jev 必须显式启用，并通过环境变量提供 API key；默认不会发生远程调用。`TETRIS_AI_AGENT` 当前支持 `heuristic`（默认）、`action`、`jev` 和 `jev-action`。其中 `action` 是完全本地的 deterministic action-native baseline。`action` 还支持独立的高层目标 `TETRIS_AI_OBJECTIVE`：`survival`（默认）完全保留现有行为；`tuck-hunter` 用于寻找/创造 action-only 机会；`build-shape` 则在同一 deterministic reachability + Risk Controller 边界内，持续让 resulting board 接近内置 Tetris-aware target。健康状态使用 `BALANCED (holes +0 / height +8 / bumpiness +8)`，普通状态使用 `CONSERVATIVE (0 / +4 / +4)`，高堆叠或 holes 较多时降为 `STRICT (0 / +0 / +2)`；`RISKY (holes +1)` 仍只用于 benchmark calibration，不会被 runtime controller 选择。当前非 survival objective 只支持 `TETRIS_AI_AGENT=action`；其它 agent 会明确拒绝该配置。

Linux / macOS：

```bash
TETRIS_AI_AGENT=jev-action TYPESAFE_API_KEY=<your-key> ./mvnw javafx:run
```

本地 Tuck Hunter：

```bash
TETRIS_AI_AGENT=action \
TETRIS_AI_OBJECTIVE=tuck-hunter \
./mvnw javafx:run
```

本地 BUILD_SHAPE（底部居中的 Tetris-aware `HEART`）：

```bash
TETRIS_AI_AGENT=action \
TETRIS_AI_OBJECTIVE=build-shape \
./mvnw javafx:run
```

仅为 BUILD_SHAPE 显式开启已知 preview 的即时救援（默认关闭）：

```bash
TETRIS_AI_AGENT=action \
TETRIS_AI_OBJECTIVE=build-shape \
TETRIS_AI_PREVIEW_RESCUE=true \
./mvnw javafx:run
```

若普通 BUILD_SHAPE 选中 SURVIVAL rank 1，但该动作使已知下一块无可见落点，AI 会按现有 SURVIVAL 顺序选择第一个能让下一块落下的替代动作；没有替代动作时保留原决策。后续决策仍从普通 BUILD_SHAPE 开始。配置仅接受 `true` / `false`，且仅适用于 `action + build-shape`。桌面继续通过异步 AI 执行器的 snapshot 校验和自动下落前 fallback 处理超时；headless 基准的延迟不能代替真实 JavaFX 时序验证。

方块尚在棋盘上方时，旋转可能暂时让四格全部不可见；只要按共享棋盘规则仍可放置，游戏会接受该操作并保留旋转状态，不要求当前帧必须有可见格。碰撞导致旋转失败时会同时恢复方块坐标和方向。

`BUILD_SHAPE` 当前只支持 fixed HEART occupancy 的单步 greedy 构造：`#` 为 REQUIRED，`.` 为 FORBIDDEN，`+` 为 SUPPORT_ALLOWED。clean completion 要求 REQUIRED 全部占用且 FORBIDDEN 全空。常规 planner 保留 SURVIVAL top-5、Risk Controller 和相对 top-1 的 Safety Budget，DANGER 时停止 creative deviation。颜色目标、自定义图案与 Jev 指令创作尚未实现。

Windows CMD：

```bat
set TETRIS_AI_AGENT=jev-action
set TYPESAFE_API_KEY=<your-key>
mvnw.cmd javafx:run
```

API key 不应写入仓库或配置文件。当前 Jev adapter 使用官方 `jev-latest` 模型和 `/v1/systemone` Choice API，对 HTTP 429 / 529 进行有限指数退避重试。

AI 决策不直接操作 JavaFX View；`GameWorld` 接收统一的 `AiPlan`。人工键盘和 AI 都使用 `GameWorld` 的同一组移动、旋转、下落方法；输入来源只区分人工输入优先和音效，AI 不模拟键盘按住/连发。在重力前完成的普通回调会在 JavaFX 线程上逐步执行这些动作：横移和旋转间隔约 45 ms，快速下落按约 20 ms/格显示，到底后立即经正常游戏流程锁定。重力仍正常推进，若导致某个动作失效则从当前方块重新决策；玩家输入、暂停或关闭 AI 会取消尚未执行的动作。仅当决策直到重力 tick 才完成或需要本地回退时，仍在 tick 内同步执行全套动作，保证既有的 deadline 语义。placement-oriented agent 会先通过 adapter 转换成 `AiPlan`，action-native agent 则可以直接返回动作序列。方块序列由独立的 7-bag generator 提供，并支持 seed，用于可重复测试和后续 benchmark。

详见 [AI 决策架构](architecture/ai-engine.md)。

## 桌面决策日志

桌面实测可额外设置 `TETRIS_AI_DECISION_TRACE=true`。控制台每个请求输出一行 `AI_DECISION`：`callback` 表示 JavaFX 回调在重力前接收计划并开始逐步播放，`gravity-ready` 表示结果在 tick 到来时已完成，`gravity-fallback` 表示 tick 到来时主决策仍未完成并使用本地回退；`cancelled` / `failed` / `fallback-failed` 也会记录。这些 outcome 表示计划被接收或回退，不保证整串动作最终完成。`elapsed_ms` 从提交到 JavaFX 处理或重力 tick，`fx_queue_ms` 在回调处理（含回调失败）时可用，其他路径为 `-1`，`fallback_ms` 是 tick 上同步回退的计算耗时。默认关闭；打印本身会影响 JavaFX 线程时序，观察值不能直接当作无诊断开销下的性能保证。

将开启诊断的一次桌面运行输出保存为日志后，可用 `java src/test/java/xyz/xuminghai/tetris/AiDecisionSummary.java ai-decision.log` 汇总各 outcome 数量、有效应用中的重力回退比例，以及完成时间、JavaFX 回调排队和同步回退耗时的 nearest-rank P95 / 最大值。Windows 使用相同命令。汇总程序忽略其他控制台行，遇到损坏的 `AI_DECISION` 行或没有诊断数据会报错。取消与失败单独计数，不进入回退比例分母。普通桌面入口仍使用随机序列；专用采集入口使用固定 seed，并在摘要中报告。相同 seed 只保证方块序列相同，JavaFX 调度、重力竞争和采集结束位置仍可能不同，不能将单次日志差异直接解释为策略收益。

Windows CMD 的一次采集示例（关闭游戏后再汇总）：

```bat
set TETRIS_AI_AGENT=action
set TETRIS_AI_OBJECTIVE=build-shape
set TETRIS_AI_PREVIEW_RESCUE=true
set TETRIS_AI_DECISION_TRACE=true
mvnw.cmd javafx:run > "%TEMP%\tetris-ai-decision.log" 2>&1
java src/test/java/xyz/xuminghai/tetris/AiDecisionSummary.java "%TEMP%\tetris-ai-decision.log"
```

同仓库 PR 修改生产 AI、游戏规则或 JavaFX 视图等相关路径时，GitHub Actions 的 **Desktop AI Timing** 会自动采集 120 秒，摘要写入 Actions 运行摘要，原始日志与汇总文件作为 artifact 保存 7 天；新提交会取消该 PR 上旧的采集任务。自动 PR 采集固定 7-bag seed `1000`；手动运行可指定 1–900 秒及 signed 64-bit `seed`。工作流使用 JavaFX 的 headless 平台和生产 `GameWorld` / `DashboardView`，仅采集入口关闭音频，固定开启 BUILD_SHAPE 的 preview rescue。这只代表 GitHub 托管 Linux runner 的 JavaFX 时钟和软件渲染环境，不能替代 Windows 桌面上的交互、音频或最终重力期限验证；较短的样本也未必遇到 preview 救援条件。

专用 `DesktopAiTimingApplication` 使用 `TETRIS_AI_TRACE_SEED`（默认 `1000`）创建独立的 `BagPieceGenerator`，通过 `GameWorld` 构造器注入。日志 `AI_TRACE_SESSION seconds=… seed=…` 和 Actions 摘要均保留实际 seed；旧日志缺失 seed 时显示 `unavailable`，损坏或拼接多个 session 的日志会报错。Windows 可设置 `TETRIS_AI_TRACE_SEED=1000`、`TETRIS_AI_TRACE_SECONDS=120`，并用 `mvnw.cmd -Dmain.class=xyz.xuminghai.tetris/xyz.xuminghai.tetris.DesktopAiTimingApplication javafx:run` 启动自动限时采集（同时保留上述 AI 与诊断环境变量）。该 seed 只影响专用采集入口，普通游戏继续随机生成方块。

采集入口还会输出 `AI_PREVIEW_RESCUE`，汇总 rank-1 检查、已知下一块不可恢复、找到替代动作的次数，以及检查和搜索耗时。这些是 AI 工作线程**算出的计划**；被重力 tick 废弃或取消的计划也可能计入，不能用它代替 `AI_DECISION` 的实际应用结果。旧日志没有此行时汇总显示 `unavailable`，不推断为零次救援。

开启 `TETRIS_AI_DECISION_TRACE=true` 后，逐步播放的 AI 计划结束时还会输出 `AI_PLAYBACK`：`completed` 表示动作执行完毕；`gravity-landed` 表示重力先使方块触底、剩余只有下落动作，直接走正常锁定；`blocked` 表示仍需其他动作但某步已不可执行、需重新决策；`piece-changed`、`manual`、`paused`、`ai-off`、`superseded` 分别标明其他打断原因。每条包含播放耗时、计划/已执行控制数和 AI 成功执行的下落格数（软下落与逐格硬下落，不含自然重力）。摘要的完成比例将前两种视为完成，只以**已记录终态的播放**为分母；采集结束时仍在进行的计划不计入，重力 tick 内同步执行的回退没有逐步播放记录。软下落每格间隔 20 毫秒，横移和旋转间隔 45 毫秒；最后一个软下落后若仅剩终结 `HARD_DROP`，立即执行终结动作并沿正常路径锁定，避免空等下一间隔。旧日志没有 `AI_PLAYBACK` 行时显示 `unavailable`。

受阻时还会输出 `AI_PLAYBACK_BLOCKED`，记录失效动作、方块类型、计划索引、动作序列和当前方块坐标，用于区分重力竞争与重复的非法控制路径。
汇总脚本忽略该受阻诊断行，但遇到格式损坏的 `AI_PLAYBACK` 终态行会报错，避免静默低估完成率分母。

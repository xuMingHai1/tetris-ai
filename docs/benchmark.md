# AI Benchmark

项目提供独立的 headless benchmark，不启动 JavaFX View、动画、音频或实时 gravity。placement-oriented 策略通过 `BoardSimulator` 的合法候选/resulting board 推进游戏；action-native 策略通过 `ActionPlanSimulator` 重放 `AiPlan`，后者继续复用 `ActionStateSearch`、`Tetris` 和 `BoardRules`。benchmark 不建立第二套 Tetris 规则。每个新方块在构造 AI snapshot 前都会先执行一次与 `GameWorld` 相同的初始自动 `downMove()`，保证 benchmark 与桌面运行时从相同坐标边界开始决策。

默认运行 1 局、最多 50 个方块、seed 从 1 开始，使用本地 heuristic：

```bash
./mvnw -Dmain.class=xyz.xuminghai.tetris/xyz.xuminghai.tetris.ai.benchmark.BenchmarkApplication javafx:run
```

可通过环境变量调整：

- `TETRIS_BENCHMARK_AGENT`: `heuristic`（默认）、`lookahead`、`jev`、`action`（deterministic action-native）、`tuck-hunter`（固定 risk profile）、`adaptive-tuck-hunter`、`build-shape`、`build-shape-preview`（benchmark-only 一步 preview lookahead）、`action-provenance`（纯本地 action-only 分布扫描）或 `jev-action`
- `TETRIS_BENCHMARK_GAMES`: 局数，默认 `1`
- `TETRIS_BENCHMARK_MAX_PIECES`: 每局最多方块数，默认 `50`
- `TETRIS_BENCHMARK_SEED`: 第一局 seed，后续每局递增，默认 `1`
- `TETRIS_BENCHMARK_RISK_PROFILE`: `strict` / `conservative`（默认）/ `balanced` / `risky`，仅影响 `tuck-hunter` benchmark
- `TYPESAFE_API_KEY`: `jev` / `jev-action` benchmark 必需

BUILD_SHAPE 还提供独立的 construction feasibility 入口。它不是 gameplay agent，不读取 `TETRIS_BENCHMARK_AGENT`；给定 seeded 7-bag 序列后，用真实 `ActionStateSearch -> PlacementCandidate -> BoardRules` 扩展可达棋盘，并用 bounded beam 保留搜索前沿：

```bash
TETRIS_BENCHMARK_GAMES=20 \
TETRIS_BENCHMARK_MAX_PIECES=24 \
TETRIS_BENCHMARK_SEED=1000 \
TETRIS_BENCHMARK_FEASIBILITY_BEAM_WIDTH=128 \
./mvnw -Dmain.class=xyz.xuminghai.tetris/xyz.xuminghai.tetris.ai.benchmark.ShapeFeasibilityApplication javafx:run
```

该模式若找到 clean completion，会输出逐 piece 的 `AiPlan` witness，并立即运行 runtime constraint audit 与 construction safety envelope；未找到只表示当前 depth / beam 预算没有找到构造路径。constraint audit 写入 `shape-witness-audit.csv`；成功路径的绝对 board-health 与 immediate continuation facts 写入 `construction-safety-envelope.csv`；同 future piece sequence 下的 witness-vs-SURVIVAL viability calibration 写入 `construction-viability.csv`。envelope extrema、greedy horizon 和 bounded-search horizon 都是 observed evidence，不应直接复制成新的安全阈值。

例如使用相同 seed 跑 10 局本地 heuristic：

```bash
TETRIS_BENCHMARK_GAMES=10 \
TETRIS_BENCHMARK_MAX_PIECES=500 \
TETRIS_BENCHMARK_SEED=1000 \
./mvnw -Dmain.class=xyz.xuminghai.tetris/xyz.xuminghai.tetris.ai.benchmark.BenchmarkApplication javafx:run
```

`jev` 与 `jev-action` benchmark 都会真实调用 TypeSafe API，因此会产生网络延迟和 token 使用量。Action-native Jev 可这样运行：

```bash
TETRIS_BENCHMARK_AGENT=jev-action \
TETRIS_BENCHMARK_GAMES=1 \
TETRIS_BENCHMARK_MAX_PIECES=50 \
TETRIS_BENCHMARK_SEED=1000 \
TYPESAFE_API_KEY=<your-key> \
./mvnw -Dmain.class=xyz.xuminghai.tetris/xyz.xuminghai.tetris.ai.benchmark.BenchmarkApplication javafx:run
```

输出包含每局 `pieces / lines / primary failures / fallback count / average and max decision latency`，以及局面健康度 `aggregate height / holes / bumpiness` 的 final / average / max。两种 Jev 模式都会汇总 confidence、token、candidate count、selected heuristic rank、top-1 agreement，以及相对本地 shortlist 第一名的 immediate metric delta。`jev-action` 还会在 shortlist 已经确定之后，按与 reachability benchmark 相同的 post-lock/post-row-clear outcome 口径标记哪些候选是旧 rotate-then-shift placement 路径无法达到的 action-only outcome，并统计候选占比与实际选择率；这个 provenance 只进入 telemetry，不发送给 Jev，也不参与排序。BUILD_SHAPE 除逐 decision telemetry 外，还输出逐局 `best_visual_error / max_required_with_zero_forbidden / min_forbidden_at_full_required / clean_completion`，aggregate summary 会统计 `games_error_le_8 / <=4 / ==0`，避免跨所有 decision 的平均 visual error 掩盖最佳构造状态。`compare-shape-guard` 额外用相同 seed 比较当前 runtime BUILD_SHAPE 与三档 benchmark-only construction guard，并输出 guard checked/rejected、selected survival rank、baseline/selected preview reachable outcomes 和 selected headroom。手动 workflow 会把这些数据分别保存为 artifact CSV。benchmark latency 是完整 agent 调用耗时，不模拟桌面游戏的实时 gravity deadline。

GitHub Actions 对同仓库、目标为当前 default branch 的 PR 自动选择最多一个相关 deterministic benchmark；新 revision 取消旧 run，外部 fork 和 Jev 不进入自动路径。选择顺序与固定参数以 [PR selector](../.github/workflows/ai-benchmark-pr.yml) 为准。

可从 GitHub Actions 手动运行 [AI Benchmark](../.github/workflows/ai-benchmark.yml)。普通 gameplay 默认 `20 games / 500 max pieces / seed 1000`，artifact 保留 30 天。常用模式包括 `compare-objective`、`compare-adaptive`、`compare-shape`、`shape-feasibility` 和 `preview-rescue-paired`。feasibility 使用独立 depth/beam 参数，不能把普通 gameplay 的 500-piece limit 当搜索深度。

Jev workflow 不会自动执行。选择 `jev`、`jev-action`、`compare` 或 `compare-action` 时必须同时：

1. 在 repository Actions secrets 中配置 `TYPESAFE_API_KEY`；
2. 显式勾选 `confirm_jev_cost`；
3. 保持单次潜在 decision 数 `games × max_pieces <= 200`。

这个限制用于避免误触发大量外部模型调用；普通 CI、push、PR 和定时质量检查都不会运行真实 Jev benchmark。

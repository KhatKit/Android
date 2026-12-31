# 工具发现对照测试

`AgentComparisonTest` 使用现有 Vibe `Replay.runIn`、`GenerationLoop` 和非流式 Chat Completions 提供商。在临时空项目中只向模型提供合成卡片、检索和模拟求助工具。不提供工作区读写、命令、设备或真实市场访问。两项离线回放验证计数和可达性，不能作为真实模型成绩。

## 显式开启

默认跳过 `compareLiveModel`。仅在确认费用预算后使用独立、限额的测试密钥。通过进程环境安全提供 `KHATKIT_EVAL_BASE_URL`（HTTPS 根地址，含版本前缀，不含 `/chat/completions`）、`KHATKIT_EVAL_MODEL` 和 `KHATKIT_EVAL_API_KEY`，勿提交凭据。一次对照包含 4 个任务，每项最多 5 次生成，每次请求输出上限 256 token。输入、推理等费用由服务商另计，客户端限制不等于金额上限。

```sh
KHATKIT_EVAL_OPT_IN=20x256 ./gradlew :app:testDebugUnitTest --tests '*AgentComparisonTest.compareLiveModel' --rerun
```

检查 JUnit 报告未跳过，再查看 `app/build/reports/vibe/live/<UUID>.json`。报告只写模型名、任务编号、终止状态和数值，不归档请求、密钥或自由文本。用完移除测试环境变量。

## 对照口径

- `static20` 模拟直接暴露前 20 张卡；`registry` 用生产工具注册中心动态加载 40 张卡。两组都可用 `khatkit__search_cloud_cards` 搜索或以 `run` 和 `args` 执行全部 40 张。此处对比工具暴露策略，不等同于运行两版完整 APK。
- 第 3、40 号站各测一次，交换先后顺序。票号固定，回执码随机；首次正确请求注入可重试错误。只有实际获得正确回执、准确回答且正常结束、无求助才算自主完成。人工干预计数为模拟求助或审批需求，不代表实际人类操作。
- `selection` 为选择当前目标工具或可用检索路径的次数占比，不评价参数正确性。`recovery` 是发生注入错误后成功取到回执的比例，未触发不算成功。分母为零、缺失用量时相应数值为 `null`；`tokens` 是各请求服务商报告的总量之和。
- 样本很小，只用于发现回归。真实项目修复、手机权限和 CLI 交互仍需分别验证。

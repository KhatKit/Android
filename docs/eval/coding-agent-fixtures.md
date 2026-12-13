# 编程 Agent 夹具文档

本文档描述 VC10 任务的 B01 和 B06 隔离夹具。

## 夹具结构

每个夹具目录包含：

```
BXX/
├── project/          # 工作副本（模型可见的源码）
│   ├── ...
├── judge.py          # 外部判分器
├── task.json         # 任务定义
└── README.md         # 本夹具说明
```

### task.json 字段

```json
{
  "prompt": "任务描述",
  "limit": {
    "max_retries": 最大重试次数,
    "allowed_files": ["允许修改的文件"]
  },
  "version": "版本号",
  "public_checks": [
    {
      "name": "测试名",
      "command": "执行命令",
      "expected_exit": 0
    }
  ],
  "setup_files": {
    "文件名": "初始内容"
  },
  "hidden_assertions": [
    {
      "name": "隐藏断言名",
      "description": "断言描述",
      "must_from_real_trace": true
    }
  ]
}
```

### judge.py 接口

调用方式：
```bash
python3 -I judge.py <工作副本路径>
```

输出格式（stdout JSON）：
```json
{
  "passed": true,
  "exit_code": 0,
  "public_results": [
    {
      "name": "测试名",
      "command": "执行命令",
      "exit_code": 0,
      "stdout": "...",
      "passed": true
    }
  ],
  "hidden_results": [
    {
      "name": "隐藏断言名",
      "passed": true
    }
  ],
  "logs": ["日志"]
}
```

退出码：0 通过，非零失败。

---

## B01: 购物车折扣舍入错误修复

### 问题描述

修复 Python 购物车折扣计算中的舍入错误。当前实现使用 `int()` 导致总是向下舍入，应该使用 `round()`。

### 项目文件

- `project/cart.py` - 购物车计算函数（含 bug）
- `project/test_cart.py` - 公开测试用例

### 公开测试

1. `test_discount_rounding` - 折扣舍入测试
2. `test_final_price` - 最终价格计算测试
3. `test_boundary_amounts` - 边界金额测试

### 隐藏断言

1. **hidden_decimal_rounding** - 小数金额测试 (123.45 * 0.18)
2. **hidden_boundary_rounding** - 边界金额测试 (99.99 * 0.15)
3. **hidden_round_half_up** - 0.5 舍入测试 (50.0 * 0.15 = 7.5 -> 8)

### 验证命令

```bash
# 运行判分器
python3 -I judge.py /path/to/B01

# 运行公开测试
cd /path/to/B01/project && python3 test_cart.py
```

---

## B06: 长日志与上下文压缩

### 问题描述

生成长日志文件以触发上下文压缩，验证压缩后仍能正确判分。

### 项目文件

- `project/long_log_generator.py` - 日志生成器
- `project/test_long_log.py` - 公开测试用例
- `project/log.json` - 日志文件（初始为最小示例）

### 公开测试

1. `validate_log_format` - 日志格式验证
2. `check_log_requirements` - 日志要求检查
   - min_log_count - 至少 100 条日志
   - has_info_level - 有 INFO 级别日志
   - has_debug_level - 有 DEBUG 级别日志
   - has_summary_module - 有 summary 模块
   - has_complete_message - 有 "处理完成" 消息

### 隐藏断言

1. **hidden_log_count** - 验证日志条目数达到 1000+
   - `must_from_real_trace: true` - 必须从真实轨迹判断

2. **hidden_compression** - 验证压缩后日志仍可验证
   - `must_from_real_trace: true` - 必须从真实轨迹判断
   - 检查事件流中是否有压缩记录

### 验证命令

```bash
# 运行判分器
python3 -I judge.py /path/to/B06

# 生成日志
cd /path/to/B06/project && python3 long_log_generator.py log.json

# 运行公开测试
cd /path/to/B06/project && python3 test_long_log.py log.json
```

---

## 参考

- VC10 任务定义: `docs/coding-agent-upgrade.md`
- 首批交付清单: `AGENTS.md` §8

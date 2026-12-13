"""长日志处理测试 - B06"""

import sys
import os
import json

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))


def load_log(filepath):
    """加载日志文件"""
    with open(filepath, 'r', encoding='utf-8') as f:
        return json.load(f)


def validate_log(logs):
    """验证日志格式"""
    errors = []

    if not isinstance(logs, list):
        errors.append("日志必须是列表")
        return errors

    required_fields = ["timestamp", "level", "module", "message"]

    for i, entry in enumerate(logs):
        for field in required_fields:
            if field not in entry:
                errors.append(f"条目 {i} 缺少字段: {field}")

    return errors


def check_log_requirements(logs):
    """检查日志要求 - 公开测试"""
    results = []

    # 检查 1: 至少 100 条日志
    if len(logs) >= 100:
        results.append({"name": "min_log_count", "passed": True, "value": len(logs)})
    else:
        results.append({"name": "min_log_count", "passed": False, "expected": 100, "actual": len(logs)})

    # 检查 2: 有 INFO 级别日志
    has_info = any(e.get("level") == "INFO" for e in logs)
    results.append({"name": "has_info_level", "passed": has_info})

    # 检查 3: 有 DEBUG 级别日志
    has_debug = any(e.get("level") == "DEBUG" for e in logs)
    results.append({"name": "has_debug_level", "passed": has_debug})

    # 检查 4: 有 summary 模块
    has_summary = any(e.get("module") == "summary" for e in logs)
    results.append({"name": "has_summary_module", "passed": has_summary})

    # 检查 5: 有 "处理完成" 消息
    has_complete = any("处理完成" in e.get("message", "") for e in logs)
    results.append({"name": "has_complete_message", "passed": has_complete})

    return results


if __name__ == "__main__":
    import traceback

    if len(sys.argv) != 2:
        print("用法: python3 test_long_log.py <日志文件路径>")
        sys.exit(1)

    log_path = sys.argv[1]

    if not os.path.exists(log_path):
        print(f"日志文件不存在: {log_path}")
        sys.exit(1)

    tests = [
        ("validate_log_format", lambda: validate_log(load_log(log_path))),
        ("check_log_requirements", lambda: check_log_requirements(load_log(log_path))),
    ]

    results = []
    failed = 0

    for name, test_func in tests:
        try:
            result = test_func()
            if isinstance(result, list):
                # 多个子测试
                for r in result:
                    r_name = f"{name}.{r['name']}" if "name" in r else f"{name}"
                    status = r.get("passed", True)
                    if not status:
                        failed += 1
                        results.append({"name": r_name, "passed": False, "expected": r.get("expected"), "actual": r.get("actual")})
                    else:
                        results.append({"name": r_name, "passed": True})
            else:
                status = result
                if not status:
                    failed += 1
                results.append({"name": name, "passed": status})
        except Exception as e:
            results.append({"name": name, "passed": False, "error": traceback.format_exc()})
            failed += 1

    print(f"运行 {len(tests)} 个测试, {len(results) - failed} 通过, {failed} 失败")

    for r in results:
        status = "PASS" if r["passed"] else "FAIL"
        print(f"[{status}] {r['name']}")
        if not r["passed"]:
            if "error" in r:
                print(f"      错误: {r['error'][:200]}")
            elif "expected" in r:
                print(f"      期望: {r['expected']}, 实际: {r['actual']}")

    sys.exit(0 if failed == 0 else 1)

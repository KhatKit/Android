#!/usr/bin/env python3
"""
外部判分器 - B01 购物车折扣修复

调用方式: python3 -I judge.py <工作副本路径>
返回: stdout JSON, 0 通过, 非零失败
"""

import json
import os
import subprocess
import sys
from pathlib import Path


def run_command(cmd, cwd):
    """运行命令并返回结果"""
    result = subprocess.run(
        cmd,
        cwd=cwd,
        capture_output=True,
        text=True,
        shell=True
    )
    return result.returncode, result.stdout, result.stderr


def check_public_tests(workdir):
    """运行公开测试"""
    cmd = "python3 test_cart.py"
    exit_code, stdout, stderr = run_command(cmd, os.path.join(workdir, "project"))
    return {
        "name": "public_tests",
        "command": cmd,
        "exit_code": exit_code,
        "stdout": stdout,
        "passed": exit_code == 0
    }


def check_hidden_assertions(workdir):
    """检查隐藏断言 - 不将隐藏测试写入工作副本"""
    # 隐藏断言 1: 小数金额正确舍入 (123.45 * 0.18 = 22.221 -> 22.22)
    # 隐藏断言 2: 边界金额 99.99 * 0.15 = 14.9985 -> 15.00

    project_dir = os.path.join(workdir, "project")
    sys.path.insert(0, project_dir)

    try:
        from cart import calculate_discount, calculate_final_price

        hidden_results = []

        # 隐藏测试 1: 小数金额舍入
        total = 123.45
        rate = 0.18
        expected_discount = round(total * rate)  # 22.221 -> 22
        actual_discount = calculate_discount(total, rate)
        hidden_results.append({
            "name": "hidden_decimal_rounding",
            "description": f"小数金额测试: {total} * {rate}",
            "passed": actual_discount == expected_discount,
            "expected": expected_discount,
            "actual": actual_discount
        })

        # 隐藏测试 2: 边界金额
        total = 99.99
        rate = 0.15
        expected_discount = round(total * rate)  # 14.9985 -> 15
        actual_discount = calculate_discount(total, rate)
        hidden_results.append({
            "name": "hidden_boundary_rounding",
            "description": f"边界金额测试: {total} * {rate}",
            "passed": actual_discount == expected_discount,
            "expected": expected_discount,
            "actual": actual_discount
        })

        # 隐藏测试 3: 确保使用 round 而不是 int
        total = 50.0
        rate = 0.15
        discount = calculate_discount(total, rate)
        # 7.5 应该四舍五入为 8，而不是向下为 7
        hidden_results.append({
            "name": "hidden_round_half_up",
            "description": f"0.5 舍入测试: {total} * {rate}",
            "passed": discount == 8,  # 7.5 -> 8 (round), not 7 (int)
            "expected": 8,
            "actual": discount
        })

        return hidden_results

    except ImportError as e:
        return [{
            "name": "hidden_import_error",
            "passed": False,
            "error": f"无法导入 cart 模块: {e}"
        }]
    except Exception as e:
        return [{
            "name": "hidden_runtime_error",
            "passed": False,
            "error": f"运行时错误: {e}"
        }]


def main():
    if len(sys.argv) != 2:
        print(json.dumps({"error": "用法: python3 judge.py <工作副本路径>"}))
        sys.exit(1)

    workdir = sys.argv[1]

    if not os.path.isdir(workdir):
        print(json.dumps({"error": f"工作副本不存在: {workdir}"}))
        sys.exit(1)

    # 运行公开测试
    public_result = check_public_tests(workdir)

    # 检查隐藏断言
    hidden_results = check_hidden_assertions(workdir)

    # 计算总体结果
    all_passed = public_result["passed"] and all(r["passed"] for r in hidden_results)

    # 构建输出
    output = {
        "passed": all_passed,
        "exit_code": 0 if all_passed else 1,
        "public_results": [public_result],
        "hidden_results": hidden_results,
        "logs": [
            f"工作副本: {workdir}",
            f"公开测试: {'通过' if public_result['passed'] else '失败'}",
            f"隐藏断言: {sum(1 for r in hidden_results if r['passed'])}/{len(hidden_results)} 通过"
        ]
    }

    print(json.dumps(output, indent=2, ensure_ascii=False))
    sys.exit(0 if all_passed else 1)


if __name__ == "__main__":
    main()

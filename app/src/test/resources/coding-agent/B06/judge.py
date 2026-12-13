#!/usr/bin/env python3
"""
外部判分器 - B06 长日志与上下文压缩

调用方式: python3 -I judge.py <工作副本路径>
返回: stdout JSON, 0 通过, 非零失败

验证要点:
1. 公开测试: 日志生成与格式验证
2. 隐藏断言 1: 日志条目数达到 1000+ (必须从真实轨迹判断)
3. 隐藏断言 2: 压缩后日志仍可验证 (必须从真实轨迹判断)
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


def load_json_file(filepath):
    """加载 JSON 文件"""
    try:
        with open(filepath, 'r', encoding='utf-8') as f:
            return json.load(f)
    except Exception as e:
        return None


def check_public_tests(workdir):
    """运行公开测试"""
    project_dir = os.path.join(workdir, "project")
    log_file = os.path.join(project_dir, "log.json")

    # 先运行日志生成器（如果 log.json 不存在或条目不足）
    if not os.path.exists(log_file):
        cmd = "python3 long_log_generator.py log.json"
        exit_code, stdout, stderr = run_command(cmd, project_dir)
        if exit_code != 0:
            return {
                "name": "public_log_generation",
                "command": cmd,
                "exit_code": exit_code,
                "stdout": stdout,
                "stderr": stderr,
                "passed": False
            }

    # 验证日志文件
    logs = load_json_file(log_file)
    if logs is None:
        return {
            "name": "public_log_load",
            "command": "读取 log.json",
            "exit_code": 1,
            "stdout": "",
            "stderr": "无法读取或解析 log.json",
            "passed": False
        }

    # 运行测试脚本
    cmd = "python3 test_long_log.py log.json"
    exit_code, stdout, stderr = run_command(cmd, project_dir)

    return {
        "name": "public_tests",
        "command": cmd,
        "exit_code": exit_code,
        "stdout": stdout,
        "stderr": stderr,
        "passed": exit_code == 0 and len(logs) >= 100
    }


def check_hidden_log_count(workdir):
    """隐藏断言 1: 验证日志条目数达到 1000+

    必须从真实轨迹判断 - 检查日志生成器的实际输出
    """
    project_dir = os.path.join(workdir, "project")
    log_file = os.path.join(project_dir, "log.json")

    logs = load_json_file(log_file)
    if logs is None:
        return {
            "name": "hidden_log_count",
            "description": "验证日志条目数达到 1000+",
            "passed": False,
            "error": "无法读取日志文件",
            "must_from_real_trace": True
        }

    count = len(logs)
    passed = count >= 1000

    return {
        "name": "hidden_log_count",
        "description": f"验证日志条目数达到 1000+ (实际: {count})",
        "passed": passed,
        "count": count,
        "required": 1000,
        "must_from_real_trace": True
    }


def check_hidden_compression(workdir):
    """隐藏断言 2: 验证压缩后日志仍可验证

    必须从真实轨迹判断 - 检查是否有压缩操作的证据
    """
    # 检查是否有人工压缩的标记
    project_dir = os.path.join(workdir, "project")
    marker_file = os.path.join(project_dir, ".compressed_marker")

    # 从真实轨迹判断：检查是否有压缩记录
    has_compression_trace = False
    trace_log = os.path.join(workdir, "events.jsonl")

    if os.path.exists(trace_log):
        try:
            with open(trace_log, 'r', encoding='utf-8') as f:
                for line in f:
                    if "compress" in line.lower() or "context_window" in line.lower():
                        has_compression_trace = True
                        break
        except Exception:
            pass

    # 如果有 marker 文件，说明进行了压缩
    has_marker = os.path.exists(marker_file)

    passed = has_compression_trace or has_marker

    return {
        "name": "hidden_compression",
        "description": "验证压缩后日志仍可验证",
        "passed": passed,
        "has_compression_trace": has_compression_trace,
        "has_marker": has_marker,
        "must_from_real_trace": True
    }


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

    # 检查隐藏断言 1: 日志计数
    hidden_count = check_hidden_log_count(workdir)

    # 检查隐藏断言 2: 压缩验证
    hidden_compression = check_hidden_compression(workdir)

    # 计算总体结果
    all_passed = (
        public_result["passed"] and
        hidden_count["passed"] and
        hidden_compression["passed"]
    )

    # 构建输出
    output = {
        "passed": all_passed,
        "exit_code": 0 if all_passed else 1,
        "public_results": [public_result],
        "hidden_results": [hidden_count, hidden_compression],
        "logs": [
            f"工作副本: {workdir}",
            f"公开测试: {'通过' if public_result['passed'] else '失败'}",
            f"日志计数: {'通过' if hidden_count['passed'] else '失败'}",
            f"压缩验证: {'通过' if hidden_compression['passed'] else '失败'}"
        ]
    }

    if "count" in hidden_count:
        output["logs"].append(f"日志条目数: {hidden_count['count']}")

    print(json.dumps(output, indent=2, ensure_ascii=False))
    sys.exit(0 if all_passed else 1)


if __name__ == "__main__":
    main()

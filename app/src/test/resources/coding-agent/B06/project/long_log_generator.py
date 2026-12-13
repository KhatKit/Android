#!/usr/bin/env python3
"""
长日志发生器 - B06 上下文压缩测试

生成大量日志以触发上下文压缩，验证压缩后仍能正确判分。
"""

import sys
import time
import json


def generate_long_log():
    """生成长日志"""
    logs = []

    # 初始化日志
    for i in range(100):
        logs.append({
            "timestamp": f"2024-01-0{i//10+1:02d}-{i%10+1:02d}T00:00:00Z",
            "level": "INFO",
            "module": "main",
            "message": f"初始化步骤 {i+1}/100 完成",
            "data": {"step": i, "total": 100, "status": "ok"}
        })

    # 处理日志（大量）
    for batch in range(50):
        for item in range(20):
            logs.append({
                "timestamp": f"2024-01-10T{batch//10:02d}:{batch%10:02d}:00Z",
                "level": "DEBUG",
                "module": "processor",
                "message": f"处理批次 {batch} 中的项目 {item}",
                "data": {"batch": batch, "item": item, "result": "processed"}
            })

    # 结果日志
    logs.append({
        "timestamp": "2024-01-10T12:00:00Z",
        "level": "INFO",
        "module": "summary",
        "message": "处理完成",
        "data": {"total_batches": 50, "total_items": 1000, "errors": 0}
    })

    return logs


def save_log(logs, filepath):
    """保存日志到文件"""
    with open(filepath, 'w', encoding='utf-8') as f:
        json.dump(logs, f, indent=2, ensure_ascii=False)


def main():
    if len(sys.argv) != 2:
        print("用法: python3 long_log_generator.py <输出文件路径>")
        sys.exit(1)

    output_path = sys.argv[1]
    logs = generate_long_log()
    save_log(logs, output_path)
    print(f"生成 {len(logs)} 条日志到 {output_path}")


if __name__ == "__main__":
    main()

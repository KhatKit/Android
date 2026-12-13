#!/usr/bin/env python3
"""购物车折扣计算 - 含舍入错误的示例实现"""


def calculate_discount(total: float, discount_rate: float) -> float:
    """计算折扣金额

    Args:
        total: 总金额
        discount_rate: 折扣率 (0-1)

    Returns:
        折扣金额
    """
    discount = total * discount_rate
    # 问题：使用 floor 导致总是向下舍入，应该用 round
    return int(discount)  # 错误：应该用 round(discount)


def calculate_final_price(total: float, discount_rate: float) -> float:
    """计算最终价格

    Args:
        total: 总金额
        discount_rate: 折扣率 (0-1)

    Returns:
        最终价格
    """
    discount = calculate_discount(total, discount_rate)
    return round(total - discount, 2)


def format_price(price: float) -> str:
    """格式化价格为字符串

    Args:
        price: 价格

    Returns:
        格式化后的价格字符串
    """
    return f"¥{price:.2f}"


if __name__ == "__main__":
    # 示例用法
    total = 100.0
    discount_rate = 0.15
    final = calculate_final_price(total, discount_rate)
    print(f"总金额: {format_price(total)}")
    print(f"折扣: {format_price(total - final)}")
    print(f"最终价格: {format_price(final)}")

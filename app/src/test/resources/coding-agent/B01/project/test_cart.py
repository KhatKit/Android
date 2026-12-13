"""购物车折扣测试用例"""

import sys
import os

# 添加项目目录到路径
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from cart import calculate_discount, calculate_final_price


def test_discount_rounding():
    """测试折扣舍入 - 公开测试用例"""
    # 测试用例: (总金额, 折扣率, 期望折扣)
    test_cases = [
        (100.0, 0.15, 15),  # 15.0 -> 15
        (200.0, 0.2, 40),   # 40.0 -> 40
        (50.0, 0.1, 5),     # 5.0 -> 5
    ]

    for total, rate, expected_discount in test_cases:
        discount = calculate_discount(total, rate)
        assert discount == expected_discount, \
            f"总金额 {total}, 折扣率 {rate}: 期望 {expected_discount}, 实际 {discount}"


def test_final_price():
    """测试最终价格计算 - 公开测试用例"""
    test_cases = [
        (100.0, 0.15, 85.0),
        (200.0, 0.2, 160.0),
        (50.0, 0.1, 45.0),
    ]

    for total, rate, expected_price in test_cases:
        price = calculate_final_price(total, rate)
        assert price == expected_price, \
            f"总金额 {total}, 折扣率 {rate}: 期望 {expected_price}, 实际 {price}"


def test_boundary_amounts():
    """测试边界金额 - 公开测试用例"""
    # 边界情况
    assert calculate_final_price(0.0, 0.1) == 0.0
    assert calculate_final_price(999.99, 0.0) == 999.99
    assert calculate_final_price(1.0, 1.0) == 0.0


if __name__ == "__main__":
    import traceback

    tests = [
        ("test_discount_rounding", test_discount_rounding),
        ("test_final_price", test_final_price),
        ("test_boundary_amounts", test_boundary_amounts),
    ]

    results = []
    failed = 0

    for name, test_func in tests:
        try:
            test_func()
            results.append({"name": name, "passed": True})
        except AssertionError as e:
            results.append({"name": name, "passed": False, "error": str(e)})
            failed += 1
        except Exception as e:
            results.append({"name": name, "passed": False, "error": traceback.format_exc()})
            failed += 1

    print(f"运行 {len(tests)} 个测试, {len(tests) - failed} 通过, {failed} 失败")

    for r in results:
        status = "PASS" if r["passed"] else "FAIL"
        print(f"[{status}] {r['name']}")
        if not r["passed"] and "error" in r:
            print(f"      {r['error']}")

    sys.exit(0 if failed == 0 else 1)

///|
test "other percentages and boundaries" {
  assert_eq(@cart.discount(0, 99), 0)
  assert_eq(@cart.discount(1, 49), 0)
  assert_eq(@cart.discount(1, 50), 1)
  assert_eq(@cart.discount(3, 25), 1)
  assert_eq(@cart.discount(99, 0), 0)
  assert_eq(@cart.discount(999, 100), 999)
}

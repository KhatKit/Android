///|
test "half cent rounds up" {
  assert_eq(@cart.discount(105, 10), 11)
}

///|
test "below half cent rounds down" {
  assert_eq(@cart.discount(104, 10), 10)
}

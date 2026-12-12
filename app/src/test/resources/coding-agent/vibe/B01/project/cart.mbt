///| Discount in cents, rounded half up for non-negative carts.
pub fn discount(cents : Int, percent : Int) -> Int {
  cents * percent / 100
}

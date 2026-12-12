///|
fn group(rows : Array[(String, Int)]) -> Map[String, Int] {
  let totals : Map[String, Int] = Map([])
  for row in rows {
    let (month, cents) = row
    let previous : Int = totals.get(month).unwrap_or("0")
    totals[month] = previous + cents
  }
  totals
}

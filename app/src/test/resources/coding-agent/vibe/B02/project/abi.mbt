///| The host writes one request and reads one response at a time.
fn address(bytes : Bytes) -> Int = "%identity"

///|
let buffers : Map[Int, Bytes] = Map([])

///|
pub fn kk_alloc(size : Int) -> Int {
  let bytes = FixedArray::unsafe_reinterpret_as_bytes(FixedArray::make(size, b'\x00'))
  let ptr = address(bytes)
  buffers[ptr] = bytes
  ptr
}

///|
pub fn kk_free(ptr : Int, _len : Int) -> Unit {
  buffers.remove(ptr)
}

///|
pub fn kk_init(_ptr : Int, _len : Int) -> Int { 0 }

///|
pub fn kk_shutdown() -> Int { 0 }

///|
pub fn kk_last_error() -> Int64 { 0L }

///|
pub fn kk_handle(ptr : Int, _len : Int) -> Int64 {
  let event = try! @json.parse(@utf8.decode_lossy(buffers[ptr][:]))
  guard event is { "payload": { "rows": data, .. }, .. } else { return 0L }
  let rows : Array[(String, Int)] = try! @json.from_json(data)
  let result = @utf8.encode(Json(group(rows)).stringify())
  let out = address(result)
  buffers[out] = result
  (out.to_int64() << 32) | result.length().to_int64()
}

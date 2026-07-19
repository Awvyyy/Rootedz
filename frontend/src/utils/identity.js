export function sameUsername(left, right) {
  if (typeof left !== 'string' || typeof right !== 'string') return false

  return left.toLowerCase() === right.toLowerCase()
}

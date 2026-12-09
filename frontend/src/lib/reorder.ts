/** A copy of the list with the item at `from` moved to index `to`. */
export function reorder<T>(list: T[], from: number, to: number): T[] {
  const copy = [...list]
  const [item] = copy.splice(from, 1)
  copy.splice(to, 0, item)
  return copy
}

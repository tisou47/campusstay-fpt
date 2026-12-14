/** DESIGN.md 5: an orange square mark plus the name. The mark is decoration; the name carries the meaning. */
export function Logo() {
  return (
    <div className="cs-logo">
      <span className="cs-logo-mark" aria-hidden="true" />
      CampusStay
    </div>
  )
}

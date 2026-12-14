import { Image, Space } from 'antd'
import { useEffect, useState } from 'react'
import { blobUrl } from '../api/client'

/** Inspection photos, fetched with the auth header (plain <img src> could not send it). */
export function PhotoThumbs({ ids }: { ids: string[] }) {
  const [urls, setUrls] = useState<(string | null)[]>([])
  const key = ids.join(',')
  useEffect(() => {
    let alive = true
    const made: string[] = []
    const list = key ? key.split(',') : []
    setUrls(list.map(() => null))
    // dòng 41: each photo on its own, so one that lands after the drawer closed is still revoked; a failed one is skipped.
    list.forEach((id, i) => {
      blobUrl(`/files/${id}`).then((u) => {
        if (!alive) return URL.revokeObjectURL(u)
        made.push(u)
        setUrls((prev) => prev.map((x, j) => (j === i ? u : x)))
      }).catch(() => undefined)
    })
    return () => {
      alive = false
      made.forEach((u) => URL.revokeObjectURL(u))
    }
  }, [key])
  if (!ids.length) return null
  return (
    <Image.PreviewGroup>
      <Space wrap>
        {urls.map((u, i) => u && <Image key={u} src={u} width={88} height={88} style={{ objectFit: 'cover' }} alt={`Ảnh ${i + 1}`} />)}
      </Space>
    </Image.PreviewGroup>
  )
}

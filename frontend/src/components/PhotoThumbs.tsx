import { Image, Space } from 'antd'
import { useEffect, useState } from 'react'
import { blobUrl } from '../api/client'

/** Inspection photos, fetched with the auth header (plain <img src> could not send it). */
export function PhotoThumbs({ ids }: { ids: string[] }) {
  // Tagged with the ids they belong to, so a new set of ids starts empty without a reset inside the effect.
  const [loaded, setLoaded] = useState<{ key: string; urls: Record<number, string> }>({ key: '', urls: {} })
  const key = ids.join(',')
  useEffect(() => {
    let alive = true
    const made: string[] = []
    const list = key ? key.split(',') : []
    // dòng 41: each photo on its own, so one that lands after the drawer closed is still revoked; a failed one is skipped.
    list.forEach((id, i) => {
      blobUrl(`/files/${id}`).then((u) => {
        if (!alive) return URL.revokeObjectURL(u)
        made.push(u)
        setLoaded((prev) => ({ key, urls: { ...(prev.key === key ? prev.urls : {}), [i]: u } }))
      }).catch(() => undefined)
    })
    return () => {
      alive = false
      made.forEach((u) => URL.revokeObjectURL(u))
    }
  }, [key])
  if (!ids.length) return null
  const urls = loaded.key === key ? loaded.urls : {}
  return (
    <Image.PreviewGroup>
      <Space wrap>
        {ids.map((_, i) => urls[i] && <Image key={urls[i]} src={urls[i]} width={88} height={88} style={{ objectFit: 'cover' }} alt={`Ảnh ${i + 1}`} />)}
      </Space>
    </Image.PreviewGroup>
  )
}

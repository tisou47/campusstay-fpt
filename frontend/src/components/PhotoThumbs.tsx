import { Image, Space } from 'antd'
import { useEffect, useState } from 'react'
import { blobUrl } from '../api/client'

/** Inspection photos, fetched with the auth header (plain <img src> could not send it). */
export function PhotoThumbs({ ids }: { ids: string[] }) {
  const [urls, setUrls] = useState<string[]>([])
  const key = ids.join(',')
  useEffect(() => {
    let alive = true
    const made: string[] = []
    Promise.all(key ? key.split(',').map((id) => blobUrl(`/files/${id}`)) : []).then((list) => {
      made.push(...list)
      if (alive) setUrls(list)
    }).catch(() => undefined)
    return () => {
      alive = false
      made.forEach((u) => URL.revokeObjectURL(u))
    }
  }, [key])
  if (!ids.length) return null
  return (
    <Image.PreviewGroup>
      <Space wrap>
        {urls.map((u, i) => <Image key={u} src={u} width={88} height={88} style={{ objectFit: 'cover' }} alt={`Ảnh ${i + 1}`} />)}
      </Space>
    </Image.PreviewGroup>
  )
}

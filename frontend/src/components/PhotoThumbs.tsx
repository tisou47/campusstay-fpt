import { Image, Space } from 'antd'
import { useEffect, useState } from 'react'
import { blobUrl } from '../api/client'
import { colors } from '../theme'

/** Inspection photos, fetched with the auth header (plain <img src> could not send it). */
export function PhotoThumbs({ ids }: { ids: string[] }) {
  // Tagged with the ids they belong to, so a new set of ids starts empty without a reset inside the effect.
  const [loaded, setLoaded] = useState<{ key: string; urls: Record<number, string | null> }>({ key: '', urls: {} })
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
      }).catch(() => {
        // Lát 29: a photo that failed says so, so nobody takes a missing photo for no photo.
        if (alive) setLoaded((prev) => ({ key, urls: { ...(prev.key === key ? prev.urls : {}), [i]: null } }))
      })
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
        {ids.map((_, i) => urls[i] === null ? (
          <div key={`lỗi-${i}`} role="img" aria-label={`Ảnh ${i + 1}: không tải được`}
            style={{ width: 88, height: 88, borderRadius: 8, background: colors.neutralBg, color: colors.neutral, fontSize: 12,
              display: 'flex', alignItems: 'center', justifyContent: 'center', textAlign: 'center', padding: 6 }}>
            Không tải được ảnh
          </div>
        ) : urls[i] && <Image key={urls[i]} src={urls[i]} width={88} height={88} style={{ objectFit: 'cover' }} alt={`Ảnh ${i + 1}`} />)}
      </Space>
    </Image.PreviewGroup>
  )
}

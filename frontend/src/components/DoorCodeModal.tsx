import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Input, Modal, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type DoorCodeStatus } from '../api/types'
import { validDoorCode, vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'

/** Enter or change a room's door code (slice 13 spec 3.2). The code is never shown back. */
export function DoorCodeModal({ room, onClose }: { room: { id: number; label: string } | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [code, setCode] = useState('')
  const { data: status } = useQuery({
    queryKey: ['door-code', room?.id],
    queryFn: () => api<DoorCodeStatus>(`/admin/rooms/${room!.id}/door-code`),
    enabled: room !== null,
  })
  const close = () => {
    setCode('')
    onClose()
  }
  const save = useMutation({
    mutationFn: () => api<void>(`/admin/rooms/${room!.id}/door-code`, json('PUT', { code })),
    onSuccess: () => {
      message.success('Đã đổi mã, đã báo cho sinh viên đang ở')
      qc.invalidateQueries({ queryKey: ['door-code'] })
      qc.invalidateQueries({ queryKey: ['tasks'] })
      close()
    },
    onError,
  })
  const invalid = code !== '' && !validDoorCode(code)
  return (
    <Modal title={`Mã cửa phòng ${room?.label ?? ''}`} open={room !== null} onCancel={close} okText="Lưu mã"
      onOk={() => save.mutate()} confirmLoading={save.isPending} okButtonProps={{ disabled: !validDoorCode(code) }} destroyOnHidden>
      <Typography.Paragraph type="secondary">
        {status?.hasCode
          ? `Đã có mã, cập nhật lúc ${status.updatedAt ? vnTime(status.updatedAt) : '—'} bởi ${status.updatedByName ?? '—'}`
          : 'Phòng chưa có mã'}
      </Typography.Paragraph>
      <Input
        inputMode="numeric"
        autoComplete="off"
        maxLength={8}
        placeholder="Mã mới, 4–8 chữ số"
        value={code}
        status={invalid ? 'error' : undefined}
        onChange={(e) => setCode(e.target.value.trim())}
        onPressEnter={() => validDoorCode(code) && save.mutate()}
      />
      {invalid && <Typography.Text type="danger">Mã gồm 4 đến 8 chữ số</Typography.Text>}
    </Modal>
  )
}

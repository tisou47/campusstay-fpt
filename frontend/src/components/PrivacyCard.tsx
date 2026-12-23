import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Input, Modal, Space, Typography } from 'antd'
import { useState } from 'react'
import { api, download } from '../api/client'
import { json, type PrivacyStatus } from '../api/types'
import { useApiError } from '../lib/useApiError'
import { fmtDateTime } from '../pages/TermsPage'
import { QueryState } from './ui/QueryState'

/** The notice, word for word the same as the app's (kế hoạch quyền riêng tư, "Chữ của thông báo"). */
const NOTICE: [string, string][] = [
  ['KTX giữ gì:', 'họ tên, MSSV, email trường, giới tính, khóa, ngành; câu trả lời khảo sát; đơn đăng ký, lượt ở, hóa đơn, khoản hoàn; số tài khoản nhận hoàn; lý do bạn viết trong các đơn; ảnh phòng khi nhận, trả, kiểm tra và sửa chữa; họ tên, quan hệ và năm sinh của người thân bạn đăng ký ngày gia đình (tự xóa, mặc định sau 90 ngày).'],
  ['Để làm gì:', 'xếp phòng, thu và hoàn tiền, sửa chữa, giải quyết khiếu nại.'],
  ['Ai xem được:', 'cán bộ KTX theo vai trò. Chỉ quản lý KTX thấy đủ số tài khoản của bạn.'],
  ['Giữ bao lâu:', 'số tài khoản nhận hoàn tự xóa sau khi không còn khoản nào cần hoàn một thời gian (mặc định 90 ngày). Phần còn lại giữ tới khi bạn xin xóa.'],
  ['Phần không xóa được:', 'hóa đơn và chứng từ tiền, lượt ở, các đơn đã gửi, ảnh làm bằng chứng, nhật ký hệ thống. Bản sao lưu cũ tự hết hạn sau 30 ngày.'],
  ['Quyền của bạn:', 'xem và tải dữ liệu của mình trên web, gửi yêu cầu xóa dữ liệu.'],
]

const CONFIRM = 'Nếu được duyệt, họ tên, email, khảo sát và số tài khoản của bạn bị xóa. Bạn không đăng nhập được nữa và không khôi phục được. '
  + 'Hóa đơn, lượt ở, ảnh và nhật ký vẫn được giữ kèm MSSV.'

const KEY = ['me', 'privacy']

/** Hồ sơ sinh viên, "Dữ liệu của tôi": the notice, the download, and a request to erase. */
export function PrivacyCard() {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [asking, setAsking] = useState(false)
  const [reason, setReason] = useState('')
  const query = useQuery({ queryKey: KEY, queryFn: () => api<PrivacyStatus>('/me/privacy') })
  const done = (text: string) => {
    message.success(text)
    qc.invalidateQueries({ queryKey: KEY })
  }
  const read = useMutation({
    mutationFn: (version: string) => api('/me/privacy/notice', json('POST', { version })),
    onSuccess: () => done('Đã ghi nhận'),
    onError,
  })
  const erase = useMutation({
    mutationFn: () => api('/me/privacy/erasure', json('POST', { reason: reason.trim() || null })),
    onSuccess: () => {
      setAsking(false)
      setReason('')
      done('Đã gửi yêu cầu. Quản lý KTX sẽ quyết định.')
    },
    onError,
  })
  const save = useMutation({ mutationFn: () => download('/me/privacy/export', 'du-lieu-cua-toi.json'), onError })

  return (
    <Card title="Dữ liệu của tôi">
      <QueryState query={query} errorText="Không tải được thông tin về dữ liệu của bạn.">
        {(p) => (
          <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
            <div>
              <Typography.Title level={5} style={{ marginTop: 0 }}>Thông báo về dữ liệu cá nhân</Typography.Title>
              {NOTICE.map(([head, body]) => (
                <Typography.Paragraph key={head} style={{ marginBottom: 8 }}><strong>{head}</strong> {body}</Typography.Paragraph>
              ))}
              {p.readVersion === p.noticeVersion && p.readAt
                ? <Typography.Text type="secondary">Bạn đã đọc thông báo này lúc {fmtDateTime(p.readAt)}.</Typography.Text>
                : <Button type="primary" loading={read.isPending} onClick={() => read.mutate(p.noticeVersion)}>Tôi đã đọc</Button>}
            </div>
            <Button loading={save.isPending} onClick={() => save.mutate()}>Tải dữ liệu của tôi</Button>
            {p.erasure?.status === 'PENDING' && (
              <Alert type="info" showIcon title="Đang chờ quản lý KTX duyệt yêu cầu xóa dữ liệu" description={`Gửi lúc ${fmtDateTime(p.erasure.requestedAt)}.`} />
            )}
            {p.erasure?.status === 'REJECTED' && (
              <Alert type="warning" showIcon title="Yêu cầu xóa dữ liệu bị từ chối"
                description={<span style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>Lý do: {p.erasure.note}</span>} />
            )}
            {p.erasure?.status !== 'PENDING' && (
              <>
                {p.blockers.length > 0 && (
                  <Alert type="warning" showIcon title="Chưa gửi yêu cầu xóa được vì:"
                    description={<ul style={{ margin: 0, paddingLeft: 18 }}>{p.blockers.map((b) => <li key={b}>{b}</li>)}</ul>} />
                )}
                <Button danger disabled={p.blockers.length > 0} onClick={() => setAsking(true)}>Yêu cầu xóa dữ liệu</Button>
              </>
            )}
          </Space>
        )}
      </QueryState>
      <Modal title="Yêu cầu xóa dữ liệu?" open={asking} onCancel={() => setAsking(false)} okText="Gửi yêu cầu"
        okButtonProps={{ danger: true }} confirmLoading={erase.isPending} onOk={() => erase.mutate()}>
        <Typography.Paragraph>{CONFIRM}</Typography.Paragraph>
        <Input.TextArea rows={3} maxLength={500} showCount style={{ marginBottom: 24 }} placeholder="Lý do (không bắt buộc)" aria-label="Lý do (không bắt buộc)"
          value={reason} onChange={(e) => setReason(e.target.value)} />
      </Modal>
    </Card>
  )
}

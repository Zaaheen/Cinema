
import { useEffect, useRef, useState } from 'react'
import { Html5QrcodeScanner } from 'html5-qrcode'
import { apiClient } from '../../api/client'

function TicketCheckInPage() {
    const [ticket, setTicket] = useState(null)
    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')
    const [scannerKey, setScannerKey] = useState(0)

    // Ngăn camera gửi cùng một mã QR nhiều lần
    const processingRef = useRef(false)

    useEffect(() => {
        const scanner = new Html5QrcodeScanner(
            'ticket-qr-reader',
            {
                fps: 10,
                qrbox: {
                    width: 250,
                    height: 250,
                },
                rememberLastUsedCamera: true,
            },
            false
        )

        scanner.render(
            async (decodedText) => {
                if (processingRef.current) return

                processingRef.current = true
                setLoading(true)
                setError('')
                setTicket(null)

                try {
                    // Gửi mã vé vừa quét lên backend
                    const response = await apiClient.post(
                        `/staff/ticket-checkins/${encodeURIComponent(decodedText)}`
                    )

                    const data = response.data?.data ?? response.data
                    setTicket(data)

                } catch (err) {
                    const message =
                        err.response?.data?.message ||
                        err.response?.data?.error ||
                        'Không thể xác nhận vé. Vui lòng kiểm tra lại.'

                    setError(message)

                } finally {
                    setLoading(false)

                    // Dừng camera sau khi đã xử lý mã QR
                    scanner.clear().catch(() => {})
                }
            },
            () => {
                // Bỏ qua lỗi khi camera chưa nhận diện được QR
            }
        )

        return () => {
            scanner.clear().catch(() => {})
        }
    }, [scannerKey])

    function scanNextTicket() {
        setTicket(null)
        setError('')
        setLoading(false)
        processingRef.current = false

        // Tạo lại vùng quét QR
        setScannerKey((previous) => previous + 1)
    }

    return (
        <div style={styles.page}>
            <div style={styles.container}>
                <h1 style={styles.heading}>Kiểm tra vé vào rạp</h1>

                <p style={styles.description}>
                    Đưa mã QR trên vé của khách vào khung quét bên dưới.
                </p>

                {!ticket && !error && (
                    <div style={styles.scannerBox}>
                        <div id="ticket-qr-reader" />
                    </div>
                )}

                {loading && (
                    <div style={styles.message}>
                        Đang kiểm tra vé...
                    </div>
                )}

                {error && (
                    <div style={styles.errorBox}>
                        <h3>Không thể xác nhận vé</h3>
                        <p>{error}</p>
                        <button
                            type="button"
                            onClick={scanNextTicket}
                            style={styles.button}
                        >
                            Quét lại
                        </button>
                    </div>
                )}

                {ticket && (
                    <div style={styles.successBox}>
                        <h2>Vé hợp lệ</h2>

                        <p>
                            <strong>Mã vé:</strong> {ticket.ticketCode}
                        </p>

                        <p>
                            <strong>Ghế:</strong> {ticket.seatLabel}
                        </p>

                        <p>
                            <strong>Trạng thái:</strong> {ticket.status}
                        </p>

                        <p>
                            <strong>Thời gian phát hành:</strong>{' '}
                            {ticket.issuedAt
                                ? new Date(ticket.issuedAt).toLocaleString('vi-VN')
                                : 'Không có thông tin'}
                        </p>

                        <button
                            type="button"
                            onClick={scanNextTicket}
                            style={styles.button}
                        >
                            Quét vé tiếp theo
                        </button>
                    </div>
                )}
            </div>
        </div>
    )
}

const styles = {
    page: {
        padding: '32px 16px',
        minHeight: '80vh',
    },
    container: {
        maxWidth: '650px',
        margin: '0 auto',
        textAlign: 'center',
    },
    heading: {
        fontSize: '28px',
        marginBottom: '12px',
    },
    description: {
        color: '#666',
        marginBottom: '24px',
    },
    scannerBox: {
        maxWidth: '500px',
        margin: '0 auto',
        padding: '16px',
        background: '#fff',
        borderRadius: '12px',
        border: '1px solid #ddd',
    },
    message: {
        marginTop: '20px',
        padding: '16px',
        background: '#f0f0f0',
        borderRadius: '8px',
    },
    successBox: {
        marginTop: '24px',
        padding: '24px',
        background: '#e8f7ed',
        border: '1px solid #86c99a',
        borderRadius: '12px',
        textAlign: 'left',
    },
    errorBox: {
        marginTop: '24px',
        padding: '24px',
        background: '#fff0f0',
        border: '1px solid #e5a0a0',
        borderRadius: '12px',
    },
    button: {
        marginTop: '16px',
        padding: '12px 20px',
        background: '#2563eb',
        color: '#fff',
        border: 'none',
        borderRadius: '8px',
        cursor: 'pointer',
        fontSize: '15px',
    },
}

export default TicketCheckInPage

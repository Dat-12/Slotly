# Kế hoạch kiểm thử — TKB Widget

Trạng thái: khung ban đầu. Chưa có code để chạy. Mỗi case ghi rõ đầu vào và kết quả mong đợi để Worker3/Worker1 map sang unit test.

## A. Ngày hiển thị theo mốc chuyển ngày

| ID | Đầu vào | Mong đợi |
|----|---------|----------|
| A1 | Bây giờ 16:59, mốc 17:00 | Hiển thị lịch hôm nay |
| A2 | Bây giờ 17:00:00, mốc 17:00 | Hiển thị lịch ngày mai |
| A3 | Bây giờ 19:59, mốc 20:00 | Hôm nay |
| A4 | Bây giờ 20:00:00, mốc 20:00 | Ngày mai |
| A5 | Mốc 00:00 | 00:00:00 là ngày mai, 23:59:59 là hôm nay |
| A6 | Mốc 23:59 | 23:58 hôm nay, 23:59 ngày mai |
| A7 | Mốc = giờ hiện tại (đúng phút, giây 0) | Ngày mai, không phải hôm nay |
| A8 | 23:59 hôm nay → 00:00 hôm sau, mốc 17:00 | Ngày hiển thị không đổi (không nhảy 2 ngày) |
| A9 | Đổi mốc từ 17:00 sang 20:00 lúc 18:00 | Ngày hiển thị đổi từ mai về hôm nay, alarm được đặt lại |

## B. Trạng thái tiết học

| ID | Đầu vào | Mong đợi |
|----|---------|----------|
| B1 | 08:00–08:45, bây giờ 07:59 | Sắp tới |
| B2 | 08:00–08:45, bây giờ 08:00 | Đang học |
| B3 | 08:00–08:45, bây giờ 08:44 | Đang học |
| B4 | 08:00–08:45, bây giờ 08:45 | Đã học (cần chốt: mốc kết thúc là mở hay đóng) |
| B5 | Hai tiết trùng giờ 08:00–08:45 và 08:30–09:15 | Cả hai đang học, không crash |
| B6 | Tiết 23:30–00:15 | Qua nửa đêm, trạng thái đúng ở 23:59 và 00:00 |
| B7 | Ngày không có tiết | Không có tiết nào nổi bật, không crash |

## C. Nút mũi tên chuyển ngày

| ID | Đầu vào | Mong đợi |
|----|---------|----------|
| C1 | Xem ngày +1 rồi tới mốc chuyển ngày kế tiếp | Tự quay về ngày tự động (Gemini đã chốt) |
| C2 | Bấm lùi từ thứ Hai về Chủ nhật tuần trước | Đúng ngày, đúng lịch tuần |
| C3 | Bấm lùi qua 01/01 và 01/03 | Không lệch năm, không lệch tháng |
| C4 | Bấm tiến/lùi 20 lần liên tiếp | Không tràn số, không lag, không crash |
| C5 | Xem ngày không có tiết | Widget hiện trạng thái trống rõ ràng |

## D. Hẹn giờ cập nhật widget

| ID | Đầu vào | Mong đợi |
|----|---------|----------|
| D1 | Khởi động lại máy | Alarm được đặt lại, widget vẫn cập nhật |
| D2 | Đổi múi giờ (UTC+7 → UTC+9) | Ngày hiển thị và alarm tính lại theo giờ mới |
| D3 | Đổi giờ hệ thống thủ công | Widget không đứng ở ngày cũ |
| D4 | Bật tiết kiệm pin / Doze qua mốc 17:00 | Widget cập nhật trễ nhưng không sai ngày |
| D5 | App bị kill khỏi recent | Alarm vẫn chạy |

## E. Nhập lịch hàng loạt và ghi chú

| ID | Đầu vào | Mong đợi |
|----|---------|----------|
| E1 | Chuỗi rỗng | Báo lỗi, không tạo tiết rác |
| E2 | Chuỗi sai định dạng | Báo lỗi rõ, không crash |
| E3 | Chuỗi có ký tự đặc biệt, tiếng Việt có dấu | Lưu và hiển thị đúng |
| E4 | Tiết chồng lấn trong cùng ngày | Cần chốt: chặn hay cho phép |
| E5 | Ghi chú dài, ghi chú có emoji | Lưu đúng, không cắt giữa ký tự |
| E6 | Xoá ghi chú | Ghi chú biến mất, tiết vẫn còn |

## F. Cần chốt với nhóm trước khi viết test

1. Tiết kết thúc 08:45 thì 08:45 tính là "đã học" hay "đang học"? (B4)
2. Tiết chồng lấn: chặn lúc nhập hay cho phép và hiển thị cả hai? (B5, E4)
3. Sau khi bấm mũi tên, mốc chuyển ngày kế tiếp có reset về ngày tự động — đã chốt là có (C1).

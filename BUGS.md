# Lỗi tìm được — Schedule.kt

Chạy: `/data/user/0/ai.antigem/files/usr/tmp/opencode/gradle-dist/gradle-8.7/bin/gradle -p . :core:test`
Kết quả lần cuối: **48/48 PASS** (3 BulkParseEdge + 15 BulkParse + 30 Schedule).

## Đã sửa (Worker4)

- BUG-5 chặn "quá 8 giờ" không ăn với tiết qua nửa đêm (`23:00–08:00`, `23:00–22:00` lọt). Đã dùng `(end - start + 1440) % 1440`. Test xanh.

## Đã sửa (Worker3)

- BUG-1 chồng lấn qua nửa đêm — tách tiết thành 2 đoạn theo thứ, bắt được. Test xanh.
- BUG-2 tiết 0 phút / giờ ngược — `isValidPeriod` chặn. Test xanh.
- BUG-3 sai thứ — `periodStatus` ném `IllegalArgumentException`. Test xanh.
- BUG-4 cutoff ngoài 0..1439 — `isValidCutoff` + `require`. Đã có hàm cho DataStore dùng.

## Còn mở

### RISK-1 — Ném exception trong đường render widget (P1)

`periodStatus` ném `IllegalArgumentException` khi `period.day` lệch `scheduleDate`. Nếu `AppWidgetProvider` quên lọc theo thứ, widget crash khi update, người dùng thấy widget trắng/không cập nhật.
Đề xuất: Repository lọc theo thứ, và `AppWidgetProvider` bọc try/catch để không chết widget.

### RISK-2 — Tiết "qua nửa đêm" dài tới 23h59 (P2)

`isValidPeriod` chỉ chặn giờ ngược nếu `start < 12:00`. Gõ `12:00–11:00` thành tiết 23 giờ, chặn mọi tiết khác trong ngày.
Đề xuất: giới hạn thời lượng tối đa (ví dụ 8 giờ).

### RISK-3 — Thông báo lỗi nhập liệu dễ sai (P3)

`validateNoOverlap` trả `false` cho cả tiết không hợp lệ (0 phút). UI sẽ báo "trùng giờ" thay vì "giờ kết thúc phải sau giờ bắt đầu".
Đề xuất: UI gọi `isValidPeriod` trước, rồi mới `validateNoOverlap`.

## Ghi chú

- Tiết qua nửa đêm: phần đuôi sau 00:00 không hiển thị vì widget đã sang ngày mới. Gemini đã chốt chấp nhận.
- Test A3 do Worker6 sửa là đúng: QA plan ghi mốc 20:00, test cũ dùng 17:00.
- A4 vẫn dùng mốc 17:00 thay vì 20:00 như plan; kết quả không đổi nhưng chưa test đúng ranh giới 20:00. Đã thêm case F.

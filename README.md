# Slotly

Widget Android hiển thị thời khóa biểu trên màn hình chính.

> **Chỉ dành cho người Việt Nam — học sinh cấp 1, 2, 3.**
> Dự án này được viết cho học sinh Việt Nam dùng thời khóa biểu theo chương trình giáo dục Việt Nam.

## Tính năng
- Widget thời khóa biểu trên màn hình chính, có nút chuyển ngày trước/sau.
- Tự chuyển ngày theo mốc cài đặt (mặc định 17h / 20h), giữ đúng sau reboot.
- Nhập lịch hàng loạt: `T2: Toán; Văn; Anh`, tự chia giờ theo tiết (45 phút), tự nối tiết.
- Giờ giải lao riêng từng cặp tiết: `T2: Toán +5; Văn +15; Anh`.
- Mục Học thêm riêng, hiển thị tách nhóm trên widget: `T7: *Toán 19:00-20:30`.
- Bộ môn có sẵn theo cấp học (Ngoại ngữ, Hoạt động trải nghiệm, hướng nghiệp…).
- 3 kiểu widget: Material You (tự động / tùy chỉnh màu), Minimal (nền trắng / đen), Glass.
- Xem trước widget ngay trong màn Cài đặt.
- Tự kiểm bản cập nhật mới trên GitHub khi mở app.

## Cài đặt
Tải APK ở mục [Releases](../../releases), bật "Cài đặt ứng dụng không rõ nguồn gốc" cho trình duyệt/file manager, rồi cài.

## Cấu trúc
- `core/` — logic thuần Kotlin, không phụ thuộc Android: tính ngày theo mốc, trạng thái tiết, parser nhập hàng loạt, so sánh phiên bản.
- `app/` — ứng dụng Android: `MainActivity`, `BulkInputActivity`, `ScheduleViewActivity`, `SettingsActivity`, `ScheduleWidgetProvider`.

## Chạy unit test
```
gradle -p . :core:test
```

## Build APK
Cần Android SDK 35 (`sdk.dir` trong `local.properties`). Cấu hình AGP 8.5.2, Kotlin 2.0.20, minSdk 26.
```
gradle -p . :app:assembleDebug
```

## Kiểm bản cập nhật
App đọc `https://api.github.com/repos/Dat-12/Slotly/releases/latest` khi mở màn hình chính; nếu tag mới hơn `versionName` đang cài thì hiện hộp thoại tải về. Mạng lỗi thì bỏ qua, không chặn app.

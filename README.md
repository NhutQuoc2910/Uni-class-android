# Uni-Class Android

Ứng dụng EduLens cho sinh viên và giảng viên. Sinh viên tham gia lớp bằng mã mời, xem lịch và thông báo, tải tài liệu, nộp tệp, xem điểm và điểm danh bằng vị trí do điện thoại báo. Giảng viên quản lý lớp, lịch học, tài liệu, thông báo, bài tập, điểm số và phiên điểm danh. Màn chi tiết điểm danh hiển thị trạng thái Có mặt/Vắng của sinh viên.

## Công nghệ

- Java và XML, ViewBinding, ViewModel, Jetpack Navigation. Hai Activity chính phục vụ hai vai trò. Tên gói là `com.ppquang06.uniclassapp`.
- Retrofit/OkHttp gọi Spring REST. WebSocket/STOMP nhận cập nhật phiên điểm danh. Room lưu cache cục bộ.
- Giảng viên mở phiên cho buổi học trong lịch. Sinh viên lấy mã phiên đang mở từ lịch của mình. Backend kiểm tra tư cách thành viên, thời hạn, mẫu GPS, khoảng cách và thiết bị khi nhận lượt điểm danh.
- Tệp bài giảng và bài nộp đi qua API backend. Khi màn hình chính hoạt động, Android tải thông báo qua REST. Sự kiện STOMP riêng của sinh viên kích hoạt tải ngay, bên cạnh lượt tải định kỳ cho cả hai vai trò. Quyền thông báo Android cho phép hiển thị cảnh báo hệ thống.

## Build và chạy

1. Cài Android Studio, JDK 21 cho Gradle, Android SDK API 37 và Platform Tools. Gradle Wrapper dùng 9.5.0. Mã Java Android được biên dịch với mức tương thích Java 11. Thiết bị chạy từ API 24.
2. Mở thư mục repo trong Android Studio để đồng bộ Gradle và thiết lập SDK. Nếu build từ terminal, để Android Studio tạo `local.properties` hoặc khai báo đường dẫn SDK cho Gradle.
3. Dựng backend từ README của repo `Uni-class-backend`. Build APK với URL backend vừa dựng. Ví dụ dưới đây dùng Android Emulator của Android Studio và backend Docker cổng 8080.

   ```bash
   ./gradlew -PUNICLASS_API_BASE_URL=http://10.0.2.2:8080/api/v1/ testDebugUnitTest assembleDebug
   ```

4. Cài `app/build/outputs/apk/debug/app-debug.apk`. Với điện thoại thật, dùng URL HTTPS hoặc IP LAN có thể truy cập từ thiết bị. Khi bỏ qua `UNICLASS_API_BASE_URL`, Gradle dùng URL HTTPS demo đã khai báo trong [app/build.gradle.kts](app/build.gradle.kts).

Dùng `gradlew.bat` tương ứng trên Windows. Chỉ thêm `--offline` sau khi đã tải đủ các dependency. Khi nghiệm thu trên điện thoại thật, kiểm tra quyền vị trí chính xác và độ chính xác của GPS trong phòng học.

Khi hạ cấp về bản APK cũ còn dùng cache chung `uniclass_offline.db`, xóa dữ liệu ứng dụng trước lần mở đầu tiên của bản cũ. Thao tác này xóa phiên đăng nhập và dữ liệu ngoại tuyến trên thiết bị. Sau khi hạ cấp, đăng nhập và tải lại dữ liệu từ Backend.

## Kiểm tra luồng điểm danh trước khi phát hành

Dùng cùng bản backend 1st Gen cho cả APK giảng viên và sinh viên. Với backend demo chạy trên máy phát triển, đặt `UNICLASS_ATTENDANCE_TEST_URL` thành URL API của demo (gồm `/api/v1/`) và xuất `DEMO_ACCOUNT_PASSWORD` và `DEMO_ADMIN_PASSWORD` từ cấu hình demo. Chạy lệnh sau.

```bash
./gradlew :app:testDebugUnitTest --tests '*AttendanceLocalBackendTest' --rerun
```

Bài test tạo một lớp thử, cho sinh viên tham gia, mở phiên bằng tài khoản giảng viên rồi dùng tài khoản sinh viên để lấy phiên từ lịch và gửi mẫu vị trí thử. Test kiểm tra giảng viên thấy đúng sinh viên có mặt, đóng phiên và lưu trữ lớp thử. Khi quay về phiên bản QR, khôi phục đồng bộ các APK và backend theo [hướng dẫn chuyển đổi và quay lui của backend](https://github.com/NhutQuoc2910/Uni-class-backend/blob/378a3e7d72481e5ff90b41bd93f4ddd2ae8221ac/README.md#chuyển-từ-qr-sang-điểm-danh-theo-lịch).

## Điểm vào mã nguồn

- [data](app/src/main/java/com/ppquang06/uniclassapp/data) chứa Retrofit API, DTO, Room và repository.
- [ui](app/src/main/java/com/ppquang06/uniclassapp/ui) chứa các màn xác thực, sinh viên, giảng viên và thành phần dùng chung.
- [res/navigation](app/src/main/res/navigation) chứa các đồ thị điều hướng. Chuỗi giao diện tiếng Việt đặt trong [strings.xml](app/src/main/res/values/strings.xml).

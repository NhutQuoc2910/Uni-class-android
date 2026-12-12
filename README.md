# Uni-Class Android

Ứng dụng EduLens cho sinh viên và giảng viên. Sinh viên tham gia lớp bằng mã mời, xem lịch và thông báo, tải tài liệu, nộp tệp, xem điểm và quét QR điểm danh. Giảng viên quản lý lớp, lịch học, tài liệu, thông báo, bài tập, điểm số và phiên điểm danh. Màn chi tiết điểm danh hiển thị trạng thái Có mặt/Vắng của sinh viên.

## Công nghệ

- Java và XML, ViewBinding, ViewModel, Jetpack Navigation. Hai Activity chính phục vụ hai vai trò. Tên gói là `com.ppquang06.uniclassapp`.
- Retrofit/OkHttp gọi Spring REST. WebSocket/STOMP nhận cập nhật phiên điểm danh. Room lưu cache cục bộ.
- CameraX, ML Kit và ZXing phục vụ luồng QR. App giảng viên tạo QR theo phiên. Backend kiểm tra hạn mã, dữ liệu Wi-Fi/GPS theo cấu hình phiên và định danh thiết bị.
- Tệp bài giảng và bài nộp đi qua API backend. Thông báo bản demo được đọc qua API khi app hoạt động. Bản demo không cần cấu hình FCM.

## Build và chạy

1. Cài Android Studio, JDK 21 cho Gradle, Android SDK API 37 và Platform Tools. Gradle Wrapper dùng 9.5.0. Mã Java Android được biên dịch với mức tương thích Java 11. Thiết bị chạy từ API 24.
2. Mở thư mục repo trong Android Studio để đồng bộ Gradle và thiết lập SDK. Nếu build từ terminal, để Android Studio tạo `local.properties` hoặc khai báo đường dẫn SDK cho Gradle.
3. Dựng backend từ README của repo `Uni-class-backend`. Build APK với URL backend vừa dựng. Ví dụ dưới đây dùng Android Emulator của Android Studio và backend Docker cổng 8080.

   ```bash
   ./gradlew -PUNICLASS_API_BASE_URL=http://10.0.2.2:8080/api/v1/ testDebugUnitTest assembleDebug
   ```

4. Cài `app/build/outputs/apk/debug/app-debug.apk`. Với điện thoại thật, dùng URL HTTPS hoặc IP LAN có thể truy cập từ thiết bị. Khi bỏ qua `UNICLASS_API_BASE_URL`, Gradle dùng URL HTTPS demo đã khai báo trong [app/build.gradle.kts](app/build.gradle.kts).

Dùng `gradlew.bat` tương ứng trên Windows. Chỉ thêm `--offline` sau khi đã tải đủ các dependency. Kiểm tra camera, Wi-Fi và vị trí trên thiết bị thật khi nghiệm thu điểm danh.

## Điểm vào mã nguồn

- [data](app/src/main/java/com/ppquang06/uniclassapp/data) chứa Retrofit API, DTO, Room và repository.
- [ui](app/src/main/java/com/ppquang06/uniclassapp/ui) chứa các màn xác thực, sinh viên, giảng viên và thành phần dùng chung.
- [res/navigation](app/src/main/res/navigation) chứa các đồ thị điều hướng. Chuỗi giao diện tiếng Việt đặt trong [strings.xml](app/src/main/res/values/strings.xml).

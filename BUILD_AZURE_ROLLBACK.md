# Build / push Android V3 / rollback

## Cập nhật repository trên Windows
Nền PATCH: `c3b7753` (main ZIP người dùng gửi). Không áp dụng lên repository đang có thay đổi hoặc merge dang dở.

Trong `UniClass-Android-Work`, kiểm tra `git status`, `git branch --show-current`, `git rev-parse HEAD`. Nếu đã ở nhánh bugfix sạch đúng commit c3b7753, giữ nhánh đó. Nếu đang ở main đúng commit, tạo `git switch -c fix/uniclass-android-bugfix-v3`. Nếu nhánh khác đã thay đổi, tạo nhánh mới từ commit nền bằng `git switch -c fix/uniclass-android-bugfix-v3 c3b7753` sau khi xác nhận working tree sạch. Không reset hoặc ghi đè nhánh đang có công việc.

Lưu PATCH V3 vào thư mục PROJECT (cha của repository). PowerShell:
```powershell
$patch = "..\UniClass_Android_V3_from_c3b7753.patch"
Test-Path $patch
git -c core.whitespace=cr-at-eol apply --check "$patch"
# Chỉ khi check thành công:
git -c core.whitespace=cr-at-eol apply "$patch"
git status
git diff --stat
```
PATCH đã chứa Compile Hotfix; không áp dụng lại PATCH V2 hoặc hotfix cũ. Nếu wrapper báo lỗi batch label, chuẩn hóa CRLF:
```powershell
$f = (Resolve-Path .\gradlew.bat).Path
$t = [IO.File]::ReadAllText($f) -replace "\r?\n", "`r`n"
[IO.File]::WriteAllText($f, $t, [Text.UTF8Encoding]::new($false))
```
JDK 21, Android SDK theo repository (compileSdk 37), thiết lập local.properties bằng Android Studio, không commit SDK path. Test/build:
```powershell
.\gradlew.bat clean
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```
Khi tất cả PASS, stage và kiểm tra trước khi commit (không đưa local.properties, .pem, .env, keystore hoặc file secret):
```powershell
git add -A
git diff --cached --check
git diff --cached --name-only
git commit -m "fix: integrate Android V2 with latest main and safe grading"
git push -u origin HEAD
```
Chỉ dùng `git push -u origin HEAD` khi đã kiểm tra HEAD là nhánh bugfix mong muốn, không phải main. Không merge PR. APK `app/build/outputs/apk/debug/app-debug.apk`. Cài qua USB `adb devices`, `.\gradlew.bat installDebug`. Nên test bằng API test riêng: Gradle property `-PUNICLASS_API_BASE_URL=https://<test-host>/api/v1/` (thay URL thực). Mặc định repo vẫn dùng endpoint Azure hiện có.

## Azure và rollback
Android không triển khai Docker/Azure. Không chạy Flyway hoặc sửa database. Backend hiện tại cần được xác nhận có API hỗ trợ lưu nháp, phiên bản chấm điểm, tên tệp, thống kê và Gmail chi tiết. Nếu backend chưa cập nhật, giữ guard và không test ghi điểm trên production. Không tự ý thay đổi Backend.

Rollback Android: giữ APK cũ và nhánh main nguyên vẹn; tạo APK từ commit đã kiểm thử trong worktree/repo riêng hoặc cài APK cũ ký cùng key. Tránh uninstall nếu cần giữ dữ liệu cục bộ. Không force push hay reset nhánh dùng chung. Rollback Backend là thao tác riêng, không nằm trong bản Android này.

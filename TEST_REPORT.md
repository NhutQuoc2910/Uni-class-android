# Báo cáo kiểm tra Android V3

## Thực tế đã thực hiện
| Hạng mục | Kết quả |
|---|---|
| Áp dụng 2 PATCH V2 trên ZIP nền 08350342 | Thành công |
| Merge ba chiều với main c3b7753 | 4 file conflict, đã xử lý |
| Dấu conflict / unmerged entries | 0 |
| File main bị xóa | 0 |
| JDK 21 JavacTask.parse, Java 11 source level | 204 file Java, 0 lỗi cú pháp (không resolve symbol hoặc dependencies) |
| Parse XML bằng lxml | 225 file, 0 lỗi cú pháp XML (không phải AAPT) |
| Kiểm tra ID trùng trong mỗi layout chính | Không phát hiện |
| Kiểm tra field binding trực tiếp dựa trên ID layout | 44 file, không thiếu ID trực tiếp; không thay thế ViewBinding build |
| javac + harness GradeScoreParser | 12/12 case PASS (8.5, 8,5, biên, input sai) |
| git diff --check | PASS |
| PATCH V3 apply trên bản main ZIP sạch | PASS (kiểm tra lại trên repository tạm) |
| Gradle testDebugUnitTest assembleDebug | CHƯA CHẠY TEST/BUILD: wrapper không tải được Gradle 9.5.0, UnknownHostException services.gradle.org |

Không tuyên bố Maven, Gradle, AAPT, APK, UI thiết bị hoặc integration test đã pass. Test DTO phiên bản mới đã thêm nhưng chưa được JUnit chạy. Hai lỗi Javac người dùng báo đã sửa đúng vị trí trong source. Không truy cập server production.

## Checklist chạy trên thiết bị và backend test
1. Đăng ký cả SV/GV; thử catalog lỗi/mất mạng, chọn ngành/đơn vị, gửi registration.
2. Màn hình 320/360dp, font 1.0/1.3/1.5: nút chuyển SV và hai action không bị cắt, nhập 8.5/8,5.
3. API grading phải trả draftActionsSupported=true. Trên backend hỗ trợ version, kiểm tra submissionVersion, draftVersion, draftBatchVersion; lưu nháp, mở lại app, công bố một/tất cả; sinh viên và tiến độ chỉ đổi khi công bố; thử request cũ sau người khác lưu/đổi bài; không bỏ guard nếu backend cũ.
4. Upload Excel, Word, PDF, PowerPoint, TXT, tệp tiếng Việt; tên gốc khi hiển thị/tải; API path không lộ trong ô nhập link; link ngoài vẫn dùng được; xoay màn hình.
5. Thông báo 3 unread, mark all, toggle, mở từ hệ thống và điều hướng đúng target; giảng viên không thấy GRADE; thử retry lỗi PATCH và khởi động lại app. Legacy notification local-only.
6. Chi tiết lớp mở Thông báo, đủ 5 tab; mở thông báo tài liệu vào đúng tab; giữ Thành viên, Thống kê, Điểm danh.
7. Thống kê trước điểm danh và sau điểm danh, lớp khác số buổi; lịch bù/nghỉ; Backend phải trả plannedSessions/completedAttendanceSessions/recordedAttendanceCount hợp lệ.
8. Gmail chi tiết, không chứa điểm/nhận xét, quyền Admin và migration: kiểm thử riêng với Backend test đã cập nhật, không phải phần Android build.

# UniClass Android V3 — hợp nhất main c3b7753 + V2

## Nguồn và phương pháp
- Main mới: `Uni-class-android-main (4).zip`, commit `c3b7753ea4acebbbd4cc7fb2af89a630265dd699` (ZIP comment).
- Nền chung: `Uni-class-android-main (3).zip`, commit `08350342f90590efaebaef429784558f5aca774c`.
- V2 được dựng lại bằng `UniClass_Android_V2_from_Original_Main.patch` và `UniClass_Android_V2_Compile_Hotfix.patch` trên nền chung. Merge ba chiều trong repository tạm, không truy cập GitHub/Azure. Không dùng snapshot cũ ghi đè main mới.
- 4 file xung đột Git được giải quyết: LecturerCreateAssignmentFragment, LecturerNotificationsFragment, StudentNotificationsFragment và fragment_lecturer_grading. Layout tạo bài tập tự merge nhưng được rà soát để bỏ nút trùng. Không xóa file nào vốn có trên main mới.

## Chức năng giữ lại và tích hợp
- Giữ điều hướng theo `NotificationItemResponse.target`, thông báo hệ thống, điều hướng lớp/bài tập/điểm danh/lịch, profile mới, luồng hạn nộp Việt Nam, bài kiểm thử thiết bị của main mới. Khi mở thông báo tài liệu, chọn tab Tài liệu trước khi reveal item; dùng danh sách lọc giống adapter.
- Đăng ký: ô ngành/khoa/đơn vị bắt buộc, thông báo tải catalog/thử lại; sửa `setText()` hỗn hợp int/String.
- Chấm điểm: giữ bố cục hai hàng của main mới (tên SV tách khỏi nút Trước/Sau); hai nút điều hướng chữ 11sp, cao 48dp; hai nút lưu nháp/công bố 56dp, đồng inset, chữ 12sp, tối đa 2 dòng, chiều cao tăng theo font scale. Giữ các ID alias của main. Input nhận dấu chấm/phẩy; parser kiểm tra 0–10.
- Lưu nháp: gửi SAVE_DRAFT/PUBLISH_ONE/PUBLISH_ALL; đọc nháp riêng, tiến độ dựa vào điểm chính thức; không cập nhật điểm chính thức lạc quan. Khóa thao tác nếu server chưa báo draftActionsSupported. Bổ sung submissionVersion/draftVersion/draftBatchVersion vào DTO và gửi phiên bản dòng được xem xét; khi lỗi ghi, tải lại dữ liệu trước khi thử lại. Đối chiếu contract từ file NotificationDeliveryPostgresIT đã gửi trước đó. Cần kiểm thử với Backend hiện đang chạy.
- File đính kèm: giữ luồng chọn tệp/link riêng và restore khi xoay màn hình của main, ưu tiên tên gốc provider, không hiện URL API trong ô link khi upload. V2 bổ sung XLS/XLSX, PPT/PPTX, TXT, MIME phù hợp, validate và tải về theo tên gốc API. SAF/Drive có thể vẫn hiển thị tệp không hợp lệ dưới dạng disabled.
- Tài liệu: loại ANNOUNCEMENT và URGENT_ANNOUNCEMENT khỏi danh sách tài liệu cả hai vai trò.
- Thông báo: giữ điều hướng main, đồng bộ PATCH read/unread với server cho ID evt-, overlay pending theo tài khoản; bỏ danh sách opened IDs cục bộ vĩnh viễn. Nhãn Đã đọc/Chưa đọc, mark all, badge và poll; ẩn GRADE ở giảng viên. Legacy item fallback local-only.
- Thống kê: thu nhỏ font, 0% tiến độ khi chưa điểm danh và đã biết số buổi dự kiến, dấu — khi chưa có dữ liệu, mẫu số tổng buổi kế hoạch theo Backend, cảnh báo 20% chỉ tham khảo. Sửa biến rate không tồn tại thành absenceRate.
- Chi tiết lớp giảng viên: 5 tab Thông báo mặc định, Bài tập, Tài liệu, Lịch dạy định kỳ, Thay đổi lịch dạy. Giữ Thành viên, Thống kê, Điểm danh và thao tác quản lý.
- Giữ stub RepositoryOfflineCachingTest và .gitattributes cho gradlew.bat; thêm test parser, DTO và phiên bản chấm điểm.

## Phạm vi
Chỉ sửa Android trong lần này. Không sửa Backend, migration, CI của main, Admin hoặc cấu hình Azure. Gửi Gmail chi tiết, tính tổng buổi và lưu nháp bền vững là chức năng Backend; Android chỉ tích hợp API. Xem TEST_REPORT.md và BUILD_AZURE_ROLLBACK.md trước khi push.

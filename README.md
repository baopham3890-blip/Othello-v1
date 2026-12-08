# Egaroucid 8x8 Pro (Android)

Ứng dụng Android (8×8 Othello) nhúng trực tiếp nhân C++20 của **Egaroucid** (`arm64-v8a`) kèm `eval.egev2`, `eval_move_ordering_end.egev` và `book.egbk3`, thiết kế giao diện phân tích di động theo phong cách droidShimax:
- Chấm điểm `+/-` trực tiếp trên mọi nước đi hợp lệ (Vàng: tối ưu, Xanh dương: giải tàn cuộc hoàn toàn, Xanh lá: dương, Đỏ: âm).
- Thanh tua biên bản (`|<`, `<`, `>`, `>|`), dán & quét phân tích cả ván để vẽ **Biểu đồ ưu thế (Eval Graph)**.
- Chế độ **Xếp cờ tự do (Board Editor)** và **Nạp Book `.egbk3` ngoài** từ bộ nhớ điện thoại.

## Cách build APK bằng GitHub Actions
1. Tạo repository mới trên GitHub và đẩy thư mục `EgaroucidMobile` lên nhánh `main`.
2. Mở tab **Actions** -> chờ workflow **Build Egaroucid 8x8 Mobile APK** chạy xong.
3. Tải artifact `EgaroucidMobile-apk` và cài `EgaroucidMobile-release-signed.apk`.

## Bản quyền
GNU General Public License v3.0 (GPL-3.0). Mã nguồn gốc Egaroucid: https://github.com/Nyanyan/Egaroucid

# HOANGGLEEE Locket Patches

Bộ bản vá dành cho **Locket Widget** trên Android, tương thích với Morphe và không cần root. Bản chỉnh sửa do [HOANGGLEEE](https://github.com/HOANGGLEEE) duy trì.

[Tiếng Việt](#vi) · [English](#en) · [Danh sách bản vá](PATCHES.md)

<!-- PATCHES_START -->
> **Danh mục bản vá** · **139 bản vá** cho Locket Widget v1.247.3, v1.247.2 và v1.247.1 · [Chi tiết](PATCHES.md)

| Ứng dụng | Mã gói | Định dạng gói gốc | Android |
| --- | --- | --- | --- |
| Locket Widget | `com.locket.Locket` | `.apkm` | 8.1 trở lên |
<!-- PATCHES_END -->

<a id="vi"></a>

## Tiếng Việt

- **Máy ảnh và video** có chế độ chụp liên hoàn, bộ lọc màu, điều chỉnh tốc độ video và dải sáng.
- **Widget** hỗ trợ đổi giao diện, khung ảnh, đồng hồ, thời tiết và màu viền theo bạn bè.
- **Kỷ niệm và quyền riêng tư** gồm lịch, danh sách yêu thích, lưu ảnh hàng loạt, khóa sinh trắc học và sao lưu cài đặt.

Có thể quản lý các tính năng đã vá trong mục **Locket X0R** của ứng dụng. Khi có tệp `.mpp`, thêm tệp đó làm nguồn cục bộ trong **Morphe Manager**, sau đó chọn tệp `.apkm` của Locket đúng phiên bản để vá.

### Cài qua Morphe

1. Mở **Morphe Manager** → **Nguồn** → nút **+**.
2. Chọn thêm nguồn từ đường dẫn và dán `https://github.com/HOANGGLEEE/lockettt`.
3. Vào **Ứng dụng** → **Locket**, chọn tệp Locket `.apkm` gốc rồi vá và cài như thường.

Khi kho có bản mới, Morphe tự thấy và báo có bản vá mới.

### Biên dịch từ mã nguồn

```powershell
.\gradlew.bat :patches:buildAndroid
```

Gradle ghi tệp `.mpp` vào thư mục `patches/build/libs/`.

<a id="en"></a>

## English

This Morphe-compatible patch project targets Locket Widget on Android. Its features cover camera and video controls, widget styling, memories, privacy, and settings backup. See the [Locket patch catalogue](PATCHES.md) for the full list.

Add `https://github.com/HOANGGLEEE/lockettt` as a source in Morphe Manager (**Sources** → **+**), then patch Locket from **Apps**. New versions in this repository show up in Morphe as updates.

Add a built `.mpp` as a local source in Morphe Manager, then select the Locket `.apkm` matching one of the supported versions.

The source is licensed under [GPL-3.0](LICENSE). See [NOTICE](NOTICE) for upstream attribution.
